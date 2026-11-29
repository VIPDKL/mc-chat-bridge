package com.mc.chatbridge;

import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;

import rikka.shizuku.Shizuku;

/**
 * Shizuku 增强：用于在无 Root 情况下，借 ADB 权限补足「所有文件访问」与省电白名单。
 * 未安装/未授权时所有入口都会安全降级，不影响 App 其它功能。
 */
public final class ShizukuHelper {

    public static final String SHIZUKU_PACKAGE = "moe.shizuku.privileged.api";
    private static final int REQ_CODE = 4242;

    private static volatile int lastGrant = -1;
    private static volatile String lastMessage = "";
    private static boolean listenerAdded = false;

    private ShizukuHelper() {
    }

    public static boolean installed(Context context) {
        try {
            context.getPackageManager().getPackageInfo(SHIZUKU_PACKAGE, 0);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean available() {
        try {
            return Shizuku.pingBinder();
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean granted() {
        try {
            if (!available()) {
                return false;
            }
            if (Shizuku.isPreV11()) {
                return true;
            }
            return Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable t) {
            return false;
        }
    }

    public static int lastGrant() {
        return lastGrant;
    }

    public static String lastMessage() {
        return lastMessage;
    }

    public static String stateText(Context context) {
        if (!installed(context)) {
            return "未安装 Shizuku";
        }
        if (!available()) {
            return "Shizuku 未运行";
        }
        return granted() ? "已授权" : "未授权";
    }

    public static synchronized void requestPermission() {
        try {
            if (!listenerAdded) {
                Shizuku.addRequestPermissionResultListener((requestCode, grantResult) -> {
                    if (requestCode == REQ_CODE) {
                        lastGrant = grantResult;
                        lastMessage = grantResult == PackageManager.PERMISSION_GRANTED ? "Shizuku 已授权" : "Shizuku 授权被拒绝";
                    }
                });
                listenerAdded = true;
            }
            Shizuku.requestPermission(REQ_CODE);
            lastMessage = "已发起 Shizuku 授权请求，请在弹窗中允许";
        } catch (Throwable t) {
            lastMessage = "发起授权失败：" + shortMsg(t);
        }
    }

    /**
     * 用 Shizuku 的 shell 身份执行增强命令，返回逐条结果文本。
     */
    public static String enhance(Context context) {
        if (!granted()) {
            return "未获得 Shizuku 权限，无法执行增强";
        }
        String pkg = context.getPackageName();
        String[] cmds = new String[]{
                "appops set " + pkg + " MANAGE_EXTERNAL_STORAGE allow",
                "cmd appops set " + pkg + " MANAGE_EXTERNAL_STORAGE allow",
                "dumpsys deviceidle whitelist +" + pkg,
                "cmd deviceidle whitelist +" + pkg,
                "am set-standby-bucket " + pkg + " exempt",
                "cmd appops set " + pkg + " RUN_ANY_IN_BACKGROUND allow",
                "cmd appops set " + pkg + " RUN_IN_BACKGROUND allow",
                "pm grant " + pkg + " android.permission.POST_NOTIFICATIONS"
        };
        StringBuilder sb = new StringBuilder();
        for (String cmd : cmds) {
            String out;
            try {
                out = run(cmd).trim();
            } catch (Throwable t) {
                out = "失败:" + shortMsg(t);
            }
            if (out.length() > 160) {
                out = out.substring(0, 160) + "…";
            }
            sb.append("$ ").append(cmd).append('\n').append(out.isEmpty() ? "(ok)" : out).append("\n\n");
        }
        LogStore.get(context).add("shizuku", "SHIZUKU", "exec", 200, "执行增强命令");
        return sb.toString().trim();
    }

    public static String run(String command) throws Exception {
        Process p = Shizuku.newProcess(new String[]{"sh", "-c", command}, null, null);
        String out = readAll(p.getInputStream());
        String err = readAll(p.getErrorStream());
        try {
            p.waitFor();
        } catch (Throwable ignored) {
        }
        if (out.isEmpty() && !err.isEmpty()) {
            return err;
        }
        return out + (err.isEmpty() ? "" : "\n" + err);
    }

    private static String readAll(InputStream in) {
        try {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) {
                bos.write(buf, 0, n);
                if (bos.size() > 512 * 1024) {
                    break;
                }
            }
            return bos.toString("UTF-8");
        } catch (Throwable t) {
            return "";
        }
    }

    public static String shortMsg(Throwable t) {
        String m = t.getMessage();
        return m == null || m.isEmpty() ? t.getClass().getSimpleName() : m;
    }

    public static String statusJson(Context context) {
        boolean inst = installed(context);
        boolean avail = available();
        boolean grant = granted();
        StringBuilder sb = new StringBuilder();
        sb.append("{\"installed\":").append(inst)
                .append(",\"available\":").append(avail)
                .append(",\"granted\":").append(grant)
                .append(",\"state\":\"").append(Util.jsonEscape(stateText(context))).append("\"")
                .append(",\"message\":\"").append(Util.jsonEscape(lastMessage)).append("\"")
                .append(",\"sdk\":").append(Build.VERSION.SDK_INT).append('}');
        return sb.toString();
    }
}
