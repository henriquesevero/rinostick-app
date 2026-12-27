package com.rinostick.app;

/**
 * Trata uma foto para servir de fundo da tela inicial sem brigar com os ícones:
 * suave no topo (ainda dá para reconhecer o lugar), bem desfocada atrás da
 * grade, com o brilho limitado para o texto claro continuar legível.
 *
 * Java puro (sem android.*): o mesmo código gera a prévia no computador.
 */
final class PhotoTone {

    private PhotoTone() { }

    /** Tamanho da versão desfocada (também usada no modo "só apps"). */
    static final int SW = 96, SH = 54;

    /** Brilho médio desejado, onde as luzes começam a ser contidas e o teto delas (0..1). */
    static final float MEAN = 0.36f, KNEE = 0.34f, MAX = 0.62f;

    /** Trata p (w×h, ARGB) no lugar e devolve a versão toda desfocada (SW×SH). */
    static int[] apply(int[] p, int w, int h) {
        int[] soft = shrink(p, w, h);
        for (int i = 0; i < 3; i++) blur(soft, SW, SH, 3);
        int r = Math.max(1, Math.round(w / 400f));
        for (int i = 0; i < 2; i++) blur(p, w, h, r);

        // Ganho: aproxima fotos claras (dia) e escuras (noite) do mesmo brilho médio.
        double sum = 0;
        for (int c : soft) sum += luma((c >> 16) & 255, (c >> 8) & 255, c & 255);
        float mean = (float) (sum / soft.length) / 255f;
        float gain = Math.max(0.55f, Math.min(1.2f, MEAN / Math.max(0.05f, mean)));

        int seed = 12345;
        for (int y = 0; y < h; y++) {
            float fy = y / (float) (h - 1);
            float k = smooth((fy - 0.32f) / 0.24f); // 0 = nítida, 1 = desfocada
            float shade = shade(fy);
            float sy = Math.max(0f, Math.min(SH - 1.001f, (y + 0.5f) * SH / h - 0.5f));
            int y0 = (int) sy;
            float ty = sy - y0;
            for (int x = 0; x < w; x++) {
                int i = y * w + x, c = p[i];
                float rr = (c >> 16) & 255, gg = (c >> 8) & 255, bb = c & 255;
                if (k > 0f) {
                    float sx = Math.max(0f, Math.min(SW - 1.001f, (x + 0.5f) * SW / w - 0.5f));
                    int x0 = (int) sx;
                    float tx = sx - x0;
                    int j = y0 * SW + x0;
                    int a = soft[j], b = soft[j + 1], d = soft[j + SW], e = soft[j + SW + 1];
                    float wa = (1 - tx) * (1 - ty), wb = tx * (1 - ty), wd = (1 - tx) * ty, we = tx * ty;
                    rr += k * (((a >> 16) & 255) * wa + ((b >> 16) & 255) * wb + ((d >> 16) & 255) * wd + ((e >> 16) & 255) * we - rr);
                    gg += k * (((a >> 8) & 255) * wa + ((b >> 8) & 255) * wb + ((d >> 8) & 255) * wd + ((e >> 8) & 255) * we - gg);
                    bb += k * ((a & 255) * wa + (b & 255) * wb + (d & 255) * wd + (e & 255) * we - bb);
                }
                // Sombra oval e suave atrás do relógio.
                float ex = (x / (float) w - 0.5f) / 0.30f, ey = (fy - 0.28f) / 0.24f;
                float clock = 1f - 0.24f * smooth(1f - (ex * ex + ey * ey));
                seed = seed * 1103515245 + 12345;
                p[i] = tone(rr, gg, bb, gain, shade * clock, ((seed >>> 16) & 255) / 255f);
            }
        }
        for (int i = 0; i < soft.length; i++) {
            int c = soft[i];
            soft[i] = tone((c >> 16) & 255, (c >> 8) & 255, c & 255, gain, 0.72f, 0.5f);
        }
        return soft;
    }

    /** Escurece um pouco o topo (saudação) e mais a área dos ícones. */
    private static float shade(float fy) {
        return 1f - 0.18f * smooth(1f - fy / 0.16f) - 0.30f * smooth((fy - 0.40f) / 0.60f);
    }

    /** Ganho + teto suave de brilho, preservando a cor; "noise" evita faixas no degradê. */
    private static int tone(float r, float g, float b, float gain, float shade, float noise) {
        float l = luma(r, g, b) / 255f;
        float in = l * gain;
        float room = MAX - KNEE, over = in - KNEE;
        float out = (over <= 0 ? in : KNEE + room * over / (room + over)) * shade; // nunca passa de MAX
        float m = l > 0.002f ? out / l : 0f;
        float grey = out * 255f, sat = 1.35f;
        return 0xFF000000
                | clamp(grey + (r * m - grey) * sat + noise) << 16
                | clamp(grey + (g * m - grey) * sat + noise) << 8
                | clamp(grey + (b * m - grey) * sat + noise);
    }

    private static float luma(float r, float g, float b) { return 0.299f * r + 0.587f * g + 0.114f * b; }

    private static int clamp(float v) { return v <= 0 ? 0 : v >= 255 ? 255 : (int) v; }

    private static float smooth(float t) {
        t = Math.max(0f, Math.min(1f, t));
        return t * t * (3 - 2 * t);
    }

    /** Reduz por média de área para SW×SH. */
    private static int[] shrink(int[] p, int w, int h) {
        int[] o = new int[SW * SH];
        for (int y = 0; y < SH; y++) {
            int y0 = y * h / SH, y1 = Math.max(y0 + 1, (y + 1) * h / SH);
            for (int x = 0; x < SW; x++) {
                int x0 = x * w / SW, x1 = Math.max(x0 + 1, (x + 1) * w / SW);
                int r = 0, g = 0, b = 0, n = 0;
                for (int yy = y0; yy < y1; yy++) for (int xx = x0; xx < x1; xx++) {
                    int c = p[yy * w + xx];
                    r += (c >> 16) & 255; g += (c >> 8) & 255; b += c & 255; n++;
                }
                o[y * SW + x] = 0xFF000000 | (r / n) << 16 | (g / n) << 8 | (b / n);
            }
        }
        return o;
    }

    /** Desfoque de caixa com soma corrida: o custo não depende do raio. */
    private static void blur(int[] p, int w, int h, int r) {
        int[] line = new int[Math.max(w, h)];
        for (int y = 0; y < h; y++) pass(p, y * w, 1, w, r, line);
        for (int x = 0; x < w; x++) pass(p, x, w, h, r, line);
    }

    private static void pass(int[] p, int off, int step, int n, int r, int[] line) {
        for (int i = 0; i < n; i++) line[i] = p[off + i * step];
        int sr = 0, sg = 0, sb = 0, d = 2 * r + 1, half = d / 2;
        for (int k = -r; k <= r; k++) {
            int c = line[Math.max(0, Math.min(n - 1, k))];
            sr += (c >> 16) & 255; sg += (c >> 8) & 255; sb += c & 255;
        }
        for (int i = 0; i < n; i++) {
            p[off + i * step] = 0xFF000000 | ((sr + half) / d) << 16 | ((sg + half) / d) << 8 | ((sb + half) / d);
            int a = line[Math.min(n - 1, i + r + 1)], b = line[Math.max(0, i - r)];
            sr += ((a >> 16) & 255) - ((b >> 16) & 255);
            sg += ((a >> 8) & 255) - ((b >> 8) & 255);
            sb += (a & 255) - (b & 255);
        }
    }
}
