import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** Setup-Symbol und -Banner: das Orbit-Logo mit einem orangen "SETUP"-Schild. Aufruf: Zielordner. */
public class MakeSetupArt {
    public static void main(String[] args) throws Exception {
        File out = new File(args[0]);
        out.mkdirs();
        BufferedImage banner = ImageIO.read(new File("design/logo-banner.png"));
        Graphics2D g = banner.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        int w = banner.getWidth(), h = banner.getHeight();
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 15));
        String t = "SETUP";
        int tw = g.getFontMetrics().stringWidth(t), pw = tw + 24, ph = 28;
        int x = w - pw - 16, y = h - ph - 14;
        g.setColor(new Color(0xFF7A1A));
        g.fillRoundRect(x, y, pw, ph, ph, ph);
        g.setColor(new Color(0x17171B));
        g.drawString(t, x + 12, y + 19);
        g.dispose();
        ImageIO.write(banner, "png", new File(out, "banner.png"));

        BufferedImage icon = ImageIO.read(new File("design/logo-icon.png"));
        g = icon.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        int s = icon.getWidth();
        g.setColor(new Color(0xFF7A1A));
        int r = s / 5;
        g.fillOval(s - r - s / 10, s - r - s / 10, r, r); // oranger Punkt unten rechts als Unterschied zu Orbit
        g.dispose();
        ImageIO.write(icon, "png", new File(out, "icon.png"));
    }
}
