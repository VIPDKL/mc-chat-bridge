package com.mc.chatbridge;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** 开机/升级/心跳时尽力恢复 HTTP 与悬浮窗；Android 后台限制下不保证 100% 成功。 */
public class BootReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent == null ? "" : intent.getAction();
        if (action == null) {
            return;
        }
        final Context app = context.getApplicationContext();
        Config cfg = Config.get(app);
        boolean bootLike = KeepAlive.ACTION_HEARTBEAT.equals(action)
                || Intent.ACTION_BOOT_COMPLETED.equals(action)
                || "android.intent.action.QUICKBOOT_POWERON".equals(action)
                || Intent.ACTION_MY_PACKAGE_REPLACED.equals(action);
        if (!bootLike) {
            return;
        }
        if (!cfg.autoStartHttp()) {
            if (cfg.keepAlive()) {
                KeepAlive.scheduleHeartbeat(app);
            }
            return;
        }
        if (bootLike) {
            new Thread(() -> {
                try {
                    if (!HttpServer.get(app).isRunning()) {
                        HttpServer.get(app).start(cfg.port());
                    }
                } catch (Throwable t) {
                    LogStore.get(app).add("local", "BOOT", "-", 0, "恢复 HTTP 失败：" + t.getMessage());
                }
            }, "mc-boot-http").start();
            if (cfg.overlayEnabled() && cfg.keepAlive()) {
                KeepAlive.startOverlay(app);
            }
        }
        if (cfg.keepAlive()) {
            KeepAlive.scheduleHeartbeat(app);
            KeepAlive.scheduleJobs(app);
            KeepAlive.startGuard(app);
        }
    }
}
