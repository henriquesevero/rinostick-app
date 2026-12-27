package com.rinostick.app;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Shader;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

/**
 * Fundo da tela inicial no estilo tvOS: cor de base (clara ou escura) e, no
 * topo, a "prateleira" com a imagem desfocada do app em foco na primeira
 * linha. Tudo é composto num bitmap pequeno e ampliado — leve para a GPU — e
 * só é redesenhado quando algo muda (sem animação contínua).
 */
public class ShelfView extends View {

    static final int BW = 192, BH = 108;

    final Bitmap buf = Bitmap.createBitmap(BW, BH, Bitmap.Config.ARGB_8888);
    final Canvas bc = new Canvas(buf);
    final Paint blit = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
    final Paint heroPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    final Paint fade = new Paint(Paint.DITHER_FLAG);
    final Paint vignette = new Paint(Paint.DITHER_FLAG);
    final Rect dst = new Rect();
    final Rect full = new Rect(0, 0, BW, BH);
    final Rect heroDst = new Rect(0, 0, BW, Math.round(BH * 0.78f));

    final boolean dark;
    final Bitmap wall; // papel de parede fixo: Apple TV ou cor lisa (null = cor do app ou foto)
    final boolean solid; // cor lisa: sem vinheta nem escurecimento
    final boolean isPhoto;
    Backgrounds.Photo photo; // foto tratada (chega depois, em segundo plano)
    float photoIn;           // entrada suave da foto
    final Paint dim = new Paint();
    final int base;
    final float strength;

    Bitmap heroFrom, heroTo;
    float mix = 1f, vis = 1f;
    ValueAnimator mixAnim, visAnim;

    public ShelfView(Context c, boolean dark, String bg) {
        super(c);
        this.dark = dark;
        this.solid = Backgrounds.isSolid(bg);
        this.isPhoto = Backgrounds.isPhoto(bg);
        this.wall = solid ? Backgrounds.solid(bg, BW, BH) : Backgrounds.APPLE.equals(bg) ? Images.wallpaper(dark) : null;
        this.base = Ui.base(dark);
        this.strength = dark ? 0.95f : 0.80f;
        int b = base & 0x00FFFFFF;
        fade.setShader(new LinearGradient(0, BH * 0.30f, 0, BH * 0.78f,
                new int[]{b, b | 0x8C000000, base}, new float[]{0f, 0.55f, 1f},
                Shader.TileMode.CLAMP));
        vignette.setShader(new LinearGradient(0, 0, 0, BH,
                new int[]{dark ? 0x26000000 : 0x00000000, 0x00000000, dark ? 0x40000000 : 0x0D000000},
                new float[]{0f, 0.4f, 1f}, Shader.TileMode.CLAMP));
        render();
        if (isPhoto) loadPhoto(c.getApplicationContext(), bg);
    }

    void loadPhoto(final Context app, final String id) {
        photo = Backgrounds.cached(id);
        if (photo != null) { photoIn = 1f; return; }
        final android.os.Handler main = new android.os.Handler(android.os.Looper.getMainLooper());
        new Thread(() -> {
            final Backgrounds.Photo p = Backgrounds.load(app, id);
            if (p == null) return; // não abriu: fica o fundo escuro liso
            main.post(() -> {
                photo = p;
                ValueAnimator in = ValueAnimator.ofFloat(0f, 1f);
                in.setDuration(350);
                in.addUpdateListener(v -> {
                    photoIn = (Float) v.getAnimatedValue();
                    invalidate();
                });
                in.start();
            });
        }, "fundo").start();
    }

    void render() {
        if (isPhoto) { // a foto é desenhada direto na tela (onDraw)
            invalidate();
            return;
        }
        if (solid) {
            bc.drawBitmap(wall, null, full, blit);
            invalidate();
            return;
        }
        if (wall != null) {
            // Papel de parede fixo; no modo "só apps" escurece/clareia um pouco.
            bc.drawBitmap(wall, null, full, blit);
            dim.setColor(base & 0x00FFFFFF | (Math.round(255 * 0.30f * (1f - vis)) << 24));
            bc.drawRect(0, 0, BW, BH, dim);
            bc.drawRect(0, 0, BW, BH, vignette);
            invalidate();
            return;
        }
        bc.drawColor(base);
        float a = strength * vis;
        if (heroFrom != null && mix < 1f) {
            heroPaint.setAlpha(Math.round(255 * a * (1f - mix)));
            bc.drawBitmap(heroFrom, null, heroDst, heroPaint);
        }
        if (heroTo != null) {
            heroPaint.setAlpha(Math.round(255 * a * mix));
            bc.drawBitmap(heroTo, null, heroDst, heroPaint);
        }
        bc.drawRect(0, 0, BW, BH, fade);
        bc.drawRect(0, 0, BW, BH, vignette);
        invalidate();
    }

    /** Troca a imagem da prateleira com cross-fade. */
    public void setHero(Bitmap b) {
        if (wall != null || isPhoto || b == heroTo) return;
        if (mixAnim != null) mixAnim.cancel();
        heroFrom = heroTo;
        heroTo = b;
        if (heroFrom == null) {
            mix = 1f;
            render();
            return;
        }
        mix = 0f;
        mixAnim = ValueAnimator.ofFloat(0f, 1f);
        mixAnim.setDuration(420);
        mixAnim.addUpdateListener(v -> {
            mix = (Float) v.getAnimatedValue();
            render();
        });
        mixAnim.start();
    }

    /** Mostra/esconde a prateleira (some quando o foco desce para outras linhas). */
    public void setHeroVisible(boolean show) {
        float target = show ? 1f : 0f;
        if (visAnim != null) visAnim.cancel();
        if (vis == target) return;
        visAnim = ValueAnimator.ofFloat(vis, target);
        visAnim.setDuration(380);
        visAnim.setInterpolator(new DecelerateInterpolator(1.5f));
        visAnim.addUpdateListener(v -> {
            vis = (Float) v.getAnimatedValue();
            render();
        });
        visAnim.start();
    }

    @Override
    protected void onDraw(Canvas c) {
        dst.set(0, 0, getWidth(), getHeight());
        if (isPhoto) {
            if (photo == null) return; // cor de base da janela
            if (vis > 0f) {
                heroPaint.setAlpha(Math.round(255 * photoIn));
                c.drawBitmap(photo.main, null, dst, heroPaint);
            }
            if (vis < 1f) { // modo "só apps": a foto fica toda desfocada
                heroPaint.setAlpha(Math.round(255 * photoIn * (1f - vis)));
                c.drawBitmap(photo.soft, null, dst, heroPaint);
            }
            return;
        }
        c.drawBitmap(buf, null, dst, blit);
    }
}
