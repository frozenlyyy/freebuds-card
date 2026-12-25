package dev.local.freebudscard;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

/** A draggable crop rectangle whose aspect ratio matches the popup. */
final class CropSelectionView extends View {
    static final float ASPECT = 340f / 220f;
    private final Paint imagePaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint shadePaint = new Paint();
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Bitmap frame;
    private final RectF image = new RectF();
    private final RectF crop = new RectF();
    private float lastX, lastY;

    CropSelectionView(Context context) {
        super(context);
        setBackgroundColor(Color.BLACK);
        shadePaint.setColor(0xAA000000);
        borderPaint.setColor(Color.WHITE);
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(dp(2));
    }

    void setFrame(Bitmap bitmap) {
        frame = bitmap;
        float maxWidth = Math.min(bitmap.getWidth(), bitmap.getHeight() * ASPECT);
        float cropHeight = maxWidth / ASPECT;
        crop.set((bitmap.getWidth() - maxWidth) / 2f, (bitmap.getHeight() - cropHeight) / 2f,
                (bitmap.getWidth() + maxWidth) / 2f, (bitmap.getHeight() + cropHeight) / 2f);
        invalidate();
    }

    void setNormalizedCrop(float left, float top, float width, float height) {
        if (frame == null || width <= 0f || height <= 0f) return;
        crop.set(left * frame.getWidth(), top * frame.getHeight(),
                (left + width) * frame.getWidth(), (top + height) * frame.getHeight());
        keepInside();
        invalidate();
    }

    void setZoom(int progress) {
        if (frame == null) return;
        float maxWidth = Math.min(frame.getWidth(), frame.getHeight() * ASPECT);
        float width = maxWidth * (1f - 0.65f * progress / 100f);
        float height = width / ASPECT;
        float centerX = crop.centerX(), centerY = crop.centerY();
        crop.set(centerX - width / 2f, centerY - height / 2f,
                centerX + width / 2f, centerY + height / 2f);
        keepInside();
        invalidate();
    }

    float[] normalizedCrop() {
        return new float[]{crop.left / frame.getWidth(), crop.top / frame.getHeight(),
                crop.width() / frame.getWidth(), crop.height() / frame.getHeight()};
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (frame == null) return;
        float scale = Math.min((float) getWidth() / frame.getWidth(), (float) getHeight() / frame.getHeight());
        float left = (getWidth() - frame.getWidth() * scale) / 2f;
        float top = (getHeight() - frame.getHeight() * scale) / 2f;
        image.set(left, top, left + frame.getWidth() * scale, top + frame.getHeight() * scale);
        canvas.drawBitmap(frame, null, image, imagePaint);
        RectF selection = new RectF(left + crop.left * scale, top + crop.top * scale,
                left + crop.right * scale, top + crop.bottom * scale);
        canvas.drawRect(image.left, image.top, image.right, selection.top, shadePaint);
        canvas.drawRect(image.left, selection.bottom, image.right, image.bottom, shadePaint);
        canvas.drawRect(image.left, selection.top, selection.left, selection.bottom, shadePaint);
        canvas.drawRect(selection.right, selection.top, image.right, selection.bottom, shadePaint);
        canvas.drawRoundRect(selection, dp(7), dp(7), borderPaint);
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        if (frame == null) return false;
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            lastX = event.getX(); lastY = event.getY();
            return true;
        }
        if (event.getActionMasked() == MotionEvent.ACTION_MOVE) {
            float scale = image.width() / frame.getWidth();
            if (scale > 0) {
                crop.offset((event.getX() - lastX) / scale, (event.getY() - lastY) / scale);
                keepInside();
                invalidate();
            }
            lastX = event.getX(); lastY = event.getY();
            return true;
        }
        return event.getActionMasked() == MotionEvent.ACTION_UP;
    }

    private void keepInside() {
        if (crop.left < 0) crop.offset(-crop.left, 0);
        if (crop.top < 0) crop.offset(0, -crop.top);
        if (crop.right > frame.getWidth()) crop.offset(frame.getWidth() - crop.right, 0);
        if (crop.bottom > frame.getHeight()) crop.offset(0, frame.getHeight() - crop.bottom);
    }

    private float dp(float value) { return value * getResources().getDisplayMetrics().density; }
}
