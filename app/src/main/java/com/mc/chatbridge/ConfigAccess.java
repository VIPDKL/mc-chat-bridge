package com.mc.chatbridge;

import java.util.List;
import java.util.Map;

/**
 * 配置校验与写入的收口点，供后台保存时使用。
 */
public final class ConfigAccess {

    private ConfigAccess() {
    }

    public static void saveFields(Map<String, String> form) {
        Config cfg = ConfigHolder.config();
        if (cfg == null) {
            return;
        }
        cfg.setFieldText(form.containsKey("f_text"));
        cfg.setFieldSender(form.containsKey("f_sender"));
        cfg.setFieldTime(form.containsKey("f_time"));
        cfg.setFieldId(form.containsKey("f_id"));
        cfg.setFieldRaw(form.containsKey("f_raw"));
        cfg.setFieldSelf(form.containsKey("f_self"));
        cfg.setFieldKeywords(form.containsKey("f_keywords"));
        cfg.setFieldBlocked(form.containsKey("f_blocked"));
        cfg.setMaxMessages(Util.parseInt(form.get("maxMessages"), cfg.maxMessages(), 1, 1000));
    }

    public static void saveCapture(Map<String, String> form) {
        Config cfg = ConfigHolder.config();
        if (cfg == null) {
            return;
        }
        int preset = Util.parseInt(form.get("regionPreset"), cfg.regionPreset(), 0, 2);
        cfg.setRegionPreset(preset);
        if (preset == 2) {
            cfg.setCustomRatios(
                    Util.parseFloat(form.get("rx0"), 0.02f, 0f, 1f),
                    Util.parseFloat(form.get("ry0"), 0.11f, 0f, 1f),
                    Util.parseFloat(form.get("rx1"), 0.50f, 0f, 1f),
                    Util.parseFloat(form.get("ry1"), 0.89f, 0f, 1f));
        }
        cfg.setCaptureInterval(Util.parseInt(form.get("interval"), cfg.captureInterval(), 300, 20000));
        cfg.setOcrEnhance(form.containsKey("ocrEnhance"));
        cfg.setSaveHistory(form.containsKey("saveHistory"));
        cfg.setIncludeSystem(form.containsKey("includeSystem"));
        cfg.setLogsEnabled(form.containsKey("logsEnabled"));
    }
}
