package com.mc.chatbridge;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.util.DisplayMetrics;
import android.view.WindowManager;

import com.google.android.gms.tasks.Task;
import com.google.mlkit.vision.text.Text;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;

public class CaptureService extends Service {

    public static final String ACTION_START = "com.mc.chatbridge.action.START";
    public static final String ACTION_STOP = "com.mc.chatbridge.action.STOP";
    public static final String EXTRA_RESULT_CODE = "result_code";
    public static final String EXTRA_RESULT_DATA = "result_data";

    private static final String CHANNEL_ID = "mc_bridge_capture";
    private static final int NOTIFICATION_ID = 1102;

    private static volatile boolean running = false;
    private static volatile long startedAt = 0;
    private static volatile String lastErrorText = "";
    private static volatile byte[] lastShot = null;
    private static volatile long lastShotAt = 0;
    private static volatile boolean shotRequested = false;
    private static volatile CaptureService instance = null;

    private MediaProjection projection;
    private VirtualDisplay virtualDisplay;
    private ImageReader imageReader;
    private HandlerThread captureThread;
    private Handler captureHandler;
    private OcrEngine ocrEngine;
    private volatile boolean ocrBusy = false;
    private long lastOcrAt = 0;
    private volatile boolean stopping = false;
    private android.os.PowerManager.WakeLock screenLock;

    public static boolean isRunning() {
        return running;
    }

    public static long startedAt() {
        return startedAt;
    }

    public static String lastError() {
        return lastErrorText;
    }

    public static byte[] lastShotJpeg() {
        return lastShot;
    }

    public static void requestShot() {
        shotRequested = true;
    }

    public static void refreshScreenLock() {
        CaptureService s = instance;
        if (s == null) {
            return;
        }
        if (Config.get(s).keepScreenOn()) {
            s.acquireScreenLock();
        } else {
            s.releaseScreenLock();
        }
    }

    public static long lastShotAt() {
        return lastShotAt;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        createChannel();
        captureThread = new HandlerThread("mc-capture");
        captureThread.start();
        captureHandler = new Handler(captureThread.getLooper());
        ocrEngine = new OcrEngine();
        instance = this;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? null : intent.getAction();
        if (ACTION_STOP.equals(action)) {
            shutdown();
            return START_NOT_STICKY;
        }
        if (running && projection != null) {
            updateNotification();
            return START_STICKY;
        }
        stopping = false;

        startForegroundSafely();

        if (intent == null || !intent.hasExtra(EXTRA_RESULT_CODE)) {
            lastErrorText = "缺少投屏授权，请重新启动监听";
            running = false;
            stopSelf();
            return START_NOT_STICKY;
        }
        int code = intent.getIntExtra(EXTRA_RESULT_CODE, 0);
        Intent data = null;
        try {
            data = (Intent) intent.getParcelableExtra(EXTRA_RESULT_DATA);
        } catch (Throwable ignored) {
        }
        if (code == 0 || data == null) {
            lastErrorText = "投屏授权无效，请重新启动监听";
            running = false;
            stopSelf();
            return START_NOT_STICKY;
        }

        try {
            HttpServer.get(getApplicationContext()).start(Config.get(this).port());
        } catch (Throwable t) {
            lastErrorText = "HTTP 服务启动失败：" + t.getMessage();
        }

        boolean ok = startProjection(code, data);
        if (!ok) {
            stopSelf();
            return START_NOT_STICKY;
        }
        running = true;
        startedAt = System.currentTimeMillis();
        lastErrorText = "";
        acquireScreenLock();
        updateNotification();
        return START_STICKY;
    }

    private void acquireScreenLock() {
        if (!Config.get(this).keepScreenOn()) {
            return;
        }
        try {
            android.os.PowerManager pm = (android.os.PowerManager) getSystemService(Context.POWER_SERVICE);
            if (pm == null) {
                return;
            }
            if (screenLock == null) {
                screenLock = pm.newWakeLock(android.os.PowerManager.SCREEN_BRIGHT_WAKE_LOCK
                        | android.os.PowerManager.ON_AFTER_RELEASE, "mcchatbridge:screen");
                screenLock.setReferenceCounted(false);
            }
            if (!screenLock.isHeld()) {
                screenLock.acquire();
            }
        } catch (Throwable ignored) {
        }
    }

    private void releaseScreenLock() {
        try {
            if (screenLock != null && screenLock.isHeld()) {
                screenLock.release();
            }
        } catch (Throwable ignored) {
        }
        screenLock = null;
    }

    private void startForegroundSafely() {
        Notification n = buildNotification();
        try {
            startForeground(NOTIFICATION_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
        } catch (Throwable t) {
            try {
                startForeground(NOTIFICATION_ID, n);
            } catch (Throwable ignored) {
            }
        }
    }

    private boolean startProjection(int code, Intent data) {
        try {
            MediaProjectionManager manager = (MediaProjectionManager) getSystemService(Context.MEDIA_PROJECTION_SERVICE);
            if (manager == null) {
                lastErrorText = "系统不支持投屏";
                return false;
            }
            projection = manager.getMediaProjection(code, data);
            if (projection == null) {
                lastErrorText = "获取投屏失败，请重新授权";
                return false;
            }
            projection.registerCallback(new MediaProjection.Callback() {
                @Override
                public void onStop() {
                    if (!stopping) {
                        running = false;
                        stopSelf();
                    }
                }
            }, new Handler(Looper.getMainLooper()));

            int[] size = screenSize();
            int width = size[0];
            int height = size[1];
            int density = screenDensity();
            imageReader = ImageReader.newInstance(width, height, android.graphics.PixelFormat.RGBA_8888, 2);
            imageReader.setOnImageAvailableListener(this::onFrame, captureHandler);

            DisplayManager dm = (DisplayManager) getSystemService(Context.DISPLAY_SERVICE);
            virtualDisplay = null;
            if (dm != null) {
                virtualDisplay = projection.createVirtualDisplay(
                        "mc-chat-capture",
                        width, height, density,
                        DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                        imageReader.getSurface(), null, captureHandler);
            }
            if (virtualDisplay == null) {
                lastErrorText = "创建虚拟屏幕失败";
                return false;
            }
            return true;
        } catch (Throwable t) {
            lastErrorText = "启动投屏失败：" + (t.getMessage() == null ? t.getClass().getSimpleName() : t.getMessage());
            return false;
        }
    }

    private int[] screenSize() {
        try {
            WindowManager wm = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                android.graphics.Rect bounds = wm.getMaximumWindowMetrics().getBounds();
                if (bounds.width() > 0 && bounds.height() > 0) {
                    return new int[]{bounds.width(), bounds.height()};
                }
            }
            DisplayMetrics dm = new DisplayMetrics();
            wm.getDefaultDisplay().getRealMetrics(dm);
            return new int[]{dm.widthPixels, dm.heightPixels};
        } catch (Throwable t) {
            DisplayMetrics dm = getResources().getDisplayMetrics();
            return new int[]{Math.max(1, dm.widthPixels), Math.max(1, dm.heightPixels)};
        }
    }

    private int screenDensity() {
        try {
            return getResources().getDisplayMetrics().densityDpi;
        } catch (Throwable t) {
            return DisplayMetrics.DENSITY_DEFAULT;
        }
    }

    private void onFrame(ImageReader reader) {
        Image image = null;
        try {
            android.os.PowerManager pm = (android.os.PowerManager) getSystemService(Context.POWER_SERVICE);
            if (pm != null && !pm.isInteractive()) {
                Image idle = reader.acquireLatestImage();
                if (idle != null) {
                    idle.close();
                }
                return;
            }
        } catch (Throwable ignored) {
        }
        try {
            image = reader.acquireLatestImage();
        } catch (Throwable t) {
            return;
        }
        if (image == null) {
            return;
        }

        if (shotRequested) {
            shotRequested = false;
            buildShot(image);
        }

        long now = SystemClock.elapsedRealtime();
        Config cfg = Config.get(this);
        if (ocrBusy || now - lastOcrAt < cfg.captureInterval()) {
            image.close();
            return;
        }
        lastOcrAt = now;

        Bitmap bitmap;
        try {
            Rect region = cfg.cropRect(image.getWidth(), image.getHeight());
            bitmap = CropUtil.crop(image, region);
        } catch (Throwable t) {
            bitmap = null;
        } finally {
            try {
                image.close();
            } catch (Throwable ignored) {
            }
        }
        if (bitmap == null) {
            return;
        }

        ocrBusy = true;
        final long capturedAt = System.currentTimeMillis();
        final Bitmap source = bitmap;
        Bitmap enhanced = null;
        if (cfg.ocrEnhance()) {
            try {
                enhanced = OcrEngine.enhance(bitmap);
            } catch (Throwable ignored) {
                enhanced = null;
            }
        }
        final Bitmap target = enhanced == null ? bitmap : enhanced;
        Task<Text> task;
        try {
            task = ocrEngine.process(target);
        } catch (Throwable t) {
            ocrBusy = false;
            if (enhanced != null && enhanced != source) {
                enhanced.recycle();
            }
            source.recycle();
            return;
        }
        task.addOnSuccessListener(text -> {
            try {
                List<ChatParser.Line> lines = OcrEngine.extract(text);
                List<ChatParser.Item> items = ChatParser.parse(lines, target.getWidth());
                if (!Config.get(CaptureService.this).includeSystem()) {
                    List<ChatParser.Item> filtered = new ArrayList<>();
                    for (ChatParser.Item it : items) {
                        if (!"system".equals(it.type)) {
                            filtered.add(it);
                        }
                    }
                    items = filtered;
                }
                ChatStore.get().onPanel(items, "ocr");
            } catch (Throwable t) {
                lastErrorText = "解析失败：" + t.getClass().getSimpleName();
            }
        }).addOnFailureListener(e -> {
            lastErrorText = "识别失败：" + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
        }).addOnCompleteListener(t -> {
            ocrBusy = false;
            try {
                if (target != source && !target.isRecycled()) {
                    target.recycle();
                }
            } catch (Throwable ignored) {
            }
            try {
                if (!source.isRecycled()) {
                    source.recycle();
                }
            } catch (Throwable ignored) {
            }
        });
    }

    private void buildShot(Image image) {
        try {
            int w = image.getWidth();
            int h = image.getHeight();
            Bitmap full = CropUtil.crop(image, new Rect(0, 0, w, h));
            if (full == null) {
                return;
            }
            int tw = 720;
            int th = Math.max(1, (int) (h * (tw / (float) w)));
            Bitmap scaled = Bitmap.createScaledBitmap(full, tw, th, true);
            full.recycle();
            Rect crop = Config.get(this).cropRect(w, h);
            Canvas canvas = new Canvas(scaled);
            Paint paint = new Paint();
            paint.setColor(Color.rgb(255, 60, 60));
            paint.setStrokeWidth(4);
            paint.setStyle(Paint.Style.STROKE);
            float sx = tw / (float) w;
            float sy = th / (float) h;
            canvas.drawRect(crop.left * sx, crop.top * sy, crop.right * sx, crop.bottom * sy, paint);
            Paint textPaint = new Paint();
            textPaint.setColor(Color.WHITE);
            textPaint.setTextSize(22);
            textPaint.setAntiAlias(true);
            canvas.drawText("识别区域", Math.max(8, crop.left * sx + 6), Math.max(24, crop.top * sy + 24), textPaint);
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            scaled.compress(Bitmap.CompressFormat.JPEG, 75, bos);
            lastShot = bos.toByteArray();
            lastShotAt = System.currentTimeMillis();
            scaled.recycle();
        } catch (Throwable ignored) {
        }
    }

    private void updateNotification() {
        try {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) {
                nm.notify(NOTIFICATION_ID, buildNotification());
            }
        } catch (Throwable ignored) {
        }
    }

    private Notification buildNotification() {
        Intent open = new Intent(this, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent openPi = PendingIntent.getActivity(this, 10, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Intent stop = new Intent(this, CaptureService.class);
        stop.setAction(ACTION_STOP);
        PendingIntent stopPi = PendingIntent.getService(this, 11, stop,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        int port = Config.DEFAULT_PORT;
        try {
            port = Config.get(this).port();
        } catch (Throwable ignored) {
        }
        Notification.Builder builder = new Notification.Builder(this, CHANNEL_ID)
                .setContentTitle("MC 聊天桥正在识别聊天")
                .setContentText("接口端口 " + port + " · 点击进入 App")
                .setSmallIcon(R.drawable.ic_stat_bridge)
                .setOngoing(true)
                .setContentIntent(openPi)
                .setShowWhen(false)
                .addAction(new Notification.Action.Builder(android.R.drawable.ic_media_pause, "停止", stopPi).build());
        return builder.build();
    }

    private void createChannel() {
        try {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) {
                return;
            }
            NotificationChannel channel = new NotificationChannel(CHANNEL_ID, "聊天监听取证", NotificationManager.IMPORTANCE_LOW);
            channel.setDescription("保持聊天识别与接口服务运行");
            channel.setShowBadge(false);
            nm.createNotificationChannel(channel);
        } catch (Throwable ignored) {
        }
    }

    private void shutdown() {
        stopping = true;
        running = false;
        startedAt = 0;
        releaseScreenLock();
        try {
            if (virtualDisplay != null) {
                virtualDisplay.release();
            }
        } catch (Throwable ignored) {
        }
        virtualDisplay = null;
        try {
            if (imageReader != null) {
                imageReader.close();
            }
        } catch (Throwable ignored) {
        }
        imageReader = null;
        try {
            if (projection != null) {
                projection.stop();
            }
        } catch (Throwable ignored) {
        }
        projection = null;
        try {
            if (ocrEngine != null) {
                ocrEngine.close();
            }
        } catch (Throwable ignored) {
        }
        stopForeground(true);
        stopSelf();
    }

    @Override
    public void onDestroy() {
        stopping = true;
        running = false;
        startedAt = 0;
        releaseScreenLock();
        try {
            if (virtualDisplay != null) {
                virtualDisplay.release();
            }
        } catch (Throwable ignored) {
        }
        try {
            if (imageReader != null) {
                imageReader.close();
            }
        } catch (Throwable ignored) {
        }
        try {
            if (projection != null) {
                projection.stop();
            }
        } catch (Throwable ignored) {
        }
        projection = null;
        try {
            if (captureThread != null) {
                captureThread.quitSafely();
            }
        } catch (Throwable ignored) {
        }
        if (instance == this) {
            instance = null;
        }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
