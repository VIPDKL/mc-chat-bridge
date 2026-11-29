package com.mc.chatbridge;

import org.junit.Test;
import org.robolectric.RuntimeEnvironment;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class ChatStoreTest {

    @Test
    public void backupAndImportRoundTrip() throws Exception {
        ChatStore store = ChatStore.get();
        store.init(RuntimeEnvironment.getApplication());
        store.clear();
        String json = "{\"version\":1,\"messages\":["
                + "{\"id\":10,\"time\":1000,\"sender\":\"甲\",\"text\":\"你好\",\"raw\":\"<甲> 你好\",\"type\":\"chat\",\"source\":\"ocr\",\"self\":false,\"keywords\":[\"你好\"],\"blocked\":false},"
                + "{\"id\":11,\"time\":2000,\"sender\":\"1257奥利给\",\"text\":\"测试\",\"raw\":\"<1257奥利给> 测试\",\"type\":\"chat\",\"source\":\"ocr\",\"self\":true,\"keywords\":[],\"blocked\":true}"
                + "]}";
        int n = store.importJson(json);
        assertEquals(2, n);
        List<ChatMessage> list = store.snapshot(0);
        assertEquals(2, list.size());
        assertTrue(list.get(1).self);
        assertTrue(list.get(1).blocked);
        String backup = store.backupJson();
        assertTrue(backup.contains("\"messages\""));
        assertTrue(backup.contains("1257奥利给"));
    }
}
