package com.chaiapps.memir;

import android.app.PendingIntent;
import android.content.Intent;
import android.os.Build;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

/** The "🔊 הקרא" button in the quick settings (pull down from the top): reads aloud what was copied last.
 *  Copy works in every app (WhatsApp, Claude, Gemini…), so this works everywhere. */
public class ReadTile extends TileService {
    static final String ACTION = "com.chaiapps.memir.READ_CLIP";

    @Override public void onStartListening() {
        Tile t = getQsTile();
        if (t == null) return;
        t.setState(Tile.STATE_INACTIVE);
        t.setLabel("הקרא");
        if (Build.VERSION.SDK_INT >= 29) t.setSubtitle("את מה שהעתקת");
        t.updateTile();
    }

    @Override public void onClick() {
        Intent i = new Intent(this, MainActivity.class).setAction(ACTION).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                startActivityAndCollapse(PendingIntent.getActivity(this, 7, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
            } else {
                startActivityAndCollapse(i);
            }
        } catch (Exception e) {
            try { startActivity(i); } catch (Exception e2) { }
        }
    }
}
