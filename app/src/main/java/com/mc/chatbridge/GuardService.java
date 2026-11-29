package com.mc.chatbridge;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;

/**
 * 常驻守护前台服务：即使投屏监听停止，也尽量让进程、HTTP 和悬浮窗活着。
 * Android 无 Root 时仍可能被厂商杀死，本服务只是多一条保活路径。
 */
public class GuardService extends Service {

    public static final String ACTION_START = "com.mc.chatbridge.GUARD_START";
    public static final String ACTION_STOP = "com.mc.chatbridge.GUARD_STOP";
    private static final int NOTIFY_ID = 1104;
    private static final String CHANNEL = "mc_bridge_guard";
    private static volatile boolean running;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private PowerManager.WakeLock screenLock;
    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            try {
                Config cfg = Config.get(GuardService.this);
                if (!cfg.keepAlive()) {
                    stopSelf();
                    return;
                }
                if (cfg.autoStartHttp() && !HttpServer.get(GuardService.this).isRunning()) {
                    final int port = cfg.port();
                    new Thread(() -> {
                        try {
                            HttpServer.get(GuardService.this).start(port);
                        } catch (Throwable t) {
                            LogStore.get(GuardService.this).add("local", "GUARD", "-", 0,
                                    "恢复 HTTP 失败：" + t.getMessage());
                        }
                    }, "mc-guard-http").start();
                }
                if (cfg.overlayEnabled() && !OverlayService.isRunning()) {
                    KeepAlive.startOverlay(GuardService.this);
                }
                syncScreenLock(cfg.keepScreenOn());
                handler.postDelayed(this, 60_000L);
            } catch (Throwable ignored) {
                handler.postDelayed(this, 60_000L);
            }
        }
    };

    public static boolean isRunning() {
        return running;
    }

    public static void start(Context c) {
        if (c == null) {
            return;
        }
        try {
            Intent i = new Intent(c, GuardService.class);
            i.setAction(ACTION_START);
            if (Build.VERSION.SDK_INT >= 26) {
                c.startForegroundService(i);
            } else {
                c.startService(i);
            }
        } catch (Throwable t) {
            LogStore.get(c).add("local", "GUARD", "-", 0, "启动守护服务失败：" + t.getMessage());
        }
    }

    public static void stop(Context c) {
        try {
            c.stopService(new Intent(c, GuardService.class));
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        running = true;
        createChannel();
        Notification n = new Notification.Builder(this, CHANNEL)
                .setContentTitle("MC 聊天桥守护中")
                .setContentText("保持后台服务与 HTTP 接口存活")
                .setSmallIcon(android.R.drawable.ic_menu_compass)
                .setOngoing(true)
                .setContentIntent(PendingIntent.getActivity(this, 0,
                        new Intent(this, MainActivity.class),
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE))
                .build();
        startForeground(NOTIFY_ID, n);
        syncScreenLock(Config.get(this).keepScreenOn());
        handler.postDelayed(tick, 5_000L);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? ACTION_START : intent.getAction();
        if (ACTION_STOP.equals(action)) {
            stopSelf();
            return START_NOT_STICKY;
        }
        return START_STICKY;
    }

    private void syncScreenLock(boolean want) {
        try {
            if (want) {
                if (screenLock == null) {
                    PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
                    if (pm == null) {
                        return;
                    }
                    screenLock = pm.newWakeLock(PowerManager.SCREEN_BRIGHT_WAKE_LOCK
                            | PowerManager.ON_AFTER_RELEASE, "mcchatbridge:guard-screen");
                    screenLock.setReferenceCounted(false);
                }
                if (!screenLock.isHeld()) {
                    screenLock.acquire();
                }
            } else if (screenLock != null && screenLock.isHeld()) {
                screenLock.release();
            }
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void onDestroy() {
        running = false;
        handler.removeCallbacks(tick);
        try {
            if (screenLock != null && screenLock.isHeld()) {
                screenLock.release();
            }
        } catch (Throwable ignored) {
        }
        super.onDestroy();
        try {
            if (Config.get(this).keepAlive()) {
                KeepAlive.scheduleHeartbeat(this);
                KeepAlive.scheduleJobs(this);
            }
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        try {
            if (Config.get(this).keepAlive()) {
                KeepAlive.scheduleHeartbeat(this);
                KeepAlive.scheduleJobs(this);
            }
        } catch (Throwable ignored) {
        }
        super.onTaskRemoved(rootIntent);
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT < 26) {
            return;
        }
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) {
            return;
        }
        NotificationChannel ch = new NotificationChannel(CHANNEL, "后台守护", NotificationManager.IMPORTANCE_LOW);
        ch.setDescription("保持聊天桥后台服务存活");
        nm.createNotificationChannel(ch);
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
