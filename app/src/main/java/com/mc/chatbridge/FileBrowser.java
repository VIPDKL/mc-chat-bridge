package com.mc.chatbridge;

import android.content.Context;
import android.os.Build;
import android.os.Environment;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * 文件管理：只允许在三个固定根目录内浏览/下载/新建/删除，所有路径都做规范化校验，避免 ../ 穿越。
 */
public class FileBrowser {

    public static final String ROOT_INTERNAL = "internal";
    public static final String ROOT_APP_EXT = "app_ext";
    public static final String ROOT_APP_INT = "app_int";

    private final Context app;

    public FileBrowser(Context context) {
        this.app = context.getApplicationContext();
    }

    public static String rootLabel(String key) {
        switch (key) {
            case ROOT_INTERNAL:
                return "内部存储";
            case ROOT_APP_EXT:
                return "App 外部目录";
            case ROOT_APP_INT:
                return "App 私有目录";
            default:
                return "内部存储";
        }
    }

    public File root(String key) {
        if (ROOT_APP_INT.equals(key)) {
            return app.getFilesDir();
        }
        if (ROOT_APP_EXT.equals(key)) {
            File f = app.getExternalFilesDir(null);
            return f == null ? app.getFilesDir() : f;
        }
        return new File(Environment.getExternalStorageDirectory().getAbsolutePath());
    }

    public static boolean normalizeRoot(String key) {
        return ROOT_INTERNAL.equals(key) || ROOT_APP_EXT.equals(key) || ROOT_APP_INT.equals(key);
    }

    public boolean hasAllFilesAccess() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                return Environment.isExternalStorageManager();
            }
            return app.checkSelfPermission(android.Manifest.permission.READ_EXTERNAL_STORAGE)
                    == android.content.pm.PackageManager.PERMISSION_GRANTED;
        } catch (Throwable t) {
            return false;
        }
    }

    public boolean internalUsable() {
        File r = root(ROOT_INTERNAL);
        return r != null && r.exists() && r.canRead();
    }

    public Resolved resolve(String rootKey, String rel) {
        if (!normalizeRoot(rootKey)) {
            return Resolved.err("未知根目录");
        }
        String clean = rel == null ? "" : rel.replace('\\', '/').trim();
        while (clean.startsWith("/")) {
            clean = clean.substring(1);
        }
        if (clean.contains("\u0000")) {
            return Resolved.err("非法路径");
        }
        File base;
        File target;
        try {
            base = root(rootKey).getCanonicalFile();
            target = clean.isEmpty() ? base : new File(base, clean).getCanonicalFile();
        } catch (Throwable t) {
            return Resolved.err("路径解析失败");
        }
        String bp = base.getAbsolutePath();
        String tp = target.getAbsolutePath();
        if (!tp.equals(bp) && !tp.startsWith(bp + File.separator)) {
            return Resolved.err("路径越界，已拒绝");
        }
        if (!target.exists()) {
            return new Resolved(base, target, "", false, "文件或目录不存在");
        }
        String relOut = tp.equals(bp) ? "" : tp.substring(bp.length() + 1).replace(File.separatorChar, '/');
        return new Resolved(base, target, relOut, true, "");
    }

    public List<Entry> list(String rootKey, String rel) {
        List<Entry> out = new ArrayList<>();
        Resolved r = resolve(rootKey, rel);
        if (!r.ok) {
            return out;
        }
        if (!r.target.isDirectory()) {
            return out;
        }
        File[] files = r.target.listFiles();
        if (files == null) {
            return out;
        }
        for (File f : files) {
            try {
                String name = f.getName();
                String childRel = r.rel.isEmpty() ? name : r.rel + "/" + name;
                out.add(new Entry(name, childRel, f.isDirectory(), f.length(), f.lastModified()));
            } catch (Throwable ignored) {
            }
        }
        Collections.sort(out, new Comparator<Entry>() {
            @Override
            public int compare(Entry a, Entry b) {
                if (a.dir != b.dir) {
                    return a.dir ? -1 : 1;
                }
                return a.name.compareToIgnoreCase(b.name);
            }
        });
        return out;
    }

    public String mkdir(String rootKey, String rel, String name) {
        if (name == null || name.trim().isEmpty()) {
            return "文件夹名不能为空";
        }
        String n = name.trim();
        if (n.contains("/") || n.contains("\\") || n.equals(".") || n.equals("..")) {
            return "文件夹名不能包含斜杠";
        }
        Resolved r = resolve(rootKey, rel);
        if (!r.ok) {
            return r.error;
        }
        if (!r.target.isDirectory()) {
            return "当前路径不是目录";
        }
        File f = new File(r.target, n);
        if (f.exists()) {
            return "同名文件或文件夹已存在";
        }
        return f.mkdirs() ? "" : "创建失败（可能没有存储权限）";
    }

    public String delete(String rootKey, String rel) {
        if (rel == null || rel.trim().isEmpty()) {
            return "不能删除根目录";
        }
        Resolved r = resolve(rootKey, rel);
        if (!r.ok) {
            return r.error;
        }
        if (r.rel.isEmpty()) {
            return "不能删除根目录";
        }
        return deleteRecursive(r.target) ? "" : "删除失败（可能没有存储权限）";
    }

    private boolean deleteRecursive(File f) {
        if (f == null) {
            return false;
        }
        if (f.isDirectory()) {
            File[] children = f.listFiles();
            if (children != null) {
                for (File c : children) {
                    if (!deleteRecursive(c)) {
                        return false;
                    }
                }
            }
        }
        return f.delete();
    }

    public static String humanSize(long bytes) {
        if (bytes < 1024) {
            return bytes + " B";
        }
        double kb = bytes / 1024.0;
        if (kb < 1024) {
            return String.format(Locale.US, "%.1f KB", kb);
        }
        double mb = kb / 1024.0;
        if (mb < 1024) {
            return String.format(Locale.US, "%.1f MB", mb);
        }
        return String.format(Locale.US, "%.2f GB", mb / 1024.0);
    }

    public static String fmtDate(long ms) {
        try {
            return new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA).format(new Date(ms));
        } catch (Throwable t) {
            return "";
        }
    }

    public static class Entry {
        public final String name;
        public final String rel;
        public final boolean dir;
        public final long size;
        public final long mtime;

        public Entry(String name, String rel, boolean dir, long size, long mtime) {
            this.name = name;
            this.rel = rel;
            this.dir = dir;
            this.size = size;
            this.mtime = mtime;
        }
    }

    public static class Resolved {
        public final File base;
        public final File target;
        public final String rel;
        public final boolean ok;
        public final String error;

        Resolved(File base, File target, String rel, boolean ok, String error) {
            this.base = base;
            this.target = target;
            this.rel = rel;
            this.ok = ok;
            this.error = error;
        }

        static Resolved err(String msg) {
            return new Resolved(null, null, "", false, msg);
        }
    }
}
