import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/**
 * Eigene Profilbilder: Farbverlauf mit einfachem weissem Zeichen und Glanzkante.
 * Aufruf: Zielordner. Erzeugt avatar_<name>.png (quadratisch, Orbit schneidet rund aus).
 */
public class MakeAvatars {

    static final int S = 384;

    public static void main(String[] args) throws Exception {
        File dir = new File(args[0]);
        make(dir, "stern", 0xFFB340, 0xFF5E3A, star());
        make(dir, "mond", 0x5B6CFF, 0x1E2A78, moon());
        make(dir, "blitz", 0xFFE15A, 0xF59E0B, bolt());
        make(dir, "herz", 0xFF6B9A, 0xE0245E, heart());
        make(dir, "planet", 0x38D6C9, 0x1677B8, null);
        make(dir, "note", 0xC084FC, 0x7C3AED, note());
        make(dir, "welle", 0x4FC3F7, 0x2563EB, null);
        make(dir, "blatt", 0x7EE08A, 0x16A34A, leaf());
    }

    static void make(File dir, String name, int top, int bottom, Shape glyph) throws Exception {
        BufferedImage image = new BufferedImage(S, S, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.setPaint(new GradientPaint(0, 0, new Color(top), S, S, new Color(bottom)));
        g.fillRect(0, 0, S, S);
        // Weicher Lichtfleck oben links.
        g.setPaint(new RadialGradientPaint(S * 0.3f, S * 0.22f, S * 0.6f,
                new float[]{0f, 1f}, new Color[]{new Color(255, 255, 255, 90), new Color(255, 255, 255, 0)}));
        g.fillRect(0, 0, S, S);

        g.setColor(new Color(0, 0, 0, 40)); // leichter Schatten unter dem Zeichen
        if (name.equals("planet")) {
            g.translate(0, 6); planet(g, true); g.translate(0, -6);
            g.setColor(Color.WHITE); planet(g, false);
        } else if (name.equals("welle")) {
            g.translate(0, 6); waves(g); g.translate(0, -6);
            g.setColor(Color.WHITE); waves(g);
        } else {
            g.fill(AffineTransform.getTranslateInstance(0, 6).createTransformedShape(glyph));
            g.setColor(Color.WHITE);
            g.fill(glyph);
        }
        g.dispose();
        ImageIO.write(image, "png", new File(dir, "avatar_" + name + ".png"));
    }

    static Shape star() {
        Path2D p = new Path2D.Double();
        for (int i = 0; i < 10; i++) {
            double r = i % 2 == 0 ? 112 : 48;
            double a = -Math.PI / 2 + i * Math.PI / 5;
            double x = S / 2.0 + Math.cos(a) * r, y = S / 2.0 + 8 + Math.sin(a) * r;
            if (i == 0) p.moveTo(x, y); else p.lineTo(x, y);
        }
        p.closePath();
        return round(p, 14);
    }

    static Shape moon() {
        Area a = new Area(new Ellipse2D.Double(S / 2.0 - 100, S / 2.0 - 100, 200, 200));
        a.subtract(new Area(new Ellipse2D.Double(S / 2.0 - 40, S / 2.0 - 138, 190, 190)));
        return a;
    }

    static Shape bolt() {
        Path2D p = new Path2D.Double();
        p.moveTo(214, 70); p.lineTo(112, 214); p.lineTo(184, 214);
        p.lineTo(162, 316); p.lineTo(272, 160); p.lineTo(198, 160); p.closePath();
        return round(p, 10);
    }

    static Shape heart() {
        Path2D p = new Path2D.Double();
        double cx = S / 2.0, top = 128;
        p.moveTo(cx, top + 30);
        p.curveTo(cx - 20, top - 40, cx - 130, top - 20, cx - 118, top + 70);
        p.curveTo(cx - 108, top + 130, cx - 40, top + 160, cx, top + 200);
        p.curveTo(cx + 40, top + 160, cx + 108, top + 130, cx + 118, top + 70);
        p.curveTo(cx + 130, top - 20, cx + 20, top - 40, cx, top + 30);
        p.closePath();
        return p;
    }

    static Shape note() {
        Area a = new Area();
        AffineTransform tilt = AffineTransform.getRotateInstance(-0.45, 0, 0);
        for (double[] head : new double[][]{{138, 262}, {252, 238}}) {
            Shape e = new Ellipse2D.Double(-40, -28, 80, 56);
            AffineTransform t = AffineTransform.getTranslateInstance(head[0], head[1]);
            t.concatenate(tilt);
            a.add(new Area(t.createTransformedShape(e)));
        }
        a.add(new Area(new Rectangle2D.Double(160, 110, 18, 150)));
        a.add(new Area(new Rectangle2D.Double(274, 86, 18, 150)));
        Path2D beam = new Path2D.Double();
        beam.moveTo(160, 110); beam.lineTo(292, 86); beam.lineTo(292, 128); beam.lineTo(160, 152);
        beam.closePath();
        a.add(new Area(beam));
        return a;
    }

    static Shape leaf() {
        Path2D p = new Path2D.Double();
        p.moveTo(110, 286);
        p.curveTo(90, 150, 190, 80, 300, 84);
        p.curveTo(310, 200, 240, 300, 110, 286);
        p.closePath();
        Area a = new Area(p);
        Path2D rib = new Path2D.Double();
        rib.moveTo(96, 304); rib.curveTo(150, 230, 210, 170, 270, 118);
        a.subtract(new Area(new BasicStroke(12, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
                .createStrokedShape(rib)));
        a.add(new Area(new BasicStroke(14, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
                .createStrokedShape(new Line2D.Double(84, 318, 112, 288))));
        return a;
    }

    static void planet(Graphics2D g, boolean shadow) {
        Shape ring = AffineTransform.getRotateInstance(-0.35, S / 2.0, S / 2.0).createTransformedShape(
                new Ellipse2D.Double(S / 2.0 - 150, S / 2.0 - 40, 300, 80));
        Shape stroke = new BasicStroke(16).createStrokedShape(ring);
        Area body = new Area(new Ellipse2D.Double(S / 2.0 - 82, S / 2.0 - 82, 164, 164));
        Area back = new Area(stroke);
        back.subtract(new Area(new Ellipse2D.Double(S / 2.0 - 98, S / 2.0 - 98, 196, 196)));
        Area front = new Area(stroke);
        front.intersect(new Area(new Rectangle2D.Double(0, S / 2.0 + 4, S, S)));
        Area all = new Area(body);
        all.add(back);
        all.add(front);
        g.fill(all);
        if (!shadow) {
            // Der vordere Ring trennt sich mit einer feinen Luecke vom Planeten.
            Area gap = new Area(new BasicStroke(30).createStrokedShape(ring));
            gap.intersect(new Area(new Rectangle2D.Double(0, S / 2.0 + 4, S, S)));
            gap.intersect(body);
            gap.subtract(front);
            Paint old = g.getPaint();
            g.setColor(new Color(0x1E9AC4));
            g.fill(gap);
            g.setPaint(old);
        }
    }

    static void waves(Graphics2D g) {
        g.setStroke(new BasicStroke(22, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        for (int i = 0; i < 3; i++) {
            double y = 140 + i * 56;
            Path2D w = new Path2D.Double();
            w.moveTo(92, y);
            w.curveTo(132, y - 36, 162, y - 36, 192, y);
            w.curveTo(222, y + 36, 252, y + 36, 292, y);
            g.draw(w);
        }
    }

    /** Spitze Ecken leicht runden: Umriss mit rundem Strich verdicken. */
    static Shape round(Shape s, float r) {
        Area a = new Area(s);
        a.add(new Area(new BasicStroke(r, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND).createStrokedShape(s)));
        return a;
    }
}
