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
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

final class PopupCard {
    private static View active;
    private static TextView batteryText;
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
            LinearLayout card = new LinearLayout(app);
            card.setOrientation(LinearLayout.HORIZONTAL);
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setPadding(dp(app, 12), dp(app, 10), dp(app, 14), dp(app, 10));
            card.setElevation(dp(app, 16));
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(Color.rgb(19, 24, 23));
            bg.setCornerRadius(dp(app, 32));
            card.setBackground(bg);
            EarbudsView earbuds = new EarbudsView(app);
            card.addView(earbuds, new LinearLayout.LayoutParams(dp(app, 84), dp(app, 70)));
            LinearLayout details = new LinearLayout(app);
            details.setOrientation(LinearLayout.VERTICAL);
            details.setPadding(dp(app, 10), 0, 0, 0);
            TextView title = new TextView(app);
            title.setText(CardState.name(app));
            title.setTextSize(16);
            title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            title.setTextColor(Color.WHITE);
            title.setMaxLines(1);
            title.setEllipsize(TextUtils.TruncateAt.END);
            details.addView(title);
            TextView state = new TextView(app);
            state.setText(demo && !CardState.connected(app) ? "Пример карточки" : "Подключены");
            state.setTextSize(12);
            state.setTextColor(Color.rgb(170, 183, 176));
            state.setPadding(0, dp(app, 3), 0, 0);
            details.addView(state);
            batteryText = new TextView(app);
            batteryText.setText("Заряд  " + CardState.batteryText(app));
            batteryText.setTextSize(13);
            batteryText.setTextColor(Color.rgb(153, 226, 187));
            batteryText.setPadding(0, dp(app, 6), 0, 0);
            details.addView(batteryText);
            card.addView(details, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                    android.graphics.PixelFormat.TRANSLUCENT);
            params.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
            params.x = 0;
            params.y = dp(app, 6);
            params.width = Math.min(app.getResources().getDisplayMetrics().widthPixels - dp(app, 32), dp(app, 340));
            try {
                window.addView(card, params);
                active = card;
                card.setAlpha(0f);
                card.setTranslationY(-dp(app, 22));
                card.animate().alpha(1f).translationY(0f).setDuration(280).start();
                card.setOnClickListener(v -> dismiss());
                handler.postDelayed(() -> {
                    if (active == card) card.animate().alpha(0f).translationY(-dp(app, 18)).setDuration(220)
                            .withEndAction(PopupCard::dismiss).start();
                }, 4200);
            } catch (RuntimeException ignored) {
                active = null;
                batteryText = null;
            }
        });
    }

    static void updateBattery(Context context) {
        handler.post(() -> {
            if (batteryText != null) batteryText.setText("Заряд  " + CardState.batteryText(context));
        });
    }

    private static void dismiss() {
        if (active != null && window != null) {
            try { window.removeViewImmediate(active); } catch (RuntimeException ignored) { }
        }
        active = null;
        batteryText = null;
        window = null;
    }

    private static int dp(Context context, float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
