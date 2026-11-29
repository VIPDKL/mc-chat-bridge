package com.mc.chatbridge;

import android.accessibilityservice.AccessibilityService;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.ArrayList;
import java.util.List;

/**
 * 无障碍辅助：仅监听《我的世界》的窗口。
 * 部分设备/版本会把聊天内容暴露成可读节点，此时可以拿到文字；
 * 但基岩版多数情况下聊天是渲染在画布上的，所以主方案仍是截屏识别。
 */
public class ChatAccessibilityService extends AccessibilityService {

    private long lastEventAt = 0;

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null) {
            return;
        }
        int type = event.getEventType();
        if (type != AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
                && type != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            return;
        }
        long now = SystemClock.elapsedRealtime();
        if (now - lastEventAt < 400) {
            return;
        }
        lastEventAt = now;
        try {
            AccessibilityNodeInfo root = getRootInActiveWindow();
            if (root == null) {
                return;
            }
            List<String> texts = new ArrayList<>();
            collect(root, texts, 0);
            if (texts.isEmpty()) {
                return;
            }
            List<ChatParser.Line> lines = new ArrayList<>();
            int y = 0;
            for (String t : texts) {
                for (String part : t.split("\n")) {
                    String s = ChatParser.normalize(part);
                    if (s.length() < 3) {
                        continue;
                    }
                    lines.add(new ChatParser.Line(s, 0, y, 600, y + 24));
                    // 无障碍节点天然是一条完整消息，拉大纵向间距防止被当成同一消息的换行。
                    y += 60;
                }
            }
            List<ChatParser.Item> items = ChatParser.parse(lines);
            ChatStore.get().onPanel(items, "accessibility");
        } catch (Throwable ignored) {
        }
    }

    private void collect(AccessibilityNodeInfo node, List<String> out, int depth) {
        if (node == null || depth > 25) {
            return;
        }
        CharSequence text = node.getText();
        if (text != null && text.length() > 0) {
            out.add(text.toString());
        }
        CharSequence desc = node.getContentDescription();
        if (desc != null && desc.length() > 0) {
            out.add(desc.toString());
        }
        int count = node.getChildCount();
        for (int i = 0; i < count; i++) {
            try {
                AccessibilityNodeInfo child = node.getChild(i);
                if (child != null) {
                    collect(child, out, depth + 1);
                }
            } catch (Throwable ignored) {
            }
        }
    }

    @Override
    public void onInterrupt() {
    }
}
