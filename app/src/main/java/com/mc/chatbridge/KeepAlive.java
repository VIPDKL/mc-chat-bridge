package com.mc.chatbridge;

import android.app.Activity;
import android.app.AlarmManager;
import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.PowerManager;
import android.provider.Settings;

/** 保活与系统设置跳转的集中入口。 */
public final class KeepAlive {

    public static final String ACTION_HEARTBEAT = "com.mc.chatbridge.HEARTBEAT";
    private static final int HEARTBEAT_REQ = 2201;
    private static final int JOB_ID = 3301;

    private KeepAlive() {
    }

    public static boolean isBatteryExempt(Context c) {
        try {
            PowerManager pm = (PowerManager) c.getSystemService(Context.POWER_SERVICE);
            return pm != null && pm.isIgnoringBatteryOptimizations(c.getPackageName());
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean canDrawOverlays(Context c) {
        try {
            return Settings.canDrawOverlays(c);
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean allFilesGranted(Context c) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                return android.os.Environment.isExternalStorageManager();
            }
            return c.checkSelfPermission(android.Manifest.permission.READ_EXTERNAL_STORAGE)
                    == android.content.pm.PackageManager.PERMISSION_GRANTED;
        } catch (Throwable t) {
            return false;
        }
    }

    public static void openAllFilesSettings(Context c) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            openAppDetails(c);
            return;
        }
        try {
            Intent i = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION);
            i.setData(Uri.parse("package:" + c.getPackageName()));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(i);
        } catch (Throwable t) {
            try {
                Intent i = new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                c.startActivity(i);
            } catch (Throwable ignored) {
            }
        }
    }

    public static void openOverlaySettings(Context c) {
        try {
            Intent i = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION);
            i.setData(Uri.parse("package:" + c.getPackageName()));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(i);
        } catch (Throwable t) {
            try {
                Intent i = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                c.startActivity(i);
            } catch (Throwable ignored) {
            }
        }
    }

    public static void requestIgnoreBattery(Activity a) {
        try {
            Intent i = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
            i.setData(Uri.parse("package:" + a.getPackageName()));
            a.startActivity(i);
        } catch (Throwable t) {
            try {
                a.startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
            } catch (Throwable ignored) {
            }
        }
    }

    public static void openAppDetails(Context c) {
        try {
            Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
            i.setData(Uri.parse("package:" + c.getPackageName()));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(i);
        } catch (Throwable ignored) {
        }
    }

    public static void scheduleHeartbeat(Context c) {
        try {
            AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
            if (am == null) {
                return;
            }
            Intent i = new Intent(c, BootReceiver.class);
            i.setAction(ACTION_HEARTBEAT);
            PendingIntent pi = PendingIntent.getBroadcast(c, HEARTBEAT_REQ, i,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            am.setInexactRepeating(AlarmManager.RTC_WAKEUP,
                    System.currentTimeMillis() + 15 * 60 * 1000L,
                    AlarmManager.INTERVAL_FIFTEEN_MINUTES, pi);
        } catch (Throwable t) {
            LogStore.get(c).add("local", "KEEPALIVE", "-", 0, "心跳注册失败：" + t.getMessage());
        }
    }

    public static void cancelHeartbeat(Context c) {
        try {
            AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
            Intent i = new Intent(c, BootReceiver.class);
            i.setAction(ACTION_HEARTBEAT);
            PendingIntent pi = PendingIntent.getBroadcast(c, HEARTBEAT_REQ, i,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            if (am != null) {
                am.cancel(pi);
            }
        } catch (Throwable ignored) {
        }
    }

    public static void scheduleJobs(Context c) {
        try {
            JobScheduler js = (JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
            if (js == null) {
                return;
            }
            JobInfo job = new JobInfo.Builder(JOB_ID, new ComponentName(c, KeepAliveJobService.class))
                    .setPeriodic(15 * 60 * 1000L)
                    .setPersisted(true)
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_NONE)
                    .build();
            js.schedule(job);
        } catch (Throwable t) {
            LogStore.get(c).add("local", "KEEPALIVE", "-", 0, "JobScheduler 注册失败：" + t.getMessage());
        }
    }

    public static void cancelJobs(Context c) {
        try {
            JobScheduler js = (JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
            if (js != null) {
                js.cancel(JOB_ID);
            }
        } catch (Throwable ignored) {
        }
    }

    public static void startGuard(Context c) {
        if (c == null || !Config.get(c).keepAlive()) {
            return;
        }
        GuardService.start(c);
    }

    public static void stopGuard(Context c) {
        GuardService.stop(c);
    }

    /** 被 Alarm/Boot/Job 唤醒时执行的最小恢复动作，避免任何一步失败影响后续。 */
    public static void tick(Context c) {
        try {
            Config cfg = Config.get(c);
            if (!cfg.keepAlive()) {
                return;
            }
            scheduleHeartbeat(c);
            scheduleJobs(c);
            if (cfg.autoStartHttp() && !HttpServer.get(c).isRunning()) {
                final int port = cfg.port();
                new Thread(() -> {
                    try {
                        HttpServer.get(c).start(port);
                    } catch (Throwable t) {
                        LogStore.get(c).add("local", "KEEPALIVE", "-", 0,
                                "心跳恢复 HTTP 失败：" + t.getMessage());
                    }
                }, "mc-heartbeat-http").start();
            }
            if (cfg.overlayEnabled() && !OverlayService.isRunning()) {
                startOverlay(c);
            }
        } catch (Throwable ignored) {
        }
    }

    public static void startOverlay(Context c) {
        if (!canDrawOverlays(c)) {
            return;
        }
        try {
            Intent i = new Intent(c, OverlayService.class);
            i.setAction(OverlayService.ACTION_START);
            if (Build.VERSION.SDK_INT >= 26) {
                c.startForegroundService(i);
            } else {
                c.startService(i);
            }
        } catch (Throwable t) {
            LogStore.get(c).add("local", "OVERLAY", "-", 0, "启动悬浮窗失败：" + t.getMessage());
        }
    }

    public static void stopOverlay(Context c) {
        try {
            Intent i = new Intent(c, OverlayService.class);
            i.setAction(OverlayService.ACTION_STOP);
            c.startService(i);
        } catch (Throwable ignored) {
        }
    }
}
