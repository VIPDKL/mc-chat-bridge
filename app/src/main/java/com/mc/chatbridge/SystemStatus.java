package com.mc.chatbridge;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Environment;
import android.os.PowerManager;
import android.os.StatFs;
import android.provider.Settings;

/** 汇总 App 运行状态、权限、电池、存储、Shizuku 等，供 App 与后台展示。 */
public final class SystemStatus {

    private SystemStatus() {
    }

    public static boolean notificationGranted(Context c) {
        try {
            if (Build.VERSION.SDK_INT >= 33) {
                return c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
            }
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean accessibilityEnabled(Context c) {
        try {
            String enabled = Settings.Secure.getString(c.getContentResolver(),
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            if (enabled == null) {
                return false;
            }
            return enabled.contains(c.getPackageName() + "/")
                    || enabled.contains(c.getPackageName() + "." + ChatAccessibilityService.class.getSimpleName());
        } catch (Throwable t) {
            return false;
        }
    }

    public static int batteryPercent(Context c) {
        try {
            Intent it = c.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (it == null) {
                return -1;
            }
            int level = it.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            int scale = it.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
            if (level < 0 || scale <= 0) {
                return -1;
            }
            return Math.round(level * 100f / scale);
        } catch (Throwable t) {
            return -1;
        }
    }

    public static boolean charging(Context c) {
        try {
            Intent it = c.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (it == null) {
                return false;
            }
            int status = it.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
            return status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL;
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean screenOn(Context c) {
        try {
            PowerManager pm = (PowerManager) c.getSystemService(Context.POWER_SERVICE);
            return pm != null && pm.isInteractive();
        } catch (Throwable t) {
            return false;
        }
    }

    public static String json(Context c) {
        Config cfg = Config.get(c);
        int httpPort = HttpServer.get(c).port();
        if (httpPort <= 0) {
            httpPort = cfg.port();
        }
        StringBuilder sb = new StringBuilder("{\"ok\":true");
        sb.append(",\"running\":").append(CaptureService.isRunning());
        sb.append(",\"port\":").append(httpPort);
        sb.append(",\"port_cfg\":").append(cfg.port());
        sb.append(",\"http_error\":\"").append(Util.jsonEscape(HttpServer.get(c).lastError())).append("\"");
        sb.append(",\"overlay\":").append(OverlayService.isRunning());
        sb.append(",\"guard\":").append(GuardService.isRunning());
        sb.append(",\"keep_screen_on\":").append(cfg.keepScreenOn());
        sb.append(",\"keep_alive\":").append(cfg.keepAlive());
        sb.append(",\"messages\":").append(ChatStore.get().size());
        sb.append(",\"battery\":").append(batteryPercent(c));
        sb.append(",\"charging\":").append(charging(c));
        sb.append(",\"screen_on\":").append(screenOn(c));
        sb.append(",\"notif\":").append(notificationGranted(c));
        sb.append(",\"overlay_perm\":").append(KeepAlive.canDrawOverlays(c));
        sb.append(",\"all_files\":").append(KeepAlive.allFilesGranted(c));
        sb.append(",\"battery_exempt\":").append(KeepAlive.isBatteryExempt(c));
        sb.append(",\"accessibility\":").append(accessibilityEnabled(c));
        sb.append(",\"shizuku\":").append(ShizukuHelper.statusJson(c));
        sb.append(",\"device\":{\"model\":\"").append(Util.jsonEscape(Build.MANUFACTURER + " " + Build.MODEL))
                .append("\",\"sdk\":").append(Build.VERSION.SDK_INT)
                .append(",\"release\":\"").append(Util.jsonEscape(Build.VERSION.RELEASE)).append("\"}");
        try {
            StatFs st = new StatFs(Environment.getExternalStorageDirectory().getAbsolutePath());
            long total = st.getTotalBytes();
            long free = st.getAvailableBytes();
            sb.append(",\"storage\":{\"total\":").append(total)
                    .append(",\"free\":").append(free)
                    .append(",\"total_text\":\"").append(FileBrowser.humanSize(total)).append("\"")
                    .append(",\"free_text\":\"").append(FileBrowser.humanSize(free)).append("\"}");
        } catch (Throwable ignored) {
            sb.append(",\"storage\":null");
        }
        sb.append('}');
        return sb.toString();
    }
}
