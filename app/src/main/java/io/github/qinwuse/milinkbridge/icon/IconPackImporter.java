package io.github.qinwuse.milinkbridge.icon;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.Log;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Imports user-supplied icon packs (ZIP files) into the app's private storage.
 *
 * <p>Every image entry's base name is treated as an iOS bundle id, e.g.
 * {@code com.tencent.xin.png} or {@code icons/com.taobao.fleamarket.webp}.
 * Supported formats: PNG / JPG / WEBP. Images are center-cropped to a square,
 * scaled down to at most 512px and rounded to a squircle, then stored under
 * {@code files/custom_icons/<safe app id>.png}. Custom icons take priority over
 * the built-in pack and the online App Store cache.
 */
public final class IconPackImporter {
    private static final String TAG = "MiLinkBridge";
    public static final String DIR_NAME = "custom_icons";
    public static final String MARKER_NAME = ".pack";
    private static final int MAX_ENTRY_BYTES = 4 * 1024 * 1024;
    private static final int MAX_TOTAL_BYTES = 32 * 1024 * 1024;
    private static final int MAX_ICONS = 400;
    private static final int MAX_ICON_SIZE = 512;
    /**
     * Cached version token. Icon lookups read it for every row during
     * composition, so re-reading the marker (and scanning the directory when
     * no pack exists) on each call caused visible frame drops when switching
     * tabs. The token is refreshed whenever a pack is imported or cleared.
     */
    private static volatile String cachedVersionToken;

    private IconPackImporter() {
    }

    public static File customDir(Context context) {
        return new File(context.getFilesDir(), DIR_NAME);
    }

    public static File customFile(Context context, String appId) {
        return new File(customDir(context), IconStore.safeName(appId) + ".png");
    }

    /** Number of custom icons currently installed. */
    public static int customIconCount(Context context) {
        File[] files = customDir(context).listFiles((d, name) ->
                name.endsWith(".png") && !name.startsWith("."));
        return files == null ? 0 : files.length;
    }

    /** Version token that changes whenever icons are imported or cleared. */
    public static String readVersionToken(Context context) {
        String cached = cachedVersionToken;
        if (cached != null) return cached;
        String token = null;
        File marker = new File(customDir(context), MARKER_NAME);
        if (marker.isFile()) {
            try (InputStream in = new FileInputStream(marker)) {
                byte[] data = readLimited(in, 128);
                token = new String(data, StandardCharsets.UTF_8).trim();
            } catch (Throwable ignored) {
            }
        }
        if (token == null || token.isEmpty()) {
            // Custom icons are only ever written together with the marker, so a
            // missing marker means no custom pack is installed. Avoid listing
            // the directory here: this method sits on the per-row hot path.
            token = "0:0";
        }
        cachedVersionToken = token;
        return token;
    }

    /**
     * Imports all valid images from a ZIP stream. Returns the number of icons
     * written. Throws IOException when the archive has no usable image at all.
     */
    public static int importZip(Context context, InputStream input) throws IOException {
        Context app = context.getApplicationContext();
        if (app == null) app = context;
        File dir = customDir(app);
        if (!dir.isDirectory() && !dir.mkdirs()) {
            throw new IOException("无法创建自定义图标目录");
        }
        int imported = 0;
        int entries = 0;
        int totalBytes = 0;
        ZipInputStream zip = new ZipInputStream(input);
        ZipEntry entry;
        while ((entry = zip.getNextEntry()) != null) {
            if (entry.isDirectory()) continue;
            String name = entry.getName() == null ? "" : entry.getName().replace('\\', '/');
            String base = name.substring(name.lastIndexOf('/') + 1).trim();
            if (base.isEmpty() || base.startsWith(".") || name.contains("__MACOSX/")) continue;
            String lower = base.toLowerCase(Locale.ROOT);
            int dot = lower.lastIndexOf('.');
            if (dot <= 0) continue;
            String ext = lower.substring(dot + 1);
            if (!ext.equals("png") && !ext.equals("jpg") && !ext.equals("jpeg")
                    && !ext.equals("webp")) {
                continue;
            }
            if (++entries > MAX_ICONS) {
                Log.w(TAG, "[iconpack] too many entries, stopping at " + MAX_ICONS);
                break;
            }
            byte[] data;
            try {
                data = readEntry(zip, MAX_ENTRY_BYTES);
            } catch (IOException tooLarge) {
                Log.w(TAG, "[iconpack] skip oversized entry " + name);
                continue;
            }
            totalBytes += data.length;
            if (totalBytes > MAX_TOTAL_BYTES) {
                throw new IOException("图标包解压后体积过大（限制 32 MB）");
            }
            String appId = base.substring(0, dot).trim();
            if (appId.isEmpty()) continue;
            Bitmap bitmap = BitmapFactory.decodeByteArray(data, 0, data.length);
            if (bitmap == null) {
                Log.w(TAG, "[iconpack] skip undecodable image " + name);
                continue;
            }
            Bitmap prepared = prepare(bitmap);
            if (!bitmap.isRecycled() && prepared != bitmap) bitmap.recycle();
            if (prepared == null) continue;
            try {
                writePng(prepared, customFile(app, appId));
                imported++;
                Log.i(TAG, "[iconpack] imported " + appId + " from " + base);
            } catch (Throwable error) {
                Log.w(TAG, "[iconpack] write failed for " + appId + ": " + error);
            } finally {
                if (!prepared.isRecycled()) prepared.recycle();
            }
        }
        if (imported == 0) {
            throw new IOException("ZIP 中没有找到可用的 PNG/JPG/WEBP 图标");
        }
        writeMarker(app, imported);
        return imported;
    }

    /** Deletes all custom icons and invalidates the version token. */
    public static void clear(Context context) {
        Context app = context.getApplicationContext();
        if (app == null) app = context;
        File dir = customDir(app);
        File[] files = dir.listFiles();
        if (files != null) {
            for (File file : files) {
                //noinspection ResultOfMethodCallIgnored
                file.delete();
            }
        }
        writeMarker(app, 0);
    }

    private static void writeMarker(Context context, int count) {
        File dir = customDir(context);
        if (!dir.isDirectory() && !dir.mkdirs()) return;
        String token = "v" + System.currentTimeMillis() + ":" + customIconCount(context);
        File temp = new File(dir, MARKER_NAME + ".tmp");
        try (FileOutputStream out = new FileOutputStream(temp)) {
            out.write(token.getBytes(StandardCharsets.UTF_8));
            out.flush();
        } catch (Throwable error) {
            Log.w(TAG, "[iconpack] marker write failed: " + error);
            return;
        }
        File marker = new File(dir, MARKER_NAME);
        if (!temp.renameTo(marker)) {
            try (FileOutputStream out = new FileOutputStream(marker)) {
                out.write(token.getBytes(StandardCharsets.UTF_8));
            } catch (Throwable ignored) {
            }
            //noinspection ResultOfMethodCallIgnored
            temp.delete();
        }
        cachedVersionToken = token;
        Log.i(TAG, "[iconpack] marker updated count=" + count + " token=" + token);
    }

    private static Bitmap prepare(Bitmap source) {
        try {
            int w = source.getWidth();
            int h = source.getHeight();
            if (w <= 0 || h <= 0) return null;
            int side = Math.min(w, h);
            Bitmap square;
            if (w == h) {
                square = source;
            } else {
                square = Bitmap.createBitmap(source, (w - side) / 2, (h - side) / 2, side, side);
            }
            if (side > MAX_ICON_SIZE) {
                Bitmap scaled = Bitmap.createScaledBitmap(square, MAX_ICON_SIZE, MAX_ICON_SIZE, true);
                if (square != source && !square.isRecycled()) square.recycle();
                square = scaled;
            }
            Bitmap rounded = IconStore.roundCorners(square, 0.22f);
            if (rounded != null && rounded != square
                    && square != source && !square.isRecycled()) {
                square.recycle();
            }
            return rounded;
        } catch (Throwable error) {
            Log.w(TAG, "[iconpack] prepare failed: " + error);
            return null;
        }
    }

    private static void writePng(Bitmap bitmap, File target) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
        byte[] png = out.toByteArray();
        File parent = target.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
            throw new IOException("无法创建目录");
        }
        File temp = new File(parent, target.getName() + ".tmp");
        try (FileOutputStream fos = new FileOutputStream(temp)) {
            fos.write(png);
            fos.flush();
        }
        if (!temp.renameTo(target)) {
            try (FileOutputStream fos = new FileOutputStream(target)) {
                fos.write(png);
                fos.flush();
            }
            //noinspection ResultOfMethodCallIgnored
            temp.delete();
        }
    }

    private static byte[] readEntry(InputStream in, int maxBytes) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int total = 0;
        int read;
        while ((read = in.read(buffer)) != -1) {
            total += read;
            if (total > maxBytes) throw new IOException("entry too large");
            out.write(buffer, 0, read);
        }
        return out.toByteArray();
    }

    private static byte[] readLimited(InputStream in, int maxBytes) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[512];
        int total = 0;
        int read;
        while ((read = in.read(buffer)) != -1) {
            total += read;
            if (total > maxBytes) break;
            out.write(buffer, 0, read);
        }
        return out.toByteArray();
    }
}
