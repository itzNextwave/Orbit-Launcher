package de.kachelhome.launcher;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.util.DisplayMetrics;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.ImageView;

import java.util.HashMap;
import java.util.Map;

/** Zeichnet die Kacheln einmalig aus Banner oder Icon der installierten App. */
class Tiles {

    static final int W_DP = 124;
    static final int H_DP = 75;
    private static final float CORNER = 0.16f; // Anteil der Kachelhoehe
    private static final float SHARP = 1.25f;  // Reserve fuer die vergroesserte Kachel

    private final Context context;
    private final Map<String, Bitmap> cache = new HashMap<>();

    private int profile;

    /** Eigene App-Namen gehoeren zum Profil. */
    void setProfile(int id) {
        profile = id;
    }

    Tiles(Context context) {
        this.context = context;
    }

    int dp(float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    Intent launchIntent(String pkg) {
        PackageManager pm = context.getPackageManager();
        Intent intent = pm.getLeanbackLaunchIntentForPackage(pkg);
        return intent != null ? intent : pm.getLaunchIntentForPackage(pkg);
    }

    /** Selbst vergebener Name, sonst der Name der App. */
    CharSequence name(String pkg) {
        String own = names().getString(pkg, null);
        return own != null ? own : originalName(pkg);
    }

    /** Leer oder gleich dem App-Namen: wieder den App-Namen verwenden. */
    void rename(String pkg, String name) {
        String own = name.trim();
        if (own.isEmpty() || own.contentEquals(originalName(pkg))) {
            names().edit().remove(pkg).apply();
        } else {
            names().edit().putString(pkg, own).apply();
        }
    }

    private SharedPreferences names() {
        return context.getSharedPreferences(Profiles.namesFile(profile), Context.MODE_PRIVATE);
    }

    CharSequence originalName(String pkg) {
        PackageManager pm = context.getPackageManager();
        try {
            return pm.getApplicationInfo(pkg, 0).loadLabel(pm);
        } catch (PackageManager.NameNotFoundException e) {
            return pkg;
        }
    }

    /** Leere Kachel-Ansicht mit runden Ecken und Schattenumriss. */
    ImageView view(Bitmap bitmap) {
        ImageView tile = new ImageView(context);
        tile.setImageBitmap(bitmap);
        tile.setScaleType(ImageView.ScaleType.FIT_XY);
        tile.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(),
                        view.getHeight() * CORNER);
            }
        });
        return tile;
    }

    /** Glanz von links oben auf der ausgewaehlten Kachel. */
    Drawable sheen(int heightDp) {
        GradientDrawable sheen = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0x38FFFFFF, 0x06FFFFFF, 0x00FFFFFF});
        sheen.setCornerRadius(dp(heightDp) * CORNER);
        sheen.setStroke(dp(0.6f), 0x40FFFFFF);
        return sheen;
    }

    Bitmap app(String pkg) {
        Bitmap bitmap = cache.get(pkg);
        if (bitmap == null) {
            try {
                bitmap = render(pkg, dp(W_DP * SHARP), dp(H_DP * SHARP));
                cache.put(pkg, bitmap);
            } catch (PackageManager.NameNotFoundException ignored) {
            }
        }
        return bitmap;
    }

    /** Glaskachel mit Plus. */
    Bitmap add() {
        int w = dp(W_DP * SHARP);
        int h = dp(H_DP * SHARP);
        Bitmap bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setShader(new LinearGradient(0, 0, w, h, 0x66FFFFFF, 0x30FFFFFF,
                Shader.TileMode.CLAMP));
        canvas.drawRoundRect(0, 0, w, h, h * CORNER, h * CORNER, paint);
        paint.setShader(null);
        paint.setColor(Color.WHITE);
        paint.setStrokeWidth(dp(2.5f * SHARP));
        paint.setStrokeCap(Paint.Cap.ROUND);
        float arm = h * 0.18f;
        canvas.drawLine(w / 2f - arm, h / 2f, w / 2f + arm, h / 2f, paint);
        canvas.drawLine(w / 2f, h / 2f - arm, w / 2f, h / 2f + arm, paint);
        return bitmap;
    }

    private Bitmap render(String pkg, int w, int h) throws PackageManager.NameNotFoundException {
        PackageManager pm = context.getPackageManager();
        ApplicationInfo app = pm.getApplicationInfo(pkg, 0);
        int bannerRes = app.banner;
        int iconRes = app.icon;
        Intent intent = launchIntent(pkg);
        if (intent != null && intent.getComponent() != null) {
            ActivityInfo info = pm.getActivityInfo(intent.getComponent(), 0);
            bannerRes = info.banner != 0 ? info.banner : bannerRes;
            iconRes = info.getIconResource() != 0 ? info.getIconResource() : iconRes;
        }

        // In doppelter Groesse zeichnen, damit auch vergroesserte Logos scharf bleiben.
        Bitmap large = Bitmap.createBitmap(2 * w, 2 * h, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(large);
        canvas.drawColor(0xFF1F222B);

        Drawable banner = load(app, bannerRes);
        if (banner != null) {
            drawCentered(canvas, banner, 2 * w, 2 * h, true);
        } else {
            Drawable icon = load(app, iconRes);
            drawCentered(canvas, icon != null ? icon : pm.getApplicationIcon(app),
                    2 * w, 2 * h, false);
        }

        Bitmap full = evenMargins(large, w, h);
        large.recycle();
        Bitmap rounded = round(full);
        full.recycle();
        return rounded;
    }

    /**
     * Setzt das Logo jedes Banners in ein gleich grosses Feld in der Mitte, damit alle Kacheln
     * denselben Abstand zum Rand haben. Der Grund darf einfarbig oder ein Verlauf sein; was
     * beim Verkleinern am Rand fehlt, wird aus den Randfarben fortgesetzt.
     */
    private static Bitmap evenMargins(Bitmap large, int w, int h) {
        int lw = large.getWidth();
        int lh = large.getHeight();
        int[] pixels = new int[lw * lh];
        large.getPixels(pixels, 0, lw, 0, 0, lw, lh);
        int inset = 4;
        int ground = pixels[inset * lw + inset];
        boolean plain = true;
        for (int x = inset; x < lw - inset && plain; x++) {
            plain = distance(pixels[inset * lw + x], ground) <= 14
                    && distance(pixels[(lh - 1 - inset) * lw + x], ground) <= 14;
        }

        // Als Logo zaehlt, was sich deutlich vom Grund der eigenen Zeile abhebt.
        int threshold = plain ? 28 : 90;
        int left = lw, top = lh, right = 0, bottom = 0;
        for (int y = inset; y < lh - inset; y++) {
            int first = pixels[y * lw + inset];
            int last = pixels[y * lw + lw - 1 - inset];
            for (int x = inset; x < lw - inset; x++) {
                int back = mix(first, last, (x - inset) / (float) (lw - 1 - 2 * inset));
                if (distance(pixels[y * lw + x], back) > threshold) {
                    left = Math.min(left, x);
                    top = Math.min(top, y);
                    right = Math.max(right, x + 1);
                    bottom = Math.max(bottom, y + 1);
                }
            }
        }
        if (right - left < lw / 10 || bottom - top < lh / 10) {
            return Bitmap.createScaledBitmap(large, w, h, true);
        }

        float whole = (float) w / lw; // Banner unveraendert
        float scale = Math.min(w * 0.70f / (right - left), h * 0.52f / (bottom - top));
        // Verlaeufe nur behutsam veraendern.
        scale = Math.max(whole * (plain ? 0.6f : 0.84f), Math.min(whole * 1.5f, scale));

        Matrix place = new Matrix();
        place.setTranslate(-(left + right) / 2f, -(top + bottom) / 2f);
        place.postScale(scale, scale);
        place.postTranslate(w / 2f, h / 2f);
        // Ohne den aeussersten Rand, damit nichts Fremdes in die Flaeche gezogen wird.
        Bitmap inner = Bitmap.createBitmap(large, inset, inset, lw - 2 * inset, lh - 2 * inset);
        place.preTranslate(inset, inset);
        BitmapShader shader =
                new BitmapShader(inner, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        shader.setLocalMatrix(place);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        paint.setShader(shader);
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        new Canvas(out).drawRect(0, 0, w, h, paint);
        return out;
    }

    private static int mix(int a, int b, float t) {
        return Color.rgb(
                Math.round(Color.red(a) * (1 - t) + Color.red(b) * t),
                Math.round(Color.green(a) * (1 - t) + Color.green(b) * t),
                Math.round(Color.blue(a) * (1 - t) + Color.blue(b) * t));
    }

    /** Groesster Unterschied der drei Farbanteile. */
    private static int distance(int a, int b) {
        return Math.max(Math.abs(Color.red(a) - Color.red(b)),
                Math.max(Math.abs(Color.green(a) - Color.green(b)),
                        Math.abs(Color.blue(a) - Color.blue(b))));
    }

    private static Bitmap round(Bitmap full) {
        int w = full.getWidth();
        int h = full.getHeight();
        Bitmap rounded = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setShader(new BitmapShader(full, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
        new Canvas(rounded).drawRoundRect(0, 0, w, h, h * CORNER, h * CORNER, paint);
        return rounded;
    }

    /** Vorschaubild eines Hintergrunds: glatt verkleinert, mit denselben Ecken wie die Kacheln. */
    Bitmap thumbnail(int res, int widthDp, int heightDp) {
        int w = dp(widthDp * SHARP);
        int h = dp(heightDp * SHARP);
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inScaled = false;
        options.inSampleSize = 2;
        Bitmap image = BitmapFactory.decodeResource(context.getResources(), res, options);
        // In Halbschritten verkleinern, sonst flimmern feine Kanten und Sterne.
        while (image.getWidth() >= w * 2) {
            image = Bitmap.createScaledBitmap(
                    image, image.getWidth() / 2, image.getHeight() / 2, true);
        }
        return round(Bitmap.createScaledBitmap(image, w, h, true));
    }

    private Drawable load(ApplicationInfo app, int res)
            throws PackageManager.NameNotFoundException {
        if (res == 0) {
            return null;
        }
        try {
            return context.getPackageManager().getResourcesForApplication(app)
                    .getDrawableForDensity(res, DisplayMetrics.DENSITY_XXXHIGH, null);
        } catch (Resources.NotFoundException e) {
            return null;
        }
    }

    /** fill: Flaeche ganz bedecken (Banner), sonst mit Rand einpassen (Icon). */
    private static void drawCentered(Canvas canvas, Drawable art, int w, int h, boolean fill) {
        int aw = art.getIntrinsicWidth() > 0 ? art.getIntrinsicWidth() : (fill ? w : h);
        int ah = art.getIntrinsicHeight() > 0 ? art.getIntrinsicHeight() : h;
        float scale = fill
                ? Math.max((float) w / aw, (float) h / ah)
                : 0.8f * Math.min((float) w / aw, (float) h / ah);
        int dw = Math.round(aw * scale);
        int dh = Math.round(ah * scale);
        art.setBounds((w - dw) / 2, (h - dh) / 2, (w + dw) / 2, (h + dh) / 2);
        art.draw(canvas);
    }
}
