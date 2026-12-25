package dev.local.freebudscard;

import android.content.Context;
import android.content.SharedPreferences;

final class CardState {
    static final String PREFS = "card";
    static final String ADDRESS = "address";
    static final String NAME = "name";
    static final String CONNECTED = "connected";
    static final String BATTERY = "battery";
    static final String VIDEO_URI = "video_uri";
    static final String CROP_LEFT = "crop_left";
    static final String CROP_TOP = "crop_top";
    static final String CROP_WIDTH = "crop_width";
    static final String CROP_HEIGHT = "crop_height";

    static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static String name(Context context) {
        return prefs(context).getString(NAME, "FreeBuds 5i");
    }

    static int battery(Context context) {
        return prefs(context).getInt(BATTERY, -1);
    }

    static boolean connected(Context context) {
        return prefs(context).getBoolean(CONNECTED, false);
    }

    static String batteryText(Context context) {
        int value = battery(context);
        return value >= 0 && value <= 100 ? value + "%" : "—";
    }
}
