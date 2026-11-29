package com.mc.chatbridge;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** 本机玩家名、检测关键词与屏蔽关键词的统一处理。 */
public final class ChatFilter {

    private ChatFilter() {
    }

    public static List<String> split(String raw) {
        List<String> out = new ArrayList<>();
        if (raw == null) {
            return out;
        }
        String[] parts = raw.split("[,，;；\\n\\r]+");
        for (String p : parts) {
            String v = p.trim();
            if (!v.isEmpty() && !out.contains(v)) {
                out.add(v);
            }
        }
        return out;
    }

    public static boolean isSelf(String sender, String raw, String selfName) {
        if (selfName == null || selfName.trim().isEmpty()) {
            return false;
        }
        String name = selfName.trim();
        String s = sender == null ? "" : sender.trim();
        if (s.equalsIgnoreCase(name)) {
            return true;
        }
        String r = raw == null ? "" : raw;
        String lower = r.toLowerCase(Locale.ROOT);
        String n = name.toLowerCase(Locale.ROOT);
        return lower.contains("<" + n + ">") || lower.contains("[" + n + "]")
                || lower.startsWith(n + ":") || lower.startsWith(n + " ");
    }

    public static List<String> find(String text, String raw, List<String> keywords) {
        List<String> out = new ArrayList<>();
        if (keywords == null || keywords.isEmpty()) {
            return out;
        }
        String all = ((text == null ? "" : text) + " " + (raw == null ? "" : raw)).toLowerCase(Locale.ROOT);
        for (String k : keywords) {
            if (!k.isEmpty() && all.contains(k.toLowerCase(Locale.ROOT)) && !out.contains(k)) {
                out.add(k);
            }
        }
        return out;
    }
}
