package nl.fabian.mewdds;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Leest uit een spelbeeld welke knoppen er staan en knipt ze los. Alles op een eigen thread. */
final class Lezer {
    /** Gemeten: gevecht 0,35 tot 1,00; andere schermen van het spel hooguit 0,10. */
    static final float GRENS = .25f;
    /** Gemeten: aanwezige kaart minstens 18, lege plek hooguit 5 (zwakste van de vier zijden). */
    static final float RAND = 11;
    /** Items: op een na zwakste zijde, want het plaatje of tellertje steekt over een zijde heen. Gemeten: item minstens 15, gebruikt en gedimd 12, leeg hooguit 9. */
    static final float RAND_ITEM = 10;
    /** Een item dat er al stond mag verder dimmen zonder te verdwijnen; een leeggeraakte plek haalt 1 a 2. */
    static final float RAND_ITEM_BLIJFT = 5;
    /** Passief: gemeten over 392 beelden, aanwezig minstens 74, afwezig hooguit 20. */
    static final float RAND_PASSIEF = 40;
    static final float RAND_VAK = 28;
    static final int LICHT = 215;

    static final class Uitkomst {
        boolean gevecht, menu;
        final Map<Knop, Bitmap> knoppen = new LinkedHashMap<>();
        final List<Knop> dek = new ArrayList<>();
        final List<Rect> vrij = new ArrayList<>();
    }

    private final List<Knop> alle = Knop.alle();
    private final float[] einde, tekst, lopen;
    private final int[] px = new int[Beeldvak.B * Beeldvak.H];
    private final Beeldvak v = new Beeldvak();
    private final Map<Knop, Bitmap> bewaard = new LinkedHashMap<>();
    private final Set<Knop> dek = new HashSet<>();
    /** Hoe vaak achter elkaar gezien: tijdens het inschuiven lijkt een lege plek soms even een kaart. */
    private final Map<Knop, Integer> keer = new java.util.HashMap<>();
    private final Map<Knop, Integer> mis = new java.util.HashMap<>();
    private float[] naam;
    private int anders;
    String verslag = "";

    Lezer(Context c) throws IOException { einde = lees(c, R.raw.eindbeurt); tekst = lees(c, R.raw.tekst); lopen = lees(c, R.raw.lopen); }

    private static float[] lees(Context c, int id) throws IOException {
        try (InputStream in = c.getResources().openRawResource(id)) {
            byte[] b = in.readAllBytes(); float[] f = new float[b.length];
            for (int i = 0; i < f.length; i++) f[i] = b[i] & 255;
            return f;
        }
    }

    void vergeet() { bewaard.clear(); dek.clear(); keer.clear(); mis.clear(); naam = null; anders = 0; }

    Uitkomst lees(Bitmap m) {
        Uitkomst u = new Uitkomst();
        if (m.getWidth() != Beeldvak.B || m.getHeight() != Beeldvak.H) { verslag = "maat " + m.getWidth() + "x" + m.getHeight(); return u; }
        m.getPixels(px, 0, Beeldvak.B, 0, 0, Beeldvak.B, Beeldvak.H);
        v.laad(px);
        float e = Beeldvak.lijkt(einde, v.randen(1000, 600, 184, 92));
        // Het spel zet soms stralen achter End Turn; dan tellen de tekst en de Move-pijl samen.
        // Gemeten over 355 beelden: in zo'n gevecht 0,39 en 0,63; buiten een gevecht haalt Move hooguit 0,22.
        u.gevecht = e >= GRENS || (beste(lopen, 24, 484, 92, 64) >= .35f && beste(tekst, 1008, 616, 116, 32) >= .28f);
        u.menu = u.gevecht && vel();
        if (u.menu) u.gevecht = false;
        if (!u.gevecht) { u.dek.addAll(dek); u.knoppen.putAll(bewaard); return u; }

        // Andere kat aan de beurt: kaarten van de vorige vergeten. Twee keer zien, want de naam schuift soms nog.
        float[] n = v.randen(96, 60, 120, 44);
        if (naam == null) naam = n;
        else if (Beeldvak.lijkt(naam, n) < .75f) { if (++anders >= 2) { bewaard.clear(); naam = n; anders = 0; } }
        else anders = 0;

        float groot = 0, klein = 0;
        for (Knop k : alle) if (k.soort == Knop.AANVAL) { if (k.klein) klein = zwakste(k); else groot = zwakste(k); }
        boolean kleineSpells = klein > groot && klein >= RAND;
        // Move en End Turn staan er in een gevecht altijd; ook donker, als ze gebruikt zijn.
        Map<Knop, Float> punt = new java.util.HashMap<>();
        for (Knop k : alle) {
            float w = k.zijden == null ? 999 : (k.soort == Knop.AANVAL || k.soort == Knop.SPELL) && k.klein != kleineSpells ? 0 : zwakste(k);
            if (w >= (k.soort == Knop.ITEM ? (bewaard.containsKey(k) ? RAND_ITEM_BLIJFT : RAND_ITEM) : k.soort == Knop.PASSIEF ? RAND_PASSIEF : RAND)) punt.put(k, w);
        }
        // Sommige plekken uit verschillende indelingen overlappen: de duidelijkste wint.
        List<Knop> op = new ArrayList<>(punt.keySet()), nu = new ArrayList<>();
        op.sort((x, y) -> Float.compare(punt.get(y), punt.get(x)));
        for (Knop k : op) { boolean vrij = true; for (Knop n2 : nu) if (botst(k, n2)) { vrij = false; break; } if (vrij) nu.add(k); }
        // De kleine passieven gebruikt het spel pas bij meer dan twee; een losse is iets anders, zoals een zwarte omtrek.
        int kp = 0;
        for (Knop k : nu) if (k.soort == Knop.PASSIEF && k.klein) kp++;
        if (kp < 2) nu.removeIf(k -> k.soort == Knop.PASSIEF && k.klein && !bewaard.containsKey(k));
        keer.keySet().retainAll(nu);

        for (Knop k : nu) ballon(k, u.vrij);
        kaarten(u.vrij);
        overEinde(u.vrij);
        StringBuilder s = new StringBuilder();
        for (Knop k : alle) {
            if (nu.contains(k)) {
                int t = keer.merge(k, 1, Integer::sum);
                if (!bewaard.containsKey(k)) {
                    boolean bezet = false;
                    for (Knop o : bewaard.keySet()) if (botst(k, o)) bezet = true;
                    // Met uitleg in beeld kan een half bedekte knop op een andere lijken.
                    if (bezet && !u.vrij.isEmpty() || t < (bezet || k.soort == Knop.ITEM ? 5 : 2)) continue; // een inschuivend uitlegvak lijkt soms even een item
                    bewaard.keySet().removeIf(o -> botst(k, o)); dek.removeIf(o -> botst(k, o));
                }
                mis.remove(k);
                bewaard.put(k, knip(m, k, u.vrij, bewaard.get(k), nu)); dek.add(k); s.append(k.naam).append(' ');
            }
            // Lang niet gezien terwijl er geen uitleg overheen ligt: weg.
            else if (bewaard.containsKey(k)) {
                boolean onder = false;
                for (Rect x : u.vrij) if (Rect.intersects(x, k.uit)) onder = true;
                int t = onder ? 0 : mis.merge(k, 1, Integer::sum);
                if (t > 12) { bewaard.remove(k); dek.remove(k); mis.remove(k); }
                else if (!onder && licht(k.uit) > .3f) dek.remove(k); // onder uitleg blijft de rest gewoon dicht
            }
            // Er ligt iets lichts overheen, zoals een tekstballon van het spel: dan niet afdekken.
            // Of het was een knop van de vorige kat: na een paar beelden hoeft de plek niet meer dicht.
            else if (dek.contains(k) && (licht(k.uit) > .3f || mis.merge(k, 1, Integer::sum) > 5)) { dek.remove(k); mis.remove(k); }
        }
        verslag = s + (u.vrij.isEmpty() ? "" : "+uitleg ");
        for (Knop k : alle) { if (bewaard.containsKey(k)) u.knoppen.put(k, bewaard.get(k)); if (dek.contains(k)) u.dek.add(k); }
        return u;
    }

    /**
     * Pauzemenu of instellingen over het gevecht: een licht vel met twee lange lichte zijranden.
     * Gemeten over 375 beelden: menu minstens 0,97; gevecht hooguit 0,46.
     */
    private boolean vel() { return rand(126, 146) >= .85f && rand(420, 438) >= .85f; }

    private float rand(int van, int tot) {
        float w = 0;
        for (int x = van; x < tot; x++) {
            int n = 0, t = 0;
            for (int y = 90; y < 560; y += 3) { t++; if (v.g[y * Beeldvak.B + x] > 150) n++; }
            w = Math.max(w, n / (float) t);
        }
        return w;
    }

    private static boolean botst(Knop a, Knop b) {
        if (a == b) return false;
        Rect r = new Rect();
        if (!r.setIntersect(a.uit, b.uit)) return false;
        float kl = Math.min(a.uit.width() * a.uit.height(), b.uit.width() * b.uit.height());
        return r.width() * r.height() > .2f * kl;
    }

    private float beste(float[] sjabloon, int x, int y, int b, int h) {
        float w = -1;
        for (int dx = -4; dx <= 4; dx += 2) for (int dy = -4; dy <= 4; dy += 2) w = Math.max(w, Beeldvak.lijkt(sjabloon, v.randen(x + dx, y + dy, b, h)));
        return w;
    }

    /** Lichtste van een paar kolommen: donkere randen van een knop erachter schijnen soms door de ballon heen. */
    private float links(int x0, int y) { return Math.max(strook(x0 + 17, y), strook(x0 + 34, y)); }
    private float rechts(int x0, int y) { return Math.max(strook(x0 + 241, y), strook(x0 + 224, y)); }

    private float strook(int x, int y) { int i = y * Beeldvak.B + x; return (v.g[i - 1] + v.g[i] + v.g[i + 1]) / 3; }

    private float zwakste(Knop k) {
        if (k.soort == Knop.ITEM) {
            float[] d = new float[4];
            for (int i = 0; i < 4; i++) { float[] z = k.zijden[i]; d[i] = v.lijn(z[0], z[1], z[2], z[3]); }
            java.util.Arrays.sort(d);
            return d[1];
        }
        float w = 999;
        for (float[] z : k.zijden) { w = Math.min(w, v.lijn(z[0], z[1], z[2], z[3])); if (w < 3) break; }
        return w;
    }

    private float licht(Rect r) {
        int n = 0, t = 0;
        for (int y = r.top; y < r.bottom; y += 3) for (int x = r.left; x < r.right; x += 3) { t++; if (v.g[y * Beeldvak.B + x] > LICHT) n++; }
        return t == 0 ? 0 : n / (float) t;
    }

    /** De uitleg die het spel boven een knop toont zolang de cursor erop staat, met eventuele extra vakjes ernaast. */
    private void ballon(Knop k, List<Rect> uit) {
        int x0 = Math.round(Math.max(0, Math.min(942, k.kx - 129))), loop = 0, onder = 0, top = 0, gat = 0;
        for (int y = Math.round(k.ky) - 15; y > Math.max(0, k.ky - 230); y--) {
            float a = links(x0, y), b = rechts(x0, y);
            // De ballon is wat doorzichtig: links kan er een witte, gekozen kaart doorheen schijnen, en donkere randen ook.
            if (a > 165 && b > 165 && b < 250 && Math.abs(a - b) < 75) { if (loop++ == 0) onder = y; top = y; gat = 0; }
            else if (loop > 0 && ++gat > 10) { if (loop >= 34) break; loop = 0; gat = 0; }
        }
        if (loop < 34 || onder <= k.ky - 85 || onder >= k.ky - 35) return;
        // Witte kaartjes van items kunnen net boven de titelstrook liggen; die strook is over de hele breedte licht.
        for (int y = top; y < Math.min(top + 48, onder - 30); y++) if (breed(x0, y) >= .8f) { top = y; break; }
        // De titelstrook steekt aan beide kanten uit; de uitleg eronder is smaller.
        uit.add(new Rect(x0 - 2, top - 6, x0 + 262, Math.min(top + 40, onder + 3)));
        uit.add(new Rect(x0 + 9, top + 30, x0 + 251, onder + 3));
        // Grijze vakjes met een begrip (Burn, Blind) sluiten rechts aan, en links als er rechts geen plaats is.
        if (x0 + 480 < Beeldvak.B) vakjes(x0 + 253, x0 + 470, x0 + 470, top, uit);
        if (x0 > 215) vakjes(x0 - 212, x0 + 5, x0 - 212, top, uit);
    }

    private float breed(int x0, int y) {
        int n = 0, a = 0;
        for (int x = x0 + 17; x <= x0 + 241; x += 7) { a++; if (strook(x, y) > 150) n++; }
        return n / (float) a;
    }

    private float vak(int x0, int y0, int x1, int y1) {
        float t = 0;
        for (int y = y0; y < y1; y++) for (int x = x0; x < x1; x++) t += v.g[y * Beeldvak.B + x];
        return t / ((x1 - x0) * (y1 - y0));
    }

    /**
     * De kaarten naast de cursor (kat, vijand, tegel, effecten): licht, 215 tot 262 breed, met strakke zijkanten.
     * Bij veel effecten hangen ze tot over de passieven en items. Gemeten over 541 beelden: geen valse treffers.
     */
    private void kaarten(List<Rect> uit) {
        int eigen = uit.size();
        List<Rect> al = new ArrayList<>();
        for (int y = 466; y < 625; y += 4) for (int x = 1; x < Beeldvak.B - 1; ) {
            if (rij(x, y) <= 130) { x++; continue; }
            int a = x, b = x, gat = 0;
            for (; x < Beeldvak.B - 1 && gat <= 16; x++) if (rij(x, y) > 130) { b = x; gat = 0; } else gat++;
            if (b - a >= 436 && b - a <= 530) {
                // Twee kaarten naast elkaar, met een smalle donkere naad ertussen.
                int n = a + 215;
                for (int q = n; q <= a + 262; q++) if (rij(q, y) < rij(n, y)) n = q;
                kaart(a, n - 3, y, eigen, uit, al); kaart(n + 3, b, y, eigen, uit, al);
            } else kaart(a, b, y, eigen, uit, al);
        }
        for (Rect q : al) uit.add(new Rect(q.left - 5, q.top - 9, q.right + 5, q.bottom + 4));
    }

    private void kaart(int a, int b, int y, int eigen, List<Rect> uit, List<Rect> al) {
        if (b - a < 210 || b - a > 262) return;
        for (int i = 0; i < eigen; i++) if (uit.get(i).contains((a + b) / 2, y)) return;
        for (Rect q : al) if (Math.abs(a - q.left) < 12 && y >= q.top && y <= q.bottom) return;
        int t = zijden(a + 6, b - 6, y, -1), o = zijden(a + 6, b - 6, y, 1);
        if (o - t < 24 || sprong(a, 1, t, o) < .8f || b < 1186 && sprong(b, -1, t, o) < .8f) return;
        al.add(new Rect(a, t, b, o));
    }

    private float rij(int x, int y) { int i = y * Beeldvak.B + x; return (v.g[i - Beeldvak.B] + v.g[i] + v.g[i + Beeldvak.B]) / 3; }

    /** Hoe ver beide zijkanten licht blijven, vanaf y omhoog of omlaag. */
    private int zijden(int l, int r, int y, int stap) {
        int laatst = y, gat = 0;
        for (int q = y; q > 0 && q < 697 && gat <= 3; q += stap) if (strook(l, q) > 120 && strook(r, q) > 120) { laatst = q; gat = 0; } else gat++;
        return laatst;
    }

    /** Deel van de regels waarop het bij deze zijkant van licht naar donker springt. */
    private float sprong(int x0, int s, int t, int o) {
        float w = 0;
        for (int x = Math.max(6, x0 - 5); x <= Math.min(1193, x0 + 5); x++) {
            int n = 0, m = 0;
            for (int y = t + 3; y < o - 2; y++) { int i = y * Beeldvak.B + x; m++; if (v.g[i + s * 3] - v.g[i - s * 3] > 30) n++; }
            w = Math.max(w, n / (float) Math.max(1, m));
        }
        return w;
    }

    /** Hoge uitleg van een vijand of tegel kan tot over End Turn hangen; de strook daarboven is anders altijd donker. */
    private void overEinde(List<Rect> uit) {
        // Eerst een lage strook, dan twee smalle: de uitleg kan ook net onder de bovenrand van de struik ophouden.
        int[][] stroken = {{576, 594}, {574, 582}, {566, 574}};
        for (int[] q : stroken) {
            float l = vak(994, q[0], 1026, q[1]);
            if (l < 120) continue;
            // De uitleg van een knop is al gevonden; die heeft zijn eigen, precieze gat.
            for (Rect b : uit) if (b.contains(1010, (q[0] + q[1]) / 2)) return;
            // Zwarte letters maken een kolom of regel donkerder: pas na een langer donker stuk houdt het vak op.
            int r = 1026, o = q[1];
            for (int x = r; x < 1196 && x - r < 12; x += 2) if (vak(x, q[0], x + 2, q[1]) > l * .6f) r = x + 2;
            for (int y = o; y < 690 && y - o < 16; y += 2) if (vak(994, y, 1026, y + 2) > l * .7f) o = y + 2;
            uit.add(new Rect(940, 460, r + 3, o + 3));
            return;
        }
    }

    private void vakjes(int l, int r, int rand, int top, List<Rect> uit) {
        if (v.lijn(rand, top + 8, rand, top + 66) < RAND_VAK) return;
        int laatst = -1, gat = 0;
        for (int y = top + 4; y < 690 && gat < 14; y++) {
            float a = strook(l + 8, y), b = strook(r - 8, y);
            if (a > 85 && a < 190 && b > 85 && b < 190 && Math.abs(a - b) < 60) { laatst = y; gat = 0; } else gat++;
        }
        if (laatst > top + 30) uit.add(new Rect(l - 4, top - 14, r + 6, laatst + 3));
    }

    /** Alleen de knop zelf, met zachte rand; waar uitleg van het spel overheen ligt blijft het vorige beeld staan. */
    private static Bitmap knip(Bitmap m, Knop k, List<Rect> uitleg, Bitmap vorig, List<Knop> samen) {
        Bitmap b = Bitmap.createBitmap(k.uit.width(), k.uit.height(), Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        c.translate(-k.uit.left, -k.uit.top);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStrokeWidth(5); p.setStrokeJoin(Paint.Join.ROUND);
        p.setMaskFilter(new BlurMaskFilter(2, BlurMaskFilter.Blur.NORMAL));
        p.setStyle(Paint.Style.FILL); c.drawPath(k.vorm, p);
        p.setStyle(Paint.Style.STROKE); c.drawPath(k.vorm, p);
        Paint q = new Paint(); q.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_IN));
        c.drawBitmap(m, k.uit, k.uit, q);
        // Een wapen hangt net boven een spell en de punt van Move boven de aanval; die horen niet op die knop.
        if (k.soort != Knop.ITEM && k.soort != Knop.LOPEN) for (Knop i : samen) if ((i.soort == Knop.ITEM || i.soort == Knop.LOPEN) && Rect.intersects(i.uit, k.uit)) {
            Paint wis = new Paint(Paint.ANTI_ALIAS_FLAG); wis.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
            wis.setStyle(Paint.Style.FILL_AND_STROKE); wis.setStrokeWidth(9);
            c.drawPath(i.vorm, wis);
        }
        // Zonder vorig beeld, zoals net na een wissel van kat, blijft dat stuk leeg tot de uitleg weg is.
        Paint over = new Paint(); over.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC));
        for (Rect u : uitleg) if (Rect.intersects(u, k.uit)) {
            c.save(); c.clipRect(u);
            if (vorig != null) c.drawBitmap(vorig, k.uit.left, k.uit.top, over); else c.drawColor(0, PorterDuff.Mode.CLEAR);
            c.restore();
        }
        return b;
    }
}
