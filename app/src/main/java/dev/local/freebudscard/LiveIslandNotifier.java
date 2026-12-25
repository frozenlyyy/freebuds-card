package dev.local.freebudscard;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.Icon;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;

/**
 * Posts a native Android 16/17 Promoted Ongoing ("Live Updates") notification
 * that ColorOS 16/17 maps directly into the system Fluid Cloud / Dynamic Island.
 */
final class LiveIslandNotifier {
    static final String CHANNEL_ID = "freebuds_live_island";
    static final int NOTIFICATION_ID = 2;
    private static final Handler handler = new Handler(Looper.getMainLooper());
    private static Runnable pendingDemoCancel;

    static boolean canPostLiveIsland(Context context) {
        NotificationManager nm = context.getSystemService(NotificationManager.class);
        if (nm == null) return false;
        if (Build.VERSION.SDK_INT >= 36) {
            return nm.canPostPromotedNotifications();
        }
        return nm.areNotificationsEnabled();
    }

    static void openLiveIslandSettings(Context context) {
        Intent intent;
        if (Build.VERSION.SDK_INT >= 36) {
            intent = new Intent(Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS);
            intent.putExtra(Settings.EXTRA_APP_PACKAGE, context.getPackageName());
        } else {
            intent = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
            intent.putExtra(Settings.EXTRA_APP_PACKAGE, context.getPackageName());
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            context.startActivity(intent);
        } catch (RuntimeException fallback) {
            Intent appSettings = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + context.getPackageName()));
            appSettings.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(appSettings);
        }
    }

    static void show(Context context, boolean demo) {
        post(context, demo, false);
    }

    static void update(Context context) {
        if (CardState.connected(context)) {
            post(context, false, true);
        }
    }

    private static void post(Context context, boolean demo, boolean silentUpdate) {
        Context app = context.getApplicationContext();
        if (Build.VERSION.SDK_INT >= 33
                && app.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        NotificationManager nm = app.getSystemService(NotificationManager.class);
        if (nm == null) return;
        ensureChannel(nm);

        Notification notification = buildNotification(app, demo, silentUpdate, true);
        if (Build.VERSION.SDK_INT >= 36 && !notification.hasPromotableCharacteristics()) {
            // Safe fallback without custom tracker icon in case OEM rejects it
            notification = buildNotification(app, demo, silentUpdate, false);
        }

        nm.notify(NOTIFICATION_ID, notification);

        if (pendingDemoCancel != null) {
            handler.removeCallbacks(pendingDemoCancel);
            pendingDemoCancel = null;
        }
        if (demo && !CardState.connected(app)) {
            pendingDemoCancel = () -> {
                if (!CardState.connected(app)) cancel(app);
            };
            handler.postDelayed(pendingDemoCancel, 12000L);
        }
    }

    private static Notification buildNotification(Context app, boolean demo, boolean silentUpdate, boolean withTrackerIcon) {
        int battery = CardState.battery(app);
        String name = CardState.name(app);
        String batteryText = CardState.batteryText(app);
        boolean hasBattery = battery >= 0 && battery <= 100;
        boolean hasVideo = CardState.prefs(app).getString(CardState.VIDEO_URI, null) != null;

        // Compact single-line subtitle so ColorOS 17 Fluid Cloud never wraps "%" onto a second line
        String text;
        if (demo && !CardState.connected(app)) {
            text = hasBattery ? ("Пример · " + batteryText) : "Пример · подключены";
        } else {
            text = hasBattery ? ("Подключены · " + batteryText) : "Подключены";
        }
        String chipText = hasBattery ? batteryText : "5i";

        Intent tapIntent = new Intent(app, IslandTapReceiver.class);
        tapIntent.setAction(IslandTapReceiver.ACTION_OPEN_CARD);
        PendingIntent tapPending = PendingIntent.getBroadcast(
                app, 101, tapIntent, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

        Intent dismissIntent = new Intent(app, IslandTapReceiver.class);
        dismissIntent.setAction(IslandTapReceiver.ACTION_DISMISS_ISLAND);
        PendingIntent dismissPending = PendingIntent.getBroadcast(
                app, 102, dismissIntent, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

        Notification.Builder builder = new Notification.Builder(app, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_earbuds)
                .setContentTitle(name)
                .setContentText(text)
                .setContentIntent(tapPending)
                .setOngoing(true)
                .setOnlyAlertOnce(silentUpdate)
                .setColorized(false)
                .setCategory(Notification.CATEGORY_STATUS)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .addAction(new Notification.Action.Builder((Icon) null, hasVideo ? "Видео" : "Карточка", tapPending).build())
                .addAction(new Notification.Action.Builder((Icon) null, "Скрыть", dismissPending).build());

        Bitmap largeIcon = loadBitmap(app, R.drawable.freebuds_island_icon);
        if (largeIcon != null) {
            builder.setLargeIcon(largeIcon);
        }

        if (Build.VERSION.SDK_INT >= 36) {
            builder.setShortCriticalText(chipText);
            Bundle extras = new Bundle();
            // Android 16/17 framework extra key (Notification.EXTRA_REQUEST_PROMOTED_ONGOING)
            extras.putBoolean("android.requestPromotedOngoing", true);
            builder.addExtras(extras);

            // Always attach ProgressStyle on API 36+ so ColorOS 17 reliably promotes to Fluid Cloud
            // even before the first Bluetooth battery level broadcast arrives.
            int progressValue = hasBattery ? battery : 100;
            int barColor = !hasBattery ? 0xFF6B7571 : (battery <= 20 ? 0xFFFF453A : 0xFF34C759);
            Notification.ProgressStyle style = new Notification.ProgressStyle()
                    .setStyledByProgress(true)
                    .setProgress(progressValue)
                    .addProgressSegment(new Notification.ProgressStyle.Segment(100).setColor(barColor));

            if (withTrackerIcon) {
                Bitmap trackerBmp = loadBitmap(app, R.drawable.ic_charge_dot);
                if (trackerBmp != null) {
                    style.setProgressTrackerIcon(Icon.createWithBitmap(trackerBmp));
                }
            }
            builder.setStyle(style);
        }

        return builder.build();
    }

    static void cancel(Context context) {
        if (pendingDemoCancel != null) {
            handler.removeCallbacks(pendingDemoCancel);
            pendingDemoCancel = null;
        }
        NotificationManager nm = context.getApplicationContext().getSystemService(NotificationManager.class);
        if (nm != null) nm.cancel(NOTIFICATION_ID);
    }

    private static void ensureChannel(NotificationManager nm) {
        NotificationChannel existing = nm.getNotificationChannel(CHANNEL_ID);
        if (existing != null) return;
        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID, "Dynamic Island (Fluid Cloud)", NotificationManager.IMPORTANCE_HIGH);
        channel.setDescription("Живая капсула подключения FreeBuds 5i в Fluid Cloud");
        channel.setSound(null, null);
        channel.enableVibration(false);
        channel.enableLights(false);
        nm.createNotificationChannel(channel);
    }

    private static Bitmap loadBitmap(Context context, int resId) {
        try {
            return BitmapFactory.decodeResource(context.getResources(), resId);
        } catch (RuntimeException ignored) {
            return null;
        }
    }
}
