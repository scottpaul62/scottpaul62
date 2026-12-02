package com.steven.voterappel;

import android.app.Activity;
import android.os.Bundle;

/** Lancée par la notification : copie le pseudo, lance le minuteur et ouvre le site. */
public class VoteActivity extends Activity {
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        int i = getIntent().getIntExtra(Votes.EXTRA_SITE, -1);
        if (i >= 0 && i < Votes.COUNT) Votes.openVote(this, i);
        finish();
    }
}
