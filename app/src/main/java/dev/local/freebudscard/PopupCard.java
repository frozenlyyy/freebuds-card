package dev.local.freebudscard;

import android.content.Context;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.DisplayCutout;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Dynamic Island-style connection card anchored directly around the top camera punch-hole.
 * - Expands smoothly out of the camera pill and collapses back into it.
 * - Earbuds & case float cleanly with zero background box or halo.
 * - When a video is configured: plays the pure video first, then during the final ~5 seconds
 *   smoothly fades in the earbuds, case, and battery levels.
 */
final class PopupCard {
    private static final long REVEAL_WINDOW_MS = 5000L;
    private static final long REVEAL_FADE_MS = 1400L;
    private static final long NO_VIDEO_HOLD_MS = 5000L;

    private static View active;
    private static TextView batteryText;
    private static VideoBackgroundView video;
    private static WindowManager window;
    private static boolean dismissing;
    private static final Handler handler = new Handler(Looper.getMainLooper());

    static void show(Context context, boolean demo) {
        handler.post(() -> {
            Context app = context.getApplicationContext();
            if (!Settings.canDrawOverlays(app)) {
                if (demo) {
                    Toast.makeText(context, "Для видео-острова выдайте разрешение поверх окон", Toast.LENGTH_LONG).show();
                }
                return;
            }
            dismissImmediate();
            window = (WindowManager) app.getSystemService(Context.WINDOW_SERVICE);
            if (window == null) return;

            int[] cutout = detectCutoutBounds(app, window);
            int islandTopY = cutout[0];
            int contentTopPad = cutout[1];

            int cardWidth = Math.min(app.getResources().getDisplayMetrics().widthPixels - dp(app, 20), dp(app, 340));
            int cardHeight = Math.round(cardWidth / CropSelectionView.ASPECT);

            FrameLayout card = new FrameLayout(app);
            card.setElevation(dp(app, 18));
            GradientDrawable background = new GradientDrawable();
            background.setColor(0xFF000000);
            background.setCornerRadius(dp(app, 32));
            background.setStroke(Math.max(1, dp(app, 0.7f)), 0x26FFFFFF);
            card.setBackground(background);
            card.setClipToOutline(true);

            boolean hasVideo = CardState.prefs(app).getString(CardState.VIDEO_URI, null) != null;

            // Subtle readability scrim: invisible while pure video plays, fades in with earbuds
            View shade = new View(app);
            GradientDrawable scrim = new GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{0x48000000, 0x26000000, 0xB8000000});
            shade.setBackground(scrim);
            shade.setAlpha(hasVideo ? 0f : 1f);

            // Foreground content (header + halo-free earbuds & case + charge)
            LinearLayout content = new LinearLayout(app);
            content.setOrientation(LinearLayout.VERTICAL);
            content.setPadding(dp(app, 16), contentTopPad, dp(app, 16), dp(app, 14));
            if (hasVideo) {
                content.setAlpha(0f);
                content.setTranslationY(dp(app, 10));
            } else {
                content.setAlpha(0f);
            }

            LinearLayout header = new LinearLayout(app);
            header.setOrientation(LinearLayout.HORIZONTAL);
            header.setGravity(Gravity.CENTER_VERTICAL);
            header.setPadding(dp(app, 2), 0, dp(app, 2), dp(app, 4));
            TextView title = text(app, CardState.name(app), 14, Color.WHITE, true);
            title.setMaxLines(1);
            title.setEllipsize(TextUtils.TruncateAt.END);
            header.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));

            View dot = new View(app);
            GradientDrawable dotBg = new GradientDrawable();
            dotBg.setShape(GradientDrawable.OVAL);
            dotBg.setColor(0xFF34C759);
            dot.setBackground(dotBg);
            LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(dp(app, 6), dp(app, 6));
            dotLp.rightMargin = dp(app, 5);
            header.addView(dot, dotLp);

            TextView state = text(app, demo && !CardState.connected(app) ? "Пример" : "Подключены", 11,
                    0xFFD0DDD6, false);
            header.addView(state);
            content.addView(header);

            LinearLayout products = new LinearLayout(app);
            products.setOrientation(LinearLayout.HORIZONTAL);
            products.setGravity(Gravity.BOTTOM);
            products.setPadding(dp(app, 4), dp(app, 2), dp(app, 4), 0);
            content.addView(products, new LinearLayout.LayoutParams(-1, 0, 1f));

            LinearLayout earbuds = product(app, R.drawable.freebuds_black_earbuds, "Наушники", true);
            LinearLayout chargeCase = product(app, R.drawable.freebuds_black_case, "Кейс", false);
            LinearLayout.LayoutParams left = new LinearLayout.LayoutParams(0, -1, 1f);
            left.rightMargin = dp(app, 8);
            products.addView(earbuds, left);
            LinearLayout.LayoutParams right = new LinearLayout.LayoutParams(0, -1, 1f);
            right.leftMargin = dp(app, 8);
            products.addView(chargeCase, right);

            final boolean[] revealed = {false};
            final Runnable revealAction = () -> {
                if (active != card || dismissing || revealed[0]) return;
                revealed[0] = true;
                if (hasVideo) {
                    shade.animate().alpha(1f).setDuration(REVEAL_FADE_MS)
                            .setInterpolator(new DecelerateInterpolator(1.6f)).start();
                    content.animate().alpha(1f).translationY(0f).setDuration(REVEAL_FADE_MS)
                            .setInterpolator(new DecelerateInterpolator(1.8f)).start();
                } else {
                    content.animate().alpha(1f).setDuration(350L)
                            .setInterpolator(new DecelerateInterpolator()).start();
                }
            };

            final Runnable autoDismiss = () -> {
                if (active == card) collapseAndDismiss(card);
            };

            if (hasVideo) {
                VideoBackgroundView videoView = new VideoBackgroundView(app, new VideoBackgroundView.Listener() {
                    @Override
                    public void onVideoPrepared(int durationMs) {
                        handler.post(() -> {
                            if (active != card || dismissing) return;
                            handler.removeCallbacks(revealAction);
                            handler.removeCallbacks(autoDismiss);

                            if (durationMs > REVEAL_WINDOW_MS + 800L) {
                                // Long/normal video: play once cleanly, reveal earbuds in the final 5 seconds
                                if (video != null) video.setLoopVideo(false);
                                long revealDelay = Math.max(600L, durationMs - REVEAL_WINDOW_MS);
                                handler.postDelayed(revealAction, revealDelay);
                                handler.postDelayed(autoDismiss, durationMs + 250L);
                            } else {
                                // Short video (<= ~5.8s): loop smoothly, show pure video first, then reveal for 5s
                                if (video != null) video.setLoopVideo(true);
                                long safeDuration = durationMs > 0 ? durationMs : 3000L;
                                long revealDelay = Math.max(1500L, safeDuration / 2L);
                                handler.postDelayed(revealAction, revealDelay);
                                handler.postDelayed(autoDismiss, revealDelay + REVEAL_WINDOW_MS);
                            }
                        });
                    }

                    @Override
                    public void onVideoCompleted() {
                        handler.post(() -> {
                            if (active != card || dismissing) return;
                            if (!revealed[0]) {
                                revealAction.run();
                                handler.removeCallbacks(autoDismiss);
                                handler.postDelayed(autoDismiss, REVEAL_WINDOW_MS);
                            } else {
                                handler.removeCallbacks(autoDismiss);
                                handler.postDelayed(autoDismiss, 200L);
                            }
                        });
                    }

                    @Override
                    public void onVideoFailed() {
                        handler.post(() -> {
                            if (active != card || dismissing) return;
                            handler.removeCallbacks(revealAction);
                            handler.removeCallbacks(autoDismiss);
                            revealAction.run();
                            handler.postDelayed(autoDismiss, NO_VIDEO_HOLD_MS);
                        });
                    }
                });
                video = videoView;
                card.addView(videoView, new FrameLayout.LayoutParams(-1, -1));
                card.addView(shade, new FrameLayout.LayoutParams(-1, -1));
            }
            card.addView(content, new FrameLayout.LayoutParams(-1, -1));

            WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                    cardWidth, cardHeight,
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                            | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                    PixelFormat.TRANSLUCENT);
            params.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
            params.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
            params.x = 0;
            params.y = islandTopY;

            // Prepare Dynamic Island morph from the top punch-hole pill
            card.setPivotX(cardWidth / 2f);
            card.setPivotY(0f);
            card.setScaleX(0.36f);
            card.setScaleY(0.18f);
            card.setAlpha(0.75f);

            try {
                window.addView(card, params);
                active = card;
                dismissing = false;
                card.setOnClickListener(v -> collapseAndDismiss(card));

                card.animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .alpha(1f)
                        .setDuration(380L)
                        .setInterpolator(new PathInterpolator(0.22f, 1f, 0.36f, 1f))
                        .start();

                if (hasVideo) {
                    // Safety fallback if video preparation takes too long
                    handler.postDelayed(revealAction, 2000L);
                    handler.postDelayed(autoDismiss, 2000L + REVEAL_WINDOW_MS);
                } else {
                    handler.postDelayed(revealAction, 120L);
                    handler.postDelayed(autoDismiss, NO_VIDEO_HOLD_MS + 350L);
                }
            } catch (RuntimeException ignored) {
                dismissImmediate();
            }
        });
    }

    static void hide() {
        handler.post(() -> {
            if (active != null) collapseAndDismiss(active);
        });
    }

    private static int[] detectCutoutBounds(Context app, WindowManager wm) {
        int fallbackTop = dp(app, 8);
        int fallbackPad = dp(app, 28);
        try {
            WindowInsets insets = wm.getCurrentWindowMetrics().getWindowInsets();
            DisplayCutout cutout = insets.getDisplayCutout();
            if (cutout != null && cutout.getSafeInsetTop() > 0) {
                int safeTop = cutout.getSafeInsetTop();
                int topY = Math.max(dp(app, 4), dp(app, 8));
                if (!cutout.getBoundingRects().isEmpty()) {
                    int rectTop = cutout.getBoundingRects().get(0).top;
                    if (rectTop > 0 && rectTop < dp(app, 28)) {
                        topY = Math.max(dp(app, 4), rectTop - dp(app, 3));
                    }
                }
                int innerTop = Math.max(dp(app, 20), Math.min(dp(app, 38), safeTop - topY + dp(app, 4)));
                return new int[]{topY, innerTop};
            }
        } catch (RuntimeException ignored) { }
        return new int[]{fallbackTop, fallbackPad};
    }

    private static LinearLayout product(Context context, int imageId, String label, boolean isEarbuds) {
        LinearLayout column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setGravity(Gravity.CENTER_HORIZONTAL);

        // Pure transparent ImageView: no light background panel, no halo around earbuds or case.
        // Optical padding balances the wider earbuds silhouette with the rounder open case.
        ImageView image = new ImageView(context);
        image.setImageResource(imageId);
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        image.setBackground(null);
        int hPad = isEarbuds ? dp(context, 4) : dp(context, 8);
        int vPad = isEarbuds ? dp(context, 4) : dp(context, 2);
        image.setPadding(hPad, vPad, hPad, vPad);
        column.addView(image, new LinearLayout.LayoutParams(-1, 0, 1f));

        TextView name = text(context, label, 11, 0xFFE2ECE7, false);
        name.setPadding(0, dp(context, 4), 0, 0);
        column.addView(name);

        TextView charge = text(context, isEarbuds ? CardState.batteryText(context) : "—", 16,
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

    private static void collapseAndDismiss(View card) {
        if (active != card || dismissing) return;
        dismissing = true;
        handler.removeCallbacksAndMessages(null);
        card.animate().cancel();
        card.animate()
                .scaleX(0.36f)
                .scaleY(0.18f)
                .alpha(0f)
                .setDuration(260L)
                .setInterpolator(new PathInterpolator(0.4f, 0f, 1f, 1f))
                .withEndAction(PopupCard::dismissImmediate)
                .start();
    }

    private static void dismissImmediate() {
        handler.removeCallbacksAndMessages(null);
        if (video != null) video.releasePlayer();
        if (active != null && window != null) {
            try {
                window.removeViewImmediate(active);
            } catch (RuntimeException ignored) { }
        }
        active = null;
        batteryText = null;
        video = null;
        window = null;
        dismissing = false;
    }

    private static TextView text(Context context, String value, int sp, int color, boolean bold) {
        TextView view = new TextView(context);
        view.setText(value);
        view.setTextSize(sp);
        view.setTextColor(color);
        view.setShadowLayer(dp(context, 3), 0, dp(context, 1), 0xBB000000);
        if (bold) view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return view;
    }

    private static int dp(Context context, float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
