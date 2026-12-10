package com.rinostick.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/** Cor dominante e fundo desfocado ("prateleira") a partir do ícone/banner. */
final class Images {

    private Images() { }

    static Drawable copy(Context c, Drawable d) {
        Drawable.ConstantState cs = d.getConstantState();
        return cs != null ? cs.newDrawable(c.getResources()).mutate() : d;
    }

    static int dominant(Context ctx, Drawable d) {
        if (d == null) return 0xFF2A2A2E;
        int n = 24;
        Bitmap b = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888);
        Drawable dd = copy(ctx, d);
        dd.setBounds(0, 0, n, n);
        dd.draw(new Canvas(b));
        int[] p = new int[n * n];
        b.getPixels(p, 0, n, 0, 0, n, n);
        b.recycle();
        long r = 0, g = 0, bl = 0, cnt = 0, rs = 0, gs = 0, bs = 0, cs = 0;
        float[] hsv = new float[3];
        for (int c : p) {
            if (Color.alpha(c) < 160) continue;
            r += Color.red(c); g += Color.green(c); bl += Color.blue(c); cnt++;
            Color.colorToHSV(c, hsv);
            if (hsv[1] > 0.25f && hsv[2] > 0.2f) {
                rs += Color.red(c); gs += Color.green(c); bs += Color.blue(c); cs++;
            }
        }
        int avg;
        if (cs > 20) avg = Color.rgb((int) (rs / cs), (int) (gs / cs), (int) (bs / cs));
        else if (cnt > 0) avg = Color.rgb((int) (r / cnt), (int) (g / cnt), (int) (bl / cnt));
        else return 0xFF2A2A2E;
        Color.colorToHSV(avg, hsv);
        hsv[2] = Math.min(hsv[2], 0.45f);
        hsv[1] = Math.min(hsv[1], 0.85f);
        return Color.HSVToColor(hsv);
    }

    static int darker(int c, float f) {
        return Color.rgb((int) (Color.red(c) * f), (int) (Color.green(c) * f), (int) (Color.blue(c) * f));
    }

    /** Bitmap pequeno, desfocado e com bordas esmaecidas (ampliado pela ShelfView). */
    static Bitmap backdrop(Context ctx, Drawable banner, Drawable icon, int color, boolean dark) {
        int w = 64, h = 36;
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        c.drawColor(color);
        if (banner != null) {
            Drawable d = copy(ctx, banner);
            d.setBounds(0, 0, w, h);
            d.draw(c);
        } else if (icon != null) {
            Drawable d = copy(ctx, icon);
            int sz = 22;
            d.setBounds((w - sz) / 2, (h - sz) / 2, (w + sz) / 2, (h + sz) / 2);
            d.draw(c);
        }
        int[] p = new int[w * h];
        b.getPixels(p, 0, w, 0, 0, w, h);
        for (int i = 0; i < 3; i++) boxBlur(p, w, h, 3);
        // No escuro, limita o brilho (banners brancos viravam um topo cinza-claro)
        // e realça a cor; no claro, limita o escuro.
        float[] hsv = new float[3];
        for (int y = 0; y < h; y++) {
            float fy = y / (float) (h - 1);
            float ay = fy < 0.45f ? 1f : Math.max(0f, 1f - (fy - 0.45f) / 0.55f);
            for (int x = 0; x < w; x++) {
                Color.colorToHSV(p[y * w + x], hsv);
                if (dark) {
                    hsv[2] = Math.min(hsv[2] * 0.85f, 0.42f);
                    hsv[1] = Math.min(1f, hsv[1] * 1.15f);
                } else {
                    hsv[2] = Math.max(hsv[2], 0.70f);
                    hsv[1] = hsv[1] * 0.85f;
                }
                p[y * w + x] = Color.HSVToColor((int) (255 * ay), hsv);
            }
        }
        b.setPixels(p, 0, w, 0, 0, w, h);
        return b;
    }

    /**
     * Papel de parede no estilo Apple TV: manchas grandes de cor bem desfocadas
     * (azul, vermelho, laranja, verde-água). Gerado uma vez, em baixa resolução.
     */
    static Bitmap wallpaper(boolean dark) {
        int w = 96, h = 54;
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        c.drawColor(0xFF5C7A96);
        // x, y (0..1), raio (fração da largura), cor
        float[][] blobs = {
                {0.10f, 0.12f, 0.42f}, {0.48f, 0.08f, 0.34f}, {0.92f, 0.22f, 0.36f},
                {0.06f, 0.48f, 0.26f}, {0.40f, 0.52f, 0.34f}, {0.70f, 0.42f, 0.30f},
                {0.14f, 0.82f, 0.38f}, {0.55f, 0.96f, 0.30f}, {0.90f, 0.82f, 0.40f},
        };
        int[] colors = {
                0xFF2F6FD6, 0xFF6C8FB8, 0xFF2FBF7A,
                0xFF3FA6F0, 0xFFE8362C, 0xFFB8CCD8,
                0xFF14B0A0, 0xFFF0552A, 0xFFFF9526,
        };
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        for (int i = 0; i < blobs.length; i++) {
            float x = blobs[i][0] * w, y = blobs[i][1] * h, r = blobs[i][2] * w;
            int col = colors[i];
            p.setShader(new RadialGradient(x, y, r, new int[]{col, col & 0xB0FFFFFF, col & 0x00FFFFFF},
                    new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP));
            c.drawCircle(x, y, r, p);
        }
        int[] px = new int[w * h];
        b.getPixels(px, 0, w, 0, 0, w, h);
        for (int i = 0; i < 3; i++) boxBlur(px, w, h, 3);
        float[] hsv = new float[3];
        for (int i = 0; i < px.length; i++) {
            int col = px[i];
            if (dark) {
                Color.colorToHSV(col, hsv);
                hsv[2] = Math.min(hsv[2] * 0.82f, 0.80f);
                hsv[1] = Math.min(1f, hsv[1] * 1.25f);
                px[i] = Color.HSVToColor(hsv);
            } else {
                // Claro: mais suave, puxado para o branco (texto escuro continua legível).
                float k = 0.12f;
                px[i] = Color.rgb(
                        Math.round(Color.red(col) + (255 - Color.red(col)) * k),
                        Math.round(Color.green(col) + (255 - Color.green(col)) * k),
                        Math.round(Color.blue(col) + (255 - Color.blue(col)) * k));
            }
        }
        b.setPixels(px, 0, w, 0, 0, w, h);
        return b;
    }

    static void boxBlur(int[] p, int w, int h, int r) {
        int[] t = new int[p.length];
        blurPass(p, t, w, h, r, true);
        blurPass(t, p, w, h, r, false);
    }

    static void blurPass(int[] src, int[] dst, int w, int h, int r, boolean horiz) {
        int n = horiz ? w : h, lines = horiz ? h : w;
        for (int l = 0; l < lines; l++) {
            for (int i = 0; i < n; i++) {
                int sr = 0, sg = 0, sb = 0, cnt = 0;
                for (int k = -r; k <= r; k++) {
                    int j = Math.min(n - 1, Math.max(0, i + k));
                    int c = src[horiz ? l * w + j : j * w + l];
                    sr += (c >> 16) & 255;
                    sg += (c >> 8) & 255;
                    sb += c & 255;
                    cnt++;
                }
                dst[horiz ? l * w + i : i * w + l] =
                        0xFF000000 | ((sr / cnt) << 16) | ((sg / cnt) << 8) | (sb / cnt);
            }
        }
    }
}
