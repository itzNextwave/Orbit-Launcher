import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import javax.imageio.ImageIO;

/**
 * Schlichtes, flaches Orbit-Logo ohne Verlaeufe und Leuchten:
 * dunkle Flaeche, ein weisser Ring als "o", ein orangefarbener Mond.
 * Die Schrift "orbit" ist aus einfachen Strichen gebaut, keine fremde Schriftart.
 * Aufruf: Zielordner (res/drawable) und Ordner fuer Vorschaubilder.
 */
public class MakeLogo {

    static final Color GROUND = new Color(0x17171B);
    static final Color MOON = new Color(0xFF7A1A);
    static final float W = 14; // Strichstaerke der Schrift

    public static void main(String[] args) throws Exception {
        File res = new File(args[0]), preview = new File(args[1]);

        // App-Symbol 108x108: nur das "o" mit Mond.
        Area[] icon = ring(54, 54, 21, 10, 8, 12.5);
        write(new File(res, "icon.xml"), 108, 108, 108, 108, 24, icon);
        png(new File(preview, "logo-icon.png"), 108, 108, 24, icon, 4);

        // Banner 320x180: Wortmarke "orbit".
        Area[] word = wordmark();
        Rectangle2D box = new Area(word[0]) {{ add(word[1]); }}.getBounds2D();
        double scale = 232 / box.getWidth();
        AffineTransform fit = AffineTransform.getTranslateInstance(160, 90);
        fit.scale(scale, scale);
        fit.translate(-box.getCenterX(), -box.getCenterY() - 4);
        Area[] banner = {word[0].createTransformedArea(fit), word[1].createTransformedArea(fit)};
        write(new File(res, "banner.xml"), 160, 90, 320, 180, 20, banner);
        png(new File(preview, "logo-banner.png"), 320, 180, 20, banner, 2);
    }

    /** Ring mit Luecke und Mond oben rechts. Liefert {weiss, orange}. */
    static Area[] ring(double cx, double cy, double r, double width, double moonR, double gapR) {
        Area ring = new Area(new BasicStroke((float) width).createStrokedShape(
                new Ellipse2D.Double(cx - r, cy - r, 2 * r, 2 * r)));
        double a = Math.toRadians(-45);
        double mx = cx + Math.cos(a) * r, my = cy + Math.sin(a) * r;
        ring.subtract(new Area(new Ellipse2D.Double(mx - gapR, my - gapR, 2 * gapR, 2 * gapR)));
        Area moon = new Area(new Ellipse2D.Double(mx - moonR, my - moonR, 2 * moonR, 2 * moonR));
        return new Area[]{ring, moon};
    }

    static Area stroke(Shape path) {
        return new Area(new BasicStroke(W, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND)
                .createStrokedShape(path));
    }

    /** Grundlinie 122, Mittellaenge 58..122, Oberlaenge ab 28. */
    static Area[] wordmark() {
        Area white = new Area();
        double x = 0;
        // o
        Area[] o = ring(x + 32, 90, 25, W, 8.5, 14);
        white.add(o[0]);
        Area moon = o[1];
        x += 64 + 13;
        // r
        double xr = x + W / 2;
        Path2D r = new Path2D.Double();
        r.moveTo(xr, 122);
        r.lineTo(xr, 92);
        r.append(new Arc2D.Double(xr, 65, 50, 50, 180, -90, Arc2D.OPEN), true);
        r.lineTo(xr + 30, 65);
        white.add(stroke(r));
        x = xr + 30 + 13;
        // b
        double xb = x + W / 2;
        white.add(stroke(new Line2D.Double(xb, 28, xb, 122)));
        white.add(stroke(new Ellipse2D.Double(xb, 65, 50, 50)));
        x = xb + 50 + W / 2 + 13;
        // i
        double xi = x + W / 2;
        white.add(stroke(new Line2D.Double(xi, 58, xi, 122)));
        white.add(new Area(new Ellipse2D.Double(xi - 8.5, 31, 17, 17)));
        x = xi + W / 2 + 13;
        // t
        double xt = x + W / 2 + 4;
        Path2D t = new Path2D.Double();
        t.moveTo(xt, 36);
        t.lineTo(xt, 104);
        t.quadTo(xt, 115, xt + 16, 115);
        white.add(stroke(t));
        white.add(stroke(new Line2D.Double(xt - 13, 65, xt + 17, 65)));
        return new Area[]{white, moon};
    }

    static String data(Shape shape) {
        StringBuilder out = new StringBuilder();
        double[] c = new double[6];
        for (PathIterator it = shape.getPathIterator(null); !it.isDone(); it.next()) {
            switch (it.currentSegment(c)) {
                case PathIterator.SEG_MOVETO: out.append(String.format(java.util.Locale.ROOT, "M%.2f,%.2f", c[0], c[1])); break;
                case PathIterator.SEG_LINETO: out.append(String.format(java.util.Locale.ROOT, "L%.2f,%.2f", c[0], c[1])); break;
                case PathIterator.SEG_QUADTO: out.append(String.format(java.util.Locale.ROOT, "Q%.2f,%.2f %.2f,%.2f", c[0], c[1], c[2], c[3])); break;
                case PathIterator.SEG_CUBICTO: out.append(String.format(java.util.Locale.ROOT, "C%.2f,%.2f %.2f,%.2f %.2f,%.2f",
                        c[0], c[1], c[2], c[3], c[4], c[5])); break;
                case PathIterator.SEG_CLOSE: out.append("Z"); break;
            }
        }
        return out.toString().replace(".00", "");
    }

    static void write(File file, int wDp, int hDp, int vw, int vh, int corner, Area[] parts) throws Exception {
        String ground = String.format(java.util.Locale.ROOT, "M%d,0H%dQ%d,0 %d,%dV%dQ%d,%d %d,%dH%dQ0,%d 0,%dV%dQ0,0 %d,0z",
                corner, vw - corner, vw, vw, corner, vh - corner, vw, vh, vw - corner, vh,
                corner, vh, vh - corner, corner, corner);
        String xml = "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n"
                + "<!-- Erzeugt von design/MakeLogo.java. Eigene, flache Grafik. -->\n"
                + "<vector xmlns:android=\"http://schemas.android.com/apk/res/android\"\n"
                + "    android:width=\"" + wDp + "dp\" android:height=\"" + hDp + "dp\"\n"
                + "    android:viewportWidth=\"" + vw + "\" android:viewportHeight=\"" + vh + "\">\n"
                + "    <path android:fillColor=\"#17171B\" android:pathData=\"" + ground + "\" />\n"
                + "    <path android:fillColor=\"#FFFFFF\" android:fillType=\"evenOdd\"\n"
                + "        android:pathData=\"" + data(parts[0]) + "\" />\n"
                + "    <path android:fillColor=\"#FF7A1A\" android:fillType=\"evenOdd\"\n"
                + "        android:pathData=\"" + data(parts[1]) + "\" />\n"
                + "</vector>\n";
        Files.writeString(file.toPath(), xml);
    }

    static void png(File file, int w, int h, int corner, Area[] parts, int zoom) throws Exception {
        BufferedImage image = new BufferedImage(w * zoom, h * zoom, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.scale(zoom, zoom);
        g.setColor(GROUND);
        g.fill(new RoundRectangle2D.Double(0, 0, w, h, corner * 2, corner * 2));
        g.setColor(Color.WHITE);
        g.fill(parts[0]);
        g.setColor(MOON);
        g.fill(parts[1]);
        g.dispose();
        ImageIO.write(image, "png", file);
    }
}
