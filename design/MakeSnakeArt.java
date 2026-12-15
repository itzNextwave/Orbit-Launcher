import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** Zeichnet Symbol und Banner fuer Snake: flach, aus dem Spielraster selbst gebaut. */
public class MakeSnakeArt {
    static final Color GROUND = new Color(0x17, 0x17, 0x1B);
    static final Color BODY = new Color(0x30, 0xD1, 0x58);
    static final Color HEAD = new Color(0x6B, 0xE5, 0x8A);
    static final Color FOOD = new Color(0xFF, 0x7A, 0x1A);

    public static void main(String[] a) throws Exception {
        File out = new File(a[0]);
        // Banner 640x360, Raster 16x9
        int[][] path = {{3,6},{4,6},{5,6},{6,6},{7,6},{7,5},{7,4},{8,4},{9,4},{10,4},{11,4},{11,5},{12,5}};
        BufferedImage banner = new BufferedImage(640, 360, BufferedImage.TYPE_INT_ARGB);
        draw(banner, 40, 0, 0, path, new int[]{14, 5}, 1, 0);
        ImageIO.write(banner, "png", new File(out, "banner.png"));
        // Symbol 256x256, Raster 6x6 (Zellen 40, Mitte versetzt)
        int[][] small = {{1,4},{2,4},{3,4},{3,3},{3,2},{4,2}};
        BufferedImage icon = new BufferedImage(256, 256, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = icon.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(GROUND);
        g.fill(new RoundRectangle2D.Float(0, 0, 256, 256, 56, 56));
        g.dispose();
        draw(icon, 36, 20, 20, small, new int[]{4, 0}, 1, 0);
        ImageIO.write(icon, "png", new File(out, "icon.png"));
    }

    static void draw(BufferedImage img, int cell, int ox, int oy, int[][] path, int[] food, int dx, int dy) {
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        if (ox == 0 && oy == 0) {
            g.setColor(GROUND);
            g.fillRect(0, 0, img.getWidth(), img.getHeight());
        }
        g.setColor(FOOD);
        g.fill(new Ellipse2D.Float(ox + food[0] * cell + cell * 0.12f, oy + food[1] * cell + cell * 0.12f, cell * 0.76f, cell * 0.76f));
        for (int i = 0; i < path.length; i++) {
            boolean head = i == path.length - 1;
            int alpha = head ? 255 : 90 + (int) (165f * i / path.length);
            Color c = head ? HEAD : BODY;
            g.setColor(new Color(c.getRed(), c.getGreen(), c.getBlue(), alpha));
            g.fill(new RoundRectangle2D.Float(ox + path[i][0] * cell + cell * 0.06f, oy + path[i][1] * cell + cell * 0.06f,
                    cell * 0.88f, cell * 0.88f, cell * 0.32f, cell * 0.32f));
        }
        int[] h = path[path.length - 1];
        g.setColor(GROUND);
        float mx = ox + h[0] * cell + cell / 2f + dx * cell * 0.18f;
        float my = oy + h[1] * cell + cell / 2f + dy * cell * 0.18f;
        float sx = -dy * cell * 0.2f, sy = dx * cell * 0.2f;
        g.fill(new Ellipse2D.Float(mx + sx - cell * 0.09f, my + sy - cell * 0.09f, cell * 0.18f, cell * 0.18f));
        g.fill(new Ellipse2D.Float(mx - sx - cell * 0.09f, my - sy - cell * 0.09f, cell * 0.18f, cell * 0.18f));
        g.dispose();
    }
}
