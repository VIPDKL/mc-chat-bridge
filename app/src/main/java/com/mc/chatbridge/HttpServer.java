package com.mc.chatbridge;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URLConnection;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class HttpServer {

    private static final int MAX_HEADER_LINE = 8192;
    private static final int MAX_BODY = 4 * 1024 * 1024;
    private static final long SESSION_TTL = 2 * 60 * 60 * 1000L;

    private static final String[] ALL_FIELDS = {"id", "time", "sender", "text", "raw", "type", "source", "self", "keywords", "blocked"};

    private static HttpServer instance;

    public static synchronized HttpServer get(Context context) {
        if (instance == null) {
            instance = new HttpServer(context.getApplicationContext());
        }
        return instance;
    }

    private final Context app;
    private volatile boolean running;
    private volatile int port = -1;
    private volatile String lastError = "";
    private ServerSocket serverSocket;
    private Thread acceptThread;
    private ExecutorService pool;
    private final Map<String, Session> sessions = new ConcurrentHashMap<>();
    private final Map<String, List<Long>> loginFailures = new ConcurrentHashMap<>();

    private HttpServer(Context context) {
        this.app = context;
    }

    public boolean isRunning() {
        return running;
    }

    public int port() {
        return port;
    }

    public String lastError() {
        return lastError;
    }

    public synchronized boolean start(int desiredPort) {
        if (running && port == desiredPort) {
            return true;
        }
        stop();
        try {
            ServerSocket ss = new ServerSocket();
            ss.setReuseAddress(true);
            ss.bind(new InetSocketAddress("0.0.0.0", desiredPort), 32);
            serverSocket = ss;
            port = desiredPort;
            running = true;
            lastError = "";
            pool = Executors.newFixedThreadPool(8, r -> {
                Thread t = new Thread(r, "mc-http-worker");
                t.setDaemon(true);
                return t;
            });
            acceptThread = new Thread(this::acceptLoop, "mc-http-accept");
            acceptThread.setDaemon(true);
            acceptThread.start();
            LogStore.get(app).add("local", "SYSTEM", "-", 0, "HTTP 服务已启动，端口 " + desiredPort);
            return true;
        } catch (Throwable e) {
            running = false;
            port = -1;
            lastError = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            LogStore.get(app).add("local", "SYSTEM", "-", 0, "HTTP 启动失败：" + lastError);
            return false;
        }
    }

    public synchronized void stop() {
        running = false;
        try {
            if (serverSocket != null) {
                serverSocket.close();
            }
        } catch (Throwable ignored) {
        }
        serverSocket = null;
        if (pool != null) {
            pool.shutdownNow();
        }
        pool = null;
        port = -1;
    }

    public synchronized void restart(int newPort) {
        stop();
        start(newPort);
    }

    private void acceptLoop() {
        while (running) {
            try {
                Socket socket = serverSocket.accept();
                ExecutorService p = pool;
                if (p == null || p.isShutdown()) {
                    socket.close();
                    break;
                }
                p.execute(() -> handle(socket));
            } catch (Throwable e) {
                if (running) {
                    try {
                        Thread.sleep(60);
                    } catch (InterruptedException ignored) {
                    }
                }
            }
        }
    }

    private void handle(Socket socket) {
        String ip = "?";
        String method = "-";
        String path = "-";
        int status = 0;
        String note = "";
        try {
            socket.setSoTimeout(10000);
            ip = socket.getInetAddress() == null ? "?" : socket.getInetAddress().getHostAddress();
            Request req = readRequest(socket);
            if (req == null) {
                return;
            }
            method = req.method;
            path = req.path;
            Response resp = route(req);
            status = resp.status;
            writeResponse(socket, resp, req.method.equals("HEAD"));
        } catch (Throwable e) {
            note = e.getClass().getSimpleName();
            status = status == 0 ? 500 : status;
            LogStore.get(app).add("local", "ERROR", path, status, note + ": " + e.getMessage());
        } finally {
            try {
                socket.close();
            } catch (Throwable ignored) {
            }
            if (Config.get(app).logsEnabled()) {
                String q = path;
                if (!q.contains("ajax=")) {
                    LogStore.get(app).add(ip, method, path, status, note);
                }
            }
        }
    }

    private Response route(Request req) {
        String p = req.path;
        if ("OPTIONS".equals(req.method)) {
            return new Response(204);
        }
        if (p.equals("/")) {
            Response r = new Response(302);
            r.headers.put("Location", "/admin.php");
            r.body = new byte[0];
            return r;
        }
        if (p.equals("/favicon.ico")) {
            return new Response(204);
        }
        if (p.equals("/api.php") || p.equals("/api")) {
            return api(req);
        }
        if (p.equals("/admin.php") || p.equals("/admin")) {
            return admin(req);
        }
        if (p.equals("/download")) {
            return download(req);
        }
        if (p.equals("/export")) {
            return export(req);
        }
        return html(404, "<!doctype html><html lang=\"zh-CN\"><meta charset=\"utf-8\"><h3>404 Not Found</h3><p>可用地址：/api.php、/admin.php、/download、/export</p>");
    }

    // ---------------------------------------------------------------- API

    private Response api(Request req) {
        Config cfg = Config.get(app);
        if (cfg.requireKey() && !keyValid(req, cfg)) {
            return json(401, "{\"ok\":false,\"error\":\"unauthorized\",\"message\":\"需要正确的 key（?key=...、X-API-Key 或 Authorization: Bearer）\"}");
        }

        Set<String> fields;
        try {
            fields = parseFields(req.query.get("fields"), cfg);
        } catch (IllegalArgumentException e) {
            return json(400, "{\"ok\":false,\"error\":\"bad_fields\",\"message\":\"" + Util.jsonEscape(e.getMessage()) + "\"}");
        }

        int limit = Util.parseInt(req.query.get("limit"), cfg.maxMessages(), 1, 1000);
        long sinceId = parseLong(req.query.get("since_id"), -1);
        long sinceTime = parseLong(req.query.get("since_time"), -1);
        if (sinceTime > 0 && sinceTime < 1000000000000L) {
            sinceTime *= 1000L;
        }
        String q = lower(req.query.get("q"));
        String sender = lower(req.query.get("sender"));
        String type = lower(req.query.get("type"));
        String selfFilter = lower(req.query.get("self"));
        String keyword = lower(req.query.get("keyword"));
        boolean includeBlocked = "1".equals(req.query.get("blocked")) || "true".equalsIgnoreCase(req.query.get("blocked"));
        boolean desc = "desc".equalsIgnoreCase(req.query.get("order"));
        boolean bare = "0".equals(req.query.get("wrap")) || "0".equals(req.query.get("meta"));
        boolean pretty = "1".equals(req.query.get("pretty")) || "true".equalsIgnoreCase(req.query.get("pretty"));
        boolean includeSystemMeta = "1".equals(req.query.get("system"));

        List<ChatMessage> all = ChatStore.get().snapshot(0);
        List<ChatMessage> filtered = new ArrayList<>();
        for (ChatMessage m : all) {
            if (sinceId >= 0 && m.id <= sinceId) {
                continue;
            }
            if (sinceTime > 0 && m.time < sinceTime) {
                continue;
            }
            if ("chat".equals(type) && !"chat".equals(m.type)) {
                continue;
            }
            if ("system".equals(type) && !"system".equals(m.type)) {
                continue;
            }
            if (sender != null && !sender.isEmpty() && !m.sender.toLowerCase(Locale.US).contains(sender)) {
                continue;
            }
            if (m.blocked && !includeBlocked) {
                continue;
            }
            if ("1".equals(selfFilter) && !m.self) {
                continue;
            }
            if ("0".equals(selfFilter) && m.self) {
                continue;
            }
            if (keyword != null && !keyword.isEmpty()) {
                boolean hit = false;
                for (String k : m.keywords) {
                    if (k.toLowerCase(Locale.US).contains(keyword)) {
                        hit = true;
                        break;
                    }
                }
                if (!hit) {
                    continue;
                }
            }
            if (q != null && !q.isEmpty()) {
                String hay = (m.text + " " + m.sender + " " + m.raw).toLowerCase(Locale.US);
                if (!hay.contains(q)) {
                    continue;
                }
            }
            filtered.add(m);
        }
        if (desc) {
            java.util.Collections.reverse(filtered);
        }
        if (filtered.size() > limit) {
            if (desc) {
                filtered = new ArrayList<>(filtered.subList(0, limit));
            } else {
                filtered = new ArrayList<>(filtered.subList(filtered.size() - limit, filtered.size()));
            }
        }

        String format = req.query.get("format");
        if ("text".equalsIgnoreCase(format) || "plain".equalsIgnoreCase(format)) {
            StringBuilder sb = new StringBuilder();
            for (ChatMessage m : filtered) {
                sb.append(Util.fmtTime(m.time)).append(' ');
                if (!m.sender.isEmpty()) {
                    sb.append('<').append(m.sender).append("> ");
                }
                sb.append(m.text).append('\n');
            }
            Response r = new Response(200);
            r.contentType = "text/plain; charset=utf-8";
            r.body = sb.toString().getBytes(StandardCharsets.UTF_8);
            return r;
        }
        if ("csv".equalsIgnoreCase(format)) {
            StringBuilder sb = new StringBuilder("\ufeff");
            sb.append(csvLine(new ArrayList<>(fields)));
            for (ChatMessage m : filtered) {
                sb.append(csvLine(values(m, fields)));
            }
            Response r = new Response(200);
            r.contentType = "text/csv; charset=utf-8";
            r.headers.put("Content-Disposition", "attachment; filename=\"mc-chat.csv\"");
            r.body = sb.toString().getBytes(StandardCharsets.UTF_8);
            return r;
        }
        if ("jsonl".equalsIgnoreCase(format) || "ndjson".equalsIgnoreCase(format)) {
            StringBuilder sb = new StringBuilder();
            for (ChatMessage m : filtered) {
                sb.append(messageJson(m, fields, false)).append('\n');
            }
            Response r = new Response(200);
            r.contentType = "application/x-ndjson; charset=utf-8";
            r.body = sb.toString().getBytes(StandardCharsets.UTF_8);
            return r;
        }

        StringBuilder sb = new StringBuilder();
        if (bare) {
            sb.append('[');
            for (int i = 0; i < filtered.size(); i++) {
                if (i > 0) {
                    sb.append(',');
                }
                sb.append(messageJson(filtered.get(i), fields, pretty));
            }
            sb.append(']');
            return json(200, sb.toString());
        }
        String nl = pretty ? "\n" : "";
        String ind = pretty ? "  " : "";
        sb.append('{').append(nl);
        sb.append(ind).append("\"ok\":true,").append(nl);
        sb.append(ind).append("\"name\":\"MC Chat Bridge\",").append(nl);
        sb.append(ind).append("\"version\":\"1.2.0\",").append(nl);
        sb.append(ind).append("\"time\":\"").append(Util.fmtDateTime(System.currentTimeMillis())).append("\",").append(nl);
        sb.append(ind).append("\"timestamp\":").append(System.currentTimeMillis()).append(',').append(nl);
        sb.append(ind).append("\"running\":").append(CaptureService.isRunning()).append(',').append(nl);
        sb.append(ind).append("\"port\":").append(port > 0 ? port : cfg.port()).append(',').append(nl);
        sb.append(ind).append("\"require_password\":").append(cfg.requireKey()).append(',').append(nl);
        sb.append(ind).append("\"count\":").append(filtered.size()).append(',').append(nl);
        if (includeSystemMeta) {
            sb.append(ind).append("\"system\":").append(SystemStatus.json(app)).append(',').append(nl);
        }
        sb.append(ind).append("\"messages\":[");
        for (int i = 0; i < filtered.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(nl).append(ind).append(ind);
            sb.append(messageJson(filtered.get(i), fields, pretty));
        }
        sb.append(nl).append(ind).append(']').append(nl).append('}');
        return json(200, sb.toString());
    }

    private boolean keyValid(Request req, Config cfg) {
        String key = req.query.get("key");
        if (key == null) {
            key = req.header("x-api-key");
        }
        if (key == null) {
            String auth = req.header("authorization");
            if (auth != null && auth.toLowerCase(Locale.US).startsWith("bearer ")) {
                key = auth.substring(7).trim();
            }
        }
        return Util.constantEquals(key, cfg.apiKey());
    }

    private Set<String> parseFields(String raw, Config cfg) {
        Set<String> out = new LinkedHashSet<>();
        if (raw != null && !raw.trim().isEmpty()) {
            for (String part : raw.split(",")) {
                String f = part.trim().toLowerCase(Locale.US);
                if (f.isEmpty()) {
                    continue;
                }
                boolean ok = false;
                for (String a : ALL_FIELDS) {
                    if (a.equals(f)) {
                        ok = true;
                        break;
                    }
                }
                if (!ok) {
                    throw new IllegalArgumentException("未知字段: " + f);
                }
                out.add(f);
            }
            if (out.isEmpty()) {
                throw new IllegalArgumentException("fields 不能为空");
            }
            return out;
        }
        if (cfg.fieldId()) {
            out.add("id");
        }
        if (cfg.fieldTime()) {
            out.add("time");
        }
        if (cfg.fieldSender()) {
            out.add("sender");
        }
        if (cfg.fieldText()) {
            out.add("text");
        }
        if (cfg.fieldRaw()) {
            out.add("raw");
        }
        out.add("type");
        if (cfg.fieldSelf()) {
            out.add("self");
        }
        if (cfg.fieldKeywords()) {
            out.add("keywords");
        }
        if (cfg.fieldBlocked()) {
            out.add("blocked");
        }
        return out;
    }

    private String messageJson(ChatMessage m, Set<String> fields, boolean pretty) {
        String nl = pretty ? "\n" : "";
        String ind = pretty ? "  " : "";
        StringBuilder sb = new StringBuilder();
        sb.append('{');
        boolean first = true;
        for (String f : fields) {
            if (!first) {
                sb.append(',');
            }
            if (pretty) {
                sb.append('\n').append(ind);
            }
            first = false;
            switch (f) {
                case "id":
                    sb.append("\"id\":").append(m.id);
                    break;
                case "time":
                    sb.append("\"time\":\"").append(Util.fmtTime(m.time)).append("\",\"timestamp\":").append(m.time);
                    break;
                case "sender":
                    sb.append("\"sender\":\"").append(Util.jsonEscape(m.sender)).append('"');
                    break;
                case "text":
                    sb.append("\"text\":\"").append(Util.jsonEscape(m.text)).append('"');
                    break;
                case "raw":
                    sb.append("\"raw\":\"").append(Util.jsonEscape(m.raw)).append('"');
                    break;
                case "type":
                    sb.append("\"type\":\"").append(Util.jsonEscape(m.type)).append('"');
                    break;
                case "source":
                    sb.append("\"source\":\"").append(Util.jsonEscape(m.source)).append('"');
                    break;
                case "self":
                    sb.append("\"self\":").append(m.self);
                    break;
                case "keywords":
                    sb.append("\"keywords\":[");
                    for (int i = 0; i < m.keywords.size(); i++) {
                        if (i > 0) {
                            sb.append(',');
                        }
                        sb.append('"').append(Util.jsonEscape(m.keywords.get(i))).append('"');
                    }
                    sb.append(']');
                    break;
                case "blocked":
                    sb.append("\"blocked\":").append(m.blocked);
                    break;
                default:
                    break;
            }
        }
        if (pretty) {
            sb.append('\n');
        }
        sb.append('}');
        return sb.toString();
    }

    private List<String> values(ChatMessage m, Set<String> fields) {
        List<String> out = new ArrayList<>();
        for (String f : fields) {
            switch (f) {
                case "id":
                    out.add(String.valueOf(m.id));
                    break;
                case "time":
                    out.add(Util.fmtDateTime(m.time));
                    break;
                case "sender":
                    out.add(m.sender);
                    break;
                case "text":
                    out.add(m.text);
                    break;
                case "raw":
                    out.add(m.raw);
                    break;
                case "type":
                    out.add(m.type);
                    break;
                case "source":
                    out.add(m.source);
                    break;
                case "self":
                    out.add(String.valueOf(m.self));
                    break;
                case "keywords":
                    out.add(String.join("|", m.keywords));
                    break;
                case "blocked":
                    out.add(String.valueOf(m.blocked));
                    break;
                default:
                    out.add("");
            }
        }
        return out;
    }

    private String csvLine(List<String> cells) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < cells.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            String v = cells.get(i) == null ? "" : cells.get(i);
            sb.append('"').append(v.replace("\"", "\"\"")).append('"');
        }
        sb.append("\r\n");
        return sb.toString();
    }

    private long parseLong(String s, long def) {
        if (s == null || s.trim().isEmpty()) {
            return def;
        }
        try {
            return Long.parseLong(s.trim());
        } catch (Exception e) {
            return def;
        }
    }

    private String lower(String s) {
        return s == null ? null : s.trim().toLowerCase(Locale.US);
    }

    // ---------------------------------------------------------------- admin

    private Response admin(Request req) {
        Config cfg = Config.get(app);
        Session session = session(req);
        boolean loggedIn = session != null;

        if (req.method.equals("POST")) {
            Map<String, String> form = Util.parseForm(req.body);
            String action = form.containsKey("action") ? form.get("action") : "";
            if ("login".equals(action)) {
                String pwd = form.get("password");
                if (isRateLimited(req.ip)) {
                    return html(429, "<!doctype html><meta charset=\"utf-8\"><h3>尝试过于频繁</h3><p>请 5 分钟后再试。</p>");
                }
                if (cfg.checkAdminPassword(pwd)) {
                    String token = Util.randomHex(24);
                    Session s = new Session(token, Util.randomHex(16), System.currentTimeMillis() + SESSION_TTL);
                    sessions.put(token, s);
                    Response r = html(303, "");
                    r.headers.put("Location", "/admin.php");
                    r.headers.put("Set-Cookie", "mcb_sid=" + token + "; Path=/; Max-Age=7200; HttpOnly; SameSite=Lax");
                    return r;
                }
                recordLoginFailure(req.ip);
                String old = req.cookie("mcb_sid");
                if (old != null) {
                    sessions.remove(old);
                }
                Response r = html(303, "");
                r.headers.put("Location", "/admin.php?err=1");
                return r;
            }

            if (!loggedIn) {
                return html(403, "<!doctype html><meta charset=\"utf-8\"><h3>会话已失效，请重新登录</h3><a href=\"/admin.php\">返回</a>");
            }
            String csrf = form.get("csrf");
            if (!Util.constantEquals(csrf, session.csrf)) {
                return html(403, "<!doctype html><meta charset=\"utf-8\"><h3>CSRF 校验失败</h3><a href=\"/admin.php\">返回</a>");
            }

            if ("logout".equals(action)) {
                sessions.remove(session.token);
                Response r = html(303, "");
                r.headers.put("Location", "/admin.php");
                r.headers.put("Set-Cookie", "mcb_sid=; Path=/; Max-Age=0; HttpOnly; SameSite=Lax");
                return r;
            }
            if ("save".equals(action)) {
                int oldPort = cfg.port();
                int newPort = Util.parseInt(form.get("port"), oldPort, 1024, 65535);
                cfg.setPort(newPort);
                cfg.setRequireKey("1".equals(form.get("requireKey")));
                String key = form.get("apiKey");
                if (key != null && !key.trim().isEmpty()) {
                    cfg.setApiKey(key.trim());
                }
                ConfigAccess.saveFields(form);
                ConfigAccess.saveCapture(form);
                if (form.containsKey("selfName")) {
                    cfg.setSelfName(form.get("selfName"));
                }
                if (form.containsKey("includeKeywords")) {
                    cfg.setIncludeKeywords(form.get("includeKeywords"));
                }
                if (form.containsKey("blockKeywords")) {
                    cfg.setBlockKeywords(form.get("blockKeywords"));
                }
                cfg.setKeepScreenOn(form.containsKey("keepScreenOn"));
                cfg.setKeepAlive(form.containsKey("keepAlive"));
                cfg.setAutoStartHttp(form.containsKey("autoStartHttp"));
                boolean wantOverlay = form.containsKey("overlayEnabled");
                cfg.setOverlayEnabled(wantOverlay);
                if (wantOverlay && !OverlayService.isRunning()) {
                    KeepAlive.startOverlay(app);
                } else if (!wantOverlay && OverlayService.isRunning()) {
                    KeepAlive.stopOverlay(app);
                }
                if (cfg.keepAlive()) {
                    KeepAlive.startGuard(app);
                    KeepAlive.scheduleJobs(app);
                } else {
                    KeepAlive.stopGuard(app);
                }
                CaptureService.refreshScreenLock();
                if (newPort != oldPort) {
                    new Handler(Looper.getMainLooper()).postDelayed(() -> restart(newPort), 350);
                }
                return redirect(savedNotice(newPort != oldPort));
            }
            if ("regenKey".equals(action)) {
                cfg.regenerateApiKey();
                return redirect("设置已保存");
            }
            if ("clearMessages".equals(action)) {
                ChatStore.get().clear();
                return redirect("消息已清空");
            }
            if ("importChats".equals(action)) {
                try {
                    int n = ChatStore.get().importJson(form.get("json"));
                    return redirect("已导入 " + n + " 条聊天记录（覆盖原有记录）", "tab=chat");
                } catch (IllegalArgumentException e) {
                    return redirect("导入失败：" + e.getMessage(), "tab=chat");
                }
            }
            if ("deleteMessage".equals(action)) {
                long id = parseLong(form.get("id"), -1);
                if (id > 0) {
                    ChatStore.get().removeById(id);
                }
                return redirect("已删除该条记录", "tab=chat");
            }
            if ("clearLogs".equals(action)) {
                LogStore.get(app).clear();
                return redirect("日志已清空");
            }
            if ("setPassword".equals(action)) {
                String np = form.get("newPassword");
                if (np == null || np.trim().length() < 6 || np.length() > 64) {
                    return redirect("新密码长度需为 6-64 位");
                }
                cfg.setAdminPassword(np.trim());
                return redirect("后台密码已更新");
            }
            if ("mkdir".equals(action)) {
                String msg = new FileBrowser(app).mkdir(form.get("root"), form.get("path"), form.get("name"));
                String dir = form.get("path") == null ? "" : form.get("path");
                return redirect(msg.isEmpty() ? "文件夹已创建" : msg,
                        "tab=files&root=" + q(form.get("root")) + "&path=" + q(dir));
            }
            if ("deleteFile".equals(action)) {
                if (!"1".equals(form.get("confirm"))) {
                    return redirect("删除前需要勾选确认");
                }
                String msg = new FileBrowser(app).delete(form.get("root"), form.get("path"));
                String dir = form.get("dir");
                if (dir == null) {
                    dir = "";
                }
                return redirect(msg.isEmpty() ? "已删除" : msg,
                        "tab=files&root=" + q(form.get("root")) + "&path=" + q(dir));
            }
            if ("stopCapture".equals(action)) {
                try {
                    Intent i = new Intent(app, CaptureService.class);
                    i.setAction(CaptureService.ACTION_STOP);
                    app.startService(i);
                    return redirect("已请求停止监听");
                } catch (Throwable t) {
                    return redirect("停止失败：" + t.getMessage());
                }
            }
            if ("restartHttp".equals(action)) {
                int p = cfg.port();
                new Handler(Looper.getMainLooper()).postDelayed(() -> restart(p), 600);
                return redirect("HTTP 服务正在重启…");
            }
            if ("shizukuRequest".equals(action)) {
                new Handler(Looper.getMainLooper()).post(ShizukuHelper::requestPermission);
                return redirect("已请求 Shizuku 授权，请查看手机弹窗");
            }
            if ("shizukuEnhance".equals(action)) {
                String out = ShizukuHelper.enhance(app);
                return redirect("Shizuku：" + (out.length() > 400 ? out.substring(0, 400) + "…" : out));
            }
            if ("openSetting".equals(action)) {
                String which = form.get("which");
                try {
                    if ("overlay".equals(which)) {
                        KeepAlive.openOverlaySettings(app);
                    } else if ("allfiles".equals(which)) {
                        KeepAlive.openAllFilesSettings(app);
                    } else if ("battery".equals(which)) {
                        Intent i = new Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
                        i.setData(android.net.Uri.parse("package:" + app.getPackageName()));
                        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                        app.startActivity(i);
                    } else if ("accessibility".equals(which)) {
                        Intent i = new Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS);
                        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                        app.startActivity(i);
                    } else {
                        KeepAlive.openAppDetails(app);
                    }
                    return redirect("已请求在手机上打开对应设置");
                } catch (Throwable t) {
                    return redirect("打开设置失败：" + ShizukuHelper.shortMsg(t));
                }
            }
            return html(400, "<!doctype html><meta charset=\"utf-8\"><h3>未知操作</h3>");
        }

        String ajax = req.query.get("ajax");
        if ("status".equals(ajax)) {
            if (!loggedIn) {
                return json(401, "{\"ok\":false,\"error\":\"unauthorized\"}");
            }
            return json(200, statusJson());
        }
        if ("sys".equals(ajax)) {
            if (!loggedIn) {
                return json(401, "{\"ok\":false,\"error\":\"unauthorized\"}");
            }
            return json(200, SystemStatus.json(app));
        }
        if ("preview".equals(ajax)) {
            if (!loggedIn) {
                return json(401, "{\"ok\":false,\"error\":\"unauthorized\"}");
            }
            return json(200, previewJson());
        }
        if ("logs".equals(ajax)) {
            if (!loggedIn) {
                return json(401, "{\"ok\":false,\"error\":\"unauthorized\"}");
            }
            return json(200, logsJson());
        }
        if ("files".equals(ajax)) {
            if (!loggedIn) {
                return json(401, "{\"ok\":false,\"error\":\"unauthorized\"}");
            }
            return json(200, filesJson(req.query.get("root"), req.query.get("path")));
        }
        if ("shizuku".equals(ajax)) {
            if (!loggedIn) {
                return json(401, "{\"ok\":false,\"error\":\"unauthorized\"}");
            }
            return json(200, ShizukuHelper.statusJson(app));
        }
        if ("chats".equals(ajax)) {
            if (!loggedIn) {
                return json(401, "{\"ok\":false,\"error\":\"unauthorized\"}");
            }
            return json(200, chatsJson(req.query.get("q"), Util.parseInt(req.query.get("limit"), 150, 1, 300)));
        }

        if ("shot".equals(req.query.get("action"))) {
            if (!loggedIn) {
                return html(403, "<!doctype html><meta charset=\"utf-8\"><h3>请先登录</h3>");
            }
            long askedAt = System.currentTimeMillis();
            CaptureService.requestShot();
            byte[] jpg = CaptureService.lastShotJpeg();
            if (CaptureService.isRunning() && (jpg == null || CaptureService.lastShotAt() < askedAt)) {
                long deadline = askedAt + 2200;
                while (System.currentTimeMillis() < deadline) {
                    try {
                        Thread.sleep(120);
                    } catch (InterruptedException ie) {
                        break;
                    }
                    if (CaptureService.lastShotAt() >= askedAt) {
                        jpg = CaptureService.lastShotJpeg();
                        break;
                    }
                }
            }
            if (jpg == null) {
                return html(503, "<!doctype html><meta charset=\"utf-8\"><style>body{background:#0b0f14;color:#93a2b1;font-family:sans-serif;padding:24px}</style><h3>暂无截屏预览</h3><p>请先在 App 中启动聊天监听，并保持游戏在前台。</p>");
            }
            Response r = new Response(200);
            r.contentType = "image/jpeg";
            r.body = jpg;
            r.headers.put("Cache-Control", "no-store");
            return r;
        }

        if (!loggedIn) {
            String err = req.query.containsKey("err") ? "密码错误，请重试。" : "";
            return html(200, AdminPage.login(err));
        }
        String notice = req.query.get("msg");
        if (notice == null) {
            if (req.query.containsKey("saved")) {
                notice = "设置已保存";
            } else if (req.query.containsKey("psaved")) {
                notice = "后台密码已更新";
            } else if (req.query.containsKey("perr")) {
                notice = "新密码长度需为 6-64 位";
            }
        }
        return html(200, AdminPage.dashboard(cfg, app, session.csrf, notice));
    }

    private Response redirect(String msg) {
        return redirect(msg, "");
    }

    private Response redirect(String msg, String extra) {
        Response r = new Response(303);
        String loc = "/admin.php?msg=" + Util.urlEncode(msg);
        if (extra != null && !extra.isEmpty()) {
            loc += "&" + extra;
        }
        r.headers.put("Location", loc);
        r.body = new byte[0];
        return r;
    }

    private String q(String s) {
        return Util.urlEncode(s == null ? "" : s);
    }

    private String savedNotice(boolean portChanged) {
        return portChanged ? "设置已保存，端口变更后服务会自动重启" : "设置已保存";
    }

    private Session session(Request req) {
        String token = req.cookie("mcb_sid");
        if (token == null) {
            return null;
        }
        Session s = sessions.get(token);
        if (s == null) {
            return null;
        }
        if (s.expiresAt < System.currentTimeMillis()) {
            sessions.remove(token);
            return null;
        }
        s.expiresAt = System.currentTimeMillis() + SESSION_TTL;
        return s;
    }

    private boolean isRateLimited(String ip) {
        List<Long> list = loginFailures.get(ip);
        if (list == null) {
            return false;
        }
        long now = System.currentTimeMillis();
        synchronized (list) {
            while (!list.isEmpty() && now - list.get(0) > 5 * 60 * 1000L) {
                list.remove(0);
            }
            return list.size() >= 8;
        }
    }

    private void recordLoginFailure(String ip) {
        List<Long> list = loginFailures.computeIfAbsent(ip, k -> new ArrayList<>());
        synchronized (list) {
            list.add(System.currentTimeMillis());
        }
    }

    // ---------------------------------------------------------------- files

    private Response download(Request req) {
        if (!authorizedForFile(req)) {
            return html(403, "<!doctype html><html lang=\"zh-CN\"><meta charset=\"utf-8\"><h3>需要登录后台或提供 API 密钥</h3><a href=\"/admin.php\">去登录</a>");
        }
        String root = req.query.get("root");
        String path = req.query.get("path");
        FileBrowser.Resolved r = new FileBrowser(app).resolve(root, path);
        if (!r.ok) {
            return html(r.error.contains("不存在") ? 404 : 403,
                    "<!doctype html><meta charset=\"utf-8\"><h3>" + Util.htmlEscape(r.error) + "</h3>");
        }
        if (r.target.isDirectory()) {
            return html(400, "<!doctype html><meta charset=\"utf-8\"><h3>不能下载文件夹</h3>");
        }
        if (!r.target.canRead()) {
            return html(403, "<!doctype html><meta charset=\"utf-8\"><h3>没有读取权限</h3><p>请在 App 权限中心开启「所有文件访问」。</p>");
        }
        Response resp = new Response(200);
        String name = r.target.getName();
        String mime = URLConnection.guessContentTypeFromName(name);
        resp.contentType = mime == null ? "application/octet-stream" : mime;
        resp.file = r.target;
        resp.contentLength = r.target.length();
        String safeName = name.replace("\r", " ").replace("\n", " ").replace("\"", "");
        resp.headers.put("Content-Disposition", "attachment; filename=\"" + safeName + "\"; filename*=UTF-8''" + Util.urlEncode(name));
        return resp;
    }

    private Response export(Request req) {
        if (!authorizedForFile(req)) {
            return html(403, "<!doctype html><meta charset=\"utf-8\"><h3>需要登录后台</h3>");
        }
        String fmt = req.query.get("format");
        if (fmt == null || fmt.isEmpty()) {
            fmt = "csv";
        }
        List<ChatMessage> all = ChatStore.get().snapshot(0);
        StringBuilder sb = new StringBuilder();
        String mime;
        String ext;
        if ("backup".equalsIgnoreCase(fmt)) {
            sb.append(ChatStore.get().backupJson());
            mime = "application/json; charset=utf-8";
            ext = "backup.json";
        } else if ("json".equalsIgnoreCase(fmt)) {
            Set<String> fields = new LinkedHashSet<>(java.util.Arrays.asList(ALL_FIELDS));
            sb.append("{\"ok\":true,\"count\":").append(all.size()).append(",\"messages\":[");
            for (int i = 0; i < all.size(); i++) {
                if (i > 0) {
                    sb.append(',');
                }
                sb.append(messageJson(all.get(i), fields, false));
            }
            sb.append("]}");
            mime = "application/json; charset=utf-8";
            ext = "json";
        } else if ("txt".equalsIgnoreCase(fmt) || "text".equalsIgnoreCase(fmt)) {
            for (ChatMessage m : all) {
                sb.append(Util.fmtDateTime(m.time)).append(' ');
                if (!m.sender.isEmpty()) {
                    sb.append('<').append(m.sender).append("> ");
                }
                sb.append(m.text).append('\n');
            }
            mime = "text/plain; charset=utf-8";
            ext = "txt";
        } else {
            Set<String> fields = new LinkedHashSet<>(java.util.Arrays.asList(ALL_FIELDS));
            sb.append('\ufeff').append(csvLine(new ArrayList<>(fields)));
            for (ChatMessage m : all) {
                sb.append(csvLine(values(m, fields)));
            }
            mime = "text/csv; charset=utf-8";
            ext = "csv";
        }
        Response r = new Response(200);
        r.contentType = mime;
        String stamp = new SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(new Date());
        r.headers.put("Content-Disposition", "attachment; filename=\"mc-chat-" + stamp + "." + ext + "\"");
        r.body = sb.toString().getBytes(StandardCharsets.UTF_8);
        return r;
    }

    private boolean authorizedForFile(Request req) {
        if (session(req) != null) {
            return true;
        }
        return keyValid(req, Config.get(app));
    }

    private String filesJson(String root, String path) {
        FileBrowser fb = new FileBrowser(app);
        String rk = FileBrowser.normalizeRoot(root) ? root : FileBrowser.ROOT_INTERNAL;
        String rp = path == null ? "" : path;
        FileBrowser.Resolved resolved = fb.resolve(rk, rp);
        StringBuilder sb = new StringBuilder("{\"ok\":true");
        sb.append(",\"root\":\"").append(rk).append('"');
        sb.append(",\"path\":\"").append(Util.jsonEscape(resolved.ok ? resolved.rel : rp)).append('"');
        sb.append(",\"all_files\":").append(fb.hasAllFilesAccess());
        sb.append(",\"error\":\"").append(Util.jsonEscape(resolved.ok ? "" : resolved.error)).append('"');
        String parent = "";
        if (resolved.ok && !resolved.rel.isEmpty()) {
            int idx = resolved.rel.lastIndexOf('/');
            parent = idx >= 0 ? resolved.rel.substring(0, idx) : "";
        }
        sb.append(",\"parent\":\"").append(Util.jsonEscape(parent)).append('"');
        sb.append(",\"roots\":[");
        for (int i = 0; i < 3; i++) {
            String k = i == 0 ? FileBrowser.ROOT_INTERNAL : (i == 1 ? FileBrowser.ROOT_APP_EXT : FileBrowser.ROOT_APP_INT);
            if (i > 0) {
                sb.append(',');
            }
            File f = fb.root(k);
            sb.append("{\"key\":\"").append(k).append("\",\"label\":\"").append(FileBrowser.rootLabel(k))
                    .append("\",\"path\":\"").append(Util.jsonEscape(f == null ? "" : f.getAbsolutePath())).append("\"}");
        }
        sb.append("],\"entries\":[");
        List<FileBrowser.Entry> list = fb.list(rk, rp);
        for (int i = 0; i < list.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            FileBrowser.Entry e = list.get(i);
            sb.append("{\"name\":\"").append(Util.jsonEscape(e.name))
                    .append("\",\"rel\":\"").append(Util.jsonEscape(e.rel))
                    .append("\",\"dir\":").append(e.dir)
                    .append(",\"size\":").append(e.size)
                    .append(",\"size_text\":\"").append(FileBrowser.humanSize(e.size))
                    .append("\",\"mtime\":").append(e.mtime)
                    .append(",\"mtime_text\":\"").append(FileBrowser.fmtDate(e.mtime)).append("\"}");
        }
        sb.append("]}");
        return sb.toString();
    }

    // ---------------------------------------------------------------- json views

    private String chatsJson(String q, int limit) {
        Set<String> fields = new LinkedHashSet<>(java.util.Arrays.asList(ALL_FIELDS));
        List<ChatMessage> all = ChatStore.get().snapshot(0);
        List<ChatMessage> out = new ArrayList<>();
        String needle = lower(q);
        for (ChatMessage m : all) {
            if (needle != null && !needle.isEmpty()) {
                String hay = (m.text + " " + m.sender + " " + m.raw).toLowerCase(Locale.US);
                if (!hay.contains(needle)) {
                    continue;
                }
            }
            out.add(m);
        }
        java.util.Collections.reverse(out);
        if (out.size() > limit) {
            out = new ArrayList<>(out.subList(0, limit));
        }
        StringBuilder sb = new StringBuilder("{\"ok\":true,\"messages\":[");
        for (int i = 0; i < out.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(messageJson(out.get(i), fields, false));
        }
        sb.append("]}");
        return sb.toString();
    }

    private String statusJson() {
        String base = SystemStatus.json(app);
        Config cfg = Config.get(app);
        StringBuilder sb = new StringBuilder();
        if (base.endsWith("}")) {
            sb.append(base, 0, base.length() - 1);
        } else {
            return base;
        }
        sb.append(",\"require_key\":").append(cfg.requireKey());
        sb.append(",\"total\":").append(ChatStore.get().total());
        sb.append(",\"last_update\":").append(ChatStore.get().lastUpdateAt());
        long started = CaptureService.startedAt();
        sb.append(",\"uptime_ms\":").append(started > 0 ? System.currentTimeMillis() - started : 0);
        sb.append(",\"interval\":").append(cfg.captureInterval());
        sb.append(",\"region\":").append(cfg.regionPreset());
        sb.append(",\"ip\":\"").append(Util.jsonEscape(Util.localIp())).append('"');
        sb.append(",\"last_error\":\"").append(Util.jsonEscape(CaptureService.lastError())).append("\"}");
        return sb.toString();
    }

    private String previewJson() {
        Config cfg = Config.get(app);
        List<ChatMessage> list = ChatStore.get().snapshot(40);
        Set<String> fields = new LinkedHashSet<>(java.util.Arrays.asList(ALL_FIELDS));
        StringBuilder sb = new StringBuilder("{\"ok\":true,\"messages\":[");
        for (int i = 0; i < list.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(messageJson(list.get(i), fields, false));
        }
        sb.append("]}");
        return sb.toString();
    }

    private String logsJson() {
        List<LogStore.Entry> list = LogStore.get(app).recent(80);
        StringBuilder sb = new StringBuilder("{\"ok\":true,\"entries\":[");
        for (int i = 0; i < list.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            LogStore.Entry e = list.get(i);
            sb.append("{\"time\":\"").append(Util.fmtDateTime(e.time)).append("\"")
                    .append(",\"ip\":\"").append(Util.jsonEscape(e.ip)).append("\"")
                    .append(",\"method\":\"").append(Util.jsonEscape(e.method)).append("\"")
                    .append(",\"path\":\"").append(Util.jsonEscape(e.path)).append("\"")
                    .append(",\"status\":").append(e.status)
                    .append(",\"note\":\"").append(Util.jsonEscape(e.note)).append("\"}");
        }
        sb.append("]}");
        return sb.toString();
    }

    private Response json(int status, String body) {
        Response r = new Response(status);
        r.contentType = "application/json; charset=utf-8";
        r.body = body.getBytes(StandardCharsets.UTF_8);
        return r;
    }

    private Response html(int status, String body) {
        Response r = new Response(status);
        r.contentType = "text/html; charset=utf-8";
        r.body = body.getBytes(StandardCharsets.UTF_8);
        return r;
    }

    private void writeResponse(Socket socket, Response resp, boolean headOnly) throws IOException {
        OutputStream out = socket.getOutputStream();
        long length = resp.file != null ? resp.contentLength : resp.body.length;
        StringBuilder head = new StringBuilder();
        head.append("HTTP/1.1 ").append(resp.status).append(' ').append(statusText(resp.status)).append("\r\n");
        head.append("Content-Type: ").append(resp.contentType).append("\r\n");
        head.append("Content-Length: ").append(length).append("\r\n");
        head.append("Connection: close\r\n");
        head.append("Cache-Control: no-store\r\n");
        head.append("X-Content-Type-Options: nosniff\r\n");
        head.append("Access-Control-Allow-Origin: *\r\n");
        head.append("Access-Control-Allow-Methods: GET, POST, OPTIONS\r\n");
        head.append("Access-Control-Allow-Headers: X-API-Key, Authorization, Content-Type\r\n");
        head.append("Access-Control-Max-Age: 600\r\n");
        for (Map.Entry<String, String> e : resp.headers.entrySet()) {
            head.append(e.getKey()).append(": ").append(e.getValue()).append("\r\n");
        }
        head.append("\r\n");
        out.write(head.toString().getBytes(StandardCharsets.UTF_8));
        if (headOnly || resp.bodyNoBody || length == 0) {
            out.flush();
            return;
        }
        if (resp.file != null) {
            try (FileInputStream fis = new FileInputStream(resp.file)) {
                byte[] buf = new byte[64 * 1024];
                int n;
                while ((n = fis.read(buf)) > 0) {
                    out.write(buf, 0, n);
                }
            }
        } else {
            out.write(resp.body);
        }
        out.flush();
    }

    private String statusText(int s) {
        switch (s) {
            case 200:
                return "OK";
            case 204:
                return "No Content";
            case 302:
                return "Found";
            case 303:
                return "See Other";
            case 400:
                return "Bad Request";
            case 401:
                return "Unauthorized";
            case 403:
                return "Forbidden";
            case 404:
                return "Not Found";
            case 405:
                return "Method Not Allowed";
            case 429:
                return "Too Many Requests";
            case 500:
                return "Internal Server Error";
            case 503:
                return "Service Unavailable";
            default:
                return "OK";
        }
    }

    private Request readRequest(Socket socket) throws IOException {
        InputStream in = socket.getInputStream();
        String line = readLine(in);
        if (line == null || line.isEmpty()) {
            return null;
        }
        String[] parts = line.split(" ");
        if (parts.length < 2) {
            return null;
        }
        Request req = new Request();
        req.method = parts[0].toUpperCase(Locale.US);
        String target = parts[1];
        int q = target.indexOf('?');
        String rawPath = q >= 0 ? target.substring(0, q) : target;
        String rawQuery = q >= 0 ? target.substring(q + 1) : "";
        if (rawPath.startsWith("http://") || rawPath.startsWith("https://")) {
            int slash = rawPath.indexOf('/', rawPath.indexOf("//") + 2);
            rawPath = slash >= 0 ? rawPath.substring(slash) : "/";
        }
        req.path = Util.urlDecode(rawPath);
        req.query = parseQuery(rawQuery);
        String h;
        int guard = 0;
        while ((h = readLine(in)) != null && !h.isEmpty() && guard++ < 40) {
            int idx = h.indexOf(':');
            if (idx > 0) {
                String name = h.substring(0, idx).trim().toLowerCase(Locale.US);
                String value = h.substring(idx + 1).trim();
                req.headers.put(name, value);
            }
        }
        String lenStr = req.header("content-length");
        int len = lenStr == null ? 0 : Util.parseInt(lenStr, 0, 0, MAX_BODY);
        if (len > 0) {
            byte[] buf = new byte[len];
            int read = 0;
            while (read < len) {
                int n = in.read(buf, read, len - read);
                if (n < 0) {
                    break;
                }
                read += n;
            }
            req.body = new String(buf, 0, read, StandardCharsets.UTF_8);
        }
        req.ip = socket.getInetAddress() == null ? "?" : socket.getInetAddress().getHostAddress();
        return req;
    }

    private Map<String, String> parseQuery(String raw) {
        Map<String, String> map = new LinkedHashMap<>();
        if (raw == null || raw.isEmpty()) {
            return map;
        }
        for (String pair : raw.split("&")) {
            if (pair.isEmpty()) {
                continue;
            }
            int idx = pair.indexOf('=');
            String k = idx >= 0 ? pair.substring(0, idx) : pair;
            String v = idx >= 0 ? pair.substring(idx + 1) : "";
            map.put(Util.urlDecode(k), Util.urlDecode(v));
        }
        return map;
    }

    private String readLine(InputStream in) throws IOException {
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        int c;
        while ((c = in.read()) != -1) {
            if (c == '\n') {
                break;
            }
            if (c == '\r') {
                continue;
            }
            buf.write(c);
            if (buf.size() > MAX_HEADER_LINE) {
                break;
            }
        }
        if (c == -1 && buf.size() == 0) {
            return null;
        }
        return buf.toString("UTF-8");
    }

    static class Session {
        final String token;
        final String csrf;
        long expiresAt;

        Session(String token, String csrf, long expiresAt) {
            this.token = token;
            this.csrf = csrf;
            this.expiresAt = expiresAt;
        }
    }

    static class Request {
        String method = "GET";
        String path = "/";
        Map<String, String> query = new LinkedHashMap<>();
        Map<String, String> headers = new LinkedHashMap<>();
        String body = "";
        String ip = "?";

        String header(String name) {
            return headers.get(name.toLowerCase(Locale.US));
        }

        String cookie(String name) {
            String c = header("cookie");
            if (c == null) {
                return null;
            }
            for (String part : c.split(";")) {
                String t = part.trim();
                int idx = t.indexOf('=');
                if (idx > 0 && t.substring(0, idx).equals(name)) {
                    return t.substring(idx + 1);
                }
            }
            return null;
        }
    }

    static class Response {
        int status;
        String contentType = "text/plain; charset=utf-8";
        byte[] body = new byte[0];
        boolean bodyNoBody = false;
        File file;
        long contentLength;
        Map<String, String> headers = new LinkedHashMap<>();

        Response(int status) {
            this.status = status;
            if (status == 204) {
                bodyNoBody = true;
            }
        }
    }
}
