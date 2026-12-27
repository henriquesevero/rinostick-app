package com.rinostick.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Fundos da tela inicial (pref "bg"):
 * "apple" (padrão), "app" (cor do app em foco), "graphite", "white",
 * "nyc:<arquivo>" ou "mine:<arquivo>" (fotos do protetor, tratadas pelo {@link PhotoTone}).
 */
final class Backgrounds {

    private Backgrounds() { }

    static final String APPLE = "apple", APP = "app", GRAPHITE = "graphite", WHITE = "white";

    static final class Option {
        final String id, label;
        Option(String id, String label) { this.id = id; this.label = label; }
    }

    static List<Option> options(Context c) {
        List<Option> l = new ArrayList<>();
        l.add(new Option(APPLE, "Apple TV"));
        l.add(new Option(APP, "Cor do app"));
        l.add(new Option(GRAPHITE, "Grafite"));
        l.add(new Option(WHITE, "Branco suave"));
        for (String[] p : Photos.NYC) l.add(new Option("nyc:" + p[0], p[1]));
        int n = 1;
        for (File f : Photos.mine(c)) l.add(new Option("mine:" + f.getName(), "Minha foto " + n++));
        return l;
    }

    /** O fundo escolhido; se a foto foi apagada, volta ao padrão. */
    static String current(Context c) {
        String id = Ui.prefs(c).getString("bg", APPLE);
        if (id.startsWith("mine:") && !new File(Photos.dir(c), id.substring(5)).exists()) return APPLE;
        return id;
    }

    static void set(Context c, String id) {
        Ui.prefs(c).edit().putString("bg", id).apply();
    }

    static String label(Context c) {
        String id = current(c);
        for (Option o : options(c)) if (o.id.equals(id)) return o.label;
        return "Apple TV";
    }

    static boolean isPhoto(String id) { return id.startsWith("nyc:") || id.startsWith("mine:"); }

    static boolean isSolid(String id) { return GRAPHITE.equals(id) || WHITE.equals(id); }

    /** Fundos que só funcionam num tema: fotos e grafite são escuros, branco é claro. Null = segue a Aparência. */
    static Boolean forcedDark(Context c) {
        String id = current(c);
        if (WHITE.equals(id)) return false;
        return isPhoto(id) || GRAPHITE.equals(id) ? Boolean.TRUE : null;
    }

    /** Cor lisa com um degradê quase imperceptível (não fica "chapada" na TV). */
    static Bitmap solid(String id, int w, int h) {
        boolean g = GRAPHITE.equals(id);
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Paint p = new Paint(Paint.DITHER_FLAG);
        p.setShader(new LinearGradient(0, 0, 0, h, g ? 0xFF2B2B2E : 0xFFF1EFEB, g ? 0xFF222225 : 0xFFE6E3DD,
                Shader.TileMode.CLAMP));
        new Canvas(b).drawRect(0, 0, w, h, p);
        return b;
    }

    // ------------------------------------------------------------------ fotos

    /** Foto pronta para o fundo: a principal e a versão toda desfocada (modo "só apps"). */
    static final class Photo {
        final String id;
        final Bitmap main, soft;
        Photo(String id, Bitmap main, Bitmap soft) { this.id = id; this.main = main; this.soft = soft; }
    }

    /** A última foto tratada (~2 MB): voltar à tela inicial não trata de novo. */
    private static volatile Photo last;

    static Photo cached(String id) {
        Photo p = last;
        return p != null && p.id.equals(id) ? p : null;
    }

    /** Abre e trata a foto. Demora: chamar fora da thread da tela. Null se não abrir. */
    static synchronized Photo load(Context c, String id) {
        Photo p = cached(id);
        if (p != null) return p;
        p = treat(c, id, 960, 540);
        if (p != null) last = p;
        return p;
    }

    /** Descarta a foto guardada quando o fundo não é mais uma foto. */
    static void trim(String id) {
        if (!isPhoto(id)) last = null;
    }

    private static Photo treat(Context c, String id, int w, int h) {
        String path = id.startsWith("nyc:") ? "asset:photos/" + id.substring(4)
                : new File(Photos.dir(c), id.substring(5)).getAbsolutePath();
        Bitmap src = Photos.load(c, new Photos.Src(path, null), w, h);
        if (src == null) return null;
        try {
            Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            float k = Math.max(w / (float) src.getWidth(), h / (float) src.getHeight());
            float dw = src.getWidth() * k, dh = src.getHeight() * k;
            new Canvas(b).drawBitmap(src, null, new RectF((w - dw) / 2, (h - dh) / 2, (w + dw) / 2, (h + dh) / 2),
                    new Paint(Paint.FILTER_BITMAP_FLAG));
            src.recycle();
            int[] p = new int[w * h];
            b.getPixels(p, 0, w, 0, 0, w, h);
            int[] s = PhotoTone.apply(p, w, h);
            b.setPixels(p, 0, w, 0, 0, w, h);
            Bitmap soft = Bitmap.createBitmap(s, PhotoTone.SW, PhotoTone.SH, Bitmap.Config.ARGB_8888);
            return new Photo(id, b, soft);
        } catch (OutOfMemoryError e) {
            return null;
        }
    }

    /** Miniatura para a tela de escolha (fora da thread da tela). */
    static Bitmap thumb(Context c, String id, boolean dark) {
        if (isPhoto(id)) {
            Photo p = treat(c, id, 320, 180);
            return p != null ? p.main : null;
        }
        if (isSolid(id)) return solid(id, 320, 180);
        if (APPLE.equals(id)) return Images.wallpaper(dark);
        // Cor do app: um exemplo, em vinho.
        Bitmap b = Bitmap.createBitmap(192, 108, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b);
        cv.drawColor(Ui.base(dark));
        cv.drawBitmap(Images.backdrop(c, null, null, 0xFFB0202E, dark), null, new Rect(0, 0, 192, 84),
                new Paint(Paint.FILTER_BITMAP_FLAG));
        return b;
    }
}
