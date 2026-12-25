package dev.local.freebudscard;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Handles taps on the system Fluid Cloud / Dynamic Island Live Update notification. */
public final class IslandTapReceiver extends BroadcastReceiver {
    static final String ACTION_OPEN_CARD = "dev.local.freebudscard.ACTION_OPEN_CARD";
    static final String ACTION_DISMISS_ISLAND = "dev.local.freebudscard.ACTION_DISMISS_ISLAND";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null) return;
        String action = intent.getAction();
        if (ACTION_OPEN_CARD.equals(action)) {
            PopupCard.show(context, !CardState.connected(context));
        } else if (ACTION_DISMISS_ISLAND.equals(action)) {
            LiveIslandNotifier.cancel(context);
            PopupCard.hide();
        }
    }
}
