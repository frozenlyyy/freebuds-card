package dev.local.freebudscard;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.bluetooth.BluetoothA2dp;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.os.IBinder;

import java.util.List;

public final class MonitorService extends Service {
    // These AOSP battery strings are SystemApi: ColorOS may suppress them for ordinary apps.
    private static final String BATTERY_ACTION = "android.bluetooth.device.action.BATTERY_LEVEL_CHANGED";
    private static final String BATTERY_EXTRA = "android.bluetooth.device.extra.BATTERY_LEVEL";
    private BluetoothAdapter adapter;
    private BluetoothProfile a2dp;
    private boolean registered;
    private final BluetoothProfile.ServiceListener profileListener = new BluetoothProfile.ServiceListener() {
        @Override
        public void onServiceConnected(int profile, BluetoothProfile proxy) {
            a2dp = proxy;
            if (profile == BluetoothProfile.A2DP) checkCurrentConnection();
        }

        @Override
        public void onServiceDisconnected(int profile) { a2dp = null; }
    };

    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) return;
            BluetoothDevice device = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
            String selected = CardState.prefs(context).getString(CardState.ADDRESS, null);
            if (device == null || selected == null || !selected.equalsIgnoreCase(device.getAddress())) return;
            String action = intent.getAction();
            if (BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED.equals(action)) {
                int state = intent.getIntExtra(BluetoothProfile.EXTRA_STATE, -1);
                if (state == BluetoothProfile.STATE_CONNECTED) {
                    CardState.prefs(context).edit().putBoolean(CardState.CONNECTED, true).apply();
                    BatteryWidget.refresh(context);
                    LiveIslandNotifier.show(context, false);
                    if (CardState.prefs(context).getString(CardState.VIDEO_URI, null) != null) {
                        PopupCard.show(context, false);
                    }
                } else if (state == BluetoothProfile.STATE_DISCONNECTED) {
                    CardState.prefs(context).edit().putBoolean(CardState.CONNECTED, false).putInt(CardState.BATTERY, -1).apply();
                    BatteryWidget.refresh(context);
                    LiveIslandNotifier.cancel(context);
                    PopupCard.hide();
                }
            } else if (BATTERY_ACTION.equals(action)) {
                int level = intent.getIntExtra(BATTERY_EXTRA, -1);
                if (level < 0 || level > 100) level = -1;
                CardState.prefs(context).edit().putInt(CardState.BATTERY, level).apply();
                BatteryWidget.refresh(context);
                if (CardState.connected(context)) {
                    PopupCard.updateBattery(context);
                    LiveIslandNotifier.update(context);
                }
            }
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        NotificationManager notifications = getSystemService(NotificationManager.class);
        notifications.createNotificationChannel(new NotificationChannel("monitor", "Фоновое отслеживание", NotificationManager.IMPORTANCE_LOW));
        Intent launch = new Intent(this, MainActivity.class);
        PendingIntent click = PendingIntent.getActivity(this, 0, launch, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification notification = new Notification.Builder(this, "monitor")
                .setSmallIcon(R.drawable.ic_earbuds)
                .setContentTitle("FreeBuds Card")
                .setContentText("Ожидание подключения наушников")
                .setContentIntent(click).setOngoing(true).build();
        startForeground(1, notification);
        IntentFilter filter = new IntentFilter();
        filter.addAction(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED);
        filter.addAction(BATTERY_ACTION);
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED);
        } else {
            registerReceiver(receiver, filter);
        }
        registered = true;
        BluetoothManager manager = getSystemService(BluetoothManager.class);
        adapter = manager == null ? null : manager.getAdapter();
        if (adapter != null && checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED) {
            adapter.getProfileProxy(this, profileListener, BluetoothProfile.A2DP);
        }
    }

    private void checkCurrentConnection() {
        if (a2dp == null || checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) return;
        String selected = CardState.prefs(this).getString(CardState.ADDRESS, null);
        List<BluetoothDevice> connected = a2dp.getConnectedDevices();
        boolean found = false;
        for (BluetoothDevice device : connected) {
            if (selected != null && selected.equalsIgnoreCase(device.getAddress())) { found = true; break; }
        }
        CardState.prefs(this).edit().putBoolean(CardState.CONNECTED, found)
                .putInt(CardState.BATTERY, found ? CardState.battery(this) : -1).apply();
        BatteryWidget.refresh(this);
        if (found) {
            LiveIslandNotifier.show(this, false);
        } else {
            LiveIslandNotifier.cancel(this);
        }
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) { return START_STICKY; }
    @Override public IBinder onBind(Intent intent) { return null; }

    @Override
    public void onDestroy() {
        if (registered) unregisterReceiver(receiver);
        if (adapter != null && a2dp != null) adapter.closeProfileProxy(BluetoothProfile.A2DP, a2dp);
        LiveIslandNotifier.cancel(this);
        PopupCard.hide();
        CardState.prefs(this).edit().putBoolean(CardState.CONNECTED, false).putInt(CardState.BATTERY, -1).apply();
        BatteryWidget.refresh(this);
        super.onDestroy();
    }
}
