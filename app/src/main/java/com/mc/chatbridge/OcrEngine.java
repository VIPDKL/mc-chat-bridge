package com.mc.chatbridge;

import android.graphics.Bitmap;
import android.graphics.Rect;

import com.google.android.gms.tasks.Task;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

public class OcrEngine {

    private final TextRecognizer recognizer;

    public OcrEngine() {
        recognizer = TextRecognition.getClient(new ChineseTextRecognizerOptions.Builder().build());
    }

    public Task<Text> process(Bitmap bitmap) {
        InputImage image = InputImage.fromBitmap(bitmap, 0);
        return recognizer.process(image);
    }

    /**
     * 我的世界聊天字体小而紧、带阴影，还有大量彩色字。先放大再按“最大颜色通道”做灰度对比增强：
     * 白色/红色/蓝色/绿色字都会被抬亮，半透明黑色聊天底板被压暗，ML Kit 更容易切出单行。
     */
    public static Bitmap enhance(Bitmap src) {
        if (src == null || src.isRecycled()) {
            return src;
        }
        int sw = src.getWidth();
        int sh = src.getHeight();
        float scale = Math.min(2.0f, Math.min(2400f / Math.max(1, sw), 2200f / Math.max(1, sh)));
        if (scale < 1.05f) {
            scale = 1.05f;
        }
        int w = Math.max(1, Math.round(sw * scale));
        int h = Math.max(1, Math.round(sh * scale));
        Bitmap scaled = Bitmap.createScaledBitmap(src, w, h, true);
        int[] pixels = new int[w * h];
        scaled.getPixels(pixels, 0, w, 0, 0, w, h);
        for (int i = 0; i < pixels.length; i++) {
            int p = pixels[i];
            int r = (p >>> 16) & 0xFF;
            int g = (p >>> 8) & 0xFF;
            int b = p & 0xFF;
            int v = Math.max(r, Math.max(g, b));
            v = (v - 42) * 2;
            if (v < 0) {
                v = 0;
            } else if (v > 255) {
                v = 255;
            }
            pixels[i] = 0xFF000000 | (v << 16) | (v << 8) | v;
        }
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        out.setPixels(pixels, 0, w, 0, 0, w, h);
        if (scaled != src) {
            scaled.recycle();
        }
        return out;
    }

    public static List<ChatParser.Line> extract(Text text) {
        return extract(text, null);
    }

    /**
     * 不只用 Text.Line：ML Kit 经常把上下两行合成一个 Line（尤其是行距很紧的聊天框）。
     * Element 仍保留每个词/字的独立坐标，这里按纵向中心聚类，重新还原视觉行。
     */
    public static List<ChatParser.Line> extract(Text text, Bitmap unused) {
        List<ChatParser.Line> out = new ArrayList<>();
        if (text == null) {
            return out;
        }
        try {
            for (Text.TextBlock block : text.getTextBlocks()) {
                for (Text.Line line : block.getLines()) {
                    String lineText = line.getText();
                    Rect lb = line.getBoundingBox();
                    if (lb == null || lineText == null || lineText.trim().isEmpty()) {
                        continue;
                    }
                    List<Text.Element> elements = line.getElements();
                    if (elements != null && elements.size() > 1) {
                        List<ElementRow> rows = clusterElements(elements, lb.height());
                        if (rows.size() > 1) {
                            for (ElementRow row : rows) {
                                if (!row.text.trim().isEmpty()) {
                                    out.add(new ChatParser.Line(row.text, row.box.left, row.box.top,
                                            row.box.right, row.box.bottom));
                                }
                            }
                            continue;
                        }
                    }
                    out.add(new ChatParser.Line(lineText, lb.left, lb.top, lb.right, lb.bottom));
                }
            }
        } catch (Throwable ignored) {
        }
        if (out.isEmpty()) {
            String all = text.getText();
            if (all != null) {
                String[] parts = all.split("\n");
                int y = 0;
                for (String p : parts) {
                    if (p != null && !p.trim().isEmpty()) {
                        out.add(new ChatParser.Line(p, 0, y, 400, y + 20));
                        y += 24;
                    }
                }
            }
        }
        return out;
    }

    private static List<ElementRow> clusterElements(List<Text.Element> elements, int lineHeight) {
        List<Text.Element> sorted = new ArrayList<>();
        for (Text.Element e : elements) {
            if (e != null && e.getBoundingBox() != null && e.getText() != null
                    && !e.getText().trim().isEmpty()) {
                sorted.add(e);
            }
        }
        Collections.sort(sorted, Comparator.comparingInt(e -> e.getBoundingBox().centerY()));
        int tol = Math.max(4, Math.min(12, Math.round(lineHeight * 0.28f)));
        List<ElementRow> rows = new ArrayList<>();
        for (Text.Element e : sorted) {
            Rect b = e.getBoundingBox();
            ElementRow target = null;
            for (ElementRow row : rows) {
                if (Math.abs(row.centerY - b.centerY()) <= tol) {
                    target = row;
                    break;
                }
            }
            if (target == null) {
                target = new ElementRow();
                rows.add(target);
            }
            target.add(e);
        }
        Collections.sort(rows, Comparator.comparingInt(r -> r.box.top));
        return rows;
    }

    private static final class ElementRow {
        int centerY;
        Rect box;
        String text = "";
        int count;
        int lastRight = Integer.MIN_VALUE;

        void add(Text.Element e) {
            Rect b = e.getBoundingBox();
            centerY = count == 0 ? b.centerY() : (centerY * count + b.centerY()) / (count + 1);
            box = box == null ? new Rect(b) : union(box, b);
            String t = e.getText();
            if (text.isEmpty()) {
                text = t;
            } else if (needsSpace(text, t, b, lastRight)) {
                text = text + " " + t;
            } else {
                text = text + t;
            }
            lastRight = b.right;
            count++;
        }
    }

    private static boolean needsSpace(String prev, String next, Rect nextBox, int lastRight) {
        if (prev.isEmpty() || next.isEmpty() || lastRight == Integer.MIN_VALUE) {
            return false;
        }
        char a = prev.charAt(prev.length() - 1);
        char b = next.charAt(0);
        if (isCjk(a) || isCjk(b)) {
            return false;
        }
        if (!Character.isLetterOrDigit(a) || !Character.isLetterOrDigit(b)) {
            return false;
        }
        return nextBox.left - lastRight > Math.max(2, nextBox.height() / 5);
    }

    private static boolean isCjk(char c) {
        return (c >= 0x4E00 && c <= 0x9FFF) || (c >= 0x3400 && c <= 0x4DBF)
                || (c >= 0x3000 && c <= 0x303F) || (c >= 0xFF00 && c <= 0xFFEF);
    }

    private static Rect union(Rect a, Rect b) {
        return new Rect(Math.min(a.left, b.left), Math.min(a.top, b.top),
                Math.max(a.right, b.right), Math.max(a.bottom, b.bottom));
    }

    public void close() {
        try {
            recognizer.close();
        } catch (Throwable ignored) {
        }
    }
}
