package com.mc.chatbridge;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;

@RunWith(RobolectricTestRunner.class)
@org.robolectric.annotation.Config(sdk = 34)
public class AdminPageTest {

    @Test
    public void rendersWithoutPlaceholdersAndWithoutPassword() throws Exception {
        Context c = RuntimeEnvironment.getApplication();
        String dash = AdminPage.dashboard(Config.get(c), c, "csrf-token", "测试提示");
        assertFalse(dash.contains("{{"));
        assertFalse(dash.contains("1314520"));
        assertTrue(dash.contains("文件管理"));
        assertTrue(dash.contains("权限中心"));
        assertTrue(dash.contains("Shizuku"));
        assertTrue(dash.contains("6486") || dash.contains("18080") || dash.contains("端口"));
        Files.write(Paths.get("/tmp/mc-admin.html"), dash.getBytes(StandardCharsets.UTF_8));

        String login = AdminPage.login("密码错误");
        assertFalse(login.contains("{{"));
        assertFalse(login.contains("1314520"));
        assertTrue(login.contains("后台密码"));
        Files.write(Paths.get("/tmp/mc-login.html"), login.getBytes(StandardCharsets.UTF_8));
    }
}
