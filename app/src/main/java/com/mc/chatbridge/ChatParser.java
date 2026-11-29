package com.mc.chatbridge;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class ChatParser {

    public static class Line {
        public String text;
        public int left;
        public int top;
        public int right;
        public int bottom;

        public Line(String text, int left, int top, int right, int bottom) {
            this.text = text == null ? "" : text;
            this.left = left;
            this.top = top;
            this.right = right;
            this.bottom = bottom;
        }

        public int height() {
            return Math.max(1, bottom - top);
        }

        public int width() {
            return Math.max(1, right - left);
        }
    }

    public static class Item {
        public String sender = "";
        public String text = "";
        public String raw = "";
        public String type = "chat";
    }

    private static final Pattern P_ANGLE = Pattern.compile("^\\s*<([^<>]{1,40})>\\s*(.*)$");
    private static final Pattern P_BRACKET = Pattern.compile("^\\s*\\[([^\\]]{1,48})\\]\\s*(.*)$");
    private static final Pattern P_ARROW = Pattern.compile("^\\s*([A-Za-z0-9_]{2,16})\\s*»\\s*(.+)$");
    private static final Pattern P_COLON = Pattern.compile("^\\s*([A-Za-z0-9_.-]{2,16})\\s*[:：]\\s*(.+)$");
    private static final Pattern P_MOSTLY_SYMBOL = Pattern.compile("^[^\\p{L}\\p{N}]{0,4}$");
    private static final Pattern P_UID = Pattern.compile("^[·\\s]*UID\\s*[:：]\\s*\\d+.*$", Pattern.CASE_INSENSITIVE);

    private static final String[] UI_BLACKLIST = new String[]{
            "聊天", "聊天栏", "聊天和命令", "chat and commands", "chat", "commands", "command",
            "好友聊天", "friends", "friend", "我的位置", "my position", "position",
            "发送消息", "发送", "输入消息", "输入", "say something", "say something...", "enter message",
            "关闭", "关闭聊天", "退出", "exit", "返回", "完成", "确定", "取消", "设置", "命令",
            "player", "players", "server", "选项", "options", "完成编辑", "done", "b站账号"
    };

    private static final String[] SYSTEM_PREFIXES = new String[]{
            "你已被给予", "你的", "服务器", "自动清理", "连锁采集", "检测到", "使用/", "感谢",
            "这是", "遇到", "模组作者", "欢迎", "已开启", "已关闭", "传送", "加入了游戏",
            "退出了游戏"
    };

    public static String normalize(String s) {
        if (s == null) {
            return "";
        }
        String t = s.replace('\u00A0', ' ').replace('\u3000', ' ');
        t = t.replaceAll("[ \\t\\x0B\\f\\r]+", " ");
        return t.trim();
    }

    public static List<Item> parse(List<Line> lines) {
        return parse(lines, 0);
    }

    public static List<Item> parse(List<Line> lines, int panelWidth) {
        List<Item> items = new ArrayList<>();
        if (lines == null || lines.isEmpty()) {
            return items;
        }
        List<Line> sorted = new ArrayList<>();
        for (Line l : lines) {
            if (l == null) {
                continue;
            }
            String t = normalize(l.text);
            if (!t.isEmpty() && !isUiLine(t)) {
                sorted.add(l);
            }
        }
        if (sorted.isEmpty()) {
            return items;
        }
        Collections.sort(sorted, new Comparator<Line>() {
            @Override
            public int compare(Line a, Line b) {
                if (a.top != b.top) {
                    return Integer.compare(a.top, b.top);
                }
                return Integer.compare(a.left, b.left);
            }
        });

        int medianHeight = medianHeight(sorted);
        int maxRight = 1;
        for (Line l : sorted) {
            maxRight = Math.max(maxRight, l.right);
        }
        // 聊天正文通常在面板左侧，不能直接用“最长一行”判断换行：短系统消息也会成为最长行。
        // 有面板宽度时用面板宽度的 38% 作下限，只有真正接近面板右缘的行才算“写满”。
        int contentRight = maxRight;
        int rightTolerance;
        if (panelWidth > 0) {
            contentRight = Math.max(maxRight, Math.round(panelWidth * 0.38f));
            rightTolerance = Math.max(10, Math.round(panelWidth * 0.008f));
        } else {
            rightTolerance = Math.max(8, Math.round(medianHeight * 0.4f));
        }

        List<Group> groups = new ArrayList<>();
        for (Line line : sorted) {
            String text = normalize(line.text);
            Group last = groups.isEmpty() ? null : groups.get(groups.size() - 1);
            boolean merged = false;
            if (last != null) {
                int gap = line.top - last.bottom;
                boolean tight = gap <= Math.max(7, (int) (medianHeight * 0.85f));
                boolean sameMargin = Math.abs(line.left - last.left) <= Math.max(10, medianHeight);
                boolean previousLineFull = last.lastLineRight >= contentRight - rightTolerance;
                boolean continuation = !looksLikeNewMessage(text)
                        && previousLineFull && tight && sameMargin;
                if (continuation) {
                    last.append(text, line.left, line.bottom, line.right);
                    merged = true;
                }
            }
            if (!merged) {
                groups.add(new Group(text, line.left, line.top, line.bottom, line.right, line.height(), line.width()));
            }
        }

        for (Group g : groups) {
            String text = normalize(g.sb.toString());
            if (text.isEmpty() || text.length() < 2) {
                continue;
            }
            if (P_MOSTLY_SYMBOL.matcher(text).matches()) {
                continue;
            }
            if (g.width() < 10) {
                continue;
            }
            Item item = extract(text);
            if (item != null) {
                items.add(item);
            }
        }
        return items;
    }

    private static int medianHeight(List<Line> lines) {
        List<Integer> heights = new ArrayList<>();
        for (Line l : lines) {
            heights.add(l.height());
        }
        Collections.sort(heights);
        return heights.get(heights.size() / 2);
    }

    private static boolean isUiLine(String text) {
        String lower = text.toLowerCase(Locale.ROOT);
        for (String w : UI_BLACKLIST) {
            if (lower.equals(w)) {
                return true;
            }
        }
        return P_UID.matcher(text).matches();
    }

    private static boolean looksLikeNewMessage(String text) {
        if (text.startsWith("<") || text.startsWith("[") || text.startsWith("【")) {
            return true;
        }
        if (P_ARROW.matcher(text).matches()) {
            return true;
        }
        return false;
    }

    private static Item extract(String text) {
        Matcher m = P_ANGLE.matcher(text);
        if (m.matches()) {
            String body = normalize(m.group(2));
            if (body.isEmpty()) {
                return null;
            }
            Item item = new Item();
            item.sender = normalize(m.group(1));
            item.text = body;
            item.raw = text;
            item.type = "chat";
            return item;
        }
        m = P_BRACKET.matcher(text);
        if (m.matches()) {
            String body = normalize(m.group(2));
            if (body.isEmpty()) {
                body = normalize(m.group(1));
                Item sys = new Item();
                sys.sender = "";
                sys.text = body;
                sys.raw = text;
                sys.type = "system";
                return sys;
            }
            Item item = new Item();
            item.sender = normalize(m.group(1));
            item.text = body;
            item.raw = text;
            item.type = "system";
            return item;
        }
        m = P_ARROW.matcher(text);
        if (m.matches()) {
            Item item = new Item();
            item.sender = normalize(m.group(1));
            item.text = normalize(m.group(2));
            item.raw = text;
            item.type = "chat";
            return item;
        }
        m = P_COLON.matcher(text);
        if (m.matches() && !looksLikeUrlOrTime(text)) {
            Item item = new Item();
            item.sender = normalize(m.group(1));
            item.text = normalize(m.group(2));
            item.raw = text;
            item.type = "chat";
            return item;
        }
        Item item = new Item();
        item.sender = "";
        item.text = text;
        item.raw = text;
        item.type = looksLikeSystem(text) ? "system" : "chat";
        return item;
    }

    private static boolean looksLikeSystem(String text) {
        for (String p : SYSTEM_PREFIXES) {
            if (text.startsWith(p)) {
                return true;
            }
        }
        return false;
    }

    private static boolean looksLikeUrlOrTime(String text) {
        String lower = text.toLowerCase(Locale.ROOT);
        return lower.startsWith("http") || lower.startsWith("https")
                || lower.matches("^[0-9]{1,2}:[0-9]{2}.*");
    }

    private static class Group {
        final StringBuilder sb = new StringBuilder();
        int left;
        int top;
        int bottom;
        int right;
        int height;
        int maxLineWidth;
        int lastLineRight;

        Group(String text, int left, int top, int bottom, int right, int height, int width) {
            this.sb.append(text);
            this.left = left;
            this.top = top;
            this.bottom = bottom;
            this.right = right;
            this.height = height;
            this.maxLineWidth = width;
            this.lastLineRight = right;
        }

        void append(String text, int lineLeft, int lineBottom, int lineRight) {
            if (needsSpace(sb, text)) {
                sb.append(' ');
            }
            sb.append(text);
            this.bottom = Math.max(this.bottom, lineBottom);
            this.right = Math.max(this.right, lineRight);
            this.lastLineRight = lineRight;
            this.maxLineWidth = Math.max(this.maxLineWidth, Math.max(1, lineRight - lineLeft));
        }

        int width() {
            return Math.max(1, right - left);
        }

        int height() {
            return Math.max(1, bottom - top);
        }
    }

    private static boolean needsSpace(StringBuilder sb, String next) {
        if (sb.length() == 0 || next.isEmpty()) {
            return false;
        }
        char a = sb.charAt(sb.length() - 1);
        char b = next.charAt(0);
        if (isCjk(a) || isCjk(b)) {
            return false;
        }
        if (a == ' ' || b == ' ') {
            return false;
        }
        return true;
    }

    private static boolean isCjk(char c) {
        Character.UnicodeBlock block = Character.UnicodeBlock.of(c);
        return block == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS
                || block == Character.UnicodeBlock.CJK_SYMBOLS_AND_PUNCTUATION
                || block == Character.UnicodeBlock.HALFWIDTH_AND_FULLWIDTH_FORMS
                || block == Character.UnicodeBlock.CJK_COMPATIBILITY_IDEOGRAPHS;
    }
}
