package de.kachelhome.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/** WLAN-Zeichen mit drei Stufen; dazu eigene Zeichen fuer Kabel und keine Verbindung. */
final class WifiIcon extends View {

    static final int OFFLINE = -1;
    static final int WIRED = -2;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF oval = new RectF();
    private int level = 3;
    private int color = Color.WHITE;

    WifiIcon(Context context) {
        super(context);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setStrokeCap(Paint.Cap.ROUND);
    }

    int level() {
        return level;
    }

    void setLevel(int level) {
        if (this.level != level) {
            this.level = level;
            invalidate();
        }
    }

    void setColor(int color) {
        this.color = color;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth(), h = getHeight(), s = Math.min(w, h);
        float cx = w / 2;
        int dim = (color & 0x00FFFFFF) | 0x4D000000;
        if (level == WIRED) {
            // Netzwerkstecker: Gehaeuse mit drei Kontakten.
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(s * 0.08f);
            paint.setColor(color);
            float top = h / 2 - s * 0.2f;
            oval.set(cx - s * 0.3f, top, cx + s * 0.3f, top + s * 0.36f);
            canvas.drawRoundRect(oval, s * 0.06f, s * 0.06f, paint);
            for (int i = -1; i <= 1; i++) {
                float x = cx + i * s * 0.13f;
                canvas.drawLine(x, top + s * 0.1f, x, top + s * 0.18f, paint);
            }
            canvas.drawLine(cx, top + s * 0.36f, cx, top + s * 0.5f, paint);
            return;
        }
        float cy = h / 2 + s * 0.3f;
        float[] outer = {s * 0.2f, s * 0.42f, s * 0.64f};
        float gap = s * 0.09f;
        paint.setStyle(Paint.Style.FILL_AND_STROKE);
        paint.setStrokeWidth(s * 0.035f);
        for (int i = 0; i < 3; i++) {
            float out = outer[i];
            path.reset();
            oval.set(cx - out, cy - out, cx + out, cy + out);
            if (i == 0) {
                path.moveTo(cx, cy);
                path.arcTo(oval, 225, 90);
            } else {
                float in = outer[i - 1] + gap;
                path.arcTo(oval, 225, 90, true);
                oval.set(cx - in, cy - in, cx + in, cy + in);
                path.arcTo(oval, 315, -90);
            }
            path.close();
            paint.setColor(level > i ? color : dim);
            canvas.drawPath(path, paint);
        }
        if (level == OFFLINE) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(s * 0.07f);
            paint.setColor(color);
            canvas.drawLine(cx - s * 0.36f, h / 2 - s * 0.3f, cx + s * 0.36f, h / 2 + s * 0.32f, paint);
        }
    }
}
