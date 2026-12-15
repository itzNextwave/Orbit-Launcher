package de.kachelhome.snake;

import android.app.Activity;
import android.os.Bundle;
import android.view.KeyEvent;

/** Ein einfaches Snake fuer die Fernbedienung. Ohne Berechtigungen, ohne Netz. */
public class SnakeActivity extends Activity {

    private GameView game;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        game = new GameView(this);
        game.setKeepScreenOn(true);
        setContentView(game);
    }

    @Override
    protected void onPause() {
        game.pause();
        super.onPause();
    }

    @Override
    public boolean onKeyDown(int code, KeyEvent event) {
        if (game.key(code)) {
            return true;
        }
        return super.onKeyDown(code, event);
    }
}
