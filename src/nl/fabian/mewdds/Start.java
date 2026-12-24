package nl.fabian.mewdds;

import android.app.Activity;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Start Mewgenics in GameNative; legt eerst uit hoe het onderste scherm aan gaat als dat nog uit staat. */
public class Start extends Activity {
    static final int MEWGENICS = 686060;
    private final Handler h = new Handler(Looper.getMainLooper());
    private int pogingen;

    @Override protected void onResume() {
        super.onResume();
        h.removeCallbacksAndMessages(null); pogingen = 0; wacht();
    }

    @Override protected void onPause() { h.removeCallbacksAndMessages(null); super.onPause(); }

    /** Vlak na een update of herstart staat de dienst wel aan, maar is Android hem nog aan het starten. */
    private void wacht() {
        if (Balk.dienst != null) { speel(); return; }
        String aan = Settings.Secure.getString(getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (aan != null && aan.contains(getPackageName() + "/") && pogingen++ < 25) { h.postDelayed(this::wacht, 200); return; }
        uitleg();
    }

    private void uitleg() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setGravity(Gravity.CENTER);
        l.setPadding(60, 40, 60, 40);
        TextView t = new TextView(this);
        t.setTextSize(20);
        t.setText("Het onderste scherm staat nog uit.\n\nZet \"Mewgenics onderscherm\" aan bij Toegankelijkheid. "
                + "Dat is nodig om de onderbalk van het spel te tonen en je tikken door te geven.\n");
        l.addView(t);
        Button aan = new Button(this);
        aan.setText("Toegankelijkheid openen");
        aan.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        l.addView(aan);
        Button zonder = new Button(this);
        zonder.setText("Spelen zonder onderste scherm");
        zonder.setOnClickListener(v -> speel());
        l.addView(zonder);
        setContentView(l);
    }

    private void speel() {
        Balk.gestart = true;
        Intent i = new Intent("app.gamenative.LAUNCH_GAME")
                .setClassName("app.gamenative", "app.gamenative.MainActivity")
                .putExtra("app_id", MEWGENICS).putExtra("game_source", "STEAM")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try { startActivity(i); finish(); }
        catch (RuntimeException e) {
            TextView t = new TextView(this);
            t.setTextSize(20); t.setPadding(60, 60, 60, 60);
            t.setText("GameNative kon niet worden gestart: " + e.getMessage());
            setContentView(t);
        }
    }
}
