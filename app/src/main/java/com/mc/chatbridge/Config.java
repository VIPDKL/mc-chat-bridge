package com.mc.chatbridge;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Rect;

public class Config {

    public static final String DEFAULT_ADMIN_PASSWORD = "1314520qW#$";
    public static final int DEFAULT_PORT = 6486;
    public static final String DEFAULT_SELF_NAME = "1257奥利给";

    private static final String PREF_NAME = "mc_bridge_config";
    private static Config instance;

    private final SharedPreferences sp;

    public static synchronized Config get(Context context) {
        if (instance == null) {
            instance = new Config(context.getApplicationContext());
        }
        return instance;
    }

    private Config(Context context) {
        sp = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        ensureDefaults();
    }

    private void ensureDefaults() {
        boolean needCommit = false;
        SharedPreferences.Editor ed = sp.edit();
        if (!sp.contains("adminSalt")) {
            ed.putString("adminSalt", Util.randomHex(16));
            needCommit = true;
        }
        if (!sp.contains("adminHash")) {
            String salt = sp.getString("adminSalt", "");
            if (salt == null || salt.isEmpty()) {
                salt = Util.randomHex(16);
                ed.putString("adminSalt", salt);
            }
            ed.putString("adminHash", Util.pbkdf2(DEFAULT_ADMIN_PASSWORD, salt, 12000));
            needCommit = true;
        }
        if (!sp.contains("apiKey")) {
            ed.putString("apiKey", Util.randomHex(16));
            needCommit = true;
        }
        if (!sp.contains("port")) {
            ed.putInt("port", DEFAULT_PORT);
            needCommit = true;
        } else if (!sp.getBoolean("portMigratedV11", false)) {
            // 老版本默认 8080，升级到 1.1.0 时迁移到新的默认端口 6486
            if (sp.getInt("port", DEFAULT_PORT) == 8080) {
                ed.putInt("port", DEFAULT_PORT);
            }
            ed.putBoolean("portMigratedV11", true);
            needCommit = true;
        }
        if (needCommit) {
            ed.commit();
        }
    }

    public int port() {
        return Util.parseInt(String.valueOf(sp.getInt("port", DEFAULT_PORT)), DEFAULT_PORT, 1024, 65535);
    }

    public void setPort(int port) {
        sp.edit().putInt("port", Util.parseInt(String.valueOf(port), DEFAULT_PORT, 1024, 65535)).apply();
    }

    public boolean requireKey() {
        return sp.getBoolean("requireKey", false);
    }

    public void setRequireKey(boolean v) {
        sp.edit().putBoolean("requireKey", v).apply();
    }

    public String apiKey() {
        String k = sp.getString("apiKey", "");
        if (k == null || k.isEmpty()) {
            k = Util.randomHex(16);
            sp.edit().putString("apiKey", k).apply();
        }
        return k;
    }

    public void setApiKey(String key) {
        sp.edit().putString("apiKey", key == null ? "" : key.trim()).apply();
    }

    public void regenerateApiKey() {
        sp.edit().putString("apiKey", Util.randomHex(16)).apply();
    }

    public boolean checkAdminPassword(String password) {
        String salt = sp.getString("adminSalt", "");
        String hash = sp.getString("adminHash", "");
        if (password == null || salt == null || hash == null) {
            return false;
        }
        String calc = Util.pbkdf2(password, salt, 12000);
        return Util.constantEquals(calc, hash);
    }

    public void setAdminPassword(String password) {
        String salt = Util.randomHex(16);
        sp.edit()
                .putString("adminSalt", salt)
                .putString("adminHash", Util.pbkdf2(password, salt, 12000))
                .apply();
    }

    public boolean fieldText() {
        return sp.getBoolean("f_text", true);
    }

    public boolean fieldSender() {
        return sp.getBoolean("f_sender", true);
    }

    public boolean fieldTime() {
        return sp.getBoolean("f_time", true);
    }

    public boolean fieldId() {
        return sp.getBoolean("f_id", true);
    }

    public boolean fieldRaw() {
        return sp.getBoolean("f_raw", false);
    }

    public boolean fieldSelf() {
        return sp.getBoolean("f_self", true);
    }

    public boolean fieldKeywords() {
        return sp.getBoolean("f_keywords", true);
    }

    public boolean fieldBlocked() {
        return sp.getBoolean("f_blocked", false);
    }

    public void setFieldSelf(boolean v) {
        sp.edit().putBoolean("f_self", v).apply();
    }

    public void setFieldKeywords(boolean v) {
        sp.edit().putBoolean("f_keywords", v).apply();
    }

    public void setFieldBlocked(boolean v) {
        sp.edit().putBoolean("f_blocked", v).apply();
    }

    public String selfName() {
        String s = sp.getString("selfName", DEFAULT_SELF_NAME);
        return s == null ? DEFAULT_SELF_NAME : s.trim();
    }

    public void setSelfName(String v) {
        sp.edit().putString("selfName", v == null ? "" : v.trim()).apply();
    }

    public String includeKeywords() {
        return sp.getString("includeKeywords", "");
    }

    public void setIncludeKeywords(String v) {
        sp.edit().putString("includeKeywords", v == null ? "" : v).apply();
    }

    public String blockKeywords() {
        return sp.getString("blockKeywords", "");
    }

    public void setBlockKeywords(String v) {
        sp.edit().putString("blockKeywords", v == null ? "" : v).apply();
    }

    public boolean ocrEnhance() {
        return sp.getBoolean("ocrEnhance", true);
    }

    public void setOcrEnhance(boolean v) {
        sp.edit().putBoolean("ocrEnhance", v).apply();
    }

    public boolean saveHistory() {
        return sp.getBoolean("saveHistory", true);
    }

    public void setSaveHistory(boolean v) {
        sp.edit().putBoolean("saveHistory", v).apply();
    }

    public void setFieldText(boolean v) {
        sp.edit().putBoolean("f_text", v).apply();
    }

    public void setFieldSender(boolean v) {
        sp.edit().putBoolean("f_sender", v).apply();
    }

    public void setFieldTime(boolean v) {
        sp.edit().putBoolean("f_time", v).apply();
    }

    public void setFieldId(boolean v) {
        sp.edit().putBoolean("f_id", v).apply();
    }

    public void setFieldRaw(boolean v) {
        sp.edit().putBoolean("f_raw", v).apply();
    }

    public int maxMessages() {
        return Util.parseInt(String.valueOf(sp.getInt("maxMessages", 50)), 50, 1, 1000);
    }

    public void setMaxMessages(int v) {
        sp.edit().putInt("maxMessages", Util.parseInt(String.valueOf(v), 50, 1, 1000)).apply();
    }

    public int regionPreset() {
        return Util.parseInt(String.valueOf(sp.getInt("regionPreset", 0)), 0, 0, 2);
    }

    public void setRegionPreset(int v) {
        sp.edit().putInt("regionPreset", Util.parseInt(String.valueOf(v), 0, 0, 2)).apply();
    }

    public float[] regionRatios() {
        int preset = regionPreset();
        if (preset == 0) {
            return new float[]{0.02f, 0.11f, 0.50f, 0.89f};
        }
        if (preset == 1) {
            return new float[]{0.0f, 0.0f, 1.0f, 1.0f};
        }
        return new float[]{
                sp.getFloat("rx0", 0.02f),
                sp.getFloat("ry0", 0.11f),
                sp.getFloat("rx1", 0.50f),
                sp.getFloat("ry1", 0.89f)
        };
    }

    public void setCustomRatios(float x0, float y0, float x1, float y1) {
        float a = Math.max(0f, Math.min(1f, x0));
        float b = Math.max(0f, Math.min(1f, y0));
        float c = Math.max(0f, Math.min(1f, x1));
        float d = Math.max(0f, Math.min(1f, y1));
        if (c <= a + 0.05f) {
            c = Math.min(1f, a + 0.05f);
        }
        if (d <= b + 0.05f) {
            d = Math.min(1f, b + 0.05f);
        }
        sp.edit().putFloat("rx0", a).putFloat("ry0", b).putFloat("rx1", c).putFloat("ry1", d).apply();
    }

    public int captureInterval() {
        return Util.parseInt(String.valueOf(sp.getInt("interval", 900)), 900, 300, 20000);
    }

    public void setCaptureInterval(int v) {
        sp.edit().putInt("interval", Util.parseInt(String.valueOf(v), 900, 300, 20000)).apply();
    }

    public boolean includeSystem() {
        return sp.getBoolean("includeSystem", true);
    }

    public void setIncludeSystem(boolean v) {
        sp.edit().putBoolean("includeSystem", v).apply();
    }

    public boolean logsEnabled() {
        return sp.getBoolean("logsEnabled", true);
    }

    public void setLogsEnabled(boolean v) {
        sp.edit().putBoolean("logsEnabled", v).apply();
    }

    public boolean keepScreenOn() {
        return sp.getBoolean("keepScreenOn", true);
    }

    public void setKeepScreenOn(boolean v) {
        sp.edit().putBoolean("keepScreenOn", v).apply();
    }

    public boolean overlayEnabled() {
        return sp.getBoolean("overlayEnabled", false);
    }

    public void setOverlayEnabled(boolean v) {
        sp.edit().putBoolean("overlayEnabled", v).apply();
    }

    public int overlayX() {
        return sp.getInt("overlayX", -1);
    }

    public int overlayY() {
        return sp.getInt("overlayY", -1);
    }

    public void setOverlayPos(int x, int y) {
        sp.edit().putInt("overlayX", x).putInt("overlayY", y).apply();
    }

    public boolean autoStartHttp() {
        return sp.getBoolean("autoStartHttp", true);
    }

    public void setAutoStartHttp(boolean v) {
        sp.edit().putBoolean("autoStartHttp", v).apply();
    }

    public boolean keepAlive() {
        return sp.getBoolean("keepAlive", true);
    }

    public void setKeepAlive(boolean v) {
        sp.edit().putBoolean("keepAlive", v).apply();
    }

    public boolean shizukuAuto() {
        return sp.getBoolean("shizukuAuto", false);
    }

    public void setShizukuAuto(boolean v) {
        sp.edit().putBoolean("shizukuAuto", v).apply();
    }

    public boolean firstRunHintSeen() {
        return sp.getBoolean("firstRunHintSeen", false);
    }

    public void setFirstRunHintSeen(boolean v) {
        sp.edit().putBoolean("firstRunHintSeen", v).apply();
    }

    public Rect cropRect(int width, int height) {
        float[] r = regionRatios();
        int left = (int) (width * r[0]);
        int top = (int) (height * r[1]);
        int right = (int) (width * r[2]);
        int bottom = (int) (height * r[3]);
        left = Math.max(0, Math.min(width - 8, left));
        top = Math.max(0, Math.min(height - 8, top));
        right = Math.max(left + 8, Math.min(width, right));
        bottom = Math.max(top + 8, Math.min(height, bottom));
        return new Rect(left, top, right, bottom);
    }
}
