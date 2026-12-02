package com.steven.voterappel;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class AlarmReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent intent) {
        int i = intent.getIntExtra(Votes.EXTRA_SITE, -1);
        if (i < 0 || i >= Votes.COUNT) return;
        long now = System.currentTimeMillis();

        if (Votes.ACTION_SNOOZE.equals(intent.getAction())) {
            Votes.cancelNotification(c, i);
            Votes.schedule(c, i, Votes.adjustQuiet(c, now + Votes.reminderMin(c) * 60_000L));
            return;
        }

        Votes.prefs(c).edit().putLong("alarm" + i, 0).apply();
        if (!Votes.enabled(c, i)) return;
        if (Votes.nextReady(c, i) > now + 5000 || Votes.inQuiet(c, now)) {
            Votes.ensureScheduled(c, i); // trop tôt ou heures calmes : on replanifie
            return;
        }
        Votes.notifyReady(c, i);
        // Tant que le vote n'est pas fait, on relance régulièrement : aucun vote raté.
        Votes.schedule(c, i, Votes.adjustQuiet(c, now + Votes.reminderMin(c) * 60_000L));
    }
}
