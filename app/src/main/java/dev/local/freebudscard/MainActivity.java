package dev.local.freebudscard;

import android.Manifest;
import android.app.Activity;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.app.AlertDialog;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public final class MainActivity extends Activity {
    private TextView status;
    private TextView videoStatus;
    private static final int PICK_VIDEO = 3;
    private final int ink = Color.rgb(23, 34, 30);

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(24), dp(40), dp(24), dp(24));
        root.setBackgroundColor(Color.rgb(250, 252, 251));
        TextView title = label("FreeBuds Card", 28, true);
        root.addView(title);
        TextView intro = label("Заряд и всплывающая карточка при подключении", 15, false);
        intro.setTextColor(Color.rgb(100, 115, 107));
        intro.setPadding(0, dp(8), 0, dp(28));
        root.addView(intro);

        LinearLayout preview = new LinearLayout(this);
        preview.setOrientation(LinearLayout.HORIZONTAL);
        preview.setGravity(android.view.Gravity.CENTER_VERTICAL);
        preview.setPadding(dp(16), dp(16), dp(16), dp(16));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.WHITE);
        bg.setCornerRadius(dp(24));
        preview.setBackground(bg);
        ImageView image = new ImageView(this);
        image.setImageResource(R.drawable.freebuds_black_earbuds);
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        preview.addView(image, new LinearLayout.LayoutParams(dp(66), dp(76)));
        ImageView caseImage = new ImageView(this);
        caseImage.setImageResource(R.drawable.freebuds_black_case);
        caseImage.setScaleType(ImageView.ScaleType.FIT_CENTER);
        preview.addView(caseImage, new LinearLayout.LayoutParams(dp(66), dp(76)));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPadding(dp(12), 0, 0, 0);
        texts.addView(label("FreeBuds 5i", 18, true));
        status = label("Не подключены", 14, false);
        status.setTextColor(Color.rgb(100, 115, 107));
        status.setPadding(0, dp(6), 0, 0);
        texts.addView(status);
        preview.addView(texts);
        root.addView(preview);

        addButton(root, "1. Выбрать наушники", this::chooseDevice);
        addButton(root, "2. Разрешить всплывающее окно", this::requestOverlay);
        addButton(root, "3. Включить отслеживание", this::startMonitor);
        addButton(root, "Выбрать видео для карточки", this::chooseVideo);
        addButton(root, "Настроить область видео", this::editCrop);
        addButton(root, "Убрать видео", this::clearVideo);
        addButton(root, "Показать пример карточки", () -> PopupCard.show(this, true));
        addButton(root, "Остановить отслеживание", () -> {
            stopService(new Intent(this, MonitorService.class));
            CardState.prefs(this).edit().putBoolean(CardState.CONNECTED, false).putInt(CardState.BATTERY, -1).apply();
            BatteryWidget.refresh(this);
            updateStatus();
        });
        TextView note = label("На рабочем столе добавьте виджет FreeBuds Card. Если ColorOS закрывает приложение в фоне, разрешите автозапуск и работу без ограничений батареи.", 13, false);
        note.setTextColor(Color.rgb(100, 115, 107));
        note.setPadding(0, dp(24), 0, 0);
        root.addView(note);
        videoStatus = label("", 13, false);
        videoStatus.setTextColor(Color.rgb(100, 115, 107));
        videoStatus.setPadding(0, dp(12), 0, 0);
        root.addView(videoStatus);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.addView(root);
        setContentView(scroll);
        updateStatus();
    }

    @Override protected void onResume() { super.onResume(); if (status != null) updateStatus(); }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != PICK_VIDEO || resultCode != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        try {
            getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            CardState.prefs(this).edit().putString(CardState.VIDEO_URI, uri.toString())
                    .remove(CardState.CROP_LEFT).remove(CardState.CROP_TOP)
                    .remove(CardState.CROP_WIDTH).remove(CardState.CROP_HEIGHT).apply();
            updateStatus();
            startActivity(new Intent(this, VideoCropActivity.class));
        } catch (SecurityException error) {
            message("Нет доступа к видео. Выберите локальный файл через системный проводник.");
        }
    }

    private void chooseVideo() {
        Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        pick.addCategory(Intent.CATEGORY_OPENABLE);
        pick.setType("video/*");
        pick.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(pick, PICK_VIDEO);
    }

    private void editCrop() {
        if (CardState.prefs(this).getString(CardState.VIDEO_URI, null) == null) {
            message("Сначала выберите видео."); return;
        }
        startActivity(new Intent(this, VideoCropActivity.class));
    }

    private void clearVideo() {
        CardState.prefs(this).edit().remove(CardState.VIDEO_URI).remove(CardState.CROP_LEFT)
                .remove(CardState.CROP_TOP).remove(CardState.CROP_WIDTH).remove(CardState.CROP_HEIGHT).apply();
        updateStatus();
    }

    private void chooseDevice() {
        if (checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT}, 1);
            return;
        }
        BluetoothManager manager = getSystemService(BluetoothManager.class);
        BluetoothAdapter adapter = manager == null ? null : manager.getAdapter();
        Set<BluetoothDevice> paired = adapter == null ? null : adapter.getBondedDevices();
        if (paired == null || paired.isEmpty()) { message("Сначала подключите FreeBuds 5i в настройках Bluetooth."); return; }
        List<BluetoothDevice> devices = new ArrayList<>(paired);
        String[] names = new String[devices.size()];
        for (int i = 0; i < devices.size(); i++) {
            String name = devices.get(i).getName();
            names[i] = name == null ? "Bluetooth-устройство " + (i + 1) : name;
        }
        new AlertDialog.Builder(this).setTitle("Выберите FreeBuds 5i").setItems(names, (dialog, selected) -> {
            BluetoothDevice device = devices.get(selected);
            CardState.prefs(this).edit().putString(CardState.ADDRESS, device.getAddress())
                    .putString(CardState.NAME, names[selected]).putBoolean(CardState.CONNECTED, false)
                    .putInt(CardState.BATTERY, -1).apply();
            BatteryWidget.refresh(this);
            updateStatus();
        }).show();
    }

    private void requestOverlay() {
        if (Settings.canDrawOverlays(this)) { message("Разрешение уже выдано."); return; }
        Intent intent = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName()));
        startActivity(intent);
    }

    private void startMonitor() {
        if (CardState.prefs(this).getString(CardState.ADDRESS, null) == null) {
            message("Сначала выберите наушники."); return;
        }
        if (checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT}, 1); return;
        }
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 2);
        }
        startForegroundService(new Intent(this, MonitorService.class));
        message("Отслеживание включено. Теперь переподключите наушники для проверки.");
    }

    private void updateStatus() {
        String selected = CardState.prefs(this).getString(CardState.ADDRESS, null);
        status.setText(selected == null ? "Наушники не выбраны" :
                (CardState.connected(this) ? "Подключены · заряд " + CardState.batteryText(this) : "Выбраны · не подключены"));
        if (videoStatus != null) videoStatus.setText(CardState.prefs(this).getString(CardState.VIDEO_URI, null) == null
                ? "Фон карточки: без видео" : "Фон карточки: своё видео");
    }

    private void addButton(LinearLayout root, String text, Runnable action) {
        Button button = new Button(this);
        button.setText(text);
        button.setAllCaps(false);
        button.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, dp(52));
        params.topMargin = dp(12);
        root.addView(button, params);
    }

    private TextView label(String text, int sp, boolean bold) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(sp);
        view.setTextColor(ink);
        if (bold) view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return view;
    }

    private void message(String text) { android.widget.Toast.makeText(this, text, android.widget.Toast.LENGTH_LONG).show(); }
    private int dp(float value) { return Math.round(value * getResources().getDisplayMetrics().density); }
}
