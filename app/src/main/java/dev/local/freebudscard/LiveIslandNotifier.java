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
 *
 * Note: Android 16+ strictly prohibits custom RemoteViews or VideoViews inside
 * promoted Live Update capsules, so this handles the real system Dynamic Island
 * pill while PopupCard handles the optional full-bleed video reveal anchored
 * around the camera cutout.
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
        Context app = context.getApplicationContext();
        if (Build.VERSION.SDK_INT >= 33
                && app.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        NotificationManager nm = app.getSystemService(NotificationManager.class);
        if (nm == null) return;
        ensureChannel(nm);

        int battery = CardState.battery(app);
        String name = CardState.name(app);
        String batteryText = CardState.batteryText(app);
        boolean hasBattery = battery >= 0 && battery <= 100;

        String title = name;
        String text;
        if (demo && !CardState.connected(app)) {
            text = hasBattery ? ("Пример · заряд " + batteryText) : "Пример · нажмите для видео-острова";
        } else {
            text = hasBattery ? ("Подключены · наушники " + batteryText) : "Подключены · нажмите для карточки";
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
                .setContentTitle(title)
                .setContentText(text)
                .setContentIntent(tapPending)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setColorized(false)
                .setCategory(Notification.CATEGORY_STATUS)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .addAction(new Notification.Action.Builder((Icon) null, "Карточка", tapPending).build())
                .addAction(new Notification.Action.Builder((Icon) null, "Скрыть", dismissPending).build());

        Bitmap largeIcon = loadLargeIcon(app);
        if (largeIcon != null) {
            builder.setLargeIcon(largeIcon);
        }

        if (Build.VERSION.SDK_INT >= 36) {
            builder.setShortCriticalText(chipText);
            Bundle extras = new Bundle();
            // Android 16/17 framework extra key (Notification.EXTRA_REQUEST_PROMOTED_ONGOING)
            extras.putBoolean("android.requestPromotedOngoing", true);
            builder.addExtras(extras);

            if (hasBattery) {
                Notification.ProgressStyle style = new Notification.ProgressStyle()
                        .setStyledByProgress(true)
                        .setProgress(battery)
                        .addProgressSegment(new Notification.ProgressStyle.Segment(100).setColor(0xFF34C759));
                builder.setStyle(style);
            }
        }

        nm.notify(NOTIFICATION_ID, builder.build());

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

    static void update(Context context) {
        if (CardState.connected(context)) {
            show(context, false);
        }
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

    private static Bitmap loadLargeIcon(Context context) {
        try {
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = 4;
            return BitmapFactory.decodeResource(context.getResources(), R.drawable.freebuds_black_earbuds, opts);
        } catch (RuntimeException ignored) {
            return null;
        }
    }
}
