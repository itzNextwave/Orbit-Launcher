import java.io.*;

/**
 * Eigene, sehr kurze Menuetoene (Sinus mit schnellem Ausklingen), als WAV.
 * Aufruf: Zielordner (res/raw).
 */
public class MakeSounds {
    static final int RATE = 44100;

    public static void main(String[] args) throws Exception {
        File dir = new File(args[0]);
        // Weiterbewegen: leises, helles Ticken.
        write(new File(dir, "sound_move.wav"), tone(0.030, 0.22, 0.004, new double[]{2300, 4600}, new double[]{1, 0.25}, 0));
        // Auswaehlen: kurzer, runder Doppelton.
        double[] a = tone(0.070, 0.26, 0.016, new double[]{1180}, new double[]{1}, 0);
        double[] b = tone(0.070, 0.20, 0.016, new double[]{1770}, new double[]{1}, 0);
        double[] select = new double[(int) (RATE * 0.095)];
        add(select, a, 0);
        add(select, b, (int) (RATE * 0.022));
        write(new File(dir, "sound_select.wav"), select);
        // Zurueck: etwas tiefer und nach unten gleitend.
        write(new File(dir, "sound_back.wav"), tone(0.075, 0.24, 0.018, new double[]{980}, new double[]{1}, -320));
    }

    /** Sinustoene mit Einblenden (2 ms) und exponentiellem Ausklingen; glide in Hz ueber die Dauer. */
    static double[] tone(double seconds, double volume, double decay, double[] freqs, double[] gains, double glide) {
        int n = (int) (RATE * seconds);
        double[] out = new double[n];
        double[] phase = new double[freqs.length];
        for (int i = 0; i < n; i++) {
            double t = (double) i / RATE;
            double env = Math.exp(-t / decay) * Math.min(1, t / 0.002);
            double v = 0;
            for (int k = 0; k < freqs.length; k++) {
                double f = freqs[k] + glide * t / seconds;
                phase[k] += 2 * Math.PI * f / RATE;
                v += Math.sin(phase[k]) * gains[k];
            }
            out[i] = v * env * volume;
        }
        // Ganz am Ende sanft auf null.
        for (int i = 0; i < Math.min(n, 88); i++) {
            out[n - 1 - i] *= i / 88.0;
        }
        return out;
    }

    static void add(double[] into, double[] part, int offset) {
        for (int i = 0; i < part.length && offset + i < into.length; i++) {
            into[offset + i] += part[i];
        }
    }

    static void write(File file, double[] samples) throws Exception {
        try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(file)))) {
            int data = samples.length * 2;
            out.writeBytes("RIFF"); le32(out, 36 + data); out.writeBytes("WAVE");
            out.writeBytes("fmt "); le32(out, 16); le16(out, 1); le16(out, 1);
            le32(out, RATE); le32(out, RATE * 2); le16(out, 2); le16(out, 16);
            out.writeBytes("data"); le32(out, data);
            for (double s : samples) {
                le16(out, (int) Math.round(Math.max(-1, Math.min(1, s)) * 32767));
            }
        }
    }

    static void le32(DataOutputStream out, int v) throws IOException {
        out.write(v); out.write(v >> 8); out.write(v >> 16); out.write(v >> 24);
    }

    static void le16(DataOutputStream out, int v) throws IOException {
        out.write(v); out.write(v >> 8);
    }
}
