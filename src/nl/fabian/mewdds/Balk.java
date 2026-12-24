package nl.fabian.mewdds;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.hardware.HardwareBuffer;
import android.hardware.display.DisplayManager;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.util.SparseArray;
import android.view.Display;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;


/**
 * Zet de knoppen van het gevecht los op het onderste scherm en dekt ze af op het bovenste.
 * Tikken mogen alleen door als de knop End Turn net nog te zien was: op het slotscherm
 * staat "Terminate" (save wissen) op dezelfde plek als de kaarten.
 */
public class Balk extends AccessibilityService {
    static final String TAG = "MewDDS", SPEL = "app.gamenative";
    /** Android staat hooguit een schermbeeld per 333 ms toe. */
    static final long BEELD_MS = 340, KIJK_MS = 700, RUST_MS = 700;
    /** Zo lang moet het spel aaneengesloten weg zijn: Android meldt het venster soms even niet, en wie naar het startscherm gaat komt vaak terug. */
    static final long WEG_MS = 600000;
    /** Zo vers moet de herkenning zijn om een tik door te geven, en zo lang blijft de balk staan zonder herkenning. */
    static final long TIK_MS = 1200, BLIJF_MS = 6000;
    static volatile Balk dienst;
    static volatile boolean gestart;

    private final Handler h = new Handler(Looper.getMainLooper());
    private WindowManager wm, wmBoven;
    private Onder onder;
    private Boven boven;
    private Lezer lezer;
    private HandlerThread werk;
    private Handler wh;
    private int venster = -1;
    private boolean bezig, spelVoor;
    /** Laatste keer dat de gevechtsbalk te zien was. */
    private long balkOp = -100000;
    private long laatstGezien;
    private int vorige = -1;
    private static String reden = "";

    @Override protected void onServiceConnected() { try { lezer = new Lezer(this); } catch (java.io.IOException e) { Log.e(TAG, "sjabloon", e); return; }
        if (werk == null) { werk = new HandlerThread("lezer"); werk.start(); wh = new Handler(werk.getLooper()); }
        dienst = this; setCacheEnabled(false); /* anders blijft een verdwenen knop "in beeld" */ h.post(kijk); Log.i(TAG, "dienst aan"); }
    @Override public void onAccessibilityEvent(AccessibilityEvent e) { h.removeCallbacks(kijk); h.post(kijk); }
    @Override public void onInterrupt() {}
    @Override public boolean onUnbind(android.content.Intent i) { stop(); return false; }
    @Override public void onDestroy() { stop(); if (werk != null) werk.quitSafely(); super.onDestroy(); }

    private void stop() { dienst = null; h.removeCallbacksAndMessages(null); spelVoor = false; verberg(); }

    /** Alleen actief na een start via deze app, tot GameNative weer weg is. */
    private final Runnable kijk = new Runnable() {
        @Override public void run() {
            h.removeCallbacks(this);
            if (!gestart) { laatstGezien = 0; spelVoor = false; verberg(); h.postDelayed(this, 3000); return; }
            int s = stand();
            long nu = SystemClock.uptimeMillis();
            if (s != 0 || laatstGezien == 0) laatstGezien = nu;
            if (s != vorige) { Log.i(TAG, "stand " + s + (s == 1 ? " door \"" + reden + "\"" : "")); vorige = s; }
            boolean was = spelVoor; spelVoor = s == 2;
            if (!spelVoor) verberg(); else if (!was) h.post(neem);
            if (nu - laatstGezien > WEG_MS) { gestart = false; Log.i(TAG, "spel is weg: gestopt"); }
            h.postDelayed(this, KIJK_MS);
        }
    };

    /** 0 = GameNative staat niet vooraan, 1 = een menu of laadscherm van GameNative, 2 = het spel zelf. */
    private int stand() {
        SparseArray<List<AccessibilityWindowInfo>> alle = getWindowsOnAllDisplays();
        List<AccessibilityWindowInfo> boven = alle.get(Display.DEFAULT_DISPLAY);
        if (boven == null) return 0;
        boolean spel = false;
        for (AccessibilityWindowInfo w : boven) {
            if (w.getType() != AccessibilityWindowInfo.TYPE_APPLICATION) continue;
            AccessibilityNodeInfo n = w.getRoot();
            if (n == null || !SPEL.contentEquals(n.getPackageName() == null ? "" : n.getPackageName())) continue;
            spel = true; venster = w.getId();
            if (heeftTekst(n, 0)) return 1;
        }
        return spel ? 2 : 0;
    }

    private static boolean heeftTekst(AccessibilityNodeInfo n, int diep) {
        if (n == null || diep > 40) return false;
        if (n.isVisibleToUser() && ((n.getText() != null && n.getText().length() > 0)
                || (n.getContentDescription() != null && n.getContentDescription().length() > 0))) {
            // GameNative houdt "Resume Game" buiten beeld klaar: alleen tellen wat echt te zien is.
            Rect r = new Rect(); n.getBoundsInScreen(r);
            if (r.isEmpty() || r.centerX() < 0 || r.centerX() >= 1200 || r.centerY() < 0 || r.centerY() >= 720) return false;
            reden = n.getText() + "|" + n.getContentDescription() + "|" + n.getClassName() + "|" + r.toShortString();
            return true;
        }
        for (int i = 0; i < n.getChildCount(); i++) if (heeftTekst(n.getChild(i), diep + 1)) return true;
        return false;
    }

    private static final int VLAGGEN = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS;
    /** De afdekking bovenin beslaat alleen de onderste strook van het scherm. */
    private static final int DEK_Y = 460;

    private void toon() {
        if (onder != null) return;
        DisplayManager dm = getSystemService(DisplayManager.class);
        Display laag = null;
        for (Display d : dm.getDisplays())
            if (d.getDisplayId() != Display.DEFAULT_DISPLAY && (d.getFlags() & Display.FLAG_PRESENTATION) != 0) { laag = d; break; }
        if (laag == null) { Log.w(TAG, "geen onderste scherm"); return; }
        // Niet focusbaar: anders gaat de controller na een tik naar het onderste scherm.
        Context c = createWindowContext(laag, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, null);
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(-1, -1,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, VLAGGEN, PixelFormat.OPAQUE);
        p.setFitInsetsTypes(0);
        wm = c.getSystemService(WindowManager.class);
        onder = new Onder(c);
        wm.addView(onder, p);
        Context c0 = createWindowContext(dm.getDisplay(Display.DEFAULT_DISPLAY), WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, null);
        WindowManager.LayoutParams q = new WindowManager.LayoutParams(Beeldvak.B, Beeldvak.H - DEK_Y,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, VLAGGEN | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE, PixelFormat.TRANSLUCENT);
        q.gravity = Gravity.TOP | Gravity.LEFT; q.y = DEK_Y;
        q.setFitInsetsTypes(0);
        wmBoven = c0.getSystemService(WindowManager.class);
        boven = new Boven(c0);
        wmBoven.addView(boven, q);
        Log.i(TAG, "balk aan");
    }

    private void verberg() {
        if (onder == null) return;
        try { wm.removeViewImmediate(onder); } catch (RuntimeException e) { Log.w(TAG, "weghalen", e); }
        try { wmBoven.removeViewImmediate(boven); } catch (RuntimeException e) { Log.w(TAG, "weghalen", e); }
        onder = null; boven = null;
        if (wh != null) wh.post(lezer::vergeet);
        Log.i(TAG, "balk uit");
    }

    /** Alleen het venster van het spel, zodat de eigen afdekking niet in beeld komt. */
    private final Runnable neem = new Runnable() {
        @Override public void run() {
            h.removeCallbacks(this);
            if (!spelVoor || bezig || venster < 0) return;
            bezig = true;
            long t0 = SystemClock.uptimeMillis();
            takeScreenshotOfWindow(venster, wh::post, new TakeScreenshotCallback() {
                @Override public void onSuccess(ScreenshotResult r) {
                    Lezer.Uitkomst u = null;
                    try (HardwareBuffer b = r.getHardwareBuffer()) {
                        Bitmap m = Bitmap.wrapHardwareBuffer(b, r.getColorSpace());
                        Bitmap z = m == null ? null : m.copy(Bitmap.Config.ARGB_8888, false);
                        if (z != null) { u = lezer.lees(z); z.recycle(); }
                        if (m != null) m.recycle();
                    } catch (RuntimeException e) { Log.e(TAG, "lezen", e); }
                    final Lezer.Uitkomst uit = u; final String wat = lezer.verslag;
                    h.post(() -> verwerk(uit, wat, t0));
                }
                @Override public void onFailure(int code) {
                    h.post(() -> {
                        bezig = false;
                        if (code != ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT) Log.w(TAG, "schermbeeld mislukt: " + code);
                        h.postDelayed(neem, 60);
                    });
                }
            });
        }
    };

    private String vorigWat = "";
    private void verwerk(Lezer.Uitkomst u, String wat, long t0) {
        bezig = false;
        long nu = SystemClock.uptimeMillis();
        if (spelVoor && u != null) {
            if (u.menu) {
                // Pauzemenu open: meteen weg, zodat niets het menu afdekt en geen tik erin terechtkomt.
                if (onder != null) Log.i(TAG, "menu open: knoppen weg");
                balkOp = -100000; verberg();
            } else if (u.gevecht) {
                balkOp = nu; toon();
                if (!wat.equals(vorigWat)) { Log.i(TAG, "knoppen: " + wat + "(" + (nu - t0) + " ms)"); vorigWat = wat; }
            } else if (nu - balkOp > BLIJF_MS) verberg();
            if (onder != null) { onder.nieuw(u.knoppen); boven.nieuw(u.dek, u.vrij); }
        }
        h.postDelayed(neem, Math.max(1, (onder != null ? BEELD_MS : RUST_MS) - (nu - t0)));
    }

    private boolean magTikken() { return SystemClock.uptimeMillis() - balkOp < TIK_MS; }

    /** Klik op de knop in het spel; lang drukken blijft lang drukken. */
    private void klik(Knop k, long duur) {
        if (!magTikken()) { Log.i(TAG, "tik tegengehouden: geen gevechtsbalk"); return; }
        h.removeCallbacks(parkeer);
        long d = Math.max(50, Math.min(duur, 2000));
        if (!raak(k.kx, k.ky, d)) Log.w(TAG, "tik niet doorgegeven");
        else Log.i(TAG, "tik " + k.naam);
        if (k.soort == Knop.EINDE) h.postDelayed(parkeer, d + 700);
    }

    private boolean raak(float x, float y, long duur) {
        Path p = new Path(); p.moveTo(x, y);
        return dispatchGesture(new GestureDescription.Builder().setDisplayId(Display.DEFAULT_DISPLAY)
                .addStroke(new GestureDescription.StrokeDescription(p, 0, duur)).build(), null, null);
    }

    /** Na End Turn blijft de uitleg ervan staan, over de rechter items van de volgende kat: cursor naar de zwarte rand boven het spel. */
    private final Runnable parkeer = () -> { if (spelVoor && magTikken()) raak(600, 8, 50); };

    /** Dekt de knoppen op het bovenste scherm af in de kleur van de donkere rand van het spel. */
    private static final class Boven extends View {
        private final Paint dek = new Paint(Paint.ANTI_ALIAS_FLAG);
        private List<Knop> knoppen = new ArrayList<>(); private List<Rect> vrij = new ArrayList<>();
        Boven(Context c) {
            super(c); setLayerType(LAYER_TYPE_SOFTWARE, null);
            dek.setColor(0xFF151514); dek.setStrokeWidth(14); dek.setStrokeJoin(Paint.Join.ROUND);
            dek.setMaskFilter(new BlurMaskFilter(1.5f, BlurMaskFilter.Blur.NORMAL));
        }
        void nieuw(List<Knop> k, List<Rect> v) { if (k.equals(knoppen) && v.equals(vrij)) return; knoppen = k; vrij = v; invalidate(); }
        @Override protected void onDraw(Canvas c) {
            c.translate(0, -DEK_Y);
            for (Rect r : vrij) c.clipOutRect(r);
            c.clipRect(0, 0, Beeldvak.B, 698);
            // Als struik getekend, net als de donkere rand van het spel zelf; doorgetrokken tot onderaan.
            Path p = new Path();
            for (Knop k : knoppen) {
                p.op(k.vorm, Path.Op.UNION);
                Rect r = k.uit; float b = r.width();
                Path t = new Path();
                t.addOval(r.left - (k.soort == Knop.EINDE ? 4 : b * .10f), r.top + 6, r.left + b * .45f, r.top + 70, Path.Direction.CW);
                p.op(t, Path.Op.UNION); t.reset();
                t.addOval(r.left + b * .30f, r.top - 5, r.left + b * .80f, r.top + 60, Path.Direction.CW);
                p.op(t, Path.Op.UNION); t.reset();
                t.addOval(r.left + b * .62f, r.top + 10, r.right + b * .08f, r.top + 76, Path.Direction.CW);
                p.op(t, Path.Op.UNION); t.reset();
                if (k.soort != Knop.ITEM) { t.addRect(r.left + 4, r.top + 40, r.right - 4, 698, Path.Direction.CW); p.op(t, Path.Op.UNION); }
            }
            // Vulling en rand apart: samen heffen ze elkaar op waar de vorm tegen de klok in loopt.
            dek.setStyle(Paint.Style.FILL); c.drawPath(p, dek);
            dek.setStyle(Paint.Style.STROKE); c.drawPath(p, dek);
        }
    }

    /** De losse knoppen: kaarten boven, daaronder passieven, items, en Move en End Turn. */
    private final class Onder extends View {
        private final Paint glad = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG), ring = new Paint(Paint.ANTI_ALIAS_FLAG);
        private Map<Knop, Bitmap> beelden = new LinkedHashMap<>();
        private Map<Knop, RectF> plek = new LinkedHashMap<>();
        private Knop vast;

        Onder(Context c) { super(c); ring.setStyle(Paint.Style.STROKE); ring.setStrokeWidth(5); ring.setColor(0xE6F2EFE6); }

        void nieuw(Map<Knop, Bitmap> m) {
            boolean anders = !m.keySet().equals(beelden.keySet());
            beelden = m;
            if (anders || plek.isEmpty()) deelIn();
            invalidate();
        }
        @Override protected void onSizeChanged(int a, int b, int c, int d) { deelIn(); }

        private void deelIn() {
            plek = new LinkedHashMap<>();
            if (getWidth() == 0) return;
            List<Knop> kaart = new ArrayList<>(), pas = new ArrayList<>(), item = new ArrayList<>();
            Knop lopen = null, einde = null;
            for (Knop k : beelden.keySet()) switch (k.soort) {
                case Knop.LOPEN: lopen = k; break;
                case Knop.EINDE: einde = k; break;
                case Knop.PASSIEF: pas.add(k); break;
                case Knop.ITEM: item.add(k); break;
                default: kaart.add(k);
            }
            float b = getWidth(), h = getHeight(), actie = 150, rij = 128, y = 12;
            float over = h - 24 - actie - (pas.isEmpty() ? 0 : rij) - (item.isEmpty() ? 0 : rij);
            zet(kaart, 12, y, b - 12, y + over - 10, 2.6f); y += over;
            if (!pas.isEmpty()) { zet(pas, 12, y, b - 12, y + rij - 10, 1.7f); y += rij; }
            if (!item.isEmpty()) { zet(item, 12, y, b - 12, y + rij - 10, 1.6f); y += rij; }
            if (lopen != null) zet(java.util.Collections.singletonList(lopen), 12, y, b * .42f, h - 12, 1.8f);
            if (einde != null) zet(java.util.Collections.singletonList(einde), b * .58f, y, b - 12, h - 12, 1.8f);
        }

        /** Een rij knoppen, zo groot als past, in het midden. */
        private void zet(List<Knop> l, float x0, float y0, float x1, float y1, float max) {
            if (l.isEmpty()) return;
            float som = 0, hoog = 0, tussen = 14;
            for (Knop k : l) { som += k.uit.width(); hoog = Math.max(hoog, k.uit.height()); }
            float s = Math.min(max, Math.min((x1 - x0 - tussen * (l.size() - 1)) / som, (y1 - y0) / hoog));
            float x = (x0 + x1 - som * s - tussen * (l.size() - 1)) / 2;
            for (Knop k : l) {
                float w = k.uit.width() * s, hh = k.uit.height() * s, y = (y0 + y1) / 2 + hoog * s / 2 - hh;
                plek.put(k, new RectF(x, y, x + w, y + hh)); x += w + tussen;
            }
        }

        @Override protected void onDraw(Canvas c) {
            c.drawColor(0xFF1B1917);
            for (Map.Entry<Knop, RectF> e : plek.entrySet()) {
                Bitmap m = beelden.get(e.getKey());
                if (m == null) continue;
                c.drawBitmap(m, null, e.getValue(), glad);
                if (e.getKey() == vast) c.drawRoundRect(e.getValue(), 16, 16, ring);
            }
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN: vast = raak(e.getX(), e.getY()); break;
                case MotionEvent.ACTION_UP:
                    if (vast != null && vast == raak(e.getX(), e.getY())) klik(vast, e.getEventTime() - e.getDownTime());
                    vast = null; break;
                case MotionEvent.ACTION_CANCEL: vast = null; break;
                default: return true;
            }
            invalidate();
            return true;
        }
        private Knop raak(float x, float y) {
            for (Map.Entry<Knop, RectF> e : plek.entrySet()) { RectF r = new RectF(e.getValue()); r.inset(-6, -6); if (r.contains(x, y)) return e.getKey(); }
            return null;
        }
    }
}
