package dev.local.freebudscard;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/** Simple original silhouette; no Huawei artwork is bundled. */
final class EarbudsView extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

    EarbudsView(Context context) { super(context); }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float sx = getWidth() / 120f;
        float sy = getHeight() / 100f;
        canvas.save();
        canvas.scale(sx, sy);
        p.setColor(0xFFE6ECE9);
        canvas.drawRoundRect(7, 42, 113, 94, 24, 24, p);
        p.setColor(0xFFD8E2DD);
        canvas.drawRoundRect(12, 49, 108, 88, 20, 20, p);
        p.setColor(0xFFFFFFFF);
        canvas.drawRoundRect(31, 26, 43, 74, 6, 6, p);
        canvas.drawRoundRect(77, 26, 89, 74, 6, 6, p);
        canvas.drawOval(24, 10, 52, 39, p);
        canvas.drawOval(68, 10, 96, 39, p);
        p.setColor(0xFFC9D8D0);
        canvas.drawOval(27, 16, 36, 27, p);
        canvas.drawOval(84, 16, 93, 27, p);
        p.setColor(0xFF53A481);
        canvas.drawCircle(60, 82, 2.2f, p);
        canvas.restore();
    }
}
