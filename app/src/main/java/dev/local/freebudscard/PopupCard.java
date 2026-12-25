package dev.local.freebudscard;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

final class PopupCard {
    private static View active;
    private static TextView batteryText;
    private static VideoBackgroundView video;
    private static WindowManager window;
    private static final Handler handler = new Handler(Looper.getMainLooper());

    static void show(Context context, boolean demo) {
        handler.post(() -> {
            Context app = context.getApplicationContext();
            if (!Settings.canDrawOverlays(app)) {
                if (demo) Toast.makeText(context, "Сначала разрешите всплывающее окно", Toast.LENGTH_LONG).show();
                return;
            }
            dismiss();
            window = (WindowManager) app.getSystemService(Context.WINDOW_SERVICE);
            FrameLayout card = new FrameLayout(app);
            card.setElevation(dp(app, 16));
            GradientDrawable background = new GradientDrawable();
            background.setColor(0xFF171D1B);
            background.setCornerRadius(dp(app, 26));
            card.setBackground(background);
            card.setClipToOutline(true);

            if (CardState.prefs(app).getString(CardState.VIDEO_URI, null) != null) {
                video = new VideoBackgroundView(app);
                card.addView(video, new FrameLayout.LayoutParams(-1, -1));
                View shade = new View(app);
                shade.setBackgroundColor(0x66000000);
                card.addView(shade, new FrameLayout.LayoutParams(-1, -1));
            }

            LinearLayout content = new LinearLayout(app);
            content.setOrientation(LinearLayout.VERTICAL);
            content.setPadding(dp(app, 15), dp(app, 12), dp(app, 15), dp(app, 13));
            card.addView(content, new FrameLayout.LayoutParams(-1, -1));

            TextView title = text(app, CardState.name(app), 15, Color.WHITE, true);
            title.setMaxLines(1);
            title.setEllipsize(TextUtils.TruncateAt.END);
            content.addView(title);
            TextView state = text(app, demo && !CardState.connected(app) ? "Пример карточки" : "Подключены", 11,
                    0xFFDCE6E0, false);
            state.setPadding(0, dp(app, 1), 0, dp(app, 6));
            content.addView(state);

            LinearLayout products = new LinearLayout(app);
            products.setOrientation(LinearLayout.HORIZONTAL);
            content.addView(products, new LinearLayout.LayoutParams(-1, 0, 1f));
            LinearLayout earbuds = product(app, R.drawable.freebuds_black_earbuds, "Наушники", true);
            LinearLayout chargeCase = product(app, R.drawable.freebuds_black_case, "Кейс", false);
            LinearLayout.LayoutParams left = new LinearLayout.LayoutParams(0, -1, 1f);
            left.rightMargin = dp(app, 6);
            products.addView(earbuds, left);
            LinearLayout.LayoutParams right = new LinearLayout.LayoutParams(0, -1, 1f);
            right.leftMargin = dp(app, 6);
            products.addView(chargeCase, right);

            WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                    android.graphics.PixelFormat.TRANSLUCENT);
            params.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
            params.x = 0;
            params.y = dp(app, 6);
            params.width = Math.min(app.getResources().getDisplayMetrics().widthPixels - dp(app, 24), dp(app, 340));
            params.height = dp(app, 220);
            try {
                window.addView(card, params);
                active = card;
                card.setOnClickListener(v -> dismiss());
                handler.postDelayed(() -> { if (active == card) dismiss(); }, 5200);
            } catch (RuntimeException ignored) {
                if (video != null) video.releasePlayer();
                active = null;
                batteryText = null;
                video = null;
                window = null;
            }
        });
    }

    private static LinearLayout product(Context context, int imageId, String label, boolean isEarbuds) {
        LinearLayout column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setGravity(Gravity.CENTER_HORIZONTAL);
        ImageView image = new ImageView(context);
        image.setImageResource(imageId);
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        GradientDrawable panel = new GradientDrawable();
        panel.setColor(0xCFE8EEEA);
        panel.setCornerRadius(dp(context, 16));
        image.setBackground(panel);
        image.setPadding(dp(context, 3), dp(context, 3), dp(context, 3), dp(context, 3));
        column.addView(image, new LinearLayout.LayoutParams(-1, 0, 1f));
        TextView name = text(context, label, 11, 0xFFDEE8E2, false);
        name.setPadding(0, dp(context, 5), 0, 0);
        column.addView(name);
        TextView charge = text(context, isEarbuds ? CardState.batteryText(context) : "—", 17,
                Color.WHITE, true);
        column.addView(charge);
        if (isEarbuds) batteryText = charge;
        return column;
    }

    static void updateBattery(Context context) {
        handler.post(() -> {
            if (batteryText != null) batteryText.setText(CardState.batteryText(context));
        });
    }

    private static void dismiss() {
        if (video != null) video.releasePlayer();
        if (active != null && window != null) {
            try { window.removeViewImmediate(active); } catch (RuntimeException ignored) { }
        }
        active = null;
        batteryText = null;
        video = null;
        window = null;
    }

    private static TextView text(Context context, String value, int sp, int color, boolean bold) {
        TextView view = new TextView(context);
        view.setText(value);
        view.setTextSize(sp);
        view.setTextColor(color);
        if (bold) view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return view;
    }

    private static int dp(Context context, float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
