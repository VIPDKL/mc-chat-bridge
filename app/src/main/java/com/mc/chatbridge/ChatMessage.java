package com.mc.chatbridge;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class ChatMessage {

    public final long id;
    public final long time;
    public final String sender;
    public final String text;
    public final String raw;
    public final String type;
    public final String source;
    public final boolean self;
    public final List<String> keywords;
    public final boolean blocked;

    public ChatMessage(long id, long time, String sender, String text, String raw, String type, String source) {
        this(id, time, sender, text, raw, type, source, false, Collections.<String>emptyList(), false);
    }

    public ChatMessage(long id, long time, String sender, String text, String raw, String type, String source,
                       boolean self, List<String> keywords, boolean blocked) {
        this.id = id;
        this.time = time;
        this.sender = sender == null ? "" : sender;
        this.text = text == null ? "" : text;
        this.raw = raw == null ? "" : raw;
        this.type = type == null ? "chat" : type;
        this.source = source == null ? "ocr" : source;
        this.self = self;
        this.keywords = keywords == null ? Collections.<String>emptyList()
                : Collections.unmodifiableList(new ArrayList<>(keywords));
        this.blocked = blocked;
    }
}
