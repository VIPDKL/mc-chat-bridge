package com.mc.chatbridge;

import android.graphics.Bitmap;
import android.graphics.Rect;
import android.media.Image;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;

public final class CropUtil {

    private CropUtil() {
    }

    public static Bitmap crop(Image image, Rect region) {
        int imgW = image.getWidth();
        int imgH = image.getHeight();
        Rect r = new Rect(region);
        if (r.left < 0) {
            r.left = 0;
        }
        if (r.top < 0) {
            r.top = 0;
        }
        if (r.right > imgW) {
            r.right = imgW;
        }
        if (r.bottom > imgH) {
            r.bottom = imgH;
        }
        if (r.right <= r.left || r.bottom <= r.top) {
            return null;
        }
        int w = r.width();
        int h = r.height();
        int[] pixels = new int[w * h];
        Image.Plane plane = image.getPlanes()[0];
        ByteBuffer buffer = plane.getBuffer();
        int rowStride = plane.getRowStride();
        int pixelStride = plane.getPixelStride();
        buffer.rewind();
        if (pixelStride == 4 && rowStride % 4 == 0) {
            IntBuffer ints = buffer.asIntBuffer();
            int rowInts = rowStride / 4;
            for (int y = 0; y < h; y++) {
                int base = (r.top + y) * rowInts + r.left;
                if (base + w > ints.capacity()) {
                    return null;
                }
                ints.position(base);
                ints.get(pixels, y * w, w);
            }
        } else {
            for (int y = 0; y < h; y++) {
                int rowBase = (r.top + y) * rowStride;
                for (int x = 0; x < w; x++) {
                    int p = rowBase + x * pixelStride;
                    if (p + 4 > buffer.limit()) {
                        return null;
                    }
                    int r0 = buffer.get(p) & 0xFF;
                    int g = buffer.get(p + 1) & 0xFF;
                    int b = buffer.get(p + 2) & 0xFF;
                    int a = buffer.get(p + 3) & 0xFF;
                    pixels[y * w + x] = (a << 24) | (r0 << 16) | (g << 8) | b;
                }
            }
        }
        return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888);
    }
}
