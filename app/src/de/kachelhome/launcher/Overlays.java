package de.kachelhome.launcher;

import android.animation.ArgbEvaluator;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ImageSpan;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextClock;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntConsumer;

/** Eigene Menues im selben Fenster: Kontextmenue und App-Auswahl. */
class Overlays {

    interface Toggle {
        /** Schaltet die App um und liefert, ob sie jetzt angezeigt wird. */
        boolean toggle(String pkg);
    }

    private static final int COLUMNS = 6;
    private static final int PICK_W_DP = 112;
    private static final int PICK_H_DP = 67;

    private final Context context;
    private final Tiles tiles;
    private final FrameLayout root;
    private final View behind;
    private FrameLayout open;
    private Runnable onClose;
    private Runnable parent; // wohin die Zurueck-Taste fuehrt
    private LinearLayout panel; // das offene Seitenmenue
    private LinearLayout list;  // dessen scrollbarer Inhalt (ohne Kopfzeile)
    /** Geschlossene Ebenen, die im naechsten Durchlauf ausgeblendet werden. */
    private final List<FrameLayout> leaving = new ArrayList<>();
    private boolean continuing; // ein Seitenmenue folgt direkt auf ein anderes

    Overlays(Context context, Tiles tiles, FrameLayout root, ViewGroup behind) {
        this.context = context;
        this.tiles = tiles;
        this.root = root;
        this.behind = behind;
    }

    boolean isOpen() {
        return open != null;
    }

    /** Wird mit true gerufen, wenn ein Seitenmenue aufgeht, und mit false, wenn alles zu ist. */
    private java.util.function.Consumer<Boolean> openListener;

    void onOpenChanged(java.util.function.Consumer<Boolean> listener) {
        openListener = listener;
    }

    /** Liegt die Ansicht im gerade offenen Menue? */
    boolean contains(View view) {
        for (View v = view; v != null; v = v.getParent() instanceof View ? (View) v.getParent() : null) {
            if (v == open) {
                return open != null;
            }
        }
        return false;
    }

    void close() {
        if (open == null) {
            return;
        }
        context.getSystemService(InputMethodManager.class)
                .hideSoftInputFromWindow(root.getWindowToken(), 0);
        FrameLayout old = open;
        open = null;
        parent = null;
        ((ViewGroup) behind).setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        old.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        old.clearFocus();
        // Erst im naechsten Durchlauf ausblenden: folgt gleich ein Seitenmenue, wird nur getauscht.
        leaving.add(old);
        root.post(() -> {
            if (open == null && openListener != null) {
                openListener.accept(false);
            }
            if (leaving.remove(old)) {
                fadeOut(old);
            }
        });
        Runnable after = onClose;
        onClose = null;
        if (after != null) {
            after.run();
        }
    }

    private void fadeOut(FrameLayout old) {
        if ("side".equals(old.getTag()) && old.getChildCount() > 0) {
            View side = old.getChildAt(0);
            side.animate().translationX(-dp(60)).setDuration(200)
                    .setInterpolator(new DecelerateInterpolator())
                    .setUpdateListener(animation -> side.invalidate()).start();
        }
        old.animate().alpha(0f).setDuration(200)
                .withEndAction(() -> root.removeView(old)).start();
    }

    /** Legt fuer das gerade geoeffnete Menue fest, wohin "Zurueck" fuehrt. */
    void onBack(Runnable up) {
        parent = up;
    }

    /** Zurueck-Taste: eine Ebene hoeher, sonst schliessen. */
    void back() {
        Runnable up = parent;
        close();
        if (up != null) {
            up.run();
        }
    }

    /** 0 = eigenes Bild (Krone), 1 = Standardfigur, danach die Bilder aus design/MakeAvatars. */
    static final int PICTURES = 10;
    private static final int[] AVATARS = {
            R.drawable.avatar_stern, R.drawable.avatar_mond, R.drawable.avatar_blitz,
            R.drawable.avatar_herz, R.drawable.avatar_planet, R.drawable.avatar_note,
            R.drawable.avatar_welle, R.drawable.avatar_blatt,
    };

    private static String pictureName(int index) {
        String[] names = L.english
                ? new String[]{"Crown", "Default", "Star", "Moon", "Bolt", "Heart", "Planet",
                        "Music", "Waves", "Leaf"}
                : new String[]{"Krone", "Standard", "Stern", "Mond", "Blitz", "Herz", "Planet",
                        "Musik", "Wellen", "Blatt"};
        return names[index];
    }
    private final Bitmap[] portraits = new Bitmap[PICTURES];
    private int picture;

    /** 0 = eigenes Bild, 1 = Standardfigur. */
    void setPicture(int index) {
        picture = index;
    }

    /** Rundes Profilbild mit feinem Rand. */
    ImageView avatar() {
        ImageView avatar = new ImageView(context);
        avatar.setImageBitmap(portrait(picture));
        avatar.setForeground(edge(1, 0x66FFFFFF));
        return avatar;
    }

    GradientDrawable edge(float widthDp, int color) {
        GradientDrawable edge = new GradientDrawable();
        edge.setShape(GradientDrawable.OVAL);
        edge.setStroke(dp(widthDp), color);
        return edge;
    }

    /** Das eigene Bild bleibt unveraendert: nur verkleinert und rund gezeichnet. */
    Bitmap portrait(int index) {
        if (portraits[index] != null) {
            return portraits[index];
        }
        int size = dp(96);
        Bitmap portrait = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(portrait);
        if (index == 1) {
            Drawable figure = context.getDrawable(R.drawable.avatar_default);
            figure.setBounds(0, 0, size, size);
            figure.draw(canvas);
        } else {
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inScaled = false;
            options.inSampleSize = index == 0 ? 4 : 1; // Krone: 2000 -> 500 Punkte
            Bitmap image = BitmapFactory.decodeResource(context.getResources(),
                    index == 0 ? R.drawable.profil : AVATARS[index - 2], options);
            while (image.getWidth() >= size * 2) {
                image = Bitmap.createScaledBitmap(
                        image, image.getWidth() / 2, image.getHeight() / 2, true);
            }
            image = Bitmap.createScaledBitmap(image, size, size, true);
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            paint.setShader(new BitmapShader(image, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
            canvas.drawCircle(size / 2f, size / 2f, size / 2f, paint);
        }
        portraits[index] = portrait;
        return portrait;
    }

    /** Auswahl des Profilbilds: zwei runde Vorschaubilder. */
    void pictures(int current, IntConsumer choose, Runnable cancelled) {
        FrameLayout layer = show(0xB0000000, cancelled);

        Glass card = new Glass(context, 28, 0x24FFFFFF);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setClipChildren(false);
        card.setPadding(dp(30), dp(20), dp(30), dp(14));
        card.setClipToPadding(false);
        TextView title = bold(text(L.t("Profilbild ändern", "Change picture"), 20, Color.WHITE, true));
        title.setGravity(Gravity.CENTER);
        card.addView(title);

        LinearLayout line = null;
        View selected = null;
        int[] order = new int[PICTURES]; // Standard zuerst, dann die Krone, dann der Rest
        order[0] = 1;
        order[1] = 0;
        for (int i = 2; i < PICTURES; i++) {
            order[i] = i;
        }
        for (int slot = 0; slot < PICTURES; slot++) {
            if (slot % 5 == 0) {
                line = new LinearLayout(context);
                line.setClipChildren(false);
                // Sonst schneidet der Innenabstand den vergroesserten Kreis oben ab.
                line.setClipToPadding(false);
                line.setPadding(0, dp(18), 0, 0);
                card.addView(line);
            }
            int i = order[slot];
            int index = i;
            LinearLayout cell = new LinearLayout(context);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER_HORIZONTAL);
            cell.setClipChildren(false);

            ImageView image = new ImageView(context);
            image.setImageBitmap(portrait(i));
            image.setForeground(edge(1, 0x66FFFFFF));
            image.setFocusable(true);
            image.setClickable(true);
            image.setDefaultFocusHighlightEnabled(false);
            image.setContentDescription(pictureName(i));
            image.setOnFocusChangeListener((view, focused) -> {
                view.setForeground(focused ? edge(2.5f, Color.WHITE) : edge(1, 0x66FFFFFF));
                view.animate().scaleX(focused ? 1.12f : 1f).scaleY(focused ? 1.12f : 1f)
                        .setDuration(180).start();
            });
            image.setOnClickListener(view -> {
                onClose = null;
                close();
                choose.accept(index);
            });
            cell.addView(image, new LinearLayout.LayoutParams(dp(72), dp(72)));

            TextView name = text((i == current ? "✓ " : "") + pictureName(i), 13, Color.WHITE, true);
            name.setPadding(0, dp(10), 0, 0);
            name.setGravity(Gravity.CENTER);
            cell.addView(name);

            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    dp(108), ViewGroup.LayoutParams.WRAP_CONTENT);
            line.addView(cell, params);
            if (i == current) {
                selected = image;
            }
        }

        layer.addView(card, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER));
        if (selected != null) {
            selected.requestFocus();
        }
    }

    /** Eintrag im Seitenmenue: Zeile mit Symbol, wahlweise mit Wert oder Schalter, oder Zwischentitel. */
    static final class Item {
        final String label;
        final int icon;
        final Runnable action;
        final boolean section;
        String value;
        Boolean on;
        boolean keep;        // true: ein Druck auf OK laesst das Menue offen
        TextView valueView;  // gesetzt, sobald die Zeile gebaut ist

        private Item(String label, int icon, Runnable action, boolean section) {
            this.label = label;
            this.icon = icon;
            this.action = action;
            this.section = section;
        }

        static Item row(String label, int icon, Runnable action) {
            return new Item(label, icon, action, false);
        }

        static Item section(String title) {
            return new Item(title, 0, null, true);
        }

        Item value(String value) {
            this.value = value;
            return this;
        }

        /** Laesst das Menue beim Druck auf OK offen; der Eintrag zeigt dann seinen Zustand live. */
        Item keep() {
            this.keep = true;
            return this;
        }

        /** Aendert den angezeigten Wert, auch wenn die Zeile schon sichtbar ist. */
        void setValue(String value) {
            this.value = value;
            if (valueView != null) {
                valueView.setText(value);
            }
        }

        Item toggle(boolean on) {
            this.on = on;
            return this;
        }
    }

    void sidebar(String name, Runnable switchProfile, String[] labels, int[] icons,
            Runnable[] actions, int selected, Runnable cancelled) {
        List<Item> items = new ArrayList<>();
        for (int i = 0; i < labels.length; i++) {
            items.add(Item.row(labels[i], icons[i], actions[i]));
        }
        sidebar(name, switchProfile, items, selected, cancelled);
    }

    /**
     * Seitenmenue links: Kopfzeile (mit Profil und Uhr oder nur Titel) und Eintraege.
     * "selected" zaehlt nur die waehlbaren Zeilen, keine Zwischentitel.
     */
    void sidebar(String name, Runnable switchProfile, List<Item> items, int selected,
            Runnable cancelled) {
        boolean profile = switchProfile != null;
        FrameLayout layer = show(0x59000000, cancelled, true);
        boolean stay = continuing;

        Glass panel = new Glass(context, 30, 0x24FFFFFF);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(10), dp(18), dp(10), dp(18));

        LinearLayout header = new LinearLayout(context);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(10), dp(6), dp(12), dp(6));
        header.setMinimumHeight(dp(52));
        if (profile) {
            header.addView(avatar(), new LinearLayout.LayoutParams(dp(40), dp(40)));
        }
        LinearLayout titles = new LinearLayout(context);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.setPadding(dp(profile ? 12 : 0), 0, 0, 0);
        TextView title = bold(text(name, 19, Color.WHITE, true));
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        titles.addView(title);
        TextView change = text(L.t("Profil wechseln", "Switch profile"), 12, 0xFF55585F, true);
        change.setVisibility(View.GONE);
        titles.addView(change);
        header.addView(titles, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        if (profile) {
            TextClock time = new TextClock(context);
            time.setFormat24Hour("HH:mm");
            time.setFormat12Hour("h:mm");
            time.setTextSize(15);
            time.setTextColor(0x99FFFFFF);
            time.setTypeface(weight(700));
            header.addView(time);
            // Ganz oben: statt der Uhrzeit steht "Profil wechseln".
            header.setFocusable(true);
            header.setClickable(true);
            header.setDefaultFocusHighlightEnabled(false);
            header.setOnFocusChangeListener((view, focused) -> {
                GradientDrawable pill = new GradientDrawable();
                pill.setColor(focused ? 0xF2FFFFFF : Color.TRANSPARENT);
                pill.setCornerRadius(dp(26));
                view.setBackground(pill);
                title.setTextColor(focused ? 0xFF111216 : Color.WHITE);
                change.setVisibility(focused ? View.VISIBLE : View.GONE);
                time.setVisibility(focused ? View.GONE : View.VISIBLE);
            });
            header.setOnKeyListener((view, code, event) -> sideKey(code, event));
            header.setOnClickListener(view -> {
                onClose = null;
                close();
                switchProfile.run();
            });
        }
        panel.addView(header);
        this.panel = panel;

        // Die Kopfzeile bleibt stehen, die Eintraege darunter lassen sich scrollen.
        ScrollView body = new ScrollView(context);
        body.setVerticalScrollBarEnabled(false);
        body.setOverScrollMode(View.OVER_SCROLL_NEVER);
        LinearLayout list = new LinearLayout(context);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(0, 0, 0, dp(6));
        body.addView(list, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        // Kleiner Pfeil unten: zeigt, dass unterhalb noch Eintraege folgen.
        FrameLayout bodyFrame = new FrameLayout(context);
        bodyFrame.addView(body, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        View more = new MoreHint(context);
        more.setAlpha(0f);
        FrameLayout.LayoutParams moreParams = new FrameLayout.LayoutParams(dp(26), dp(14),
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        moreParams.bottomMargin = dp(4);
        bodyFrame.addView(more, moreParams);
        Runnable syncMore = () -> more.animate()
                .alpha(body.canScrollVertically(1) ? 0.75f : 0f).setDuration(160).start();
        body.setOnScrollChangeListener((view, x, y, oldX, oldY) -> syncMore.run());
        body.addOnLayoutChangeListener((view, l, t, r, b, ol, ot, or, ob) -> syncMore.run());
        panel.addView(bodyFrame, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        this.list = list;

        View first = null;
        int index = 0;
        boolean top = true;
        for (Item item : items) {
            if (item.section) {
                TextView section = text(item.label, 12, 0x8CFFFFFF, true);
                section.setSingleLine(true);
                section.setEllipsize(android.text.TextUtils.TruncateAt.END);
                section.setPadding(dp(14), dp(top ? 16 : 12), dp(14), dp(4));
                list.addView(section);
                top = false;
                continue;
            }
            View row = rowView(item);
            row.setOnKeyListener((view, code, event) -> sideKey(code, event));
            if (item.on != null) {
                // Schalter: erst sichtbar umlegen, dann ausfuehren.
                OnOff knob = row.findViewWithTag(OnOff.TAG);
                boolean[] busy = {false};
                row.setOnClickListener(view -> {
                    if (busy[0]) {
                        return;
                    }
                    busy[0] = true;
                    knob.flip(!knob.on);
                    view.postDelayed(() -> {
                        if (open != layer) {
                            return; // inzwischen geschlossen
                        }
                        onClose = null;
                        close();
                        item.action.run();
                    }, 230);
                });
            } else {
                row.setOnClickListener(view -> {
                    if (item.keep) {
                        item.action.run();
                        return;
                    }
                    onClose = null;
                    close();
                    item.action.run();
                });
            }
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(46));
            params.topMargin = dp(top ? 18 : 2);
            top = false;
            list.addView(row, params);
            if (index == selected) {
                first = row;
            }
            index++;
        }

        FrameLayout.LayoutParams panelParams = new FrameLayout.LayoutParams(
                dp(270), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.START);
        panelParams.setMargins(dp(24), dp(22), 0, dp(22));
        layer.addView(panel, panelParams);
        if (stay) {
            // Untermenue: die Flaeche bleibt stehen, nur der Inhalt gleitet herein.
            List<View> kids = new ArrayList<>();
            kids.add(header);
            for (int i = 0; i < list.getChildCount(); i++) {
                kids.add(list.getChildAt(i));
            }
            for (int i = 0; i < kids.size(); i++) {
                View child = kids.get(i);
                child.setAlpha(0f);
                child.setTranslationX(dp(18));
                child.animate().alpha(1f).translationX(0).setStartDelay(i * 16L)
                        .setDuration(220).setInterpolator(new DecelerateInterpolator()).start();
            }
        } else {
            panel.setTranslationX(-dp(300));
            panel.animate().translationX(0).setDuration(280)
                    .setInterpolator(new DecelerateInterpolator(1.8f))
                    .setUpdateListener(animation -> panel.invalidate()).start();
        }
        if (first != null) {
            first.requestFocus();
        }
        if (openListener != null) {
            openListener.accept(true);
        }
    }

    /** Erklaerender Text unten im gerade geoeffneten Seitenmenue. */
    void note(CharSequence value) {
        TextView note = text(value, 13, 0xB3FFFFFF, false);
        note.setPadding(dp(14), dp(14), dp(14), 0);
        note.setLineSpacing(dp(2), 1f);
        (list != null ? list : panel).addView(note);
    }

    /** Nach rechts verlaesst man das Seitenmenue, nach links geht es eine Ebene hoeher. */
    private boolean sideKey(int code, KeyEvent event) {
        boolean right = code == KeyEvent.KEYCODE_DPAD_RIGHT;
        if (!right && !(code == KeyEvent.KEYCODE_DPAD_LEFT && parent != null)) {
            return false;
        }
        if (event.getAction() == KeyEvent.ACTION_DOWN) {
            if (right) {
                close();
            } else {
                back();
            }
        }
        return true;
    }

    /** Profile nebeneinander: waehlen, bearbeiten oder ein neues anlegen. */
    void profiles(List<String> names, List<Integer> pictures, List<Boolean> locked, int current,
            int focused,
            IntConsumer choose, IntConsumer edit, Runnable add, Runnable cancelled) {
        FrameLayout layer = show(0xB0000000, cancelled);

        Glass card = new Glass(context, 28, 0x24FFFFFF);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setClipChildren(false);
        card.setClipToPadding(false);
        card.setPadding(dp(24), dp(22), dp(24), dp(20));
        TextView title = bold(text(L.t("Profil wechseln", "Switch profile"), 20, Color.WHITE, true));
        title.setGravity(Gravity.CENTER);
        card.addView(title);

        LinearLayout line = new LinearLayout(context);
        line.setGravity(Gravity.CENTER_HORIZONTAL);
        line.setClipChildren(false);
        line.setClipToPadding(false);
        line.setPadding(0, dp(22), 0, 0);
        View selected = null;
        int count = names.size() + (names.size() < Profiles.MAX ? 1 : 0);
        for (int i = 0; i < count; i++) {
            int index = i;
            boolean fresh = i == names.size();

            LinearLayout cell = new LinearLayout(context);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER_HORIZONTAL);
            cell.setClipChildren(false);

            ImageView image = new ImageView(context);
            if (fresh) {
                image.setImageResource(R.drawable.ic_add);
                image.setPadding(dp(24), dp(24), dp(24), dp(24));
                GradientDrawable ground = new GradientDrawable();
                ground.setShape(GradientDrawable.OVAL);
                ground.setColor(0x33FFFFFF);
                image.setBackground(ground);
            } else {
                image.setImageBitmap(portrait(pictures.get(i)));
            }
            image.setForeground(edge(1, 0x66FFFFFF));
            image.setFocusable(true);
            image.setClickable(true);
            image.setDefaultFocusHighlightEnabled(false);
            image.setContentDescription(fresh ? L.t("Neues Profil", "New profile") : names.get(i));
            image.setOnFocusChangeListener((view, has) -> {
                view.setForeground(has ? edge(2.5f, Color.WHITE) : edge(1, 0x66FFFFFF));
                view.animate().scaleX(has ? 1.12f : 1f).scaleY(has ? 1.12f : 1f)
                        .setDuration(180).start();
            });
            image.setOnClickListener(view -> {
                onClose = null;
                close();
                if (fresh) {
                    add.run();
                } else {
                    choose.accept(index);
                }
            });
            cell.addView(image, new LinearLayout.LayoutParams(dp(80), dp(80)));

            TextView name = text(fresh ? L.t("Neu", "New")
                    : (i == current ? "✓ " : "") + names.get(i), 14, Color.WHITE, true);
            name.setGravity(Gravity.CENTER);
            name.setSingleLine(true);
            name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            name.setPadding(dp(4), dp(14), dp(4), dp(10));
            if (!fresh && locked.get(i)) {
                lockMark(name, 13);
            }
            cell.addView(name, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            if (!fresh) {
                TextView change = text(L.t("Bearbeiten", "Edit"), 12, Color.WHITE, true);
                change.setGravity(Gravity.CENTER);
                change.setFocusable(true);
                change.setClickable(true);
                change.setDefaultFocusHighlightEnabled(false);
                change.setOnFocusChangeListener((view, has) -> {
                    GradientDrawable pill = new GradientDrawable();
                    pill.setColor(has ? 0xF2FFFFFF : 0x24FFFFFF);
                    pill.setCornerRadius(dp(14));
                    view.setBackground(pill);
                    change.setTextColor(has ? 0xFF111216 : Color.WHITE);
                });
                GradientDrawable pill = new GradientDrawable();
                pill.setColor(0x24FFFFFF);
                pill.setCornerRadius(dp(14));
                change.setBackground(pill);
                change.setOnClickListener(view -> {
                    onClose = null;
                    close();
                    edit.accept(index);
                });
                cell.addView(change, new LinearLayout.LayoutParams(dp(92), dp(28)));
            }

            line.addView(cell, new LinearLayout.LayoutParams(
                    dp(116), ViewGroup.LayoutParams.WRAP_CONTENT));
            if (i == focused) {
                selected = image;
            }
        }
        card.addView(line);

        layer.addView(card, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER));
        if (selected != null) {
            selected.requestFocus();
        }
    }

    private View row(String label, int icon) {
        return rowView(Item.row(label, icon, null));
    }

    private View rowView(Item item) {
        LinearLayout row = new LinearLayout(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(10), 0, dp(12), 0);
        row.setFocusable(true);
        row.setClickable(true);
        row.setDefaultFocusHighlightEnabled(false);

        ImageView image = new ImageView(context);
        image.setImageResource(item.icon);
        image.setPadding(dp(6), dp(6), dp(6), dp(6));
        row.addView(image, new LinearLayout.LayoutParams(dp(34), dp(34)));
        TextView text = text(item.label, 16, Color.WHITE, true);
        text.setPadding(dp(12), 0, 0, 0);
        text.setSingleLine(true);
        text.setEllipsize(android.text.TextUtils.TruncateAt.END);
        row.addView(text, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

        TextView value = null;
        if (item.value != null) {
            value = text(item.value, 14, 0x99FFFFFF, false);
            value.setSingleLine(true);
            value.setPadding(dp(8), 0, 0, 0);
            row.addView(value);
            item.valueView = value;
        }
        OnOff knob = null;
        if (item.on != null) {
            knob = new OnOff(item.on);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(40), dp(24));
            params.setMarginStart(dp(8));
            row.addView(knob, params);
        }

        TextView shownValue = value;
        OnOff shownKnob = knob;
        row.setOnFocusChangeListener((view, focused) -> {
            GradientDrawable pill = new GradientDrawable();
            pill.setColor(focused ? 0xF2FFFFFF : Color.TRANSPARENT);
            pill.setCornerRadius(dp(23));
            view.setBackground(pill);
            text.setTextColor(focused ? 0xFF111216 : Color.WHITE);
            image.setColorFilter(focused ? 0xFF111216 : Color.WHITE);
            if (shownValue != null) {
                shownValue.setTextColor(focused ? 0x99111216 : 0x99FFFFFF);
            }
            if (shownKnob != null) {
                shownKnob.setFocused(focused);
            }
            view.animate().translationZ(focused ? dp(8) : 0).setDuration(120).start();
        });
        return row;
    }

    /** Kleiner Schalter wie in den Einstellungen: gruen ist an. */
    private final class OnOff extends FrameLayout {
        static final String TAG = "switch";
        boolean on;
        private boolean focused;
        private final View knob;
        private final GradientDrawable track = new GradientDrawable();

        OnOff(boolean on) {
            super(context);
            this.on = on;
            setTag(TAG);
            track.setCornerRadius(dp(12));
            track.setColor(color());
            setBackground(track);
            knob = new View(context);
            GradientDrawable circle = new GradientDrawable();
            circle.setShape(GradientDrawable.OVAL);
            circle.setColor(Color.WHITE);
            knob.setBackground(circle);
            knob.setElevation(dp(1));
            FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                    dp(20), dp(20), Gravity.CENTER_VERTICAL | Gravity.START);
            params.leftMargin = dp(2);
            addView(knob, params);
            knob.setTranslationX(on ? dp(16) : 0);
        }

        private int color() {
            return on ? 0xFF30D158 : focused ? 0x33000000 : 0x47FFFFFF;
        }

        void setFocused(boolean focused) {
            this.focused = focused;
            track.setColor(color());
        }

        void flip(boolean value) {
            int from = color();
            on = value;
            int to = color();
            knob.animate().translationX(on ? dp(16) : 0).setDuration(200)
                    .setInterpolator(new DecelerateInterpolator()).start();
            ValueAnimator fade = ValueAnimator.ofObject(new ArgbEvaluator(), from, to);
            fade.setDuration(200);
            fade.addUpdateListener(animation -> track.setColor((int) animation.getAnimatedValue()));
            fade.start();
        }
    }

    /**
     * Grosse Profilauswahl nach dem Einschalten, wie "Wer schaut?" bei Streaming-Apps.
     * Zurueck behaelt das aktuelle Profil.
     */
    void chooser(List<String> names, List<Integer> pictures, List<Boolean> locked, int current,
            IntConsumer choose,
            Runnable cancelled) {
        FrameLayout layer = show(0xFF000000, cancelled);
        ImageView backdrop = new ImageView(context);
        backdrop.setImageResource(Glass.backdrop());
        backdrop.setScaleType(ImageView.ScaleType.CENTER_CROP);
        backdrop.setColorFilter(0x8C000000);
        layer.addView(backdrop);

        LinearLayout column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setGravity(Gravity.CENTER_HORIZONTAL);
        column.setClipChildren(false);
        TextView title = bold(text(L.t("Wer schaut gerade?", "Who's watching?"), 32,
                Color.WHITE, true));
        title.setGravity(Gravity.CENTER);
        column.addView(title);

        LinearLayout line = new LinearLayout(context);
        line.setClipChildren(false);
        line.setClipToPadding(false);
        line.setPadding(0, dp(40), 0, 0);
        View selected = null;
        for (int i = 0; i < names.size(); i++) {
            int index = i;
            LinearLayout cell = new LinearLayout(context);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER_HORIZONTAL);
            cell.setClipChildren(false);

            ImageView image = new ImageView(context);
            image.setImageBitmap(portrait(pictures.get(i)));
            image.setForeground(edge(1, 0x66FFFFFF));
            image.setFocusable(true);
            image.setClickable(true);
            image.setDefaultFocusHighlightEnabled(false);
            image.setContentDescription(names.get(i));
            image.setElevation(dp(6));
            TextView name = text(names.get(i), 17, 0xB3FFFFFF, true);
            name.setGravity(Gravity.CENTER);
            name.setSingleLine(true);
            name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            name.setPadding(dp(4), dp(18), dp(4), 0);
            if (locked.get(i)) {
                lockMark(name, 15);
            }
            image.setOnFocusChangeListener((view, has) -> {
                view.setForeground(has ? edge(3, Color.WHITE) : edge(1, 0x66FFFFFF));
                view.animate().scaleX(has ? 1.15f : 1f).scaleY(has ? 1.15f : 1f)
                        .translationZ(has ? dp(18) : 0).setDuration(220)
                        .setInterpolator(new DecelerateInterpolator()).start();
                name.setTextColor(has ? Color.WHITE : 0xB3FFFFFF);
                name.setTypeface(weight(has ? 700 : 600));
            });
            image.setOnClickListener(view -> {
                onClose = null;
                close();
                choose.accept(index);
            });
            cell.addView(image, new LinearLayout.LayoutParams(dp(120), dp(120)));
            cell.addView(name, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            line.addView(cell, new LinearLayout.LayoutParams(
                    dp(170), ViewGroup.LayoutParams.WRAP_CONTENT));
            // Nacheinander auftauchen.
            cell.setAlpha(0f);
            cell.setTranslationY(dp(24));
            cell.animate().alpha(1f).translationY(0).setStartDelay(120 + i * 70L)
                    .setDuration(360).setInterpolator(new DecelerateInterpolator(1.6f)).start();
            if (i == current) {
                selected = image;
            }
        }
        column.addView(line);
        layer.addView(column, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER));
        if (selected != null) {
            selected.requestFocus();
        }
    }

    /** Kleines Glasmenue direkt an der Kachel, wie beim langen Druecken in tvOS. */
    void menu(View anchor, String pkg, String[] labels, int[] icons, Runnable[] actions,
            Runnable cancelled) {
        int[] position = new int[2];
        anchor.getLocationInWindow(position);
        int width = Math.round(anchor.getWidth() * anchor.getScaleX());
        int height = Math.round(anchor.getHeight() * anchor.getScaleY());
        FrameLayout layer = show(0x80000000, cancelled);

        // Die gewaehlte Kachel bleibt ueber der Abdunklung stehen.
        ImageView copy = tiles.view(tiles.app(pkg));
        copy.setForeground(tiles.sheen(Tiles.H_DP));
        copy.setElevation(dp(16));
        FrameLayout.LayoutParams copyParams = new FrameLayout.LayoutParams(width, height);
        copyParams.leftMargin = position[0];
        copyParams.topMargin = position[1];
        layer.addView(copy, copyParams);

        Glass card = new Glass(context, 22, 0x24FFFFFF);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(8), dp(8), dp(8), dp(8));
        TextView title = text(tiles.name(pkg), 12, 0x8CFFFFFF, true);
        title.setPadding(dp(12), dp(2), dp(12), dp(4));
        card.addView(title);

        View first = null;
        for (int i = 0; i < labels.length; i++) {
            Runnable action = actions[i];
            View row = row(labels[i], icons[i]);
            row.setOnClickListener(view -> {
                onClose = null; // eine gewaehlte Aktion ist kein Abbruch
                close();
                action.run();
            });
            card.addView(row, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(40)));
            if (first == null) {
                first = row;
            }
        }

        int cardWidth = dp(220);
        int cardHeight = dp(8 + 24 + 40 * labels.length + 8);
        int x = position[0] + width / 2 - cardWidth / 2;
        x = Math.max(dp(24), Math.min(x, root.getWidth() - cardWidth - dp(24)));
        int y = position[1] - cardHeight - dp(14);
        boolean above = y >= dp(16);
        if (!above) {
            y = position[1] + height + dp(14);
        }
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                cardWidth, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.leftMargin = x;
        // Nie aus dem Bild ragen.
        params.topMargin = Math.max(dp(16),
                Math.min(y, root.getHeight() - cardHeight - dp(16)));
        layer.addView(card, params);
        if (first != null) {
            first.requestFocus();
        }

        // Aus Richtung der Kachel aufklappen.
        card.setPivotX(cardWidth / 2f);
        card.setPivotY(above ? cardHeight : 0);
        card.setScaleX(0.7f);
        card.setScaleY(0.7f);
        card.animate().scaleX(1f).scaleY(1f).setDuration(240)
                .setInterpolator(new OvershootInterpolator(1.1f))
                .withEndAction(card::invalidate).start();
    }

    /** Namensfeld mit Bildschirmtastatur; steht oben, damit die Tastatur Platz hat. */
    void rename(String heading, CharSequence detail, CharSequence current, String resetLabel,
            Consumer<String> save, Runnable cancelled) {
        FrameLayout layer = show(0xB0000000, cancelled);

        Glass card = new Glass(context, 26, 0x24FFFFFF);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(14), dp(16), dp(14), dp(14));
        TextView title = bold(text(heading, 20, Color.WHITE, true));
        title.setPadding(dp(10), 0, 0, 0);
        card.addView(title);
        TextView original = text(detail, 12, 0x8CFFFFFF, false);
        original.setPadding(dp(10), dp(2), 0, dp(12));
        card.addView(original);

        EditText input = new EditText(context);
        input.setText(current);
        input.setSelectAllOnFocus(true);
        input.setSingleLine(true);
        input.setTextSize(16);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        input.setImeOptions(EditorInfo.IME_ACTION_DONE);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(30)});
        input.setPadding(dp(14), dp(10), dp(14), dp(10));
        input.setDefaultFocusHighlightEnabled(false);
        input.setOnFocusChangeListener((view, focused) -> {
            GradientDrawable field = new GradientDrawable();
            field.setColor(focused ? 0xF2FFFFFF : 0x24FFFFFF);
            field.setCornerRadius(dp(14));
            view.setBackground(field);
            input.setTextColor(focused ? 0xFF111216 : Color.WHITE);
        });
        card.addView(input, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(46)));

        Consumer<String> finish = name -> {
            onClose = null;
            close();
            save.accept(name);
        };
        input.setOnEditorActionListener((view, action, event) -> {
            if (action != EditorInfo.IME_ACTION_DONE) {
                return false;
            }
            finish.accept(input.getText().toString());
            return true;
        });

        View keep = row(L.t("Sichern", "Save"), R.drawable.ic_check);
        keep.setOnClickListener(view -> finish.accept(input.getText().toString()));
        LinearLayout.LayoutParams first = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(42));
        first.topMargin = dp(10);
        card.addView(keep, first);
        View reset = row(resetLabel, R.drawable.ic_reset);
        reset.setOnClickListener(view -> finish.accept(""));
        card.addView(reset, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(42)));

        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                dp(360), ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        params.topMargin = dp(36);
        layer.addView(card, params);
        input.requestFocus();
        input.post(() -> context.getSystemService(InputMethodManager.class)
                .showSoftInput(input, InputMethodManager.SHOW_IMPLICIT));
    }

    /** Orbit-Einstellungen: Hintergrund waehlen; er ist sofort dahinter zu sehen. */
    void wallpapers(int current, IntConsumer choose, Runnable closed) {
        FrameLayout layer = show(0x26000000, closed);

        View shade = new View(context);
        shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,
                new int[]{0xE6000000, 0x80000000, 0x00000000}));
        layer.addView(shade, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(380), Gravity.BOTTOM));

        LinearLayout column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setClipChildren(false);
        TextView title = bold(text(L.t("Orbit-Hintergrund", "Orbit wallpaper"), 28, Color.WHITE, true));
        title.setShadowLayer(dp(8), 0, dp(1), 0xB0000000);
        column.addView(title);
        TextView hint = text(L.t("OK wählt das Bild  ·  Zurück geht zum Menü", "OK selects the picture  ·  Back returns to the menu"),
                14, 0xCCFFFFFF, false);
        hint.setPadding(0, dp(4), 0, dp(10));
        column.addView(hint);

        // Auf kleinen Bildschirmen scrollt die Auswahl, statt unten abgeschnitten zu werden.
        Capped body = new Capped(context,
                context.getResources().getDisplayMetrics().heightPixels - dp(140));
        body.setVerticalScrollBarEnabled(false);
        body.setOverScrollMode(View.OVER_SCROLL_NEVER);
        body.setClipToPadding(false);
        body.setPadding(dp(16), dp(8), dp(16), dp(8));
        LinearLayout rowsBox = new LinearLayout(context);
        rowsBox.setOrientation(LinearLayout.VERTICAL);
        rowsBox.setClipChildren(false);
        body.addView(rowsBox);
        column.addView(body);

        List<View> badges = new ArrayList<>();
        LinearLayout line = null;
        View selected = null;
        for (int i = 0; i < Wallpapers.IDS.length; i++) {
            if (i % 5 == 0) {
                line = new LinearLayout(context);
                line.setClipChildren(false);
                line.setClipToPadding(false);
                line.setPadding(0, dp(8), 0, dp(4));
                rowsBox.addView(line);
            }
            int index = i;

            LinearLayout cell = new LinearLayout(context);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setClipChildren(false);
            FrameLayout frame = new FrameLayout(context);
            frame.setClipChildren(false);

            ImageView thumb = tiles.view(tiles.thumbnail(Wallpapers.IMAGES[i], 146, 82));
            thumb.setFocusable(true);
            thumb.setDefaultFocusHighlightEnabled(false);
            thumb.setContentDescription(Wallpapers.name(i));
            frame.addView(thumb, new FrameLayout.LayoutParams(dp(146), dp(82)));

            TextView badge = text("✓", 14, 0xFF14182A, true);
            badge.setGravity(Gravity.CENTER);
            GradientDrawable circle = new GradientDrawable();
            circle.setShape(GradientDrawable.OVAL);
            circle.setColor(Color.WHITE);
            circle.setStroke(dp(1), 0x66000000);
            badge.setBackground(circle);
            badge.setTranslationZ(dp(20));
            badge.setOutlineProvider(null);
            badge.setVisibility(i == current ? View.VISIBLE : View.INVISIBLE);
            FrameLayout.LayoutParams badgeParams = new FrameLayout.LayoutParams(
                    dp(20), dp(20), Gravity.TOP | Gravity.END);
            badgeParams.setMargins(0, dp(5), dp(5), 0);
            frame.addView(badge, badgeParams);
            badges.add(badge);
            cell.addView(frame);

            TextView name = text(Wallpapers.name(i), 12, Color.WHITE, false);
            name.setGravity(Gravity.CENTER);
            name.setPadding(0, dp(9), 0, 0);
            cell.addView(name, new LinearLayout.LayoutParams(
                    dp(146), ViewGroup.LayoutParams.WRAP_CONTENT));

            thumb.setOnFocusChangeListener((view, focused) -> {
                view.setForeground(focused ? tiles.sheen(82) : null);
                view.animate().translationZ(focused ? dp(14) : 0).setDuration(180).start();
                frame.animate().scaleX(focused ? 1.12f : 1f).scaleY(focused ? 1.12f : 1f)
                        .setDuration(180).start();
            });
            thumb.setOnClickListener(view -> {
                for (int b = 0; b < badges.size(); b++) {
                    badges.get(b).setVisibility(b == index ? View.VISIBLE : View.INVISIBLE);
                }
                choose.accept(index);
            });

            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            params.setMarginStart(i % 5 == 0 ? 0 : dp(22));
            line.addView(cell, params);
            if (i == current) {
                selected = thumb;
            }
        }

        FrameLayout.LayoutParams columnParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        columnParams.bottomMargin = dp(30);
        layer.addView(column, columnParams);
        if (selected != null) {
            selected.requestFocus();
        }
    }

    /** Alle Apps als Kacheln mit Haken. */
    void picker(List<String> packages, List<String> selected, Toggle toggle, Runnable closed) {
        FrameLayout layer = show(0xFF0B0D1A, closed);
        // Deckend: die Startseite darf nicht durch die Auswahl scheinen.
        ImageView backdrop = new ImageView(context);
        backdrop.setImageResource(Glass.backdrop());
        backdrop.setScaleType(ImageView.ScaleType.CENTER_CROP);
        backdrop.setColorFilter(0xB0080A18);
        layer.addView(backdrop);

        LinearLayout column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setClipChildren(false);
        column.setClipToPadding(false);
        column.setPadding(dp(84), dp(34), dp(84), dp(40));

        column.addView(bold(text(L.t("Apps verwalten", "Manage apps"), 30, Color.WHITE, true)));
        TextView hint = text(L.t("OK blendet ein oder aus  ·  Zurück schließt", "OK shows or hides  ·  Back closes"),
                 14, 0xB3FFFFFF, false);
        hint.setPadding(0, dp(4), 0, dp(14));
        column.addView(hint);

        LinearLayout line = null;
        View first = null;
        for (int i = 0; i < packages.size(); i++) {
            if (i % COLUMNS == 0) {
                line = new LinearLayout(context);
                line.setGravity(Gravity.CENTER_HORIZONTAL);
                line.setClipChildren(false);
                // Sonst schneidet der Innenabstand die vergroesserte Kachel oben gerade ab.
                line.setClipToPadding(false);
                line.setPadding(0, dp(10), 0, dp(10));
                column.addView(line);
                line.setGravity(Gravity.START);
            }
            String pkg = packages.get(i);
            View cell = pickerCell(pkg, selected.contains(pkg), toggle);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    dp(PICK_W_DP), ViewGroup.LayoutParams.WRAP_CONTENT);
            params.setMarginStart(i % COLUMNS == 0 ? 0 : dp(24));
            line.addView(cell, params);
            if (first == null) {
                first = cell.findViewWithTag(pkg);
            }
        }

        ScrollView scroll = new ScrollView(context);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipChildren(false);
        scroll.addView(column);
        layer.addView(scroll);
        if (first != null) {
            first.requestFocus();
        }
    }

    private View pickerCell(String pkg, boolean visible, Toggle toggle) {
        LinearLayout cell = new LinearLayout(context);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setClipChildren(false);

        FrameLayout frame = new FrameLayout(context);
        frame.setClipChildren(false);
        ImageView tile = tiles.view(tiles.app(pkg));
        tile.setTag(pkg);
        tile.setFocusable(true);
        tile.setDefaultFocusHighlightEnabled(false);
        frame.addView(tile, new FrameLayout.LayoutParams(dp(PICK_W_DP), dp(PICK_H_DP)));

        TextView badge = text("✓", 14, 0xFF14182A, true);
        badge.setGravity(Gravity.CENTER);
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(Color.WHITE);
        circle.setStroke(dp(1), 0x66000000); // auch auf weissen Kacheln sichtbar
        badge.setBackground(circle);
        // Ueber der angehobenen Kachel, aber ohne eigenen Schatten.
        badge.setTranslationZ(dp(20));
        badge.setOutlineProvider(null);
        FrameLayout.LayoutParams badgeParams = new FrameLayout.LayoutParams(
                dp(20), dp(20), Gravity.TOP | Gravity.END);
        badgeParams.setMargins(0, dp(4), dp(4), 0);
        frame.addView(badge, badgeParams);
        cell.addView(frame);

        TextView label = text(tiles.name(pkg), 13, Color.WHITE, false);
        label.setGravity(Gravity.CENTER);
        label.setSingleLine(true);
        label.setEllipsize(android.text.TextUtils.TruncateAt.END);
        label.setPadding(0, dp(10), 0, 0);
        LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(
                dp(PICK_W_DP + 20), ViewGroup.LayoutParams.WRAP_CONTENT);
        // Lange Namen duerfen in die Luecken ragen.
        labelParams.leftMargin = -dp(10);
        labelParams.rightMargin = -dp(10);
        cell.addView(label, labelParams);

        mark(tile, badge, visible);
        tile.setOnFocusChangeListener((view, focused) -> {
            view.setForeground(focused ? tiles.sheen(PICK_H_DP) : null);
            view.animate().translationZ(focused ? dp(14) : 0).setDuration(180).start();
            // Kachel und Haken gemeinsam vergroessern.
            frame.animate()
                    .scaleX(focused ? 1.1f : 1f)
                    .scaleY(focused ? 1.1f : 1f)
                    .setDuration(180)
                    .start();
        });
        tile.setOnClickListener(view -> mark(tile, badge, toggle.toggle(pkg)));
        return cell;
    }

    private static void mark(View tile, View badge, boolean visible) {
        tile.setAlpha(visible ? 1f : 0.4f);
        badge.setVisibility(visible ? View.VISIBLE : View.INVISIBLE);
    }

    /** Kleines Schloss vor dem Namen eines Profils mit PIN. */
    private void lockMark(TextView name, int sizeDp) {
        Drawable lock = context.getDrawable(R.drawable.ic_lock).mutate();
        lock.setBounds(0, 0, dp(sizeDp), dp(sizeDp));
        lock.setAlpha(190);
        // Als Teil des Textes, damit Schloss und Name zusammen mittig stehen.
        SpannableStringBuilder line = new SpannableStringBuilder(" ");
        line.setSpan(new ImageSpan(lock, ImageSpan.ALIGN_CENTER), 0, 1,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        line.append("  ").append(name.getText());
        name.setText(line);
    }

    private static final int PIN_LENGTH = 4;

    /**
     * PIN-Eingabe mit Zahlenfeld, nur mit der Fernbedienung bedienbar (auch Zifferntasten gehen).
     * Nach der letzten Ziffer prueft "entered": null heisst angenommen (das Feld schliesst sich,
     * wenn "entered" nichts anderes oeffnet), sonst erscheint die Meldung und das Feld wackelt.
     */
    void pin(String title, String subtitle, Function<String, String> entered, Runnable closed) {
        FrameLayout layer = show(0xFF000000, closed);
        ImageView backdrop = new ImageView(context);
        backdrop.setImageResource(Glass.backdrop());
        backdrop.setScaleType(ImageView.ScaleType.CENTER_CROP);
        backdrop.setColorFilter(0xB3000000);
        layer.addView(backdrop);

        LinearLayout column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setGravity(Gravity.CENTER_HORIZONTAL);
        column.setClipChildren(false);
        TextView head = bold(text(title, 28, Color.WHITE, true));
        head.setGravity(Gravity.CENTER);
        column.addView(head);
        TextView sub = text(subtitle, 16, 0xB3FFFFFF, false);
        sub.setGravity(Gravity.CENTER);
        sub.setPadding(0, dp(6), 0, 0);
        column.addView(sub);

        LinearLayout dots = new LinearLayout(context);
        dots.setGravity(Gravity.CENTER);
        dots.setPadding(0, dp(22), 0, dp(6));
        View[] dot = new View[PIN_LENGTH];
        for (int i = 0; i < PIN_LENGTH; i++) {
            dot[i] = new View(context);
            LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(dp(14), dp(14));
            at.setMargins(dp(9), 0, dp(9), 0);
            dots.addView(dot[i], at);
        }
        column.addView(dots);
        TextView message = text(" ", 15, 0xFFFF453A, true);
        message.setGravity(Gravity.CENTER);
        message.setPadding(0, dp(6), 0, dp(14));
        column.addView(message);

        StringBuilder digits = new StringBuilder();
        boolean[] busy = {false};
        Runnable paint = () -> {
            for (int i = 0; i < PIN_LENGTH; i++) {
                GradientDrawable ring = new GradientDrawable();
                ring.setShape(GradientDrawable.OVAL);
                ring.setColor(i < digits.length() ? Color.WHITE : 0x40FFFFFF);
                dot[i].setBackground(ring);
            }
        };
        paint.run();

        Runnable submit = () -> {
            busy[0] = true;
            layer.postDelayed(() -> {
                if (open != layer) {
                    return;
                }
                String code = digits.toString();
                // Waehrend der Pruefung gehoert das Schliessen dem Aufrufer, der etwas Neues oeffnen darf.
                Runnable keep = onClose;
                onClose = null;
                String error = entered.apply(code);
                if (open != layer) {
                    return;
                }
                if (error == null) {
                    close();
                    return;
                }
                onClose = keep;
                digits.setLength(0);
                paint.run();
                message.setText(error);
                ObjectAnimator shake = ObjectAnimator.ofFloat(dots, "translationX",
                        0, -dp(14), dp(14), -dp(10), dp(10), -dp(5), 0);
                shake.setDuration(380);
                shake.start();
                busy[0] = false;
            }, 140);
        };
        Runnable changed = () -> {
            paint.run();
            message.setText(" ");
            if (digits.length() == PIN_LENGTH && !busy[0]) {
                submit.run();
            }
        };
        View.OnKeyListener typed = (view, code, event) -> {
            if (event.getAction() != KeyEvent.ACTION_DOWN || busy[0]) {
                return false;
            }
            if (code >= KeyEvent.KEYCODE_0 && code <= KeyEvent.KEYCODE_9) {
                digits.append((char) ('0' + code - KeyEvent.KEYCODE_0));
                changed.run();
                return true;
            }
            if (code == KeyEvent.KEYCODE_DEL && digits.length() > 0) {
                digits.setLength(digits.length() - 1);
                changed.run();
                return true;
            }
            return false;
        };

        String[][] keys = {{"1", "2", "3"}, {"4", "5", "6"}, {"7", "8", "9"}, {"⌫", "0", ""}};
        View start = null;
        for (String[] rowKeys : keys) {
            LinearLayout row = new LinearLayout(context);
            row.setGravity(Gravity.CENTER);
            row.setClipChildren(false);
            for (String key : rowKeys) {
                TextView button = text(key, key.equals("⌫") ? 22 : 24, Color.WHITE, true);
                button.setGravity(Gravity.CENTER);
                LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(dp(84), dp(50));
                at.setMargins(dp(5), dp(4), dp(5), dp(4));
                if (key.isEmpty()) {
                    button.setVisibility(View.INVISIBLE);
                    row.addView(button, at);
                    continue;
                }
                GradientDrawable pill = new GradientDrawable();
                pill.setCornerRadius(dp(25));
                pill.setColor(0x33FFFFFF);
                button.setBackground(pill);
                button.setFocusable(true);
                button.setClickable(true);
                button.setDefaultFocusHighlightEnabled(false);
                button.setContentDescription(key.equals("⌫") ? L.t("Löschen", "Delete") : key);
                button.setOnFocusChangeListener((view, has) -> {
                    pill.setColor(has ? 0xF2FFFFFF : 0x33FFFFFF);
                    button.setTextColor(has ? 0xFF111114 : Color.WHITE);
                    view.animate().scaleX(has ? 1.08f : 1f).scaleY(has ? 1.08f : 1f)
                            .setDuration(140).start();
                });
                button.setOnKeyListener(typed);
                button.setOnClickListener(view -> {
                    if (busy[0]) {
                        return;
                    }
                    if (key.equals("⌫")) {
                        if (digits.length() > 0) {
                            digits.setLength(digits.length() - 1);
                            changed.run();
                        }
                    } else {
                        digits.append(key);
                        changed.run();
                    }
                });
                row.addView(button, at);
                if (key.equals("5")) {
                    start = button;
                }
            }
            column.addView(row);
        }
        layer.addView(column, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER));
        column.setAlpha(0f);
        column.setTranslationY(dp(16));
        column.animate().alpha(1f).translationY(0).setDuration(260)
                .setInterpolator(new DecelerateInterpolator(1.6f)).start();
        if (start != null) {
            start.requestFocus();
        }
    }

    private FrameLayout show(int dim, Runnable closed) {
        return show(dim, closed, false);
    }

    private FrameLayout show(int dim, Runnable closed, boolean side) {
        close();
        // Folgt ein Seitenmenue auf ein anderes, wird das alte sofort ersetzt statt ausgeblendet.
        continuing = false;
        if (side) {
            for (int i = leaving.size() - 1; i >= 0; i--) {
                FrameLayout old = leaving.get(i);
                if ("side".equals(old.getTag())) {
                    leaving.remove(i);
                    root.removeView(old);
                    continuing = true;
                }
            }
        }
        onClose = closed;
        ((ViewGroup) behind).setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        FrameLayout layer = new FrameLayout(context);
        layer.setTag(side ? "side" : null);
        layer.setBackgroundColor(dim);
        layer.setClickable(true);
        if (!continuing) {
            layer.setAlpha(0f);
            layer.animate().alpha(1f).setDuration(180).start();
        }
        root.addView(layer, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        open = layer;
        return layer;
    }

    /** Kleiner Abwaerts-Pfeil, selbst gezeichnet. */
    private static final class MoreHint extends View {
        private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);

        MoreHint(Context context) {
            super(context);
            line.setStyle(Paint.Style.STROKE);
            line.setStrokeCap(Paint.Cap.ROUND);
            line.setStrokeJoin(Paint.Join.ROUND);
            line.setColor(0xFFFFFFFF);
            line.setStrokeWidth(2f * context.getResources().getDisplayMetrics().density);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight(), pad = line.getStrokeWidth();
            android.graphics.Path chevron = new android.graphics.Path();
            chevron.moveTo(pad, pad);
            chevron.lineTo(w / 2f, h - pad);
            chevron.lineTo(w - pad, pad);
            canvas.drawPath(chevron, line);
        }
    }

    /** ScrollView mit hoechstens der angegebenen Hoehe. */
    private static final class Capped extends ScrollView {
        private final int max;

        Capped(Context context, int max) {
            super(context);
            this.max = Math.max(max, 1);
        }

        @Override
        protected void onMeasure(int widthSpec, int heightSpec) {
            int size = MeasureSpec.getSize(heightSpec);
            int cap = size > 0 ? Math.min(size, max) : max;
            super.onMeasure(widthSpec, MeasureSpec.makeMeasureSpec(cap, MeasureSpec.AT_MOST));
        }
    }

    private TextView text(CharSequence value, int size, int color, boolean medium) {
        TextView view = new TextView(context);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setTypeface(weight(medium ? 600 : 400));
        return view;
    }

    static Typeface weight(int weight) {
        return Typeface.create(Typeface.SANS_SERIF, weight, false);
    }

    private static TextView bold(TextView view) {
        view.setTypeface(weight(700));
        return view;
    }

    private int dp(float value) {
        return tiles.dp(value);
    }
}
