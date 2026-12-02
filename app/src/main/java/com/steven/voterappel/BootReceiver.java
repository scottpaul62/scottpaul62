package com.steven.voterappel;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Les alarmes sont effacées au redémarrage : on les reprogramme. */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent intent) {
        for (int i = 0; i < Votes.COUNT; i++) {
            Votes.prefs(c).edit().putLong("alarm" + i, 0).apply();
            if (Votes.enabled(c, i) && Votes.nextReady(c, i) <= System.currentTimeMillis()) {
                Votes.schedule(c, i, Votes.adjustQuiet(c, System.currentTimeMillis() + 30_000L));
            } else {
                Votes.ensureScheduled(c, i);
            }
        }
    }
}
