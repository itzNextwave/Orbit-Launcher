package de.kachelhome.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

/** SD-Karte, die sich je nach belegtem Speicher von unten fuellt. */
final class StorageIcon extends View {

    /** Ab hier faerbt sich die Fuellung rot. */
    private static final int FULL = 90;
    private static final int DARK = 0xB3111216;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path body = new Path();
    private int percent = 0;

    StorageIcon(Context context) {
        super(context);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setStrokeCap(Paint.Cap.ROUND);
    }

    void setPercent(int percent) {
        percent = Math.max(0, Math.min(100, percent));
        if (this.percent != percent) {
            this.percent = percent;
            setContentDescription(L.t("Speicher ", "Storage ") + percent
                    + L.t(" % belegt", " % used"));
            invalidate();
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        // Gezeichnet auf einem Raster von 24 x 32 Einheiten, abgeschrägte Ecke oben links.
        float u = getWidth() / 24f;
        float stroke = 1.8f * u;
        float l = 2.9f * u, r = 21.1f * u, t = 1.9f * u, b = 30.1f * u, c = 6f * u, k = 2f * u;
        body.reset();
        body.moveTo(l + c, t);
        body.lineTo(r - k, t);
        body.quadTo(r, t, r, t + k);
        body.lineTo(r, b - k);
        body.quadTo(r, b, r - k, b);
        body.lineTo(l + k, b);
        body.quadTo(l, b, l, b - k);
        body.lineTo(l, t + c);
        body.close();

        float fillTop = b - (b - t) * percent / 100f;
        if (percent > 0) {
            fillTop = Math.min(fillTop, b - 1.6f * u);
            canvas.save();
            canvas.clipPath(body);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(percent >= FULL ? 0xFFFF453A : Color.WHITE);
            canvas.drawRect(0, fillTop, getWidth(), getHeight(), paint);
            canvas.restore();
        }

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(stroke);
        paint.setColor(Color.WHITE);
        canvas.drawPath(body, paint);

        // Kontakte oben: dunkel auf der Fuellung, weiss darueber.
        paint.setStrokeWidth(1.4f * u);
        paint.setColor(percent > 0 && 6.75f * u >= fillTop ? DARK : Color.WHITE);
        for (int i = 0; i < 3; i++) {
            float x = (10.5f + i * 3f) * u;
            canvas.drawLine(x, 4.6f * u, x, 9f * u, paint);
        }
    }
}
