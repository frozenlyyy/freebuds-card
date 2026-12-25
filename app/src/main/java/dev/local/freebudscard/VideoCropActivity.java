package dev.local.freebudscard;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

/** Lets the user drag and resize the exact rectangle displayed in the popup. */
public final class VideoCropActivity extends Activity {
    private CropSelectionView selector;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        String saved = CardState.prefs(this).getString(CardState.VIDEO_URI, null);
        if (saved == null) { finish(); return; }
        Bitmap frame = readFrame(Uri.parse(saved));
        if (frame == null) {
            Toast.makeText(this, "Не удалось открыть кадр видео. Выберите другой файл.", Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(28), dp(20), dp(20));
        root.setBackgroundColor(0xFF111614);
        TextView title = text("Область видео", 23, Color.WHITE);
        root.addView(title);
        TextView hint = text("Перетащите рамку на нужное место. Ползунок меняет размер видимой области.", 14, 0xFFBEC9C3);
        hint.setPadding(0, dp(9), 0, dp(18));
        root.addView(hint);

        selector = new CropSelectionView(this);
        selector.setFrame(frame);
        float left = CardState.prefs(this).getFloat(CardState.CROP_LEFT, 0f);
        float top = CardState.prefs(this).getFloat(CardState.CROP_TOP, 0f);
        float width = CardState.prefs(this).getFloat(CardState.CROP_WIDTH, 0f);
        float height = CardState.prefs(this).getFloat(CardState.CROP_HEIGHT, 0f);
        if (width > 0f && height > 0f) selector.setNormalizedCrop(left, top, width, height);
        root.addView(selector, new LinearLayout.LayoutParams(-1, 0, 1f));

        TextView zoom = text("Масштаб", 14, Color.WHITE);
        zoom.setPadding(0, dp(18), 0, 0);
        root.addView(zoom);
        SeekBar slider = new SeekBar(this);
        slider.setMax(100);
        if (width > 0f) {
            float maxWidth = Math.min(frame.getWidth(), frame.getHeight() * CropSelectionView.ASPECT);
            slider.setProgress(Math.max(0, Math.min(100,
                    Math.round((1f - width * frame.getWidth() / maxWidth) / 0.65f * 100f))));
        }
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int value, boolean fromUser) {
                if (fromUser) selector.setZoom(value);
            }
            @Override public void onStartTrackingTouch(SeekBar bar) { }
            @Override public void onStopTrackingTouch(SeekBar bar) { }
        });
        root.addView(slider);

        Button save = new Button(this);
        save.setText("Сохранить кадр");
        save.setAllCaps(false);
        save.setOnClickListener(v -> {
            float[] crop = selector.normalizedCrop();
            CardState.prefs(this).edit()
                    .putFloat(CardState.CROP_LEFT, crop[0]).putFloat(CardState.CROP_TOP, crop[1])
                    .putFloat(CardState.CROP_WIDTH, crop[2]).putFloat(CardState.CROP_HEIGHT, crop[3]).apply();
            finish();
        });
        LinearLayout.LayoutParams saveParams = new LinearLayout.LayoutParams(-1, dp(52));
        saveParams.gravity = Gravity.CENTER_HORIZONTAL;
        saveParams.topMargin = dp(12);
        root.addView(save, saveParams);
        setContentView(root);
    }

    private Bitmap readFrame(Uri uri) {
        MediaMetadataRetriever retriever = new MediaMetadataRetriever();
        try {
            retriever.setDataSource(this, uri);
            int width = Integer.parseInt(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH));
            int height = Integer.parseInt(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT));
            float scale = Math.min(1f, 900f / Math.max(width, height));
            Bitmap frame = retriever.getScaledFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    Math.max(1, Math.round(width * scale)), Math.max(1, Math.round(height * scale)));
            if (frame == null) frame = retriever.getFrameAtTime(1_000_000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
            return frame;
        } catch (RuntimeException error) {
            return null;
        } finally {
            try { retriever.release(); } catch (RuntimeException ignored) { }
        }
    }

    private TextView text(String value, int size, int color) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        return view;
    }

    private int dp(float value) { return Math.round(value * getResources().getDisplayMetrics().density); }
}
