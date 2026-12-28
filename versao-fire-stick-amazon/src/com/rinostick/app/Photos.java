package com.rinostick.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Fotos do protetor de tela: as de Nova York (em assets/photos, licença livre,
 * créditos em {@link #CREDITS}) ou as enviadas pelo usuário (files/photos,
 * pelo {@link PhotoServer}).
 */
final class Photos {

    private Photos() { }

    /** Arquivo em assets/photos → legenda mostrada no protetor. */
    static final String[][] NYC = {
            {"central-park.jpg", "Central Park"},
            {"brooklyn-bridge.jpg", "Ponte do Brooklyn"},
            {"lower-manhattan-sunset.jpg", "Lower Manhattan ao entardecer"},
            {"hudson-yards.jpg", "Hudson Yards"},
            {"brooklyn-bridge-night.jpg", "Ponte do Brooklyn à noite"},
            {"queensboro-bridge.jpg", "Ponte Queensboro"},
            {"empire-state.jpg", "Empire State Building"},
            {"lower-manhattan-night.jpg", "Lower Manhattan à noite"},
    };

    /**
     * Fundos da NBA (só para a tela inicial, não entram no protetor). Os "time-*"
     * têm logos registrados e artes sem licença: só para uso pessoal, com o repositório privado.
     */
    static final String[][] NBA = {
            {"msg-azul.jpg", "Madison Square Garden, azul"},
            {"msg-laranja.jpg", "Madison Square Garden, laranja"},
            {"time-knicks.jpg", "Knicks"},
            {"time-knicks-nyk.jpg", "Knicks, emblema NYK"},
            {"time-knicks-preto.jpg", "Knicks, preto e branco"},
            {"time-warriors-azul.jpg", "Warriors, azul"},
            {"time-warriors-amarelo.jpg", "Warriors, amarelo"},
            {"time-warriors-california.jpg", "Warriors, Califórnia"},
            {"time-lakers.jpg", "Lakers"},
            {"time-celtics.jpg", "Celtics"},
            {"time-bulls.jpg", "Bulls"},
            {"time-heat.jpg", "Heat"},
            {"time-nets.jpg", "Nets"},
            {"time-cavaliers.jpg", "Cavaliers"},
            {"time-pistons.jpg", "Pistons"},
            {"time-rockets.jpg", "Rockets"},
            {"time-pacers.jpg", "Pacers"},
            {"time-grizzlies.jpg", "Grizzlies"},
            {"time-thunder.jpg", "Thunder"},
            {"time-kings.jpg", "Kings"},
    };

    static final String CREDITS =
            "Fotos de Nova York (Wikimedia Commons):\n"
            + "Central Park — Superbass, CC BY-SA 4.0\n"
            + "Ponte do Brooklyn — Arild Vågen, CC BY-SA 4.0\n"
            + "Lower Manhattan, Hudson Yards, Ponte Queensboro — King of Hearts, CC BY-SA 4.0\n"
            + "Ponte do Brooklyn à noite — Martin St-Amant (S23678), CC BY 3.0\n"
            + "Empire State Building — Dllu, CC BY-SA 4.0\n"
            + "Madison Square Garden (fundos) — Tzim78, CC BY-SA 4.0\n"
            + "Recortadas e reduzidas para 1920×1080.";

    // ------------------------------------------------------------------ modo

    /** "nyc" (padrão), "mine" (minhas fotos) ou "aurora" (animação antiga). */
    static String mode(Context c) {
        return Ui.prefs(c).getString("ssPhotos", "nyc");
    }

    static void setMode(Context c, String m) {
        Ui.prefs(c).edit().putString("ssPhotos", m).apply();
    }

    static String modeLabel(Context c) {
        String m = mode(c);
        if ("aurora".equals(m)) return "Aurora (animação)";
        if ("mine".equals(m)) {
            int n = mine(c).size();
            return n == 0 ? "Minhas fotos (nenhuma; usando Nova York)" : "Minhas fotos (" + n + ")";
        }
        return "Nova York";
    }

    // ------------------------------------------------------------------ fontes

    /** Uma foto: de assets ("asset:...") ou um arquivo; legenda opcional. */
    static final class Src {
        final String path, caption;
        Src(String path, String caption) { this.path = path; this.caption = caption; }
    }

    /** As fotos do modo atual, embaralhadas. Sem fotos próprias, usa as de Nova York. */
    static List<Src> playlist(Context c) {
        List<Src> out = new ArrayList<>();
        if ("mine".equals(mode(c))) {
            for (File f : mine(c)) out.add(new Src(f.getAbsolutePath(), null));
        }
        if (out.isEmpty()) {
            for (String[] p : NYC) out.add(new Src("asset:photos/" + p[0], p[1] + "  ·  Nova York"));
        }
        Collections.shuffle(out);
        return out;
    }

    static File dir(Context c) {
        File d = new File(c.getFilesDir(), "photos");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    static List<File> mine(Context c) {
        File[] fs = dir(c).listFiles((d, n) -> n.endsWith(".jpg"));
        List<File> l = new ArrayList<>(fs != null ? Arrays.asList(fs) : Collections.<File>emptyList());
        Collections.sort(l, (a, b) -> a.getName().compareTo(b.getName()));
        return l;
    }

    static void deleteAll(Context c) {
        for (File f : mine(c)) f.delete();
    }

    // ------------------------------------------------------------------ imagens

    /** Abre a foto já reduzida para caber em w×h (cobrindo), sem estourar a memória. */
    static Bitmap load(Context c, Src s, int w, int h) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            decode(c, s.path, o);
            if (o.outWidth <= 0 || o.outHeight <= 0) return null;
            int sample = 1;
            while (o.outWidth / (sample * 2) >= w && o.outHeight / (sample * 2) >= h) sample *= 2;
            o = new BitmapFactory.Options();
            o.inSampleSize = sample;
            return decode(c, s.path, o);
        } catch (Throwable t) {
            return null; // arquivo estragado ou sem memória: pula a foto
        }
    }

    private static Bitmap decode(Context c, String path, BitmapFactory.Options o) throws Exception {
        if (path.startsWith("asset:")) {
            try (InputStream in = c.getAssets().open(path.substring(6))) {
                return BitmapFactory.decodeStream(in, null, o);
            }
        }
        return BitmapFactory.decodeFile(path, o);
    }

    /**
     * Guarda uma foto enviada (JPEG já reduzido pelo navegador). Confere se é
     * uma imagem de verdade e, se vier grande demais, reduz para até 2560 px.
     * Devolve o nome do arquivo ou null.
     */
    static String save(Context c, File tmp) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(tmp.getAbsolutePath(), o);
        if (o.outWidth <= 0 || o.outHeight <= 0) { tmp.delete(); return null; }
        String name = System.currentTimeMillis() + ".jpg";
        File dst = new File(dir(c), name);
        if (Math.max(o.outWidth, o.outHeight) <= 2560 && "image/jpeg".equals(o.outMimeType)) {
            if (!tmp.renameTo(dst)) { tmp.delete(); return null; }
            return name;
        }
        try {
            int sample = 1;
            while (Math.max(o.outWidth, o.outHeight) / (sample * 2) >= 1920) sample *= 2;
            BitmapFactory.Options o2 = new BitmapFactory.Options();
            o2.inSampleSize = sample;
            Bitmap b = BitmapFactory.decodeFile(tmp.getAbsolutePath(), o2);
            if (b == null) return null;
            try (FileOutputStream out = new FileOutputStream(dst)) {
                b.compress(Bitmap.CompressFormat.JPEG, 88, out);
            }
            b.recycle();
            return name;
        } catch (Throwable t) {
            dst.delete();
            return null;
        } finally {
            tmp.delete();
        }
    }
}
