package de.kachelhome.launcher;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.SoundPool;
import android.os.SystemClock;

/** Leise, kurze Menuetoene aus res/raw (erzeugt von design/MakeSounds.java). */
final class Sounds {

    private static final float VOLUME = 0.5f;

    private final SoundPool pool;
    private final int move, select, back;
    private long lastMove;
    boolean enabled = true;

    Sounds(Context context) {
        pool = new SoundPool.Builder()
                .setMaxStreams(3)
                .setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build())
                .build();
        move = pool.load(context, R.raw.sound_move, 1);
        select = pool.load(context, R.raw.sound_select, 1);
        back = pool.load(context, R.raw.sound_back, 1);
    }

    /** Fokus wandert weiter; bei gehaltener Taste nicht oefter als alle 45 ms. */
    void move() {
        long now = SystemClock.uptimeMillis();
        if (now - lastMove < 45) {
            return;
        }
        lastMove = now;
        play(move, 0.8f);
    }

    void select() {
        play(select, 1f);
    }

    void back() {
        play(back, 1f);
    }

    private void play(int id, float gain) {
        if (enabled) {
            pool.play(id, VOLUME * gain, VOLUME * gain, 1, 0, 1f);
        }
    }

    void release() {
        pool.release();
    }
}
