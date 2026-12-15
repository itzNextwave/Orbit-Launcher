package de.kachelhome.snake;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.View;

import java.util.ArrayDeque;
import java.util.Locale;
import java.util.Random;

/** Spielfeld, Regeln und Zeichnen. Wand und eigener Koerper beenden das Spiel. */
final class GameView extends View {

    private static final int COLS = 32;
    private static final int ROWS = 18;
    private static final int START_DELAY = 150;
    private static final int MIN_DELAY = 70;

    private enum State { READY, PLAYING, PAUSED, OVER }

    private static final int GROUND = 0xFF141418;
    private static final int BOARD = 0xFF1D1D23;
    private static final int BODY = 0xFF30D158;
    private static final int HEAD = 0xFF6BE58A;
    private static final int FOOD = 0xFFFF7A1A;

    private final boolean german = "de".equals(Locale.getDefault().getLanguage());
    private final SharedPreferences prefs;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Random random = new Random();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    private final ArrayDeque<Integer> snake = new ArrayDeque<>(); // vorn = Kopf, Zelle = y * COLS + x
    private final boolean[] occupied = new boolean[COLS * ROWS];
    private int dx = 1;
    private int dy = 0;
    private int nextDx = 1;
    private int nextDy = 0;
    private int food;
    private int score;
    private int best;
    private int eaten;
    private State state = State.READY;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (state != State.PLAYING) {
                return;
            }
            step();
            invalidate();
            if (state == State.PLAYING) {
                handler.postDelayed(this, Math.max(MIN_DELAY, START_DELAY - eaten * 3));
            }
        }
    };

    GameView(Context context) {
        super(context);
        prefs = context.getSharedPreferences("snake", Context.MODE_PRIVATE);
        best = prefs.getInt("best", 0);
        setFocusable(true);
        reset();
    }

    private void reset() {
        snake.clear();
        java.util.Arrays.fill(occupied, false);
        int y = ROWS / 2;
        for (int x = 8; x >= 5; x--) { // Kopf zuerst
            snake.addLast(y * COLS + x);
            occupied[y * COLS + x] = true;
        }
        dx = nextDx = 1;
        dy = nextDy = 0;
        score = 0;
        eaten = 0;
        placeFood();
    }

    private void placeFood() {
        if (snake.size() >= COLS * ROWS) {
            food = -1;
            return;
        }
        int cell;
        do {
            cell = random.nextInt(COLS * ROWS);
        } while (occupied[cell]);
        food = cell;
    }

    private void step() {
        dx = nextDx;
        dy = nextDy;
        int head = snake.peekFirst();
        int x = head % COLS + dx;
        int y = head / COLS + dy;
        if (x < 0 || y < 0 || x >= COLS || y >= ROWS) {
            gameOver();
            return;
        }
        int cell = y * COLS + x;
        boolean grows = cell == food;
        if (!grows) {
            int tail = snake.removeLast(); // das Schwanzende macht Platz, bevor der Kopf es betritt
            occupied[tail] = false;
        }
        if (occupied[cell]) {
            gameOver();
            return;
        }
        snake.addFirst(cell);
        occupied[cell] = true;
        if (grows) {
            eaten++;
            score += 10;
            if (score > best) {
                best = score;
                prefs.edit().putInt("best", best).apply();
            }
            placeFood();
            if (food < 0) {
                gameOver(); // Feld voll: gewonnen
            }
        }
    }

    private void gameOver() {
        state = State.OVER;
    }

    void pause() {
        handler.removeCallbacks(tick);
        if (state == State.PLAYING) {
            state = State.PAUSED;
        }
        invalidate();
    }

    private void resume() {
        state = State.PLAYING;
        handler.removeCallbacks(tick);
        handler.postDelayed(tick, 200);
        invalidate();
    }

    /** Liefert true, wenn die Taste verarbeitet wurde. */
    boolean key(int code) {
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_UP:
                return turn(0, -1);
            case KeyEvent.KEYCODE_DPAD_DOWN:
                return turn(0, 1);
            case KeyEvent.KEYCODE_DPAD_LEFT:
                return turn(-1, 0);
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                return turn(1, 0);
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
                switch (state) {
                    case READY:
                    case PAUSED:
                        resume();
                        break;
                    case PLAYING:
                        pause();
                        break;
                    default:
                        reset();
                        resume();
                }
                return true;
            case KeyEvent.KEYCODE_BACK:
                if (state == State.PLAYING) {
                    pause(); // erst anhalten, ein zweites Mal Zurueck beendet
                    return true;
                }
                return false;
            default:
                return false;
        }
    }

    private boolean turn(int ndx, int ndy) {
        if (state == State.OVER) {
            return true;
        }
        // Nicht direkt zurueck in den eigenen Koerper; die Richtung gilt ab dem naechsten Schritt.
        if (ndx != -dx || ndy != -dy) {
            nextDx = ndx;
            nextDy = ndy;
        }
        if (state == State.READY || state == State.PAUSED) {
            resume();
        }
        return true;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        canvas.drawColor(GROUND);

        float top = h * 0.11f;
        float cell = Math.min(w * 0.96f / COLS, (h - top - h * 0.03f) / ROWS);
        float left = (w - cell * COLS) / 2f;
        float boardTop = top;

        // Kopfzeile
        paint.setTypeface(Typeface.create(Typeface.SANS_SERIF, 700, false));
        paint.setTextSize(h * 0.045f);
        paint.setColor(Color.WHITE);
        paint.setTextAlign(Paint.Align.LEFT);
        canvas.drawText((german ? "Punkte " : "Score ") + score, left, top * 0.68f, paint);
        paint.setColor(0x99FFFFFF);
        paint.setTextAlign(Paint.Align.RIGHT);
        canvas.drawText((german ? "Rekord " : "Best ") + best, left + cell * COLS, top * 0.68f, paint);

        // Spielfeld
        rect.set(left, boardTop, left + cell * COLS, boardTop + cell * ROWS);
        paint.setColor(BOARD);
        canvas.drawRoundRect(rect, cell * 0.8f, cell * 0.8f, paint);

        // Futter
        if (food >= 0) {
            float fx = left + (food % COLS + 0.5f) * cell;
            float fy = boardTop + (food / COLS + 0.5f) * cell;
            paint.setColor(FOOD);
            canvas.drawCircle(fx, fy, cell * 0.38f, paint);
        }

        // Schlange: der Schwanz wird leicht durchsichtig
        int index = 0;
        int count = snake.size();
        for (int c : snake) {
            float cx = left + (c % COLS) * cell;
            float cy = boardTop + (c / COLS) * cell;
            rect.set(cx + cell * 0.06f, cy + cell * 0.06f, cx + cell * 0.94f, cy + cell * 0.94f);
            int color = index == 0 ? HEAD : BODY;
            int alpha = index == 0 ? 255 : 255 - (int) (120f * index / Math.max(1, count));
            paint.setColor((alpha << 24) | (color & 0xFFFFFF));
            canvas.drawRoundRect(rect, cell * 0.32f, cell * 0.32f, paint);
            if (index == 0) {
                drawEyes(canvas, cx, cy, cell);
            }
            index++;
        }

        if (state != State.PLAYING) {
            drawNotice(canvas, w, h);
        }
    }

    private void drawEyes(Canvas canvas, float cx, float cy, float cell) {
        paint.setColor(0xFF141418);
        float mx = cx + cell / 2f + dx * cell * 0.18f;
        float my = cy + cell / 2f + dy * cell * 0.18f;
        float sx = -dy * cell * 0.2f; // zur Seite versetzt, senkrecht zur Richtung
        float sy = dx * cell * 0.2f;
        canvas.drawCircle(mx + sx, my + sy, cell * 0.09f, paint);
        canvas.drawCircle(mx - sx, my - sy, cell * 0.09f, paint);
    }

    private void drawNotice(Canvas canvas, int w, int h) {
        paint.setColor(0xB3141418);
        canvas.drawRect(0, 0, w, h, paint);
        String title;
        String line;
        if (state == State.OVER) {
            title = food < 0 && snake.size() >= COLS * ROWS
                    ? (german ? "Geschafft!" : "You won!")
                    : (german ? "Game Over" : "Game over");
            line = (german ? "OK für ein neues Spiel" : "Press OK for a new game");
        } else if (state == State.PAUSED) {
            title = german ? "Pausiert" : "Paused";
            line = german ? "OK oder Pfeiltaste zum Fortsetzen, Zurück zum Beenden"
                    : "OK or an arrow key to continue, Back to quit";
        } else {
            title = "Snake";
            line = german ? "Steuere mit den Pfeiltasten. OK startet und pausiert."
                    : "Steer with the arrow keys. OK starts and pauses.";
        }
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTypeface(Typeface.create(Typeface.SANS_SERIF, 700, false));
        paint.setColor(Color.WHITE);
        paint.setTextSize(h * 0.09f);
        canvas.drawText(title, w / 2f, h * 0.46f, paint);
        if (state == State.OVER) {
            paint.setTextSize(h * 0.05f);
            paint.setColor(BODY);
            canvas.drawText((german ? "Punkte " : "Score ") + score
                    + (score > 0 && score == best ? (german ? "  ·  neuer Rekord" : "  ·  new best") : ""),
                    w / 2f, h * 0.54f, paint);
        }
        paint.setTypeface(Typeface.create(Typeface.SANS_SERIF, 400, false));
        paint.setTextSize(h * 0.04f);
        paint.setColor(0xCCFFFFFF);
        canvas.drawText(line, w / 2f, h * 0.63f, paint);
    }
}
