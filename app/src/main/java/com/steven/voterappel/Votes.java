package com.steven.voterappel;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.AudioAttributes;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.PowerManager;
import android.widget.Toast;

import java.util.Calendar;

/** Toute la logique : réglages, minuteurs de vote, alarmes et notifications. */
public final class Votes {
    private Votes() {}

    public static final int COUNT = 2;
    public static final String CHANNEL = "vote_ready";
    public static final String EXTRA_SITE = "site";
    public static final String ACTION_FIRE = "com.steven.voterappel.FIRE";
    public static final String ACTION_SNOOZE = "com.steven.voterappel.SNOOZE";

    private static final String[] DEF_NAME = {"Site N°1", "Site N°2"};
    private static final String[] DEF_URL = {"https://serveur-minecraft.com/", "https://serveur-prive.net/"};
    private static final int[] DEF_COOLDOWN_MIN = {90, 180};

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("votes", Context.MODE_PRIVATE);
    }

    // ---------- Réglages ----------
    public static String name(Context c, int i) { return prefs(c).getString("name" + i, DEF_NAME[i]); }
    public static String url(Context c, int i) { return prefs(c).getString("url" + i, DEF_URL[i]); }
    public static int cooldownMin(Context c, int i) { return prefs(c).getInt("cd" + i, DEF_COOLDOWN_MIN[i]); }
    public static boolean enabled(Context c, int i) { return prefs(c).getBoolean("on" + i, true); }
    public static long nextReady(Context c, int i) { return prefs(c).getLong("next" + i, 0); }
    public static long lastVote(Context c, int i) { return prefs(c).getLong("last" + i, 0); }
    public static long alarmAt(Context c, int i) { return prefs(c).getLong("alarm" + i, 0); }

    public static String pseudo(Context c) { return prefs(c).getString("pseudo", "StevenO2LP"); }
    /** Rappel répété tant que le vote n'est pas fait. */
    public static int reminderMin(Context c) { return prefs(c).getInt("reminder", 10); }
    /** Marge ajoutée au délai pour ne jamais arriver trop tôt (le vote réel se fait après le captcha). */
    public static int marginSec(Context c) { return prefs(c).getInt("margin", 60); }
    public static boolean quietOn(Context c) { return prefs(c).getBoolean("quiet", false); }
    public static int quietStart(Context c) { return prefs(c).getInt("qstart", 0); }
    public static int quietEnd(Context c) { return prefs(c).getInt("qend", 8); }

    public static void saveSite(Context c, int i, String name, String url, int cdMin, boolean on) {
        prefs(c).edit().putString("name" + i, name).putString("url" + i, url)
                .putInt("cd" + i, cdMin).putBoolean("on" + i, on).apply();
        ensureScheduled(c, i);
    }

    public static void saveGlobal(Context c, String pseudo, int reminder, int margin,
                                  boolean quiet, int qStart, int qEnd) {
        prefs(c).edit().putString("pseudo", pseudo).putInt("reminder", reminder)
                .putInt("margin", margin).putBoolean("quiet", quiet)
                .putInt("qstart", qStart).putInt("qend", qEnd).apply();
        for (int i = 0; i < COUNT; i++) ensureScheduled(c, i);
    }

    // ---------- Actions ----------
    /** Copie le pseudo, démarre le minuteur et ouvre le site de vote. */
    public static void openVote(Context c, int i) {
        ClipboardManager cm = (ClipboardManager) c.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("pseudo", pseudo(c)));
        markVoted(c, i);
        try {
            Intent view = new Intent(Intent.ACTION_VIEW, Uri.parse(url(c, i)));
            view.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(view);
            Toast.makeText(c, "Pseudo " + pseudo(c) + " copié — colle-le sur le site", Toast.LENGTH_LONG).show();
        } catch (ActivityNotFoundException e) {
            Toast.makeText(c, "Lien invalide : " + url(c, i), Toast.LENGTH_LONG).show();
        }
    }

    public static void markVoted(Context c, int i) {
        long now = System.currentTimeMillis();
        prefs(c).edit().putLong("last" + i, now)
                .putLong("next" + i, now + cooldownMin(c, i) * 60_000L + marginSec(c) * 1000L)
                .putLong("alarm" + i, 0).apply();
        cancelNotification(c, i);
        ensureScheduled(c, i);
    }

    /** Synchronise avec le minuteur affiché sur le site du serveur (ex. 01:06:47). */
    public static void setRemaining(Context c, int i, long remainingMs) {
        long now = System.currentTimeMillis();
        prefs(c).edit().putLong("next" + i, now + remainingMs + marginSec(c) * 1000L)
                .putLong("alarm" + i, 0).apply();
        if (remainingMs > 0) cancelNotification(c, i);
        ensureScheduled(c, i);
    }

    /** Vote raté (captcha, etc.) : le site redevient « prêt ». */
    public static void reset(Context c, int i) {
        prefs(c).edit().putLong("next" + i, 0).putLong("alarm" + i, 0).apply();
        ensureScheduled(c, i);
    }

    // ---------- Planification ----------
    public static void ensureScheduled(Context c, int i) {
        if (!enabled(c, i)) {
            cancelAlarm(c, i);
            cancelNotification(c, i);
            return;
        }
        long now = System.currentTimeMillis();
        long next = nextReady(c, i);
        long pending = alarmAt(c, i);
        long target;
        if (next > now) target = next;
        else if (pending > now) target = pending;
        else target = now + reminderMin(c) * 60_000L;
        schedule(c, i, adjustQuiet(c, target));
    }

    static void schedule(Context c, int i, long at) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        PendingIntent pi = alarmIntent(c, i);
        boolean exact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms();
        if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
        prefs(c).edit().putLong("alarm" + i, at).apply();
    }

    static void cancelAlarm(Context c, int i) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        am.cancel(alarmIntent(c, i));
        prefs(c).edit().putLong("alarm" + i, 0).apply();
    }

    private static PendingIntent alarmIntent(Context c, int i) {
        Intent in = new Intent(c, AlarmReceiver.class).setAction(ACTION_FIRE).putExtra(EXTRA_SITE, i);
        return PendingIntent.getBroadcast(c, 100 + i, in,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static boolean inQuiet(Context c, long t) {
        if (!quietOn(c)) return false;
        int s = quietStart(c), e = quietEnd(c);
        if (s == e) return false;
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(t);
        int h = cal.get(Calendar.HOUR_OF_DAY);
        return s < e ? (h >= s && h < e) : (h >= s || h < e);
    }

    /** Si l'heure tombe pendant les heures calmes, décale à la fin de celles-ci. */
    static long adjustQuiet(Context c, long t) {
        if (!inQuiet(c, t)) return t;
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(t);
        cal.set(Calendar.HOUR_OF_DAY, quietEnd(c));
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        if (cal.getTimeInMillis() <= t) cal.add(Calendar.DAY_OF_MONTH, 1);
        return cal.getTimeInMillis();
    }

    // ---------- Notification ----------
    static void createChannel(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        NotificationChannel ch = new NotificationChannel(CHANNEL, "Vote disponible",
                NotificationManager.IMPORTANCE_HIGH);
        ch.setDescription("Prévient quand tu peux revoter");
        ch.enableVibration(true);
        ch.setVibrationPattern(new long[]{0, 300, 150, 300});
        ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        ch.setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).build());
        nm.createNotificationChannel(ch);
    }

    static void notifyReady(Context c, int i) {
        createChannel(c);
        Intent vote = new Intent(c, VoteActivity.class).putExtra(EXTRA_SITE, i)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_HISTORY);
        PendingIntent votePi = PendingIntent.getActivity(c, 200 + i, vote,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Intent snooze = new Intent(c, AlarmReceiver.class).setAction(ACTION_SNOOZE).putExtra(EXTRA_SITE, i);
        PendingIntent snoozePi = PendingIntent.getBroadcast(c, 300 + i, snooze,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification n = new Notification.Builder(c, CHANNEL)
                .setSmallIcon(R.drawable.ic_vote)
                .setColor(0xFFF5C023)
                .setContentTitle("🗳️ Va voter ! " + name(c, i))
                .setContentText("Ton vote est dispo. Touche pour voter (" + pseudo(c) + ")")
                .setCategory(Notification.CATEGORY_REMINDER)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setContentIntent(votePi)
                .setAutoCancel(true)
                .addAction(new Notification.Action.Builder(null, "VOTER", votePi).build())
                .addAction(new Notification.Action.Builder(null,
                        "Dans " + reminderMin(c) + " min", snoozePi).build())
                .build();
        c.getSystemService(NotificationManager.class).notify(1 + i, n);
        wakeScreen(c);
    }

    static void cancelNotification(Context c, int i) {
        c.getSystemService(NotificationManager.class).cancel(1 + i);
    }

    /** Allume l'écran quelques secondes (sans sonnerie de réveil). */
    @SuppressWarnings("deprecation")
    static void wakeScreen(Context c) {
        PowerManager pm = (PowerManager) c.getSystemService(Context.POWER_SERVICE);
        if (pm == null || pm.isInteractive()) return;
        PowerManager.WakeLock wl = pm.newWakeLock(PowerManager.SCREEN_BRIGHT_WAKE_LOCK
                | PowerManager.ACQUIRE_CAUSES_WAKEUP | PowerManager.ON_AFTER_RELEASE, "voterappel:wake");
        wl.acquire(8000);
    }
}
