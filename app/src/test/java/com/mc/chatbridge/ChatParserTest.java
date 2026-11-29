package com.mc.chatbridge;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class ChatParserTest {

    private ChatParser.Line line(String text, int left, int top, int right, int bottom) {
        return new ChatParser.Line(text, left, top, right, bottom);
    }

    @Test
    public void doesNotMergeShortSystemLinesIntoOne() {
        List<ChatParser.Line> lines = new ArrayList<>();
        lines.add(line("你已被给予530个胡萝卜", 70, 190, 330, 214));
        lines.add(line("你已被给予27个胡萝卜", 70, 220, 320, 244));
        lines.add(line("你已被给予552个胡萝卜", 70, 250, 345, 274));
        List<ChatParser.Item> items = ChatParser.parse(lines);
        assertEquals(3, items.size());
        assertEquals("你已被给予530个胡萝卜", items.get(0).text);
        assertEquals("你已被给予27个胡萝卜", items.get(1).text);
        assertTrue(items.get(2).text.contains("552"));
    }

    @Test
    public void mergesWrappedLineOnlyWhenPreviousReachedRightEdge() {
        List<ChatParser.Line> lines = new ArrayList<>();
        lines.add(line("<玩家甲> 这是一条很长很长的消息，需要换行继续显示，", 70, 190, 1090, 214));
        lines.add(line("第二行接着上一行写完了。", 70, 218, 520, 242));
        lines.add(line("你已被给予3个胡萝卜", 70, 246, 300, 270));
        List<ChatParser.Item> items = ChatParser.parse(lines);
        assertEquals(2, items.size());
        assertEquals("玩家甲", items.get(0).sender);
        assertTrue(items.get(0).text.contains("第二行"));
        assertEquals("你已被给予3个胡萝卜", items.get(1).text);
    }

    @Test
    public void startsNewPlayerMessageEvenWhenTight() {
        List<ChatParser.Line> lines = new ArrayList<>();
        lines.add(line("<甲> 第一句话", 70, 190, 500, 214));
        lines.add(line("<乙> 第二句话", 70, 214, 500, 238));
        List<ChatParser.Item> items = ChatParser.parse(lines);
        assertEquals(2, items.size());
        assertEquals("甲", items.get(0).sender);
        assertEquals("乙", items.get(1).sender);
    }

    @Test
    public void filtersHeaderAndUidLines() {
        List<ChatParser.Line> lines = new ArrayList<>();
        lines.add(line("· UID: 0", 100, 160, 250, 184));
        lines.add(line("好友聊天", 1800, 30, 2100, 60));
        lines.add(line("<甲> 你好", 70, 200, 300, 224));
        List<ChatParser.Item> items = ChatParser.parse(lines);
        assertEquals(1, items.size());
        assertEquals("你好", items.get(0).text);
    }

    @Test
    public void selfAndKeywordFilter() {
        assertTrue(ChatFilter.isSelf("1257奥利给", "<1257奥利给> 你好", "1257奥利给"));
        assertFalse(ChatFilter.isSelf("其他人", "<其他人> 你好", "1257奥利给"));
        List<String> kw = ChatFilter.split("钻石, 交易\n管理员");
        assertEquals(3, kw.size());
        List<String> hit = ChatFilter.find("有人卖钻石吗", "<甲> 有人卖钻石吗", kw);
        assertEquals(1, hit.size());
    }
}
