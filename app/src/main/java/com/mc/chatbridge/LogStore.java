package com.mc.chatbridge;

import android.content.Context;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileWriter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

public class LogStore {

    public static class Entry {
        public final long time;
        public final String ip;
        public final String method;
        public final String path;
        public final int status;
        public final String note;

        Entry(long time, String ip, String method, String path, int status, String note) {
            this.time = time;
            this.ip = ip;
            this.method = method;
            this.path = path;
            this.status = status;
            this.note = note;
        }
    }

    private static final int MAX_ENTRIES = 500;
    private static LogStore instance;

    private final ArrayDeque<Entry> entries = new ArrayDeque<>();
    private final File logFile;

    public static synchronized LogStore get(Context context) {
        if (instance == null) {
            instance = new LogStore(context.getApplicationContext());
        }
        return instance;
    }

    private LogStore(Context context) {
        File dir = new File(context.getFilesDir(), "logs");
        if (!dir.exists()) {
            dir.mkdirs();
        }
        logFile = new File(dir, "access.log");
    }

    public synchronized void add(String ip, String method, String path, int status, String note) {
        Entry e = new Entry(System.currentTimeMillis(), ip, method, path, status, note);
        entries.addLast(e);
        while (entries.size() > MAX_ENTRIES) {
            entries.removeFirst();
        }
        appendToFile(e);
    }

    private void appendToFile(Entry e) {
        try {
            if (logFile.length() > 1024 * 1024) {
                File old = new File(logFile.getParentFile(), "access.1.log");
                if (old.exists()) {
                    old.delete();
                }
                logFile.renameTo(old);
            }
            BufferedWriter w = new BufferedWriter(new FileWriter(logFile, true));
            try {
                w.write(Util.fmtDateTime(e.time));
                w.write(" | ");
                w.write(e.ip == null ? "-" : e.ip);
                w.write(" | ");
                w.write(e.method == null ? "-" : e.method);
                w.write(" ");
                w.write(e.path == null ? "-" : e.path);
                w.write(" | ");
                w.write(String.valueOf(e.status));
                if (e.note != null && !e.note.isEmpty()) {
                    w.write(" | ");
                    w.write(e.note);
                }
                w.newLine();
            } finally {
                w.close();
            }
        } catch (Throwable ignored) {
        }
    }

    public synchronized List<Entry> recent(int limit) {
        List<Entry> all = new ArrayList<>(entries);
        if (limit <= 0 || limit >= all.size()) {
            return all;
        }
        return new ArrayList<>(all.subList(all.size() - limit, all.size()));
    }

    public synchronized void clear() {
        entries.clear();
        try {
            if (logFile.exists()) {
                logFile.delete();
            }
        } catch (Throwable ignored) {
        }
    }
}
