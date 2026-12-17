package com.qinwuse.milinkbridge.app;

import android.app.Activity;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.view.ViewGroup;
import android.widget.ScrollView;
import android.widget.TextView;

import com.qinwuse.milinkbridge.BuildConfig;

/** Module status screen: static feature summary and setup instructions. */
public class MainActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        float density = getResources().getDisplayMetrics().density;
        int pad = (int) (24 * density);

        TextView text = new TextView(this);
        text.setTextSize(15);
        text.setLineSpacing(0, 1.25f);
        text.setPadding(pad, pad * 2, pad, pad);
        text.setTextIsSelectable(true);
        text.setText(buildText());

        ScrollView scroll = new ScrollView(this);
        scroll.addView(text, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(scroll);
    }

    private String buildText() {
        String milinkVersion = "未安装";
        try {
            milinkVersion = getPackageManager()
                    .getPackageInfo("com.milink.service", 0).versionName;
        } catch (PackageManager.NameNotFoundException ignored) {
        }

        return "MiLink Bridge\n\n"
                + "版本：" + BuildConfig.VERSION_NAME + "（" + BuildConfig.VERSION_CODE + "）\n"
                + "作用域：com.milink.service\n"
                + "注入进程：com.milink.service.persistent / com.milink.crossdeviceservice\n"
                + "本机小米互联服务：" + milinkVersion + "\n\n"
                + "功能\n"
                + "• iPhone → 小米：放行全部应用通知（解除类别过滤与 4 应用订阅名单）\n"
                + "• 应用图标同步：优先使用小米本机已安装应用的图标；未安装的应用按 iOS 包名\n"
                + "  从 App Store 查询并缓存官方图标；首次遇到时临时显示文字徽标\n"
                + "• 小米 → iPhone：仅放行 iPhone 目标的客户端限制（云端订阅校验仍会拒绝名单外包名）\n\n"
                + "启用步骤\n"
                + "1. 在 LSPosed 管理器中启用 MiLink Bridge（作用域自动包含 com.milink.service）\n"
                + "2. 重启 com.milink.service（或重启设备）；必要时开关一次蓝牙触发通知重推\n"
                + "3. 电脑执行：adb logcat -s MiLinkBridge\n"
                + "4. 在 iPhone 上触发任意应用通知，查看 IN-* 与 [icon] 日志\n\n"
                + "日志字段\n"
                + "  [IN-valid]      iPhone 通知类别/事件校验结果\n"
                + "  [IN-subscribed] iOS 应用订阅名单校验结果\n"
                + "  [icon]          图标解析结果（本地包名 / appstore / badge）\n"
                + "  OUT-*           小米 → iPhone 方向的观测日志\n";
    }
}
