package com.mc.chatbridge;

import android.content.Context;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class ChatStore {

    public static final int MAX_HISTORY = 1000;
    public static final String HISTORY_FILE = "chat_history.json";

    private static final ChatStore INSTANCE = new ChatStore();

    public static ChatStore get() {
        return INSTANCE;
    }

    private final ArrayDeque<ChatMessage> history = new ArrayDeque<>();
    private final List<String> panel = new ArrayList<>();
    private final CopyOnWriteArrayList<Runnable> listeners = new CopyOnWriteArrayList<>();
    private final ExecutorService writer = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "chat-store-writer");
        t.setDaemon(true);
        return t;
    });

    private Context app;
    private File historyFile;
    private boolean initialized;
    private long nextId = 1;
    private long lastUpdateAt = 0;
    private long totalReceived = 0;
    private volatile long saveGeneration = 0;

    private ChatStore() {
    }

    public synchronized void init(Context context) {
        if (initialized || context == null) {
            return;
        }
        app = context.getApplicationContext();
        historyFile = new File(app.getFilesDir(), HISTORY_FILE);
        load();
        initialized = true;
    }

    private Config config() {
        Config c = ConfigHolder.config();
        if (c == null && app != null) {
            c = Config.get(app);
        }
        return c;
    }

    public void addListener(Runnable r) {
        if (r != null && !listeners.contains(r)) {
            listeners.add(r);
        }
    }

    public void removeListener(Runnable r) {
        listeners.remove(r);
    }

    private void notifyListeners() {
        for (Runnable r : listeners) {
            try {
                r.run();
            } catch (Throwable ignored) {
            }
        }
    }

    public synchronized void onPanel(List<ChatParser.Item> items, String source) {
        if (items == null || items.isEmpty()) {
            return;
        }
        List<String> current = new ArrayList<>();
        for (ChatParser.Item it : items) {
            String key = ChatParser.normalize(it.raw.isEmpty() ? it.text : it.raw);
            if (!key.isEmpty()) {
                current.add(key);
            }
        }
        if (current.isEmpty()) {
            return;
        }

        List<String> newLines;
        int overlap = overlapLength(panel, current);
        if (overlap > 0) {
            newLines = new ArrayList<>(current.subList(overlap, current.size()));
        } else {
            int anchor = -1;
            int anchorPos = -1;
            int from = Math.max(0, panel.size() - 6);
            for (int i = from; i < panel.size(); i++) {
                String p = panel.get(i);
                for (int j = current.size() - 1; j >= 0; j--) {
                    if (current.get(j).equals(p)) {
                        if (i > anchor) {
                            anchor = i;
                            anchorPos = j;
                        }
                        break;
                    }
                }
            }
            if (anchorPos >= 0) {
                newLines = new ArrayList<>(current.subList(anchorPos + 1, current.size()));
            } else {
                newLines = current;
            }
        }

        Config cfg = config();
        List<String> includes = ChatFilter.split(cfg == null ? "" : cfg.includeKeywords());
        List<String> blocks = ChatFilter.split(cfg == null ? "" : cfg.blockKeywords());
        String selfName = cfg == null ? Config.DEFAULT_SELF_NAME : cfg.selfName();
        if (!selfName.isEmpty() && !includes.contains(selfName)) {
            // 本机名字默认也作为检测词，其他玩家提到你时 keywords 会命中。
            includes.add(selfName);
        }

        long now = System.currentTimeMillis();
        boolean changed = false;
        for (ChatParser.Item it : items) {
            String key = ChatParser.normalize(it.raw.isEmpty() ? it.text : it.raw);
            if (!newLines.contains(key)) {
                continue;
            }
            if (isRecentDuplicate(it.sender, it.text)) {
                continue;
            }
            boolean self = ChatFilter.isSelf(it.sender, it.raw, selfName);
            List<String> matched = ChatFilter.find(it.text, it.raw, includes);
            boolean blocked = !ChatFilter.find(it.text, it.raw, blocks).isEmpty();
            ChatMessage msg = new ChatMessage(nextId++, now, it.sender, it.text, it.raw, it.type, source,
                    self, matched, blocked);
            history.addLast(msg);
            totalReceived++;
            changed = true;
            while (history.size() > MAX_HISTORY) {
                history.removeFirst();
            }
        }
        if (changed) {
            lastUpdateAt = now;
            notifyListeners();
            if (cfg == null || cfg.saveHistory()) {
                persistAsync();
            }
        }
        panel.clear();
        panel.addAll(current);
    }

    private boolean isRecentDuplicate(String sender, String text) {
        String t = ChatParser.normalize(text);
        String s = ChatParser.normalize(sender);
        int checked = 0;
        Iterator<ChatMessage> it = history.descendingIterator();
        while (it.hasNext() && checked < 4) {
            ChatMessage m = it.next();
            checked++;
            if (ChatParser.normalize(m.sender).equals(s) && ChatParser.normalize(m.text).equals(t)) {
                return true;
            }
        }
        return false;
    }

    private static int overlapLength(List<String> prev, List<String> cur) {
        int max = Math.min(prev.size(), cur.size());
        for (int k = max; k > 0; k--) {
            boolean ok = true;
            for (int i = 0; i < k; i++) {
                if (!prev.get(prev.size() - k + i).equals(cur.get(i))) {
                    ok = false;
                    break;
                }
            }
            if (ok) {
                return k;
            }
        }
        return 0;
    }

    public synchronized List<ChatMessage> snapshot(int limit) {
        List<ChatMessage> all = new ArrayList<>(history);
        if (limit <= 0 || limit >= all.size()) {
            return all;
        }
        return new ArrayList<>(all.subList(all.size() - limit, all.size()));
    }

    public synchronized List<ChatMessage> since(long id, int limit) {
        List<ChatMessage> out = new ArrayList<>();
        for (ChatMessage m : history) {
            if (m.id > id) {
                out.add(m);
            }
        }
        if (limit > 0 && out.size() > limit) {
            return new ArrayList<>(out.subList(out.size() - limit, out.size()));
        }
        return out;
    }

    public synchronized int size() {
        return history.size();
    }

    public synchronized long total() {
        return totalReceived;
    }

    public synchronized long lastUpdateAt() {
        return lastUpdateAt;
    }

    public synchronized void clear() {
        history.clear();
        panel.clear();
        totalReceived = 0;
        lastUpdateAt = 0;
        nextId = 1;
        saveGeneration++;
        deleteHistoryFile();
        notifyListeners();
    }

    public synchronized String previewText(int limit) {
        List<ChatMessage> list = snapshot(limit);
        if (list.isEmpty()) {
            return "";
        }
        Collections.reverse(list);
        StringBuilder sb = new StringBuilder();
        for (ChatMessage m : list) {
            sb.append(Util.fmtTime(m.time)).append("  ");
            if (!m.sender.isEmpty()) {
                sb.append('<').append(m.sender).append("> ");
            }
            sb.append(m.text).append('\n');
        }
        return sb.toString().trim();
    }

    /** 备份为带版本号的 JSON。 */
    public synchronized String backupJson() {
        JsonObject root = new JsonObject();
        root.addProperty("app", "MC聊天桥");
        root.addProperty("version", 1);
        root.addProperty("exported_at", System.currentTimeMillis());
        root.addProperty("count", history.size());
        JsonArray arr = new JsonArray();
        for (ChatMessage m : history) {
            arr.add(toJson(m));
        }
        root.add("messages", arr);
        return prettyGson().toJson(root);
    }

    private static JsonObject toJson(ChatMessage m) {
        JsonObject o = new JsonObject();
        o.addProperty("id", m.id);
        o.addProperty("time", m.time);
        o.addProperty("sender", m.sender);
        o.addProperty("text", m.text);
        o.addProperty("raw", m.raw);
        o.addProperty("type", m.type);
        o.addProperty("source", m.source);
        o.addProperty("self", m.self);
        JsonArray kw = new JsonArray();
        for (String k : m.keywords) {
            kw.add(k);
        }
        o.add("keywords", kw);
        o.addProperty("blocked", m.blocked);
        return o;
    }

    private static Gson prettyGson() {
        return new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    }

    /** 导入备份，覆盖当前记录。返回导入条数，失败抛 IllegalArgumentException。 */
    public synchronized int importJson(String json) {
        if (json == null || json.trim().isEmpty()) {
            throw new IllegalArgumentException("内容为空");
        }
        try {
            JsonElement el = JsonParser.parseString(json.trim());
            JsonArray arr;
            if (el.isJsonArray()) {
                arr = el.getAsJsonArray();
            } else if (el.isJsonObject()) {
                JsonElement msg = el.getAsJsonObject().get("messages");
                if (msg == null || !msg.isJsonArray()) {
                    throw new IllegalArgumentException("缺少 messages 数组");
                }
                arr = msg.getAsJsonArray();
            } else {
                throw new IllegalArgumentException("不是 JSON 数组或对象");
            }
            List<ChatMessage> list = new ArrayList<>();
            for (JsonElement item : arr) {
                if (item == null || !item.isJsonObject()) {
                    continue;
                }
                JsonObject o = item.getAsJsonObject();
                ChatMessage m = fromJson(o, "import");
                if (m != null) {
                    list.add(m);
                }
            }
            if (list.isEmpty() && arr.size() > 0) {
                throw new IllegalArgumentException("没有可导入的消息");
            }
            history.clear();
            long maxId = 0;
            for (ChatMessage m : list) {
                maxId = Math.max(maxId, m.id);
                history.addLast(m);
            }
            while (history.size() > MAX_HISTORY) {
                history.removeFirst();
            }
            nextId = maxId + 1;
            totalReceived = history.size();
            lastUpdateAt = System.currentTimeMillis();
            panel.clear();
            saveGeneration++;
            persistNow();
            notifyListeners();
            return history.size();
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalArgumentException("JSON 解析失败: " + e.getMessage());
        }
    }

    private static ChatMessage fromJson(JsonObject o, String defaultSource) {
        String text = optString(o, "text", "");
        String raw = optString(o, "raw", text);
        if (text.isEmpty() && raw.isEmpty()) {
            return null;
        }
        long time = optLong(o, "time", System.currentTimeMillis());
        List<String> kw = new ArrayList<>();
        JsonElement karr = o.get("keywords");
        if (karr != null && karr.isJsonArray()) {
            for (JsonElement k : karr.getAsJsonArray()) {
                if (k != null && k.isJsonPrimitive()) {
                    String v = k.getAsString();
                    if (!v.isEmpty()) {
                        kw.add(v);
                    }
                }
            }
        }
        return new ChatMessage(optLong(o, "id", 0), time,
                optString(o, "sender", ""), text, raw,
                optString(o, "type", "chat"), optString(o, "source", defaultSource),
                optBool(o, "self", false), kw, optBool(o, "blocked", false));
    }

    private static String optString(JsonObject o, String key, String def) {
        try {
            JsonElement e = o.get(key);
            return e == null || e.isJsonNull() ? def : e.getAsString();
        } catch (Throwable t) {
            return def;
        }
    }

    private static long optLong(JsonObject o, String key, long def) {
        try {
            JsonElement e = o.get(key);
            return e == null || e.isJsonNull() ? def : e.getAsLong();
        } catch (Throwable t) {
            return def;
        }
    }

    private static boolean optBool(JsonObject o, String key, boolean def) {
        try {
            JsonElement e = o.get(key);
            return e == null || e.isJsonNull() ? def : e.getAsBoolean();
        } catch (Throwable t) {
            return def;
        }
    }

    public synchronized void removeById(long id) {
        Iterator<ChatMessage> it = history.iterator();
        while (it.hasNext()) {
            if (it.next().id == id) {
                it.remove();
                totalReceived = Math.max(0, totalReceived - 1);
                notifyListeners();
                persistAsync();
                return;
            }
        }
    }

    private void load() {
        if (historyFile == null || !historyFile.isFile()) {
            return;
        }
        try (FileInputStream in = new FileInputStream(historyFile)) {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                bos.write(buf, 0, n);
            }
            String body = new String(bos.toByteArray(), StandardCharsets.UTF_8).trim();
            if (body.isEmpty()) {
                return;
            }
            JsonElement el = JsonParser.parseString(body);
            JsonArray arr = null;
            if (el.isJsonArray()) {
                arr = el.getAsJsonArray();
            } else if (el.isJsonObject()) {
                JsonElement msg = el.getAsJsonObject().get("messages");
                if (msg != null && msg.isJsonArray()) {
                    arr = msg.getAsJsonArray();
                }
            }
            if (arr == null) {
                return;
            }
            long maxId = 0;
            for (JsonElement item : arr) {
                if (item == null || !item.isJsonObject()) {
                    continue;
                }
                ChatMessage m = fromJson(item.getAsJsonObject(), "history");
                if (m == null) {
                    continue;
                }
                maxId = Math.max(maxId, m.id);
                history.addLast(m);
            }
            while (history.size() > MAX_HISTORY) {
                history.removeFirst();
            }
            nextId = maxId + 1;
            totalReceived = history.size();
            if (!history.isEmpty()) {
                lastUpdateAt = history.peekLast().time;
            }
        } catch (Throwable ignored) {
            // 损坏的历史文件不应阻止 App 启动
        }
    }

    private void persistAsync() {
        if (historyFile == null) {
            return;
        }
        final long gen = saveGeneration;
        final String body = backupJson();
        writer.execute(() -> {
            if (gen == saveGeneration) {
                writeFile(body);
            }
        });
    }

    private synchronized void persistNow() {
        if (historyFile != null) {
            final long gen = saveGeneration;
            final String body = backupJson();
            writer.execute(() -> {
                if (gen == saveGeneration) {
                    writeFile(body);
                }
            });
        }
    }

    private void writeFile(String body) {
        if (historyFile == null) {
            return;
        }
        File tmp = new File(historyFile.getParentFile(), HISTORY_FILE + ".tmp");
        try (FileOutputStream out = new FileOutputStream(tmp)) {
            out.write(body.getBytes(StandardCharsets.UTF_8));
            out.getFD().sync();
        } catch (Throwable ignored) {
            return;
        }
        if (!tmp.renameTo(historyFile)) {
            // 某些文件系统 rename 会失败，退回直接覆盖
            try (FileOutputStream out = new FileOutputStream(historyFile)) {
                out.write(body.getBytes(StandardCharsets.UTF_8));
            } catch (Throwable ignored) {
            }
            tmp.delete();
        }
    }

    private void deleteHistoryFile() {
        if (historyFile != null) {
            historyFile.delete();
            new File(historyFile.getParentFile(), HISTORY_FILE + ".tmp").delete();
        }
    }
}
