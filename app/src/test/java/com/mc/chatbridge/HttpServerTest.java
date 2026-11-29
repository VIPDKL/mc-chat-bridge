package com.mc.chatbridge;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@RunWith(RobolectricTestRunner.class)
@org.robolectric.annotation.Config(sdk = 34)
public class HttpServerTest {

    private static final int PORT = 18080;

    private Context ctx;

    @Before
    public void setUp() {
        ctx = RuntimeEnvironment.getApplication();
        Config cfg = Config.get(ctx);
        cfg.setPort(PORT);
        cfg.setRequireKey(false);
        cfg.setAdminPassword(Config.DEFAULT_ADMIN_PASSWORD);
        ChatStore.get().clear();
        boolean started = HttpServer.get(ctx).start(PORT);
        assertTrue("server should start", started);
    }

    @Test
    public void testApiAndAdminFlow() throws Exception {
        Resp api = call("GET", "/api.php", null, null);
        assertEquals(200, api.code);
        assertTrue(api.body.contains("\"ok\":true"));

        Resp loginPage = call("GET", "/admin.php", null, null);
        assertEquals(200, loginPage.code);
        assertTrue(loginPage.body.contains("后台密码"));

        Resp badLogin = call("POST", "/admin.php", "action=login&password=wrong", null);
        assertEquals(303, badLogin.code);
        assertTrue(badLogin.location().contains("err=1"));

        Resp login = call("POST", "/admin.php", "action=login&password=" + url(Config.DEFAULT_ADMIN_PASSWORD), null);
        assertEquals(303, login.code);
        String cookie = login.cookie();
        assertNotNull(cookie);

        Resp dash = call("GET", "/admin.php", null, cookie);
        assertEquals(200, dash.code);
        assertTrue(dash.body.contains("接口与识别"));

        String csrf = match(dash.body, "name=\"csrf\" value=\"([0-9a-f]+)\"");
        assertNotNull(csrf);

        Resp save = call("POST", "/admin.php",
                "action=save&csrf=" + csrf + "&port=" + PORT + "&requireKey=1&apiKey=testkey123"
                        + "&f_text=1&f_sender=1&f_time=1&f_id=1&f_raw=0"
                        + "&maxMessages=10&regionPreset=0&interval=900&includeSystem=1&logsEnabled=1", cookie);
        assertEquals(303, save.code);
        assertTrue(Config.get(ctx).requireKey());
        assertEquals("testkey123", Config.get(ctx).apiKey());

        Resp denied = call("GET", "/api.php", null, null);
        assertEquals(401, denied.code);

        Resp allowed = call("GET", "/api.php?key=testkey123&limit=5", null, null);
        assertEquals(200, allowed.code);

        List<ChatParser.Item> items = new ArrayList<>();
        ChatParser.Item it = new ChatParser.Item();
        it.sender = "Steve";
        it.text = "自动化测试消息";
        it.raw = "<Steve> 自动化测试消息";
        it.type = "chat";
        items.add(it);
        ChatStore.get().onPanel(items, "ocr");

        Resp withMsg = call("GET", "/api.php?key=testkey123&limit=5", null, null);
        assertTrue(withMsg.body.contains("自动化测试消息"));
        assertTrue(withMsg.body.contains("\"sender\":\"Steve\""));

        Resp textFmt = call("GET", "/api.php?key=testkey123&format=text", null, null);
        assertEquals(200, textFmt.code);
        assertTrue(textFmt.body.contains("自动化测试消息"));
        assertTrue(textFmt.body.contains("<Steve>"));

        Resp since = call("GET", "/api.php?key=testkey123&since_id=999999", null, null);
        assertEquals(200, since.code);
        assertTrue(since.body.contains("\"count\":0"));

        Resp notFound = call("GET", "/nope", null, null);
        assertEquals(404, notFound.code);

        Resp noCsrf = call("POST", "/admin.php", "action=save&port=" + PORT, cookie);
        assertEquals(403, noCsrf.code);

        Resp logs = call("GET", "/admin.php?ajax=logs", null, cookie);
        assertEquals(200, logs.code);
        assertTrue(logs.body.contains("\"entries\""));

        Resp shot = call("GET", "/admin.php?action=shot", null, cookie);
        assertEquals(503, shot.code);

        Resp fieldsApi = call("GET", "/api.php?key=testkey123&fields=text", null, null);
        assertEquals(200, fieldsApi.code);
        assertTrue(fieldsApi.body.contains("\"text\":\"自动化测试消息\""));
        assertTrue(!fieldsApi.body.contains("\"sender\""));

        Resp qApi = call("GET", "/api.php?key=testkey123&q=" + url("自动化") + "&order=desc&pretty=1", null, null);
        assertEquals(200, qApi.code);
        assertTrue(qApi.body.contains("自动化测试消息"));

        Resp noMatch = call("GET", "/api.php?key=testkey123&q=nothingmatch", null, null);
        assertTrue(noMatch.body.contains("\"count\":0"));

        Resp jsonl = call("GET", "/api.php?key=testkey123&format=jsonl&fields=id,text", null, null);
        assertEquals(200, jsonl.code);
        assertTrue(jsonl.body.contains("自动化测试消息"));
        assertTrue(jsonl.body.contains("\n"));

        Resp csv = call("GET", "/api.php?key=testkey123&format=csv", null, null);
        assertEquals(200, csv.code);
        assertTrue(csv.body.startsWith("\ufeff\"id\"") || csv.body.contains("\"text\""));

        Resp options = call("OPTIONS", "/api.php", null, null);
        assertEquals(204, options.code);
        assertNotNull(options.headers.get("Access-Control-Allow-Methods"));

        java.io.File f = new java.io.File(ctx.getFilesDir(), "test-file.txt");
        java.nio.file.Files.write(f.toPath(), "hello-download".getBytes(StandardCharsets.UTF_8));

        Resp files = call("GET", "/admin.php?ajax=files&root=app_int&path=", null, cookie);
        assertEquals(200, files.code);
        assertTrue(files.body.contains("test-file.txt"));
        assertTrue(files.body.contains("\"all_files\""));

        Resp dlNoAuth = call("GET", "/download?root=app_int&path=test-file.txt", null, null);
        assertEquals(403, dlNoAuth.code);

        Resp dl = call("GET", "/download?root=app_int&path=test-file.txt", null, cookie);
        assertEquals(200, dl.code);
        assertEquals("hello-download", dl.body);

        Resp traversal = call("GET", "/download?root=app_int&path=../../../../etc/hosts", null, cookie);
        assertTrue(traversal.code == 403 || traversal.code == 404);

        Resp chats = call("GET", "/admin.php?ajax=chats&q=" + url("自动化"), null, cookie);
        assertEquals(200, chats.code);
        assertTrue(chats.body.contains("自动化测试消息"));

        Resp sys = call("GET", "/admin.php?ajax=sys", null, cookie);
        assertEquals(200, sys.code);
        assertTrue(sys.body.contains("battery"));

        Resp shz = call("GET", "/admin.php?ajax=shizuku", null, cookie);
        assertEquals(200, shz.code);
        assertTrue(shz.body.contains("installed"));
    }

    private String url(String s) {
        try {
            return java.net.URLEncoder.encode(s, "UTF-8");
        } catch (Exception e) {
            return "";
        }
    }

    private String match(String body, String regex) {
        Matcher m = Pattern.compile(regex).matcher(body);
        if (m.find()) {
            return m.group(1);
        }
        return null;
    }

    private Resp call(String method, String path, String body, String cookie) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL("http://127.0.0.1:" + PORT + path).openConnection();
        conn.setConnectTimeout(6000);
        conn.setReadTimeout(6000);
        conn.setInstanceFollowRedirects(false);
        conn.setRequestMethod(method);
        if (cookie != null) {
            conn.setRequestProperty("Cookie", cookie);
        }
        if (body != null) {
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
            OutputStream os = conn.getOutputStream();
            os.write(body.getBytes(StandardCharsets.UTF_8));
            os.close();
        }
        int code = conn.getResponseCode();
        InputStream is = code >= 400 ? conn.getErrorStream() : conn.getInputStream();
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        if (is != null) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = is.read(buf)) > 0) {
                bos.write(buf, 0, n);
            }
            is.close();
        }
        Resp r = new Resp();
        r.code = code;
        r.body = new String(bos.toByteArray(), StandardCharsets.UTF_8);
        r.headers = conn.getHeaderFields();
        conn.disconnect();
        return r;
    }

    static class Resp {
        int code;
        String body = "";
        java.util.Map<String, List<String>> headers;

        String cookie() {
            List<String> setCookies = headers.get("Set-Cookie");
            if (setCookies == null || setCookies.isEmpty()) {
                return null;
            }
            String v = setCookies.get(0);
            int semi = v.indexOf(';');
            return semi >= 0 ? v.substring(0, semi) : v;
        }

        String location() {
            List<String> loc = headers.get("Location");
            return loc == null || loc.isEmpty() ? "" : loc.get(0);
        }
    }
}
