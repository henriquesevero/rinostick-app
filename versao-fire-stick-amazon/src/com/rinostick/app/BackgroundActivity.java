package com.rinostick.app;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Outline;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Escolha do fundo da tela inicial: miniaturas numa grade de 4, por seções. OK aplica na
 * hora (o fundo desta própria tela muda junto); Voltar sai.
 */
public class BackgroundActivity extends Activity {

    static final int COLS = 4;

    final Map<String, Bitmap> thumbs = new HashMap<>();
    final Map<String, ImageView> images = new HashMap<>();
    boolean dark, quiet;
    volatile boolean gone;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.init(this);
        Ui.initSounds(this);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        build(Backgrounds.current(this));
        loadThumbs();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        gone = true;
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        if (e.getKeyCode() == KeyEvent.KEYCODE_BACK || e.getKeyCode() == KeyEvent.KEYCODE_MENU) {
            if (e.getAction() == KeyEvent.ACTION_UP) {
                Ui.back(this);
                finish();
                overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
            }
            return true;
        }
        return super.dispatchKeyEvent(e);
    }

    void build(String focusId) {
        dark = Ui.isDark(this);
        quiet = true;
        images.clear();
        String current = Backgrounds.current(this);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Ui.base(dark));
        root.addView(new ShelfView(this, dark, current), new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));
        // Véu: a escolha aparece ao fundo sem competir com as miniaturas.
        View veil = new View(this);
        veil.setBackgroundColor(dark ? 0x73101012 : 0x59F1EFEB);
        root.addView(veil, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));

        int w = (int) Ui.px(368), h = w * 9 / 16, gap = (int) Ui.px(36);
        int side = (Ui.W - COLS * w - (COLS - 1) * gap) / 2;

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setClipChildren(false);
        page.setPadding(side, (int) Ui.px(64), side, (int) Ui.px(56));

        TextView title = Ui.text(this, Ui.px(48), Ui.semibold, Ui.text(dark));
        title.setText("Fundo");
        page.addView(title);

        List<Backgrounds.Option> opts = Backgrounds.options(this);
        LinearLayout row = null;
        View focus = null;
        String section = null;
        int inRow = 0;
        for (int i = 0; i < opts.size(); i++) {
            boolean first = !opts.get(i).section.equals(section);
            if (first) {
                section = opts.get(i).section;
                inRow = 0;
                TextView st = Ui.text(this, Ui.px(28), Ui.semibold, Ui.text(dark));
                st.setText(section);
                LinearLayout.LayoutParams stl = new LinearLayout.LayoutParams(Ui.WRAP, Ui.WRAP);
                stl.topMargin = (int) Ui.px(i == 0 ? 32 : 52);
                page.addView(st, stl);
            }
            if (inRow % COLS == 0) {
                row = new LinearLayout(this);
                row.setClipChildren(false);
                LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP);
                rl.topMargin = (int) Ui.px(first ? 20 : 30);
                page.addView(row, rl);
            }
            Backgrounds.Option o = opts.get(i);
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(w, Ui.WRAP);
            if (inRow++ % COLS != COLS - 1) cl.rightMargin = gap;
            View tile = tile(o, o.id.equals(current), w, h);
            row.addView(tile, cl);
            if (o.id.equals(focusId) || focus == null) focus = tile.findViewWithTag(o.id);
        }

        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        sv.addView(page);
        root.addView(sv, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));
        setContentView(root);
        final View f = focus;
        root.post(() -> {
            if (f != null) f.requestFocus();
            quiet = false;
        });
    }

    View tile(final Backgrounds.Option o, boolean selected, int w, int h) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setClipChildren(false);

        final float radius = Ui.px(18);
        FrameLayout card = new FrameLayout(this);
        card.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View v, Outline out) {
                out.setRoundRect(0, 0, v.getWidth(), v.getHeight(), radius);
            }
        });
        card.setClipToOutline(true);
        card.setBackgroundColor(Ui.module(dark));
        card.setTag(o.id);
        card.setFocusable(true);
        card.setClickable(true);

        ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.FIT_XY);
        iv.setImageBitmap(thumbs.get(o.id));
        images.put(o.id, iv);
        card.addView(iv, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));

        // Contorno: fino em todas (o branco não some no branco), forte na que está em foco.
        final GradientDrawable ring = Ui.round(0x00000000, radius);
        final int thin = Math.max(1, (int) Ui.px(1.5f)), thick = (int) Ui.px(5);
        final int idle = dark ? 0x33FFFFFF : 0x26000000;
        ring.setStroke(thin, idle);
        View rv = new View(this);
        rv.setBackground(ring);
        card.addView(rv, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));

        if (selected) {
            TextView ok = Ui.text(this, Ui.px(24), Ui.bold, 0xFF1C1C1E);
            ok.setText("✓");
            ok.setGravity(Gravity.CENTER);
            ok.setBackground(Ui.round(0xFFF3F2EF, Ui.px(22)));
            int s = (int) Ui.px(44);
            FrameLayout.LayoutParams kl = new FrameLayout.LayoutParams(s, s, Gravity.BOTTOM | Gravity.END);
            kl.rightMargin = kl.bottomMargin = (int) Ui.px(14);
            card.addView(ok, kl);
        }
        col.addView(card, new LinearLayout.LayoutParams(w, h));

        final int soft = dark ? 0xCCF3F2EF : 0xB31C1C1E;
        final TextView l = Ui.text(this, Ui.px(24), Ui.medium, soft);
        l.setText(o.label);
        l.setSingleLine(true);
        l.setEllipsize(TextUtils.TruncateAt.END);
        l.setPadding((int) Ui.px(4), (int) Ui.px(16), 0, 0);
        col.addView(l);

        card.setOnFocusChangeListener((v, has) -> {
            ring.setStroke(has ? thick : thin, has ? (dark ? 0xFFF3F2EF : 0xFF1C1C1E) : idle);
            l.setTextColor(has ? Ui.text(dark) : soft);
            v.animate().scaleX(has ? 1.04f : 1f).scaleY(has ? 1.04f : 1f)
                    .translationZ(has ? Ui.px(14) : 0).setDuration(180).start();
            if (!has) return;
            // Rola mostrando também o nome embaixo da miniatura.
            col.requestRectangleOnScreen(new Rect(0, -(int) Ui.px(80), w, h + (int) Ui.px(80)));
            if (!quiet) Ui.tick(this);
        });
        card.setOnClickListener(v -> {
            Ui.select(this);
            if (o.id.equals(Backgrounds.current(this))) return;
            Backgrounds.set(this, o.id);
            build(o.id);
        });
        return col;
    }

    /** Gera as miniaturas uma a uma em segundo plano; aparecem conforme ficam prontas. */
    void loadThumbs() {
        final boolean d = Ui.prefersDark(this);
        final List<Backgrounds.Option> opts = Backgrounds.options(this);
        Thread t = new Thread(() -> {
            for (final Backgrounds.Option o : opts) {
                if (gone) return;
                final Bitmap b = Backgrounds.thumb(this, o.id, d);
                if (b == null) continue;
                runOnUiThread(() -> {
                    thumbs.put(o.id, b);
                    ImageView iv = images.get(o.id);
                    if (iv == null) return;
                    iv.setImageBitmap(b);
                    iv.setAlpha(0f);
                    iv.animate().alpha(1f).setDuration(200).start();
                });
            }
        }, "fundos");
        t.setPriority(Thread.MIN_PRIORITY + 1);
        t.start();
    }
}
