package com.mc.chatbridge;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.TextView;

/**
 * 悬浮控制：在其他应用（包括游戏）上显示一个可拖动的小按钮，显示监听开/停状态，点击切换。
 * 同时利用悬浮窗的 FLAG_KEEP_SCREEN_ON，在开启「屏幕常亮」时阻止息屏。
 */
public class OverlayService extends Service {

    public static final String ACTION_START = "com.mc.chatbridge.overlay.START";
    public static final String ACTION_STOP = "com.mc.chatbridge.overlay.STOP";

    private static final String CHANNEL_ID = "mc_bridge_overlay";
    private static final int NOTIFICATION_ID = 1103;

    private static volatile boolean running = false;

    private WindowManager wm;
    private TextView button;
    private WindowManager.LayoutParams params;
    private Handler handler;
    private Runnable ticker;
    private boolean dragging;
    private boolean moved;
    private float downRawX;
    private float downRawY;
    private int downX;
    private int downY;
    private long downAt;

    public static boolean isRunning() {
        return running;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        handler = new Handler(Looper.getMainLooper());
        createChannel();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }
        startForegroundSafely();
        if (!Settings.canDrawOverlays(this)) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (button == null) {
            showButton();
        }
        running = true;
        scheduleTicker();
        return START_STICKY;
    }

    private void startForegroundSafely() {
        Notification n = buildNotification();
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(NOTIFICATION_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            } else {
                startForeground(NOTIFICATION_ID, n);
            }
        } catch (Throwable t) {
            try {
                startForeground(NOTIFICATION_ID, n);
            } catch (Throwable ignored) {
            }
        }
    }

    private void showButton() {
        wm = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
        if (wm == null) {
            stopSelf();
            return;
        }
        button = new TextView(this);
        button.setTextSize(12);
        button.setGravity(Gravity.CENTER);
        button.setTextColor(Color.WHITE);
        button.setPadding(dp(4), dp(4), dp(4), dp(4));
        button.setElevation(dp(6));

        params = new WindowManager.LayoutParams(
                dp(62), dp(62),
                Build.VERSION.SDK_INT >= 26 ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                        : WindowManager.LayoutParams.TYPE_PHONE,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.TOP | Gravity.START;
        int savedX = Config.get(this).overlayX();
        int savedY = Config.get(this).overlayY();
        int maxX = Math.max(0, getResources().getDisplayMetrics().widthPixels - dp(62));
        int maxY = Math.max(0, getResources().getDisplayMetrics().heightPixels - dp(62));
        params.x = Math.max(0, Math.min(maxX, savedX >= 0 ? savedX : 12));
        params.y = Math.max(0, Math.min(maxY, savedY >= 0 ? savedY : 260));
        if (Config.get(this).keepScreenOn()) {
            params.flags |= WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON;
        }
        updateLook();

        button.setOnTouchListener((v, e) -> {
            switch (e.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    dragging = true;
                    moved = false;
                    downRawX = e.getRawX();
                    downRawY = e.getRawY();
                    downX = params.x;
                    downY = params.y;
                    downAt = System.currentTimeMillis();
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (!dragging) {
                        return true;
                    }
                    int dx = (int) (e.getRawX() - downRawX);
                    int dy = (int) (e.getRawY() - downRawY);
                    if (Math.abs(dx) > dp(6) || Math.abs(dy) > dp(6)) {
                        moved = true;
                    }
                    if (moved) {
                        params.x = downX + dx;
                        params.y = downY + dy;
                        try {
                            wm.updateViewLayout(button, params);
                        } catch (Throwable ignored) {
                        }
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                    dragging = false;
                    if (moved) {
                        Config.get(OverlayService.this).setOverlayPos(params.x, params.y);
                    } else if (System.currentTimeMillis() - downAt > 650) {
                        openApp();
                    } else {
                        toggleCapture();
                    }
                    return true;
                default:
                    return false;
            }
        });
        try {
            wm.addView(button, params);
        } catch (Throwable t) {
            LogStore.get(this).add("local", "OVERLAY", "-", 0, "悬浮窗创建失败：" + t.getMessage());
            stopSelf();
        }
    }

    private void toggleCapture() {
        if (CaptureService.isRunning()) {
            Intent i = new Intent(this, CaptureService.class);
            i.setAction(CaptureService.ACTION_STOP);
            try {
                startService(i);
                toastTip("已请求停止监听");
            } catch (Throwable ignored) {
            }
        } else {
            openApp();
        }
        updateLook();
    }

    private void openApp() {
        try {
            Intent i = new Intent(this, MainActivity.class);
            i.setAction(MainActivity.ACTION_START_CAPTURE);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            startActivity(i);
        } catch (Throwable t) {
            toastTip("无法打开 App，请手动点击图标");
        }
    }

    private void toastTip(String s) {
        LogStore.get(this).add("local", "OVERLAY", "-", 0, s);
    }

    private void updateLook() {
        if (button == null) {
            return;
        }
        boolean on = CaptureService.isRunning();
        if (on) {
            button.setText("监听中\n点此停止");
            button.setBackground(round(Color.parseColor("#1E7F5C"), Color.parseColor("#2ECC8F")));
        } else {
            button.setText("已停止\n点此启动");
            button.setBackground(round(Color.parseColor("#5A1E22"), Color.parseColor("#F05252")));
        }
        button.setTextColor(Color.WHITE);
    }

    private GradientDrawable round(int fill, int stroke) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(32));
        g.setStroke(dp(2), stroke);
        return g;
    }

    private void scheduleTicker() {
        if (handler == null) {
            return;
        }
        if (ticker != null) {
            handler.removeCallbacks(ticker);
        }
        ticker = new Runnable() {
            @Override
            public void run() {
                updateLook();
                if (button != null && params != null) {
                    int maxX = Math.max(0, getResources().getDisplayMetrics().widthPixels - dp(62));
                    int maxY = Math.max(0, getResources().getDisplayMetrics().heightPixels - dp(62));
                    int nx = Math.max(0, Math.min(maxX, params.x));
                    int ny = Math.max(0, Math.min(maxY, params.y));
                    if (nx != params.x || ny != params.y) {
                        params.x = nx;
                        params.y = ny;
                        try {
                            wm.updateViewLayout(button, params);
                        } catch (Throwable ignored) {
                        }
                    }
                }
                boolean keep = Config.get(OverlayService.this).keepScreenOn();
                if (button != null && params != null) {
                    boolean has = (params.flags & WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) != 0;
                    if (keep != has) {
                        if (keep) {
                            params.flags |= WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON;
                        } else {
                            params.flags &= ~WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON;
                        }
                        try {
                            wm.updateViewLayout(button, params);
                        } catch (Throwable ignored) {
                        }
                    }
                }
                handler.postDelayed(this, 1000);
            }
        };
        handler.post(ticker);
    }

    private Notification buildNotification() {
        Intent open = new Intent(this, MainActivity.class);
        open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent pi = PendingIntent.getActivity(this, 0, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, CHANNEL_ID)
                : new Notification.Builder(this);
        b.setContentTitle("MC 聊天桥 · 悬浮控制")
                .setContentText("悬浮按钮已开启，可随时启停监听")
                .setSmallIcon(R.drawable.ic_stat_bridge)
                .setOngoing(true)
                .setContentIntent(pi);
        return b.build();
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) {
                return;
            }
            NotificationChannel ch = new NotificationChannel(CHANNEL_ID, "悬浮控制", NotificationManager.IMPORTANCE_LOW);
            ch.setShowBadge(false);
            nm.createNotificationChannel(ch);
        }
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    @Override
    public void onDestroy() {
        running = false;
        if (handler != null && ticker != null) {
            handler.removeCallbacks(ticker);
        }
        if (button != null && wm != null) {
            try {
                wm.removeView(button);
            } catch (Throwable ignored) {
            }
        }
        button = null;
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
