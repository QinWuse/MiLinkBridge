package io.github.qinwuse.milinkbridge.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * Optional root keep-alive for MiLink.
 *
 * <p>When enabled the companion app asks {@code su} for root and installs a
 * tiny watchdog script that periodically:
 * <ul>
 *   <li>adds MiLink and this app to the Doze / battery-optimisation whitelist</li>
 *   <li>allows background execution via appops</li>
 *   <li>puts MiLink into the active standby bucket</li>
 *   <li>raises MiLink processes to a very low {@code oom_score_adj}</li>
 * </ul>
 * Settings persist across reboots; the watchdog is re-launched by
 * {@link BootReceiver} when the option stays enabled.
 */
public final class RootKeepAlive {
    private static final String TAG = "MiLinkBridgeUI";
    private static final String PREFS = "milinkbridge_ui";
    private static final String KEY_ENABLED = "root_keepalive";
    private static final String KEY_MODE = "keepalive_mode";
    /** Keep-alive disabled. */
    public static final String MODE_OFF = "off";
    /** Root script keeps MiLink alive automatically. */
    public static final String MODE_ROOT = "root";
    /** User configures battery / autostart manually in system settings. */
    public static final String MODE_MANUAL = "manual";
    private static final String WATCHDOG_FILE = "milink_keepalive.sh";
    private static final String PID_FILE = "/data/local/tmp/milinkbridge_keepalive.pid";
    private static final String MARKER_OK = "MILINK_OK";
    private static final String MARKER_FAIL = "MILINK_FAIL";

    private static final String[] SU_BINARIES = {
            "su",
            "/data/adb/ksu/bin/su",
            "/data/adb/magisk/su",
            "/system/bin/su"
    };

    private static final ExecutorService IO = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "MB-RootKeepAlive");
        thread.setDaemon(true);
        return thread;
    });

    public interface Callback {
        void onResult(boolean ok, String detail);
    }

    private RootKeepAlive() {
    }

    /** Current keep-alive mode: off, root or manual. */
    public static String getMode(Context context) {
        if (context == null) return MODE_OFF;
        SharedPreferences prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String mode = prefs.getString(KEY_MODE, null);
        if (MODE_ROOT.equals(mode) || MODE_MANUAL.equals(mode) || MODE_OFF.equals(mode)) {
            return mode;
        }
        // Migrate the legacy boolean flag written by older versions.
        return prefs.getBoolean(KEY_ENABLED, false) ? MODE_ROOT : MODE_OFF;
    }

    /** Persists the selected keep-alive mode. */
    public static void setMode(Context context, String mode) {
        if (context == null) return;
        String normalized = MODE_ROOT.equals(mode) || MODE_MANUAL.equals(mode) ? mode : MODE_OFF;
        SharedPreferences prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        prefs.edit()
                .putString(KEY_MODE, normalized)
                .putBoolean(KEY_ENABLED, MODE_ROOT.equals(normalized))
                .apply();
    }

    /** True only when root keep-alive is the selected mode. */
    public static boolean isEnabled(Context context) {
        return MODE_ROOT.equals(getMode(context));
    }

    /** Applies (or removes) root keep-alive on a background thread. */
    public static void applyAsync(Context context, boolean enable, Callback callback) {
        if (context == null) return;
        Context resolved = context.getApplicationContext();
        final Context app = resolved == null ? context : resolved;
        IO.execute(() -> {
            boolean ok = false;
            String detail;
            try {
                if (enable) {
                    File script = writeWatchdog(app);
                    detail = runSu(buildEnableLauncher(script.getAbsolutePath()));
                    ok = detail.contains(MARKER_OK);
                } else {
                    detail = runSu(buildDisableScript());
                    ok = detail.contains(MARKER_OK);
                }
                Log.i(TAG, "[keepalive] enable=" + enable + " ok=" + ok
                        + " output=" + detail.replace('\n', ' ').trim());
            } catch (Throwable error) {
                detail = error.toString();
                Log.w(TAG, "[keepalive] enable=" + enable + " failed: " + error, error);
            }
            if (callback != null) {
                callback.onResult(ok, detail == null ? "" : detail);
            }
        });
    }

    private static File writeWatchdog(Context app) throws IOException {
        File script = new File(app.getFilesDir(), WATCHDOG_FILE);
        byte[] data = buildWatchdogScript().getBytes(StandardCharsets.UTF_8);
        try (FileOutputStream out = new FileOutputStream(script)) {
            out.write(data);
            out.flush();
        }
        return script;
    }

    private static String buildWatchdogScript() {
        return String.join("\n",
                "#!/system/bin/sh",
                "# MiLink Bridge root keep-alive watchdog",
                "PIDFILE=" + PID_FILE,
                "if [ -f \"$PIDFILE\" ]; then",
                "  OLD=$(cat \"$PIDFILE\" 2>/dev/null)",
                "  if [ -n \"$OLD\" ] && kill -0 \"$OLD\" 2>/dev/null; then",
                "    exit 0",
                "  fi",
                "fi",
                "echo $$ > \"$PIDFILE\"",
                "while true; do",
                "  cmd deviceidle whitelist +com.milink.service >/dev/null 2>&1",
                "  cmd deviceidle whitelist +io.github.qinwuse.milinkbridge >/dev/null 2>&1",
                "  cmd appops set com.milink.service RUN_IN_BACKGROUND allow >/dev/null 2>&1",
                "  cmd appops set com.milink.service RUN_ANY_IN_BACKGROUND allow >/dev/null 2>&1",
                "  cmd appops set io.github.qinwuse.milinkbridge RUN_IN_BACKGROUND allow >/dev/null 2>&1",
                "  cmd appops set io.github.qinwuse.milinkbridge RUN_ANY_IN_BACKGROUND allow >/dev/null 2>&1",
                "  am set-standby-bucket com.milink.service active >/dev/null 2>&1",
                "  am set-standby-bucket io.github.qinwuse.milinkbridge active >/dev/null 2>&1",
                "  for d in /proc/[0-9]*; do",
                // 不再调用 Toybox tr 读取 cmdline：进程刚退出时残留的
                // /proc/$pid 可能让 tr 收不到 EOF 而空转占满 CPU。
                // 用 shell 内建 read 读取单行 comm，并先确认进程文件仍可读。
                "    [ -r \"$d/status\" ] || continue",
                "    [ -r \"$d/comm\" ] || continue",
                "    C=\"\"",
                "    IFS= read -r C < \"$d/comm\" 2>/dev/null || continue",
                "    case \"$C\" in",
                "      com.milink.serv*|com.milink.cros*)",
                "        echo -900 > \"$d/oom_score_adj\" 2>/dev/null",
                "        ;;",
                "    esac",
                "  done",
                "  sleep 30",
                "done",
                "");
    }

    private static String buildStopOldWatchdogScript() {
        return String.join("\n",
                "PIDFILE=" + PID_FILE,
                "if [ -f \"$PIDFILE\" ]; then",
                "  OLD=$(cat \"$PIDFILE\" 2>/dev/null)",
                "  case \"$OLD\" in ''|*[!0-9]*) OLD=\"\" ;; esac",
                "  if [ -n \"$OLD\" ] && kill -0 \"$OLD\" 2>/dev/null; then",
                "    # 先结束旧看门狗的子进程（例如旧版脚本遗留的 tr），",
                "    # 再结束旧脚本，避免遗留高 CPU 子进程。",
                "    for s in /proc/[0-9]*/stat; do",
                "      [ -r \"$s\" ] || continue",
                "      IFS= read -r L < \"$s\" 2>/dev/null || continue",
                "      R=${L##*) }",
                "      set -- $R",
                "      if [ \"$2\" = \"$OLD\" ]; then",
                "        P=${s#/proc/}",
                "        P=${P%/stat}",
                "        case \"$P\" in ''|*[!0-9]*) ;; *) kill -9 \"$P\" 2>/dev/null ;; esac",
                "      fi",
                "    done",
                "    kill \"$OLD\" 2>/dev/null",
                "    sleep 1",
                "    kill -9 \"$OLD\" 2>/dev/null",
                "  fi",
                "  rm -f \"$PIDFILE\"",
                "fi");
    }

    private static String buildEnableLauncher(String scriptPath) {
        return String.join("\n",
                buildStopOldWatchdogScript(),
                "if command -v nohup >/dev/null 2>&1; then",
                "  nohup sh '" + scriptPath + "' >/dev/null 2>&1 &",
                "else",
                "  sh '" + scriptPath + "' >/dev/null 2>&1 &",
                "fi",
                "sleep 1",
                "if [ -f \"$PIDFILE\" ] && kill -0 \"$(cat \"$PIDFILE\")\" 2>/dev/null; then",
                "  echo " + MARKER_OK,
                "else",
                "  echo " + MARKER_FAIL,
                "fi",
                "");
    }

    private static String buildDisableScript() {
        return String.join("\n",
                buildStopOldWatchdogScript(),
                "cmd deviceidle whitelist -com.milink.service >/dev/null 2>&1",
                "cmd deviceidle whitelist -io.github.qinwuse.milinkbridge >/dev/null 2>&1",
                "cmd appops set com.milink.service RUN_IN_BACKGROUND default >/dev/null 2>&1",
                "cmd appops set com.milink.service RUN_ANY_IN_BACKGROUND default >/dev/null 2>&1",
                "cmd appops set io.github.qinwuse.milinkbridge RUN_IN_BACKGROUND default >/dev/null 2>&1",
                "cmd appops set io.github.qinwuse.milinkbridge RUN_ANY_IN_BACKGROUND default >/dev/null 2>&1",
                "echo " + MARKER_OK,
                "");
    }

    /**
     * Runs a shell script through root. Tries common su paths and reports the
     * merged stdout/stderr output.
     */
    private static String runSu(String script) {
        for (String su : SU_BINARIES) {
            Process process = null;
            try {
                ProcessBuilder builder = new ProcessBuilder(su, "-c", "sh");
                builder.redirectErrorStream(true);
                process = builder.start();
                try (OutputStream stdin = process.getOutputStream()) {
                    stdin.write(script.getBytes(StandardCharsets.UTF_8));
                    stdin.flush();
                }
                boolean finished = process.waitFor(60, TimeUnit.SECONDS);
                if (!finished) {
                    process.destroy();
                    return "TIMEOUT";
                }
                StringBuilder output = new StringBuilder();
                try (BufferedReader reader = new BufferedReader(
                        new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        if (output.length() > 0) output.append('\n');
                        output.append(line);
                    }
                }
                int code = process.exitValue();
                String text = output.toString();
                if (code == 0 || text.contains(MARKER_OK) || text.contains(MARKER_FAIL)) {
                    return text;
                }
                Log.w(TAG, "[keepalive] " + su + " exit=" + code + " output=" + text);
            } catch (IOException missing) {
                Log.d(TAG, "[keepalive] su candidate failed: " + su + " (" + missing + ")");
            } catch (Throwable error) {
                Log.w(TAG, "[keepalive] su candidate error: " + su + " (" + error + ")");
            } finally {
                if (process != null) process.destroy();
            }
        }
        return "NO_SU";
    }
}
