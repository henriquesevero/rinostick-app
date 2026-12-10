package com.rinostick.app;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ObjectAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.view.View;
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Protetor de tela com fotos (estilo Apple TV): troca a cada 20 s com
 * cross-fade e um zoom/deslize bem lento (Ken Burns). Relógio grande no canto
 * inferior esquerdo e a legenda da foto à direita.
 *
 * Desempenho: as fotos são abertas numa thread, já reduzidas ao tamanho da
 * tela; o movimento é só escala/translação da ImageView numa camada de
 * hardware (a GPU faz tudo, sem redesenhar a foto).
 */
class PhotoShowView extends FrameLayout {

    static final long SHOW_MS = 20000, FADE_MS = 2000;

    final FrameLayout stage;
    final ImageView[] views = new ImageView[2];
    final Bitmap[] bitmaps = new Bitmap[2];
    final TextView clock, date, caption;
    final Handler main = new Handler(Looper.getMainLooper());
    final ExecutorService loader = Executors.newSingleThreadExecutor();
    final Random rnd = new Random();
    final List<Photos.Src> list;
    int next, front = -1;
    boolean running;

    final Runnable advance = this::showNext;
    final Runnable tick = new Runnable() {
        @Override public void run() {
            updateClock();
            main.postDelayed(this, 15000);
        }
    };

    PhotoShowView(Context c) {
        super(c);
        Ui.init(c);
        setBackgroundColor(0xFF000000);
        list = Photos.playlist(c);

        // As duas fotos ficam num "palco" próprio, sempre abaixo do relógio e da legenda.
        stage = new FrameLayout(c);
        addView(stage, new LayoutParams(Ui.MATCH, Ui.MATCH));
        for (int i = 0; i < 2; i++) {
            ImageView v = new ImageView(c);
            v.setScaleType(ImageView.ScaleType.CENTER_CROP);
            v.setAlpha(0f);
            v.setLayerType(LAYER_TYPE_HARDWARE, null); // escala/alpha só na GPU
            views[i] = v;
            stage.addView(v, new LayoutParams(Ui.MATCH, Ui.MATCH));
        }

        // Sombra só embaixo, para o relógio e a legenda ficarem legíveis em qualquer foto.
        View shade = new View(c);
        shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x00000000, 0x33000000, 0x99000000}));
        addView(shade, new LayoutParams(Ui.MATCH, (int) Ui.px(420), Gravity.BOTTOM));

        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        clock = Ui.text(c, Ui.px(150), Ui.light, 0xFFFFFFFF);
        clock.setIncludeFontPadding(false);
        clock.setShadowLayer(Ui.px(30), 0, Ui.px(3), 0x66000000);
        box.addView(clock);
        date = Ui.text(c, Ui.px(34), Ui.medium, 0xD9FFFFFF);
        date.setShadowLayer(Ui.px(16), 0, Ui.px(2), 0x66000000);
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(Ui.WRAP, Ui.WRAP);
        dl.topMargin = (int) Ui.px(10);
        dl.leftMargin = (int) Ui.px(6);
        box.addView(date, dl);
        LayoutParams bl = new LayoutParams(Ui.WRAP, Ui.WRAP, Gravity.BOTTOM | Gravity.START);
        bl.leftMargin = (int) Ui.px(96);
        bl.bottomMargin = (int) Ui.px(80);
        addView(box, bl);

        caption = Ui.text(c, Ui.px(26), Ui.medium, 0xB3FFFFFF);
        caption.setShadowLayer(Ui.px(12), 0, Ui.px(2), 0x66000000);
        LayoutParams cl = new LayoutParams(Ui.WRAP, Ui.WRAP, Gravity.BOTTOM | Gravity.END);
        cl.rightMargin = (int) Ui.px(96);
        cl.bottomMargin = (int) Ui.px(92);
        addView(caption, cl);
    }

    void start() {
        if (running) return;
        running = true;
        main.post(tick);
        showNext();
    }

    void stop() {
        running = false;
        main.removeCallbacks(advance);
        main.removeCallbacks(tick);
        for (ImageView v : views) v.animate().cancel();
    }

    /** Libera as fotos e a thread (chamar ao fechar de vez). */
    void release() {
        stop();
        loader.shutdownNow();
        for (int i = 0; i < 2; i++) {
            views[i].setImageDrawable(null);
            if (bitmaps[i] != null) { bitmaps[i].recycle(); bitmaps[i] = null; }
        }
    }

    void updateClock() {
        String fmt = DateFormat.is24HourFormat(getContext()) ? "HH:mm" : "h:mm";
        clock.setText(DateFormat.format(fmt, System.currentTimeMillis()));
        String ds = new SimpleDateFormat("EEEE, d 'de' MMMM", new Locale("pt", "BR")).format(new Date());
        date.setText(ds.substring(0, 1).toUpperCase() + ds.substring(1));
    }

    void showNext() {
        if (!running || list.isEmpty()) return;
        final int tries = list.size();
        final int w = Math.max(1, Ui.W), h = Math.max(1, Ui.H);
        loader.execute(() -> {
            Bitmap b = null;
            Photos.Src s = null;
            for (int i = 0; i < tries && b == null; i++) {
                s = list.get(next);
                next = (next + 1) % list.size();
                b = Photos.load(getContext(), s, w, h);
            }
            final Bitmap bm = b;
            final Photos.Src src = s;
            main.post(() -> {
                if (!running || bm == null) { if (bm != null) bm.recycle(); return; }
                present(bm, src);
            });
        });
    }

    void present(Bitmap bm, Photos.Src src) {
        final int in = front < 0 ? 0 : 1 - front;
        final int out = front;
        final ImageView v = views[in];
        v.animate().cancel();
        if (bitmaps[in] != null && bitmaps[in] != bm) bitmaps[in].recycle();
        bitmaps[in] = bm;
        v.setImageBitmap(bm);
        v.bringToFront(); // dentro do palco: a nova foto por cima da anterior

        // Ken Burns: zoom lento (entrando ou saindo) e um deslize suave para um lado.
        float shift = Ui.px(50) * (rnd.nextBoolean() ? 1f : -1f);
        boolean zoomIn = rnd.nextBoolean();
        float s0 = zoomIn ? 1.04f : 1.14f, s1 = zoomIn ? 1.14f : 1.04f;
        v.setScaleX(s0);
        v.setScaleY(s0);
        v.setTranslationX(-shift);
        v.animate().scaleX(s1).scaleY(s1).translationX(shift)
                .setDuration(SHOW_MS + FADE_MS * 2).setInterpolator(new LinearInterpolator()).start();

        // Cross-fade: só a nova aparece por cima; a de baixo some depois, sem piscar.
        ObjectAnimator fade = ObjectAnimator.ofFloat(v, View.ALPHA, 0f, 1f);
        fade.setDuration(FADE_MS);
        if (out >= 0) {
            final ImageView ov = views[out];
            fade.addListener(new AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(Animator a) {
                    ov.animate().cancel();
                    ov.setAlpha(0f);
                }
            });
        }
        fade.start();
        front = in;

        caption.animate().cancel();
        caption.animate().alpha(0f).setDuration(400).withEndAction(() -> {
            caption.setText(src != null && src.caption != null ? src.caption : "");
            caption.animate().alpha(1f).setDuration(800).start();
        }).start();
        main.removeCallbacks(advance);
        main.postDelayed(advance, SHOW_MS);
    }
}
