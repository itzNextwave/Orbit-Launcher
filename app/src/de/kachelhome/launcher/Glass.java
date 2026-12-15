package de.kachelhome.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.LinearLayout;

/**
 * Flaeche im Stil von fluessigem Glas: zeigt den passenden Ausschnitt des vorab
 * weichgezeichneten Hintergrunds, am Rand leicht vergroessert wie durch eine Linse,
 * dazu eine Lichtkante oben links und unten rechts. Zur Laufzeit wird nichts weichgezeichnet.
 */
class Glass extends LinearLayout {

    private static Bitmap blurred;
    private static int backdrop;

    private final Paint image = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint lens = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint tint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gloss = new Paint(Paint.ANTI_ALIAS_FLAG);
    private BitmapShader shader, lensShader;
    private Bitmap shown;
    private final Matrix matrix = new Matrix();
    private final RectF bounds = new RectF();
    private final RectF rim = new RectF();
    private final int[] position = new int[2];
    private final float radius;
    private final float density;
    private float surface = 1f; // Deckkraft der Flaeche; Kinder bleiben unberuehrt
    private android.animation.ValueAnimator surfaceAnim;

    /** Weichgezeichnete Fassung des gewaehlten Hintergrunds fuer alle Glasflaechen. */
    static void use(Context context, int blurredRes) {
        backdrop = blurredRes;
        blurred = BitmapFactory.decodeResource(context.getResources(), blurredRes);
    }

    static int backdrop() {
        return backdrop;
    }

    Glass(Context context, float radiusDp, int tintColor) {
        super(context);
        density = getResources().getDisplayMetrics().density;
        radius = radiusDp * density;
        tint.setColor(tintColor);
        edge.setStyle(Paint.Style.STROKE);
        edge.setStrokeWidth(1.2f * density);
        lens.setStyle(Paint.Style.STROKE);
        setWillNotDraw(false);
        // Weicher Schatten unter der Flaeche.
        setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), radius);
            }
        });
        setElevation(10 * density);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        super.onSizeChanged(w, h, oldW, oldH);
        // Glanz oben, nach unten auslaufend.
        gloss.setShader(new LinearGradient(0, 0, 0, h * 0.5f,
                0x24FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
        // Lichtkante: oben links hell, Mitte fast unsichtbar, unten rechts wieder heller.
        edge.setShader(new LinearGradient(0, 0, w, h,
                new int[]{0xC0FFFFFF, 0x30FFFFFF, 0x10FFFFFF, 0x66FFFFFF},
                new float[]{0f, 0.3f, 0.65f, 1f}, Shader.TileMode.CLAMP));
        lens.setStrokeWidth(Math.min(radius * 0.6f, 9 * density));
    }

    /** Blendet nur die Glasflaeche (samt Schatten) weich ein oder aus, nicht ihren Inhalt. */
    void fadeSurface(float target) {
        if (surfaceAnim != null) {
            surfaceAnim.cancel();
        }
        surfaceAnim = android.animation.ValueAnimator.ofFloat(surface, target);
        surfaceAnim.setDuration(180);
        surfaceAnim.addUpdateListener(animation -> {
            surface = (float) animation.getAnimatedValue();
            setOutlineAmbientShadowColor(android.graphics.Color.argb((int) (255 * surface), 0, 0, 0));
            setOutlineSpotShadowColor(android.graphics.Color.argb((int) (255 * surface), 0, 0, 0));
            invalidate();
        });
        surfaceAnim.start();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (blurred == null || surface <= 0.01f) {
            return;
        }
        int w = getWidth(), h = getHeight();
        int saved = -1;
        if (surface < 1f) {
            saved = canvas.saveLayerAlpha(0, 0, w, h, (int) (255 * surface));
        }
        bounds.set(0, 0, w, h);
        getLocationInWindow(position);
        if (shown != blurred) {
            shown = blurred;
            shader = new BitmapShader(blurred, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            lensShader = new BitmapShader(blurred, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            image.setShader(shader);
            lens.setShader(lensShader);
        }
        View root = getRootView();
        matrix.setScale((float) root.getWidth() / blurred.getWidth(),
                (float) root.getHeight() / blurred.getHeight());
        matrix.postTranslate(-position[0], -position[1]);
        shader.setLocalMatrix(matrix);
        canvas.drawRoundRect(bounds, radius, radius, image);

        // Linse: am Rand erscheint der Hintergrund etwas vergroessert und verschoben.
        matrix.postScale(1.1f, 1.1f, w / 2f, h / 2f);
        lensShader.setLocalMatrix(matrix);
        float half = lens.getStrokeWidth() / 2;
        rim.set(bounds);
        rim.inset(half, half);
        canvas.drawRoundRect(rim, Math.max(0, radius - half), Math.max(0, radius - half), lens);

        canvas.drawRoundRect(bounds, radius, radius, tint);
        canvas.drawRoundRect(bounds, radius, radius, gloss);
        float line = edge.getStrokeWidth() / 2;
        rim.set(bounds);
        rim.inset(line, line);
        canvas.drawRoundRect(rim, radius, radius, edge);
        if (saved >= 0) {
            canvas.restoreToCount(saved);
        }
    }
}
