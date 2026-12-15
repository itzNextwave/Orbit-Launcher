import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Random;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;

/**
 * Erzeugt alle Hintergruende samt weicher Fassung.
 * Aufruf: Zielordner, danach beliebig viele name=bilddatei fuer vorhandene Bilder.
 */
public class MakeWallpapers {

    static final int W = 1920, H = 1080;
    static File dir;

    public static void main(String[] args) throws Exception {
        dir = new File(args[0]);
        // name=datei uebernimmt ein Bild; ein blosser Name erzeugt nur diesen Hintergrund.
        java.util.Set<String> only = new java.util.HashSet<>();
        for (int i = 1; i < args.length; i++) {
            String[] pair = args[i].split("=", 2);
            if (pair.length == 2) {
                save(pair[0], fit(ImageIO.read(new File(pair[1]))));
            } else {
                only.add(pair[0]);
            }
        }
        if (!only.isEmpty()) {
            for (String name : only) {
                save(name, (BufferedImage) MakeWallpapers.class.getDeclaredMethod(name).invoke(null));
            }
            return;
        }
        save("aurora", aurora());
        save("wellen", wellen());
        save("duenen", duenen());
        save("kosmos", kosmos());
        save("lichter", lichter());
        save("farben", farben());
        save("nacht", nacht());
        save("glas", glas());
        save("berge", berge());
        save("ozean", ozean());
        save("morgen", morgen());
        save("wald", wald());
        save("graphit", graphit());
    }

    /** Glasblasen mit Lichtkante auf tiefem Blau. */
    static BufferedImage glas() {
        BufferedImage image = canvas();
        Graphics2D g = graphics(image);
        vertical(g, 0, H, 0x0A1440, 0x1A0B3A);
        radial(g, 400, 300, 900, 0x2A5CFF, 150);
        radial(g, 1600, 900, 900, 0xB03AFF, 120);
        double[][] blobs = {{560, 640, 300}, {1300, 380, 230}, {1580, 760, 150}, {920, 250, 110},
                {300, 260, 90}};
        for (double[] b : blobs) {
            double x = b[0], y = b[1], r = b[2];
            Ellipse2D shape = new Ellipse2D.Double(x - r, y - r, 2 * r, 2 * r);
            g.setPaint(new RadialGradientPaint((float) (x - r * 0.3), (float) (y - r * 0.4), (float) (r * 1.4),
                    new float[]{0f, 0.6f, 1f}, new Color[]{alpha(0xFFFFFF, 70), alpha(0x9DB8FF, 34),
                    alpha(0x6F7CFF, 60)}));
            g.fill(shape);
            g.setStroke(new BasicStroke((float) (r * 0.025)));
            g.setPaint(new GradientPaint((float) (x - r), (float) (y - r), alpha(0xFFFFFF, 200),
                    (float) (x + r), (float) (y + r), alpha(0xFFFFFF, 30)));
            g.draw(shape);
            g.setPaint(new GradientPaint((float) x, (float) (y - r), alpha(0xFFFFFF, 120),
                    (float) x, (float) (y - r * 0.4), alpha(0xFFFFFF, 0)));
            g.fill(new Ellipse2D.Double(x - r * 0.6, y - r * 0.9, r * 1.2, r * 0.6));
        }
        g.dispose();
        return image;
    }

    /** Bergketten in der Morgendaemmerung. */
    static BufferedImage berge() {
        BufferedImage image = canvas();
        Graphics2D g = graphics(image);
        vertical(g, 0, H, 0x2B3A78, 0xF2A38C);
        radial(g, 1350, 640, 520, 0xFFD9A8, 170);
        int[] colors = {0x6A6FA8, 0x4D5288, 0x353A6A, 0x22264A, 0x14162E};
        Random random = new Random(9);
        for (int layer = 0; layer < colors.length; layer++) {
            double base = 540 + layer * 110;
            Path2D ridge = new Path2D.Double();
            ridge.moveTo(0, H);
            double y = base;
            for (int x = 0; x <= W + 60; x += 60) {
                y = base - Math.abs(Math.sin(x / (260.0 + layer * 40) + layer)) * (220 - layer * 30)
                        + random.nextInt(26);
                ridge.lineTo(x, y);
            }
            ridge.lineTo(W, H);
            ridge.closePath();
            g.setColor(new Color(colors[layer]));
            g.fill(ridge);
        }
        g.dispose();
        return image;
    }

    /** Tiefsee mit Lichtstrahlen von oben. */
    static BufferedImage ozean() {
        BufferedImage image = canvas();
        Graphics2D g = graphics(image);
        vertical(g, 0, H, 0x0E6C8F, 0x03122A);
        radial(g, 960, -200, 900, 0x7FE3FF, 140);
        Random random = new Random(17);
        for (int i = 0; i < 14; i++) {
            double x = 200 + random.nextDouble() * 1500, spread = 60 + random.nextDouble() * 140;
            Path2D ray = new Path2D.Double();
            ray.moveTo(x - 30, 0); ray.lineTo(x + 30, 0);
            ray.lineTo(x + spread + 200, H); ray.lineTo(x - spread + 200, H); ray.closePath();
            g.setPaint(new GradientPaint(0, 0, alpha(0xBFF4FF, 24 + random.nextInt(20)), 0, 800,
                    alpha(0xBFF4FF, 0)));
            g.fill(ray);
        }
        for (int i = 0; i < 70; i++) {
            float r = 2 + random.nextFloat() * 6;
            float x = random.nextFloat() * W, y = 300 + random.nextFloat() * 780;
            g.setColor(new Color(255, 255, 255, 30 + random.nextInt(60)));
            g.draw(new Ellipse2D.Float(x, y, r, r));
        }
        g.dispose();
        return image;
    }

    /** Pastell wie ein frueher Morgen. */
    static BufferedImage morgen() {
        BufferedImage image = canvas();
        Graphics2D g = graphics(image);
        vertical(g, 0, H, 0x8FB7FF, 0xFFC2D1);
        radial(g, 300, 900, 900, 0xFFE0B5, 200);
        radial(g, 1650, 200, 800, 0xB9A2FF, 170);
        radial(g, 1100, 700, 600, 0xFFFFFF, 70);
        g.dispose();
        return image;
    }

    /** Nebliger Wald im Abendlicht. */
    static BufferedImage wald() {
        BufferedImage image = canvas();
        Graphics2D g = graphics(image);
        vertical(g, 0, H, 0x16324A, 0x6E8F7A);
        Random random = new Random(29);
        int[] colors = {0x4E6E68, 0x37554F, 0x243D3A, 0x142624, 0x0A1514};
        for (int layer = 0; layer < colors.length; layer++) {
            double ground = 640 + layer * 95;
            g.setColor(new Color(colors[layer]));
            g.fillRect(0, (int) ground, W, H);
            for (int x = -40; x < W + 40; x += 34 + random.nextInt(40)) {
                double h = 140 + random.nextInt(160) + layer * 40;
                double w = h * 0.28;
                Path2D tree = new Path2D.Double();
                tree.moveTo(x, ground - h); tree.lineTo(x + w, ground + 4); tree.lineTo(x - w, ground + 4);
                tree.closePath();
                g.fill(tree);
            }
            // Nebel zwischen den Reihen.
            g.setPaint(new GradientPaint(0, (float) ground - 60, alpha(0xC8DCD2, 0), 0, (float) ground + 40,
                    alpha(0xC8DCD2, 46)));
            g.fillRect(0, (int) ground - 60, W, 100);
        }
        g.dispose();
        return image;
    }

    /** Schlichtes Graphit mit feinem Glanz. */
    static BufferedImage graphit() {
        BufferedImage image = canvas();
        Graphics2D g = graphics(image);
        vertical(g, 0, H, 0x2A2C31, 0x111214);
        g.setPaint(new GradientPaint(0, 0, alpha(0xFFFFFF, 0), 1400, 900, alpha(0xFFFFFF, 26)));
        Path2D sheen = new Path2D.Double();
        sheen.moveTo(700, 0); sheen.lineTo(1300, 0); sheen.lineTo(700, H); sheen.lineTo(100, H);
        sheen.closePath();
        g.fill(sheen);
        radial(g, 1500, 200, 700, 0x5A6170, 90);
        g.dispose();
        return image;
    }

    static BufferedImage aurora() {
        BufferedImage image = canvas();
        Graphics2D g = graphics(image);
        vertical(g, 0, H, 0x030814, 0x0B2233);
        stars(g, new Random(11), 420, 800);
        int[] colors = {0x3CF0B0, 0x2BC6D8, 0x7A6CF0};
        for (int band = 0; band < 3; band++) {
            double phase = band * 2.1;
            for (int x = 0; x < W; x += 3) {
                double base = 420 + band * 70 + Math.sin(x / 260.0 + phase) * 110
                        + Math.sin(x / 97.0 + phase * 2) * 34;
                double height = 260 + Math.sin(x / 150.0 + phase) * 90;
                double glow = 0.55 + 0.45 * Math.sin(x / 41.0 + phase * 3) * Math.sin(x / 173.0);
                int alpha = (int) (20 + 62 * Math.max(0, glow));
                g.setPaint(new LinearGradientPaint(x, (float) (base - height), x, (float) (base + 30),
                        new float[]{0f, 0.82f, 1f}, new Color[]{alpha(colors[band], 0),
                        alpha(colors[band], alpha), alpha(colors[band], 0)}));
                g.fill(new Rectangle2D.Double(x, base - height, 3, height + 30));
            }
        }
        Random random = new Random(5);
        g.setColor(new Color(0x020509));
        Path2D hills = new Path2D.Double();
        hills.moveTo(0, H);
        for (int x = 0; x <= W; x += 40) {
            hills.lineTo(x, 880 + Math.sin(x / 310.0) * 60 + random.nextInt(18));
        }
        hills.lineTo(W, H);
        g.fill(hills);
        g.dispose();
        return image;
    }

    static BufferedImage wellen() {
        BufferedImage image = canvas();
        Graphics2D g = graphics(image);
        vertical(g, 0, H, 0x1A0B2E, 0x2A0E36);
        int[] from = {0xFF7A59, 0xF2456E, 0xC22E93, 0x7B2CB0, 0x3F2A9E, 0x1E2C7A};
        int[] to = {0xFFC36B, 0xFF7E7E, 0xE84AA8, 0xA548D0, 0x5E4BC8, 0x2C4AA8};
        for (int i = 0; i < from.length; i++) {
            double top = 300 + i * 125;
            Path2D wave = new Path2D.Double();
            wave.moveTo(0, H);
            wave.lineTo(0, top + Math.sin(i * 1.7) * 90);
            wave.curveTo(420, top - 210 + i * 30, 820, top + 230 - i * 22,
                    1250, top - 20);
            wave.curveTo(1520, top - 190 + i * 12, 1760, top + 40, W, top - 130 + i * 26);
            wave.lineTo(W, H);
            wave.closePath();
            for (int s = 26; s > 0; s -= 3) {
                g.setColor(new Color(0, 0, 0, 7));
                g.fill(AffineTransform.getTranslateInstance(0, -s).createTransformedShape(wave));
            }
            g.setPaint(new GradientPaint(0, (float) top, new Color(from[i]),
                    W, (float) top + 260, new Color(to[i])));
            g.fill(wave);
        }
        g.dispose();
        return image;
    }

    static BufferedImage duenen() {
        BufferedImage image = canvas();
        Graphics2D g = graphics(image);
        vertical(g, 0, 700, 0x16204A, 0xF0A871);
        g.setColor(new Color(0xF0A871));
        g.fillRect(0, 700, W, H - 700);
        radial(g, 560, 520, 380, 0xFFE2B8, 150);
        g.setColor(new Color(0xFFEBCB));
        g.fill(new Ellipse2D.Float(500, 460, 120, 120));
        int[] light = {0xD98A62, 0xC06A4C, 0x96483F, 0x612B37};
        int[] dark = {0x9C5763, 0x78384E, 0x4C1F3C, 0x250F2A};
        for (int i = 0; i < light.length; i++) {
            double top = 620 + i * 105;
            double peak = i % 2 == 0 ? 1350 - i * 90 : 620 + i * 80;
            Path2D dune = new Path2D.Double();
            dune.moveTo(0, top + 90);
            dune.curveTo(peak * 0.4, top + 70, peak * 0.75, top - 70, peak, top - 60);
            dune.curveTo(peak + (W - peak) * 0.3, top - 40, W - 250, top + 90, W, top + 40);
            dune.lineTo(W, H);
            dune.lineTo(0, H);
            dune.closePath();
            g.setPaint(new GradientPaint(0, (float) top - 60, new Color(light[i]),
                    0, (float) top + 260, new Color(dark[i])));
            g.fill(dune);
            Path2D shade = new Path2D.Double();
            shade.moveTo(peak, top - 60);
            shade.curveTo(peak + 60, top + 40, peak - 160, top + 150, peak - 40, H);
            shade.lineTo(W, H);
            shade.lineTo(W, top + 40);
            shade.curveTo(W - 250, top + 90, peak + (W - peak) * 0.3, top - 40, peak, top - 60);
            g.setColor(alpha(dark[i], 120));
            g.fill(shade);
        }
        g.dispose();
        return image;
    }

    static BufferedImage kosmos() {
        BufferedImage image = canvas();
        Graphics2D g = graphics(image);
        g.setColor(new Color(0x05040F));
        g.fillRect(0, 0, W, H);
        Random random = new Random(23);
        int[] clouds = {0x5B2A86, 0x1F4E9E, 0xB0386F, 0x1E7E8C};
        for (int i = 0; i < 260; i++) {
            double t = random.nextDouble();
            int x = (int) (t * W + random.nextGaussian() * 120);
            int y = (int) (900 - t * 720 + random.nextGaussian() * 110);
            radial(g, x, y, 60 + random.nextInt(190),
                    clouds[(int) Math.min(3, Math.max(0, t * 4 + random.nextGaussian() * 0.5))], 26);
        }
        stars(g, random, 1500, H);
        for (int i = 0; i < 14; i++) {
            int x = random.nextInt(W), y = random.nextInt(H);
            radial(g, x, y, 16, 0xCFE0FF, 150);
            g.setColor(Color.WHITE);
            g.fill(new Ellipse2D.Float(x - 2, y - 2, 4, 4));
        }
        g.dispose();
        return image;
    }

    static BufferedImage lichter() {
        BufferedImage image = canvas();
        Graphics2D g = graphics(image);
        vertical(g, 0, H, 0x0E1226, 0x1B1030);
        Random random = new Random(41);
        int[] colors = {0xFFB25C, 0xFF6F91, 0x6FA8FF, 0x8CF0D0, 0xC59BFF};
        for (int i = 0; i < 90; i++) {
            float r = 18 + random.nextFloat() * random.nextFloat() * 130;
            float x = random.nextFloat() * W;
            float y = (float) (H * 0.62 + random.nextGaussian() * 250);
            int color = colors[random.nextInt(colors.length)];
            g.setPaint(new RadialGradientPaint(x, y, r, new float[]{0f, 0.86f, 1f},
                    new Color[]{alpha(color, 46), alpha(color, 70), alpha(color, 0)}));
            g.fill(new Ellipse2D.Float(x - r, y - r, 2 * r, 2 * r));
        }
        g.dispose();
        return image;
    }

    /** Frueherer Hintergrund: weiche Farbflaechen. */
    static BufferedImage farben() {
        BufferedImage image = canvas();
        Graphics2D g = graphics(image);
        g.setColor(new Color(0x101A33));
        g.fillRect(0, 0, W, H);
        radial(g, 320, 220, 1040, 0x2F5C9E, 255);
        radial(g, 1640, 80, 920, 0x7A4E8C, 255);
        radial(g, 1120, 1040, 1080, 0x1F7A78, 255);
        radial(g, 1840, 860, 720, 0xC0645A, 255);
        g.dispose();
        return image;
    }

    /** Allererster Hintergrund: ruhiges Dunkel. */
    static BufferedImage nacht() {
        BufferedImage image = canvas();
        Graphics2D g = graphics(image);
        vertical(g, 0, H, 0x1C202B, 0x0B0C10);
        g.dispose();
        return image;
    }

    // ---------- Hilfen

    static BufferedImage canvas() {
        return new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
    }

    static Graphics2D graphics(BufferedImage image) {
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        return g;
    }

    static Color alpha(int rgb, int a) {
        return new Color(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, a);
    }

    static void vertical(Graphics2D g, int top, int bottom, int from, int to) {
        g.setPaint(new GradientPaint(0, top, new Color(from), 0, bottom, new Color(to)));
        g.fillRect(0, top, W, bottom - top);
    }

    static void radial(Graphics2D g, int x, int y, int r, int color, int a) {
        g.setPaint(new RadialGradientPaint(x, y, r, new float[]{0f, 1f},
                new Color[]{alpha(color, a), alpha(color, 0)}));
        g.fillOval(x - r, y - r, 2 * r, 2 * r);
    }

    static void stars(Graphics2D g, Random random, int count, int maxY) {
        for (int i = 0; i < count; i++) {
            float size = 0.7f + random.nextFloat() * random.nextFloat() * 2.4f;
            g.setColor(new Color(255, 255, 255, 40 + random.nextInt(170)));
            g.fill(new Ellipse2D.Float(random.nextFloat() * W, random.nextFloat() * maxY,
                    size, size));
        }
    }

    static BufferedImage fit(BufferedImage source) {
        double scale = Math.max((double) W / source.getWidth(), (double) H / source.getHeight());
        int w = (int) Math.round(source.getWidth() * scale);
        int h = (int) Math.round(source.getHeight() * scale);
        BufferedImage out = canvas();
        Graphics2D g = graphics(out);
        g.drawImage(source, (W - w) / 2, (H - h) / 2, w, h, null);
        g.dispose();
        return out;
    }

    static BufferedImage scale(BufferedImage source, int w, int h) {
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = graphics(out);
        g.drawImage(source, 0, 0, w, h, null);
        g.dispose();
        return out;
    }

    /** Bild mit etwas Rauschen gegen Farbstufen, dazu die weiche Fassung fuer die Glasflaechen. */
    static void save(String name, BufferedImage image) throws Exception {
        Random noise = new Random(3);
        for (int y = 0; y < H; y++) {
            for (int x = 0; x < W; x++) {
                int rgb = image.getRGB(x, y);
                int n = noise.nextInt(3) - 1;
                int r = Math.max(0, Math.min(255, (rgb >> 16 & 255) + n));
                int g = Math.max(0, Math.min(255, (rgb >> 8 & 255) + n));
                int b = Math.max(0, Math.min(255, (rgb & 255) + n));
                image.setRGB(x, y, r << 16 | g << 8 | b);
            }
        }
        jpeg(image, new File(dir, "bg_" + name + ".jpg"), 0.9f);
        BufferedImage small = image;
        while (small.getWidth() > 120) {
            small = scale(small, small.getWidth() / 2, small.getHeight() / 2);
        }
        jpeg(scale(scale(small, 240, 135), 480, 270),
                new File(dir, "bg_" + name + "_blur.jpg"), 0.9f);
    }

    static void jpeg(BufferedImage image, File file, float quality) throws Exception {
        file.delete();
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpg").next();
        ImageWriteParam param = writer.getDefaultWriteParam();
        param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
        param.setCompressionQuality(quality);
        try (ImageOutputStream out = ImageIO.createImageOutputStream(file)) {
            writer.setOutput(out);
            writer.write(null, new IIOImage(image, null, null), param);
        }
        writer.dispose();
    }
}
