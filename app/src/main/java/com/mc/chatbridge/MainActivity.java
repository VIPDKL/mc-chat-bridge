package com.mc.chatbridge;

import android.Manifest;
import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {

    public static final String ACTION_START_CAPTURE = "com.mc.chatbridge.action.START_CAPTURE";

    private static final int REQ_PROJECTION = 1101;
    private static final int REQ_NOTIFICATION = 1102;
    private static final int REQ_STORAGE = 1103;

    private TextView tvStatus;
    private TextView tvPort;
    private TextView tvUrl;
    private TextView tvCount;
    private TextView tvPreview;
    private TextView tvTip;
    private TextView tvPerm;
    private TextView tvInitPwd;
    private CheckBox cbKeepScreen;
    private CheckBox cbOverlay;
    private boolean binding;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            refreshUi();
            handler.postDelayed(this, 1000);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        tvStatus = findViewById(R.id.tvStatus);
        tvPort = findViewById(R.id.tvPort);
        tvUrl = findViewById(R.id.tvUrl);
        tvCount = findViewById(R.id.tvCount);
        tvPreview = findViewById(R.id.tvPreview);
        tvTip = findViewById(R.id.tvTip);
        tvPerm = findViewById(R.id.tvPerm);
        tvInitPwd = findViewById(R.id.tvInitPwd);
        cbKeepScreen = findViewById(R.id.cbKeepScreen);
        cbOverlay = findViewById(R.id.cbOverlay);

        if (Config.get(this).checkAdminPassword(Config.DEFAULT_ADMIN_PASSWORD)) {
            tvInitPwd.setText("初始密码：" + Config.DEFAULT_ADMIN_PASSWORD + "（仅本机显示，可长按复制）");
            tvInitPwd.setOnLongClickListener(v -> {
                copyToClipboard(Config.DEFAULT_ADMIN_PASSWORD);
                return true;
            });
        } else {
            tvInitPwd.setText("后台密码已修改（不再是初始密码）\n忘记密码：系统设置 → 应用 → MC 聊天桥 → 清除数据");
        }

        applyInsets();

        findViewById(R.id.btnStart).setOnClickListener(v -> startCaptureFlow());
        findViewById(R.id.btnStop).setOnClickListener(v -> stopCapture());
        findViewById(R.id.btnAdmin).setOnClickListener(v -> openAdmin());
        findViewById(R.id.btnAccessibility).setOnClickListener(v -> openAccessibilitySettings());
        findViewById(R.id.btnAllFiles).setOnClickListener(v -> KeepAlive.openAllFilesSettings(this));
        findViewById(R.id.btnOverlayPerm).setOnClickListener(v -> KeepAlive.openOverlaySettings(this));
        findViewById(R.id.btnBattery).setOnClickListener(v -> KeepAlive.requestIgnoreBattery(this));
        findViewById(R.id.btnShizuku).setOnClickListener(v -> requestShizuku());
        findViewById(R.id.btnShizukuPlus).setOnClickListener(v -> runShizukuEnhance());

        cbKeepScreen.setOnCheckedChangeListener((b, checked) -> {
            if (binding) {
                return;
            }
            Config.get(this).setKeepScreenOn(checked);
            CaptureService.refreshScreenLock();
            tvTip.setText(checked ? "已开启屏幕常亮" : "已关闭屏幕常亮");
        });
        cbOverlay.setOnCheckedChangeListener((b, checked) -> {
            if (binding) {
                return;
            }
            if (checked && !KeepAlive.canDrawOverlays(this)) {
                binding = true;
                b.setChecked(false);
                binding = false;
                Config.get(this).setOverlayEnabled(false);
                Toast.makeText(this, "请先开启「显示在其他应用上层」权限", Toast.LENGTH_LONG).show();
                KeepAlive.openOverlaySettings(this);
                return;
            }
            Config.get(this).setOverlayEnabled(checked);
            if (checked) {
                KeepAlive.startOverlay(this);
                tvTip.setText("悬浮控制已开启：可拖动，点一下启停，长按打开 App");
            } else {
                KeepAlive.stopOverlay(this);
                tvTip.setText("已关闭悬浮控制");
            }
        });

        tvUrl.setOnLongClickListener(v -> {
            copyToClipboard(tvUrl.getText().toString());
            return true;
        });

        ensureNotificationPermission();
        startServerAsync();
        refreshUi();
        if (ACTION_START_CAPTURE.equals(getIntent().getAction())) {
            handler.postDelayed(this::startCaptureFlow, 350);
        }
    }

    private void applyInsets() {
        ScrollView scroll = findViewById(R.id.scroll);
        final int left = scroll.getPaddingLeft();
        final int top = scroll.getPaddingTop();
        final int right = scroll.getPaddingRight();
        final int bottom = scroll.getPaddingBottom();
        scroll.setOnApplyWindowInsetsListener((v, insets) -> {
            v.setPadding(left, top + insets.getSystemWindowInsetTop(),
                    right, bottom + insets.getSystemWindowInsetBottom());
            return insets;
        });
    }

    private void ensureNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33) {
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                try {
                    requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIFICATION);
                } catch (Throwable ignored) {
                }
            }
        }
        if (Build.VERSION.SDK_INT <= 32) {
            String[] legacy = {Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE};
            boolean need = checkSelfPermission(legacy[0]) != PackageManager.PERMISSION_GRANTED
                    || checkSelfPermission(legacy[1]) != PackageManager.PERMISSION_GRANTED;
            if (need) {
                try {
                    requestPermissions(legacy, REQ_STORAGE);
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private void startServerAsync() {
        new Thread(() -> {
            boolean ok = HttpServer.get(getApplicationContext()).start(Config.get(this).port());
            runOnUiThread(() -> {
                if (!ok) {
                    tvTip.setText("端口 " + Config.get(this).port() + " 启动失败："
                            + HttpServer.get(getApplicationContext()).lastError() + "，可在后台修改端口");
                }
            });
        }, "mc-http-start").start();
    }

    private void startCaptureFlow() {
        if (CaptureService.isRunning()) {
            Toast.makeText(this, "监听已经在运行", Toast.LENGTH_SHORT).show();
            return;
        }
        new Thread(() -> {
            boolean ok = HttpServer.get(getApplicationContext()).start(Config.get(this).port());
            if (!ok) {
                runOnUiThread(() -> Toast.makeText(this, "HTTP 端口被占用，请先修改端口", Toast.LENGTH_LONG).show());
            }
        }, "mc-http-start2").start();
        try {
            MediaProjectionManager manager = (MediaProjectionManager) getSystemService(Context.MEDIA_PROJECTION_SERVICE);
            if (manager == null) {
                Toast.makeText(this, "当前系统不支持屏幕捕获", Toast.LENGTH_LONG).show();
                return;
            }
            startActivityForResult(manager.createScreenCaptureIntent(), REQ_PROJECTION);
        } catch (Throwable t) {
            Toast.makeText(this, "无法发起投屏授权：" + t.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_PROJECTION) {
            return;
        }
        if (resultCode != RESULT_OK || data == null) {
            tvTip.setText("已取消投屏授权，未开始监听");
            return;
        }
        Intent intent = new Intent(this, CaptureService.class);
        intent.setAction(CaptureService.ACTION_START);
        intent.putExtra(CaptureService.EXTRA_RESULT_CODE, resultCode);
        intent.putExtra(CaptureService.EXTRA_RESULT_DATA, data);
        try {
            startForegroundService(intent);
            tvTip.setText("已启动，请切回游戏并展开聊天栏");
        } catch (Throwable t) {
            try {
                startService(intent);
                tvTip.setText("已启动，请切回游戏并展开聊天栏");
            } catch (Throwable t2) {
                tvTip.setText("启动失败：" + t2.getMessage());
                Toast.makeText(this, "启动失败：" + t2.getMessage(), Toast.LENGTH_LONG).show();
            }
        }
        handler.postDelayed(this::refreshUi, 800);
    }

    private void stopCapture() {
        try {
            Intent intent = new Intent(this, CaptureService.class);
            intent.setAction(CaptureService.ACTION_STOP);
            startService(intent);
            tvTip.setText("正在停止…");
        } catch (Throwable t) {
            Toast.makeText(this, "停止失败：" + t.getMessage(), Toast.LENGTH_SHORT).show();
        }
        handler.postDelayed(this::refreshUi, 800);
    }

    private void requestShizuku() {
        if (!ShizukuHelper.installed(this)) {
            Toast.makeText(this, "未安装 Shizuku。请先安装 Shizuku 并用 ADB/无线调试启动服务。", Toast.LENGTH_LONG).show();
            return;
        }
        if (!ShizukuHelper.available()) {
            Toast.makeText(this, "Shizuku 服务未运行，请先打开 Shizuku 并按提示启动。", Toast.LENGTH_LONG).show();
            return;
        }
        if (ShizukuHelper.granted()) {
            Toast.makeText(this, "Shizuku 已授权", Toast.LENGTH_SHORT).show();
            return;
        }
        ShizukuHelper.requestPermission();
        tvTip.setText("已发起 Shizuku 授权，请在手机弹窗中允许");
    }

    private void runShizukuEnhance() {
        if (!ShizukuHelper.granted()) {
            Toast.makeText(this, "请先授权 Shizuku", Toast.LENGTH_LONG).show();
            return;
        }
        tvTip.setText("正在通过 Shizuku 执行增强…");
        new Thread(() -> {
            String out = ShizukuHelper.enhance(getApplicationContext());
            runOnUiThread(() -> {
                tvTip.setText(out.length() > 220 ? out.substring(0, 220) + "…" : out);
                Toast.makeText(this, "增强命令已执行，详见提示或后台日志", Toast.LENGTH_LONG).show();
                refreshUi();
            });
        }, "mc-shizuku").start();
    }

    private void openAdmin() {
        int port = Config.get(this).port();
        boolean wasRunning = HttpServer.get(getApplicationContext()).isRunning();
        if (!wasRunning) {
            new Thread(() -> {
                HttpServer.get(getApplicationContext()).start(port);
            }, "mc-http-start3").start();
        }
        handler.postDelayed(() -> openBrowser(port), wasRunning ? 0 : 450);
    }

    private void openBrowser(int port) {
        String url = "http://127.0.0.1:" + port + "/admin.php";
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            startActivity(intent);
        } catch (Throwable t) {
            try {
                Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse("http://" + Util.localIp() + ":" + port + "/admin.php"));
                startActivity(intent);
            } catch (Throwable t2) {
                Toast.makeText(this, "没有可用浏览器，请手动访问 " + url, Toast.LENGTH_LONG).show();
            }
        }
    }

    private void openAccessibilitySettings() {
        try {
            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
            Toast.makeText(this, "在列表中找到「MC 聊天桥 · 无障碍辅助」并开启", Toast.LENGTH_LONG).show();
        } catch (Throwable t) {
            Toast.makeText(this, "无法打开无障碍设置", Toast.LENGTH_SHORT).show();
        }
    }

    private String mark(boolean ok) {
        return ok ? "✓" : "✗";
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (intent != null && ACTION_START_CAPTURE.equals(intent.getAction())) {
            handler.postDelayed(this::startCaptureFlow, 250);
        }
    }

    private void copyToClipboard(String text) {
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("MC Chat Bridge", text));
                Toast.makeText(this, "已复制", Toast.LENGTH_SHORT).show();
            }
        } catch (Throwable ignored) {
        }
    }

    private void refreshUi() {
        Config cfg = Config.get(this);
        boolean running = CaptureService.isRunning();
        int port = cfg.port();
        String ip = Util.localIp();

        tvStatus.setText(running ? "运行中" : "未启动");
        tvStatus.setTextColor(running ? Color.parseColor("#2ECC8F") : Color.parseColor("#F05252"));
        binding = true;
        cbKeepScreen.setChecked(cfg.keepScreenOn());
        cbOverlay.setChecked(cfg.overlayEnabled());
        binding = false;
        String perm = "通知 " + mark(SystemStatus.notificationGranted(this))
                + " · 所有文件 " + mark(KeepAlive.allFilesGranted(this))
                + " · 悬浮窗 " + mark(KeepAlive.canDrawOverlays(this))
                + " · 电池优化 " + mark(KeepAlive.isBatteryExempt(this))
                + "\n无障碍 " + mark(SystemStatus.accessibilityEnabled(this))
                + " · Shizuku " + ShizukuHelper.stateText(this)
                + (OverlayService.isRunning() ? " · 悬浮窗运行中" : "");
        tvPerm.setText(perm);
        tvPort.setText(String.valueOf(port));
        tvUrl.setText("http://" + (ip.isEmpty() ? "127.0.0.1" : ip) + ":" + port + "/api.php");
        tvCount.setText(ChatStore.get().size() + " 条");

        String preview = ChatStore.get().previewText(8);
        if (preview.isEmpty()) {
            tvPreview.setText("（暂无数据）\n\n启动监听后，游戏聊天栏展开时即可自动识别。");
        } else {
            tvPreview.setText(preview);
        }

        String err = CaptureService.lastError();
        if (!running && err != null && !err.isEmpty()) {
            tvTip.setText("上次错误：" + err);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshUi();
        handler.removeCallbacks(ticker);
        handler.post(ticker);
        if (!HttpServer.get(getApplicationContext()).isRunning()) {
            startServerAsync();
        }
        Config cfg = Config.get(this);
        if (cfg.keepAlive()) {
            KeepAlive.scheduleHeartbeat(this);
            KeepAlive.scheduleJobs(this);
            KeepAlive.startGuard(this);
        }
        if (cfg.overlayEnabled() && KeepAlive.canDrawOverlays(this) && !OverlayService.isRunning()) {
            KeepAlive.startOverlay(this);
        }
        refreshUi();
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(ticker);
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacks(ticker);
        super.onDestroy();
    }
}
