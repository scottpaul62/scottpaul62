package com.steven.voterappel;

import android.Manifest;
import android.app.Activity;
import android.app.AlarmManager;
import android.app.AlertDialog;
import android.app.NotificationManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class MainActivity extends Activity {
    private static final int BG = 0xFF161013, CARD = 0xFF231B1F, BORDER = 0xFF3A2E33,
            GOLD = 0xFFF5C023, GOLD_DARK = 0xFFB8860B, TEXT = 0xFFE8E0E3, MUTED = 0xFF9A8F94,
            GREEN = 0xFF4CD964, RED_BADGE = 0xFF5A1A1A;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final TextView[] status = new TextView[Votes.COUNT];
    private final TextView[] detail = new TextView[Votes.COUNT];
    private final Button[] voteBtn = new Button[Votes.COUNT];
    private final SimpleDateFormat hm = new SimpleDateFormat("HH:mm", Locale.FRANCE);

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            refresh();
            handler.postDelayed(this, 1000);
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        Votes.createChannel(this);
        if (Build.VERSION.SDK_INT >= 33 &&
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        for (int i = 0; i < Votes.COUNT; i++) Votes.ensureScheduled(this, i);
        buildUi();
        handler.post(tick);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(tick);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        buildUi();
    }

    // ---------------- UI ----------------
    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BG);
        scroll.setFillViewport(true);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(28), dp(18), dp(28));
        scroll.addView(root);

        TextView title = text("Votez et Gagnez", 28, GOLD, true);
        title.setGravity(Gravity.CENTER);
        root.addView(title);
        TextView sub = text("Pseudo : " + Votes.pseudo(this), 15, MUTED, false);
        sub.setGravity(Gravity.CENTER);
        sub.setPadding(0, dp(4), 0, dp(18));
        root.addView(sub);

        addWarnings(root);

        for (int i = 0; i < Votes.COUNT; i++) root.addView(siteCard(i));

        Button settings = smallButton("⚙  Réglages généraux");
        settings.setOnClickListener(v -> globalDialog());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(48));
        lp.topMargin = dp(6);
        root.addView(settings, lp);

        TextView help = text("Touche VOTER : le pseudo est copié, le site s'ouvre et le minuteur démarre. "
                + "Tu seras alerté (écran allumé) dès que tu peux revoter, puis relancé toutes les "
                + Votes.reminderMin(this) + " min tant que ce n'est pas fait.\n\n"
                + "Captcha raté ? Touche « Raté ». Tu as voté ailleurs ? « Synchro » et recopie le "
                + "minuteur affiché sur le site du serveur (ex. 01:06:47).", 13, MUTED, false);
        help.setPadding(dp(4), dp(18), dp(4), 0);
        root.addView(help);

        setContentView(scroll);
        refresh();
    }

    private View siteCard(int i) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(18), dp(16), dp(18), dp(16));
        card.setBackground(rounded(CARD, BORDER, 18));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(14);
        card.setLayoutParams(lp);

        String cd = formatCooldown(Votes.cooldownMin(this, i));
        TextView t = text(Votes.name(this, i) + " • " + cd, 20, GOLD, true);
        card.addView(t);
        TextView host = text(Uri.parse(Votes.url(this, i)).getHost()
                + (Votes.enabled(this, i) ? "" : "   (alertes désactivées)"), 13, MUTED, false);
        card.addView(host);

        status[i] = text("", 26, TEXT, true);
        status[i].setPadding(0, dp(10), 0, 0);
        card.addView(status[i]);
        detail[i] = text("", 13, MUTED, false);
        detail[i].setPadding(0, 0, 0, dp(12));
        card.addView(detail[i]);

        voteBtn[i] = new Button(this);
        voteBtn[i].setText("VOTER");
        voteBtn[i].setTextSize(18);
        voteBtn[i].setTypeface(Typeface.DEFAULT_BOLD);
        voteBtn[i].setAllCaps(false);
        voteBtn[i].setOnClickListener(v -> Votes.openVote(this, i));
        card.addView(voteBtn[i], new LinearLayout.LayoutParams(-1, dp(56)));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(8), 0, 0);
        Button sync = smallButton("⏱ Synchro");
        sync.setOnClickListener(v -> syncDialog(i));
        Button raté = smallButton("↺ Raté");
        raté.setOnClickListener(v -> {
            Votes.reset(this, i);
            Toast.makeText(this, "Remis à « prêt »", Toast.LENGTH_SHORT).show();
            refresh();
        });
        Button edit = smallButton("✎ Lien");
        edit.setOnClickListener(v -> siteDialog(i));
        row.addView(sync, weighted());
        row.addView(raté, weighted());
        row.addView(edit, weighted());
        card.addView(row);
        return card;
    }

    private void refresh() {
        long now = System.currentTimeMillis();
        for (int i = 0; i < Votes.COUNT; i++) {
            if (status[i] == null) continue;
            long left = Votes.nextReady(this, i) - now;
            boolean ready = left <= 0;
            if (ready) {
                status[i].setText("✅ PRÊT À VOTER");
                status[i].setTextColor(GREEN);
                voteBtn[i].setBackground(rounded(GOLD, GOLD_DARK, 14));
                voteBtn[i].setTextColor(0xFF2A1A05);
            } else {
                status[i].setText("⏳ " + hms(left));
                status[i].setTextColor(TEXT);
                voteBtn[i].setBackground(rounded(0xFF4A3B22, 0xFF5E4A2A, 14));
                voteBtn[i].setTextColor(0xFFCDBB8A);
            }
            StringBuilder sb = new StringBuilder();
            long alarm = Votes.alarmAt(this, i);
            if (!Votes.enabled(this, i)) sb.append("Alertes coupées");
            else if (alarm > 0) sb.append(ready ? "Prochain rappel à " : "Alerte à ").append(hm.format(new Date(alarm)));
            long last = Votes.lastVote(this, i);
            if (last > 0) sb.append("  •  Dernier vote ").append(hm.format(new Date(last)));
            detail[i].setText(sb.toString());
        }
    }

    private void addWarnings(LinearLayout root) {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (!nm.areNotificationsEnabled()) {
            root.addView(warning("Les notifications sont bloquées : tu ne seras pas alerté.", "Autoriser", v -> {
                startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()));
            }));
        }
        if (Build.VERSION.SDK_INT >= 31) {
            AlarmManager am = getSystemService(AlarmManager.class);
            if (!am.canScheduleExactAlarms()) {
                root.addView(warning("Alarmes précises désactivées : les alertes peuvent avoir du retard.", "Activer", v ->
                        startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                                Uri.parse("package:" + getPackageName())))));
            }
        }
        PowerManager pm = getSystemService(PowerManager.class);
        if (!pm.isIgnoringBatteryOptimizations(getPackageName())) {
            root.addView(warning("Recommandé (Samsung) : retire l'optimisation batterie pour ne jamais rater une alerte.",
                    "Régler", v -> {
                        try {
                            startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                    Uri.parse("package:" + getPackageName())));
                        } catch (Exception e) {
                            startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
                        }
                    }));
        }
    }

    private View warning(String msg, String action, View.OnClickListener l) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.HORIZONTAL);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setPadding(dp(14), dp(10), dp(10), dp(10));
        box.setBackground(rounded(RED_BADGE, 0xFF7A2A2A, 12));
        TextView t = text(msg, 13, TEXT, false);
        box.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        Button b = smallButton(action);
        b.setOnClickListener(l);
        box.addView(b, new LinearLayout.LayoutParams(-2, dp(40)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(12);
        box.setLayoutParams(lp);
        return box;
    }

    // ---------------- Dialogues ----------------
    private void syncDialog(int i) {
        EditText in = field("01:06:47", "", InputType.TYPE_CLASS_DATETIME | InputType.TYPE_DATETIME_VARIATION_TIME);
        LinearLayout box = form();
        box.addView(label("Recopie le minuteur affiché à côté de « " + Votes.name(this, i)
                + " » sur la page de vote du serveur (HH:MM:SS, ou juste des minutes)."));
        box.addView(in);
        dialog("Synchroniser " + Votes.name(this, i), box, () -> {
            long ms = parseDuration(in.getText().toString());
            if (ms < 0) {
                Toast.makeText(this, "Format invalide. Exemple : 01:06:47", Toast.LENGTH_LONG).show();
                return;
            }
            Votes.setRemaining(this, i, ms);
            buildUi();
        });
    }

    private void siteDialog(int i) {
        LinearLayout box = form();
        EditText name = field("Nom", Votes.name(this, i), InputType.TYPE_CLASS_TEXT);
        EditText url = field("https://…", Votes.url(this, i), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        EditText cd = field("minutes", String.valueOf(Votes.cooldownMin(this, i)), InputType.TYPE_CLASS_NUMBER);
        CheckBox on = new CheckBox(this);
        on.setText("Alertes activées pour ce site");
        on.setTextColor(TEXT);
        on.setChecked(Votes.enabled(this, i));
        box.addView(label("Nom"));
        box.addView(name);
        box.addView(label("Lien de la page de vote (astuce : dans l'historique Chrome, appui long → Copier le lien)"));
        box.addView(url);
        box.addView(label("Délai entre deux votes (minutes)"));
        box.addView(cd);
        box.addView(on);
        dialog("Réglages " + Votes.name(this, i), box, () -> {
            String u = url.getText().toString().trim();
            if (!u.startsWith("http")) u = "https://" + u;
            int minutes = parseInt(cd.getText().toString(), Votes.cooldownMin(this, i));
            Votes.saveSite(this, i, name.getText().toString().trim(), u, Math.max(1, minutes), on.isChecked());
            buildUi();
        });
    }

    private void globalDialog() {
        LinearLayout box = form();
        EditText pseudo = field("Pseudo", Votes.pseudo(this), InputType.TYPE_CLASS_TEXT);
        EditText rem = field("minutes", String.valueOf(Votes.reminderMin(this)), InputType.TYPE_CLASS_NUMBER);
        EditText margin = field("secondes", String.valueOf(Votes.marginSec(this)), InputType.TYPE_CLASS_NUMBER);
        CheckBox quiet = new CheckBox(this);
        quiet.setText("Heures calmes (pas d'alerte la nuit)");
        quiet.setTextColor(TEXT);
        quiet.setChecked(Votes.quietOn(this));
        EditText qs = field("début (h)", String.valueOf(Votes.quietStart(this)), InputType.TYPE_CLASS_NUMBER);
        EditText qe = field("fin (h)", String.valueOf(Votes.quietEnd(this)), InputType.TYPE_CLASS_NUMBER);
        box.addView(label("Pseudo Minecraft (copié à chaque vote)"));
        box.addView(pseudo);
        box.addView(label("Relance si pas voté (minutes)"));
        box.addView(rem);
        box.addView(label("Marge de sécurité ajoutée au délai (secondes)"));
        box.addView(margin);
        box.addView(quiet);
        box.addView(label("Heure de début → heure de fin (0-23)"));
        box.addView(qs);
        box.addView(qe);
        dialog("Réglages généraux", box, () -> {
            Votes.saveGlobal(this,
                    pseudo.getText().toString().trim(),
                    Math.max(1, parseInt(rem.getText().toString(), 10)),
                    Math.max(0, parseInt(margin.getText().toString(), 60)),
                    quiet.isChecked(),
                    clampHour(parseInt(qs.getText().toString(), 0)),
                    clampHour(parseInt(qe.getText().toString(), 8)));
            buildUi();
        });
    }

    private void dialog(String title, View content, Runnable onOk) {
        ScrollView sv = new ScrollView(this);
        sv.addView(content);
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(title)
                .setView(sv)
                .setPositiveButton("OK", (d, w) -> onOk.run())
                .setNegativeButton("Annuler", null)
                .show();
    }

    // ---------------- Helpers ----------------
    /** "01:06:47" → ms ; "38:38" → 38 min 38 s ; "45" → 45 min. -1 si invalide. */
    static long parseDuration(String s) {
        s = s.trim();
        boolean hours = s.matches(".*[hH].*");
        s = s.replaceAll("[hH]", ":").replaceAll("[mM ]", ":");
        if (s.endsWith(":")) s = s + "0";
        if (s.isEmpty()) return -1;
        String[] p = s.split("[:.]+");
        if (hours && p.length == 2) p = new String[]{p[0], p[1], "0"};
        try {
            long h = 0, m, sec = 0;
            if (p.length == 3) { h = Long.parseLong(p[0]); m = Long.parseLong(p[1]); sec = Long.parseLong(p[2]); }
            else if (p.length == 2) { m = Long.parseLong(p[0]); sec = Long.parseLong(p[1]); }
            else if (p.length == 1) { m = Long.parseLong(p[0]); }
            else return -1;
            return ((h * 60 + m) * 60 + sec) * 1000L;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private static String hms(long ms) {
        long s = (ms + 999) / 1000;
        return String.format(Locale.FRANCE, "%02d:%02d:%02d", s / 3600, (s / 60) % 60, s % 60);
    }

    private static String formatCooldown(int min) {
        int h = min / 60, m = min % 60;
        if (h == 0) return m + "MIN";
        return m == 0 ? h + "H" : h + "H" + String.format(Locale.FRANCE, "%02d", m);
    }

    private static int parseInt(String s, int def) {
        try { return Integer.parseInt(s.trim()); } catch (Exception e) { return def; }
    }

    private static int clampHour(int h) { return Math.max(0, Math.min(23, h)); }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private TextView text(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private TextView label(String s) {
        TextView t = text(s, 13, MUTED, false);
        t.setPadding(0, dp(10), 0, dp(2));
        return t;
    }

    private EditText field(String hint, String value, int type) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setText(value);
        e.setInputType(type);
        e.setTextColor(TEXT);
        e.setHintTextColor(MUTED);
        e.setSingleLine(true);
        return e;
    }

    private LinearLayout form() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(22), dp(6), dp(22), dp(6));
        return box;
    }

    private Button smallButton(String label) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(14);
        b.setTextColor(GOLD);
        b.setBackground(rounded(0xFF2E2328, BORDER, 12));
        return b;
    }

    private LinearLayout.LayoutParams weighted() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(44), 1);
        lp.setMargins(dp(3), 0, dp(3), 0);
        return lp;
    }

    private GradientDrawable rounded(int fill, int stroke, int radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(radiusDp));
        g.setStroke(dp(1), stroke);
        return g;
    }
}
