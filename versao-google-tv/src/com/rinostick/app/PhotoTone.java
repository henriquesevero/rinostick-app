package com.rinostick.app;

/**
 * Trata uma foto para servir de fundo da tela inicial sem brigar com os ícones,
 * só com luz: a foto fica nítida, com o brilho equilibrado e um escurecimento
 * gradual atrás da grade. Sem desfoque (na TV parecia imagem esticada).
 *
 * Java puro (sem android.*): o mesmo código gera a prévia no computador.
 */
final class PhotoTone {

    private PhotoTone() { }

    /** Brilho médio desejado, onde as luzes começam a ser contidas e o teto delas (0..1). */
    static final float MEAN = 0.36f, KNEE = 0.38f, MAX = 0.72f, SAT = 1.12f;

    /** Trata p (w×h, ARGB) no lugar. centerClock: escurece de leve atrás do relógio grande. */
    static void apply(int[] p, int w, int h, boolean centerClock) {
        final float oval = centerClock ? 0.30f : 0f;
        // Ganho: aproxima fotos claras (dia) e escuras (noite) do mesmo brilho médio.
        double sum = 0;
        int n = 0;
        for (int i = 0; i < p.length; i += 37, n++) sum += luma((p[i] >> 16) & 255, (p[i] >> 8) & 255, p[i] & 255);
        float mean = (float) (sum / n) / 255f;
        float gain = Math.max(0.60f, Math.min(1.15f, MEAN / Math.max(0.05f, mean)));

        // Curva de brilho pronta para cada nível: multiplicador da cor.
        float[] curve = new float[256];
        float room = MAX - KNEE;
        for (int i = 0; i < 256; i++) {
            float in = i / 255f * gain, over = in - KNEE;
            float out = over <= 0 ? in : KNEE + room * over / (room + over); // nunca passa de MAX
            curve[i] = i == 0 ? gain : out / (i / 255f);
        }

        int seed = 12345;
        for (int y = 0; y < h; y++) {
            float fy = y / (float) (h - 1);
            float shade = shade(fy);
            float ey = (fy - 0.28f) / 0.30f;
            for (int x = 0; x < w; x++) {
                int i = y * w + x, c = p[i];
                float r = (c >> 16) & 255, g = (c >> 8) & 255, b = c & 255;
                float l = luma(r, g, b);
                // Sombra oval e suave atrás do relógio.
                float ex = (x / (float) w - 0.5f) / 0.36f;
                float m = curve[(int) l] * shade * (1f - oval * smooth(1f - (ex * ex + ey * ey)));
                seed = seed * 1103515245 + 12345;
                float noise = ((seed >>> 16) & 255) / 255f; // evita faixas no degradê
                float grey = l * m * (1f - SAT) + noise;
                p[i] = 0xFF000000 | clamp(r * m * SAT + grey) << 16 | clamp(g * m * SAT + grey) << 8 | clamp(b * m * SAT + grey);
            }
        }
    }

    /** Escurece um pouco o topo (saudação) e bastante a área dos ícones. */
    private static float shade(float fy) {
        return 1f - 0.25f * smooth(1f - fy / 0.18f) - 0.70f * smooth((fy - 0.36f) / 0.30f);
    }

    private static float luma(float r, float g, float b) { return 0.299f * r + 0.587f * g + 0.114f * b; }

    private static int clamp(float v) { return v <= 0 ? 0 : v >= 255 ? 255 : (int) v; }

    private static float smooth(float t) {
        t = Math.max(0f, Math.min(1f, t));
        return t * t * (3 - 2 * t);
    }
}
