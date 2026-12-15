package de.kachelhome.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/** Eine Fernbedienung, die sich je nach Akkustand von unten fuellt. */
final class RemoteBatteryIcon extends View {

    /** Ab hier faerbt sich die Fuellung rot. */
    private static final int LOW = 15;
    private static final int DARK = 0xB3111216;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();
    private final Path clip = new Path();
    private int percent = -1;

    RemoteBatteryIcon(Context context) {
        super(context);
    }

    void setPercent(int percent) {
        if (this.percent != percent) {
            this.percent = percent;
            setContentDescription(percent < 0
                    ? L.t("Fernbedienung, Akkustand unbekannt", "Remote, battery level unknown")
                    : L.t("Fernbedienung ", "Remote ") + percent + " %");
            invalidate();
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        // Gezeichnet auf einem Raster von 20 x 32 Einheiten.
        float u = getWidth() / 20f;
        float stroke = 1.8f * u;
        float left = 3f * u, right = 17f * u, top = 1f * u, bottom = 31f * u;

        // Fuellung, auf das Innere der Huelle begrenzt.
        float innerTop = top + stroke, innerBottom = bottom - stroke;
        float fillTop = innerBottom - (innerBottom - innerTop) * Math.max(0, percent) / 100f;
        if (percent >= 0) {
            canvas.save();
            clip.reset();
            box.set(left + stroke / 2, top + stroke / 2, right - stroke / 2, bottom - stroke / 2);
            clip.addRoundRect(box, 6f * u, 6f * u, Path.Direction.CW);
            canvas.clipPath(clip);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(percent <= LOW ? 0xFFFF453A : Color.WHITE);
            canvas.drawRect(left, fillTop, right, bottom, paint);
            canvas.restore();
        }

        // Huelle.
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(stroke);
        paint.setColor(Color.WHITE);
        box.set(left, top, right, bottom);
        box.inset(stroke / 2, stroke / 2);
        canvas.drawRoundRect(box, 6.5f * u, 6.5f * u, paint);

        // Ring fuers Steuerkreuz und eine Taste: dunkel auf der Fuellung, weiss darueber.
        float ringY = 9f * u, dotY = 18.5f * u;
        int ring = ringY >= fillTop && percent >= 0 ? DARK : Color.WHITE;
        int dot = dotY >= fillTop && percent >= 0 ? DARK : Color.WHITE;
        paint.setStrokeWidth(1.4f * u);
        paint.setColor(ring);
        canvas.drawCircle(10f * u, ringY, 2.7f * u, paint);
        paint.setStyle(Paint.Style.FILL);
        if (percent < 0) {
            // Stand unbekannt: leere Huelle mit Fragezeichen statt der Taste.
            paint.setColor(Color.WHITE);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            paint.setTextSize(15f * u);
            canvas.drawText("?", 10f * u, 27.4f * u, paint);
            return;
        }
        paint.setColor(dot);
        canvas.drawCircle(10f * u, dotY, 1.3f * u, paint);
    }
}
