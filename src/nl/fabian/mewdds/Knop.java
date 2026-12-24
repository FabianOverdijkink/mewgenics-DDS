package nl.fabian.mewdds;

import android.graphics.Matrix;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import java.util.ArrayList;
import java.util.List;

/**
 * Een knop van de gevechtsbalk. De plekken komen uit CombatMenu in swfs/ui.swf (1280 x 720, spelversie 1.1.21239);
 * het spel tekent dat op 0,9375 met 22,5 pixels zwart erboven.
 */
final class Knop {
    static final int LOPEN = 0, AANVAL = 1, SPELL = 2, PASSIEF = 3, ITEM = 4, EINDE = 5;
    final String naam; final int soort;
    /** Klikpunt, uitsnede en vorm in spelbeeldpunten. */
    final float kx, ky; final Rect uit; final Path vorm;
    /** Vier zijden (x0 y0 x1 y1) die er moeten zijn als de knop in beeld is; null = met sjabloon. */
    final float[][] zijden;
    /** Kleine kaarten horen bij de indeling voor veel spells. */
    final boolean klein;

    private Knop(String naam, int soort, float tx, float ty, float s, boolean klein) {
        this.naam = naam; this.soort = soort; this.klein = klein;
        float x = tx * .9375f, y = ty * .9375f + 22.5f, k = s * .9375f;
        Matrix m = new Matrix(); m.setScale(k, k); m.postTranslate(x, y);
        Path p = new Path(); RectF r; float[][] z = null; float cx = 0, cy = 0;
        switch (soort) {
            case AANVAL: case SPELL:
                // Smal bovenaan voor het soortteken, zodat er niets van de buurkaart meekomt.
                float li = soort == AANVAL ? -53 : -37, re = soort == AANVAL ? 53 : 45;
                // Elke klasse heeft een eigen lijst; die van de tovenaar heeft punten opzij.
                float pt = soort == AANVAL ? 0 : 4;
                r = new RectF(li - 3 - pt, -80, re + 3 + pt, 71);
                veelhoek(p, li, -44, -25, -54, -25, -76, 27, -76, 27, -54, re, -44, re + pt, 0, re, 69, li, 69, li - pt, 0);
                z = recht(-34, 38, -30, 34); break;
            case PASSIEF:
                r = new RectF(-56, -36, 59, 36);
                veelhoek(p, -53, -30, 54, -35, 57, -2, 48, 30, -48, 35, -54, -2);
                // Het plaatje zelf, want de lijst eromheen verschilt per klasse.
                z = recht(-36.5f, 40.8f, -22.6f, 19); break;
            case ITEM:
                r = new RectF(-16, -12, 58, 66);
                veelhoek(p, -1, -6, 48, -6, 56, 62, 2, 66, -13, 42);
                z = new float[][]{{2, 0, 45, 0}, {45, 0, 51, 49}, {-7, 38, 51, 49}, {2, 0, -7, 38}}; cx = 23; cy = 22; break;
            case LOPEN:
                m.reset(); r = new RectF(16, 474, 130, 556);
                veelhoek(p, 24, 491, 81, 497, 80, 481, 125, 513, 87, 549, 85, 534, 25, 533); cx = 66; cy = 513; break;
            default:
                m.reset(); r = new RectF(988, 574, 1192, 698);
                veelhoek(p, 992, 598, 1116, 607, 1116, 581, 1184, 635, 1118, 690, 1118, 682, 1060, 682, 1046, 672, 992, 670); cx = 1060; cy = 632;
        }
        if (z != null) for (float[] l : z) m.mapPoints(l);
        zijden = z;
        p.transform(m); vorm = p;
        m.mapRect(r);
        uit = new Rect(Math.max(0, Math.round(r.left)), Math.round(r.top), Math.min(1200, Math.round(r.right)), Math.min(697, Math.round(r.bottom)));
        float[] c = {cx, cy}; m.mapPoints(c); kx = c[0]; ky = c[1];
    }

    private static float[][] recht(float a, float b, float c, float d) {
        return new float[][]{{a, c, a, d}, {b, c, b, d}, {a, c, b, c}, {a, d, b, d}};
    }

    private static void veelhoek(Path p, float... q) {
        p.moveTo(q[0], q[1]);
        for (int i = 2; i < q.length; i += 2) p.lineTo(q[i], q[i + 1]);
        p.close();
    }

    static List<Knop> alle() {
        List<Knop> l = new ArrayList<>();
        l.add(new Knop("lopen", LOPEN, 0, 0, 1, false));
        l.add(new Knop("einde", EINDE, 0, 0, 1, false));
        l.add(new Knop("aanval", AANVAL, 62.2f, 638.1f, 1.106f, false));
        l.add(new Knop("aanval", AANVAL, 57.55f, 648.6f, .906f, true));
        float[] groot = {162.85f, 256.9f, 352.15f, 447.5f}, klein = {138.9f, 216.85f, 295.8f, 374.85f, 456.35f};
        for (int i = 0; i < groot.length; i++) l.add(new Knop("spell" + i, SPELL, groot[i], 644.4f, 1, false));
        for (int i = 0; i < klein.length; i++) l.add(new Knop("spell" + i, SPELL, klein[i], 652.8f, .819f, true));
        l.add(new Knop("passiefL", PASSIEF, 379.05f, 659.75f, 1.18f, false));
        l.add(new Knop("passief0", PASSIEF, 823.05f, 659.75f, 1.18f, false));
        l.add(new Knop("passief1", PASSIEF, 968.55f, 657.3f, 1.18f, false));
        float[][] kp = {{846.4f, 625.2f}, {930.6f, 625.1f}, {1014.1f, 625.1f}, {761f, 685.35f}, {846.4f, 685.35f}, {930.6f, 685.35f}, {1014.1f, 685.35f}};
        for (int i = 0; i < kp.length; i++) l.add(new Knop("passiefk" + i, PASSIEF, kp[i][0], kp[i][1], .716f, true));
        l.add(new Knop("item0", ITEM, 144.65f, 504.2f, 1.122f, false));
        l.add(new Knop("item1", ITEM, 229.65f, 504.2f, 1.122f, false));
        l.add(new Knop("item2", ITEM, 1047.75f, 511f, 1, false));
        l.add(new Knop("item3", ITEM, 1121.9f, 511f, 1, false));
        l.add(new Knop("item4", ITEM, 1196.15f, 511f, 1, false));
        return l;
    }
}
