package dev.local.freebudscard;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public final class MainActivity extends Activity {
    private TextView status;
    private TextView islandStatus;
    private TextView videoStatus;
    private static final int PICK_VIDEO = 3;
    private final int ink = Color.rgb(23, 34, 30);

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(24), dp(40), dp(24), dp(24));
        root.setBackgroundColor(Color.rgb(250, 252, 251));
        TextView title = label("FreeBuds Card", 28, true);
        root.addView(title);
        TextView intro = label("Fluid Cloud / Dynamic Island и видео-карточка подключения", 14, false);
        intro.setTextColor(Color.rgb(100, 115, 107));
        intro.setPadding(0, dp(6), 0, dp(22));
        root.addView(intro);

        // Dark OLED preview card so halo-free black earbuds & case are clearly visible
        LinearLayout preview = new LinearLayout(this);
        preview.setOrientation(LinearLayout.HORIZONTAL);
        preview.setGravity(android.view.Gravity.CENTER_VERTICAL);
        preview.setPadding(dp(16), dp(16), dp(16), dp(16));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFF0E1110);
        bg.setCornerRadius(dp(26));
        preview.setBackground(bg);

        ImageView image = new ImageView(this);
        image.setImageResource(R.drawable.freebuds_black_earbuds);
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        preview.addView(image, new LinearLayout.LayoutParams(dp(64), dp(72)));

        ImageView caseImage = new ImageView(this);
        caseImage.setImageResource(R.drawable.freebuds_black_case);
        caseImage.setScaleType(ImageView.ScaleType.FIT_CENTER);
        LinearLayout.LayoutParams caseLp = new LinearLayout.LayoutParams(dp(64), dp(72));
        caseLp.leftMargin = dp(4);
        preview.addView(caseImage, caseLp);

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPadding(dp(12), 0, 0, 0);
        TextView nameLabel = label("FreeBuds 5i", 17, true);
        nameLabel.setTextColor(Color.WHITE);
        texts.addView(nameLabel);
        status = label("Не подключены", 13, false);
        status.setTextColor(0xFFB8C7BF);
        status.setPadding(0, dp(5), 0, 0);
        texts.addView(status);
        preview.addView(texts);
        root.addView(preview);

        addButton(root, "1. Выбрать наушники", this::chooseDevice);
        addButton(root, "2. Разрешить Dynamic Island (Fluid Cloud / 流体云)", this::requestLiveIsland);
        addButton(root, "3. Разрешить видео-остров поверх экрана", this::requestOverlay);
        addButton(root, "4. Включить отслеживание", this::startMonitor);
        addButton(root, "Выбрать видео для острова", this::chooseVideo);
        addButton(root, "Настроить область видео", this::editCrop);
        addButton(root, "Убрать видео", this::clearVideo);
        addButton(root, "Показать Dynamic Island (Fluid Cloud)", this::showFluidCloudDemo);
        addButton(root, "Показать видео-остров", this::showVideoCardDemo);
        addButton(root, "Остановить отслеживание", () -> {
            stopService(new Intent(this, MonitorService.class));
            LiveIslandNotifier.cancel(this);
            PopupCard.hide();
            CardState.prefs(this).edit().putBoolean(CardState.CONNECTED, false).putInt(CardState.BATTERY, -1).apply();
            BatteryWidget.refresh(this);
            updateStatus();
        });

        islandStatus = label("", 13, false);
        islandStatus.setTextColor(Color.rgb(70, 90, 80));
        islandStatus.setPadding(0, dp(18), 0, 0);
        root.addView(islandStatus);

        videoStatus = label("", 13, false);
        videoStatus.setTextColor(Color.rgb(100, 115, 107));
        videoStatus.setPadding(0, dp(8), 0, 0);
        root.addView(videoStatus);

        TextView note = label("В системной капсуле Fluid Cloud (ColorOS 17) отображается живой статус подключения и заряд. Видео с плавным появлением наушников в последние 5 секунд раскрывается прямо из выреза камеры. Если ColorOS закрывает приложение, разрешите автозапуск и работу без ограничений батареи.", 12, false);
        note.setTextColor(Color.rgb(100, 115, 107));
        note.setPadding(0, dp(14), 0, 0);
        root.addView(note);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.addView(root);
        setContentView(scroll);
        updateStatus();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (status != null) updateStatus();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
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

    private void showFluidCloudDemo() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 2);
            return;
        }
        if (!LiveIslandNotifier.canPostLiveIsland(this)) {
            message("Включите Fluid Cloud / Живые уведомления для FreeBuds Card в п. 2");
            LiveIslandNotifier.openLiveIslandSettings(this);
            return;
        }
        LiveIslandNotifier.show(this, true);
    }

    private void showVideoCardDemo() {
        PopupCard.show(this, true);
    }

    private void requestLiveIsland() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 2);
            return;
        }
        LiveIslandNotifier.openLiveIslandSettings(this);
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
            message("Сначала выберите видео.");
            return;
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
        if (paired == null || paired.isEmpty()) {
            message("Сначала подключите FreeBuds 5i в настройках Bluetooth.");
            return;
        }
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
        if (Settings.canDrawOverlays(this)) {
            message("Разрешение уже выдано.");
            return;
        }
        Intent intent = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName()));
        startActivity(intent);
    }

    private void startMonitor() {
        if (CardState.prefs(this).getString(CardState.ADDRESS, null) == null) {
            message("Сначала выберите наушники.");
            return;
        }
        if (checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT}, 1);
            return;
        }
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 2);
        }
        startForegroundService(new Intent(this, MonitorService.class));
        message("Отслеживание включено. Переподключите наушники для проверки.");
    }

    private void updateStatus() {
        String selected = CardState.prefs(this).getString(CardState.ADDRESS, null);
        status.setText(selected == null ? "Наушники не выбраны" :
                (CardState.connected(this) ? "Подключены · заряд " + CardState.batteryText(this) : "Выбраны · не подключены"));
        if (islandStatus != null) {
            boolean promoted = LiveIslandNotifier.canPostLiveIsland(this);
            boolean overlay = Settings.canDrawOverlays(this);
            islandStatus.setText("Dynamic Island (Fluid Cloud): " + (promoted ? "включён" : "нужно разрешить (п. 2)")
                    + "\nВидео-остров поверх экрана: " + (overlay ? "разрешён" : "нужно разрешить (п. 3)"));
        }
        if (videoStatus != null) {
            videoStatus.setText(CardState.prefs(this).getString(CardState.VIDEO_URI, null) == null
                    ? "Видео-остров: без видео" : "Видео-остров: своё видео (наушники появляются в последние 5 сек)");
        }
    }

    private void addButton(LinearLayout root, String text, Runnable action) {
        Button button = new Button(this);
        button.setText(text);
        button.setAllCaps(false);
        button.setTextColor(ink);
        button.setTextSize(14);
        button.setPadding(dp(16), dp(12), dp(16), dp(12));
        button.setMinHeight(dp(48));
        button.setMinimumHeight(dp(48));
        GradientDrawable btnBg = new GradientDrawable();
        btnBg.setColor(0xFFE6ECE9);
        btnBg.setCornerRadius(dp(14));
        button.setBackground(btnBg);
        button.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(10);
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
