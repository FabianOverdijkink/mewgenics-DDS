package nl.fabian.mewdds;

/** Helderheid van het spelbeeld (1200 x 720) en randvergelijking met een sjabloon. */
final class Beeldvak {
    static final int B = 1200, H = 720;
    final float[] g = new float[B * H];

    void laad(int[] px) {
        for (int i = 0; i < g.length; i++) {
            int p = px[i];
            g[i] = .299f * (p >> 16 & 255) + .587f * (p >> 8 & 255) + .114f * (p & 255);
        }
    }

    /** Randen van een vak op een kwart van de grootte. */
    float[] randen(int x, int y, int b, int h) {
        int kb = b / 4, kh = h / 4;
        float[] q = new float[kb * kh], r = new float[(kb - 1) * (kh - 1)];
        for (int j = 0; j < kh * 4; j++) for (int i = 0; i < kb * 4; i++) q[j / 4 * kb + i / 4] += g[(y + j) * B + x + i] / 16f;
        for (int j = 0; j < kh - 1; j++) for (int i = 0; i < kb - 1; i++) {
            float v = q[j * kb + i];
            r[j * (kb - 1) + i] = Math.abs(q[j * kb + i + 1] - v) + Math.abs(q[(j + 1) * kb + i] - v);
        }
        return r;
    }

    static float lijkt(float[] a, float[] b) {
        double ga = 0, gb = 0, ab = 0, aa = 0, bb = 0; int n = a.length;
        for (int i = 0; i < n; i++) { ga += a[i]; gb += b[i]; }
        ga /= n; gb /= n;
        for (int i = 0; i < n; i++) { double p = a[i] - ga, q = b[i] - gb; ab += p * q; aa += p * p; bb += q * q; }
        return (float) (ab / (Math.sqrt(aa * bb) + 1e-6));
    }

    private float dik(float x, float y, float nx, float ny, int van, int tot) {
        float s = 0; int n = 0;
        for (int k = van; k <= tot; k++) {
            int i = Math.round(x + nx * k), j = Math.round(y + ny * k);
            if (i < 0 || j < 0 || i >= B || j >= H) continue;
            s += g[j * B + i]; n++;
        }
        return n == 0 ? 0 : s / n;
    }

    /** Hoe duidelijk er een rechte lijn of rand langs dit lijnstuk loopt; een paar pixels ernaast mag. */
    float lijn(float x0, float y0, float x1, float y1) {
        float dx = x1 - x0, dy = y1 - y0, l = (float) Math.hypot(dx, dy), nx = -dy / l, ny = dx / l, best = 0;
        int n = Math.max(8, (int) (l * .84f / 3));
        float[] d = new float[n];
        for (int o = -7; o <= 7; o++) {
            for (int i = 0; i < n; i++) {
                float t = .08f + .84f * i / (n - 1), x = x0 + dx * t + nx * o, y = y0 + dy * t + ny * o;
                d[i] = Math.max(dik(x, y, nx, ny, -5, -4), dik(x, y, nx, ny, 4, 5)) - dik(x, y, nx, ny, -1, 1);
            }
            java.util.Arrays.sort(d);
            best = Math.max(best, d[n / 4]);
        }
        return best;
    }
}
