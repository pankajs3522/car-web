// Originally written by Pankaj Sharma - https://theencryptedone.com
package app.carweb.launcher;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.widget.LinearLayout;
import android.widget.TextView;

/** A large keyboard for the car screen, where the phone's own keyboard is drawn far too small. */
@SuppressLint("ViewConstructor")
class CarKeyboard extends LinearLayout {

    interface Listener {
        void onText(String text);
        void onBackspace();
        void onEnter();
        void onHide();
        void onUsePhone();
    }

    private static final String[] LETTERS = {"qwertyuiop", "asdfghjkl", "zxcvbnm"};
    private static final String[] SYMBOLS = {"1234567890", "@#$_&-+()/", "=*\"':;!?%"};
    private static final int REPEAT_START_MS = 400;
    private static final int REPEAT_MS = 60;

    private final Listener listener;
    private boolean symbols;
    private boolean shift;

    CarKeyboard(Context context, Listener listener) {
        super(context);
        this.listener = listener;
        setOrientation(VERTICAL);
        setBackgroundColor(context.getColor(R.color.rail));
        setPadding(dp(4), dp(4), dp(4), dp(4));
        build();
    }

    /** Back to plain letters, for the next text field. */
    void reset() {
        symbols = false;
        shift = false;
        build();
    }

    private void build() {
        removeAllViews();
        String[] rows = symbols ? SYMBOLS : LETTERS;
        for (int i = 0; i < rows.length; i++) {
            LinearLayout row = addRow();
            boolean last = i == rows.length - 1;
            if (last && !symbols) {
                addKey(row, "\u21E7", R.string.key_shift, 1.4f, shift, () -> {
                    shift = !shift;
                    build();
                });
            }
            for (char c : rows[i].toCharArray()) {
                String text = String.valueOf(shift && !symbols ? Character.toUpperCase(c) : c);
                addKey(row, text, 0, 1f, false, () -> type(text));
            }
            if (last) {
                repeatWhileHeld(addKey(row, "\u232B", R.string.key_backspace, 1.4f, false,
                        listener::onBackspace));
            }
        }
        LinearLayout row = addRow();
        addKey(row, symbols ? "ABC" : "123", 0, 1.3f, false, () -> {
            symbols = !symbols;
            build();
        });
        addKey(row, getContext().getString(R.string.key_phone), 0, 1.5f, false, listener::onUsePhone);
        addKey(row, getContext().getString(R.string.key_space), 0, 3.4f, false, () -> type(" "));
        addKey(row, ".", 0, 1f, false, () -> type("."));
        addKey(row, ".com", 0, 1.2f, false, () -> type(".com"));
        addKey(row, getContext().getString(R.string.key_hide), 0, 1.2f, false, listener::onHide);
        addKey(row, getContext().getString(R.string.key_enter), 0, 1.4f, true, listener::onEnter);
    }

    private void type(String text) {
        listener.onText(text);
        if (shift) {
            shift = false;
            build();
        }
    }

    private LinearLayout addRow() {
        LinearLayout row = new LinearLayout(getContext());
        row.setGravity(Gravity.CENTER);
        // Large keys, but never more than about half of the screen in total.
        int height = Math.min(dp(64), getResources().getDisplayMetrics().heightPixels / 8);
        addView(row, new LayoutParams(-1, height));
        return row;
    }

    private TextView addKey(LinearLayout row, String text, int description, float weight,
            boolean highlighted, Runnable action) {
        TextView key = new TextView(getContext());
        key.setText(text);
        if (description != 0) key.setContentDescription(getContext().getString(description));
        key.setGravity(Gravity.CENTER);
        key.setTextSize(TypedValue.COMPLEX_UNIT_DIP, text.length() > 1 ? 19 : 26);
        key.setTextColor(getContext().getColor(highlighted ? R.color.on_accent : R.color.text));
        GradientDrawable shape = new GradientDrawable();
        shape.setCornerRadius(dp(10));
        shape.setColor(getContext().getColor(highlighted ? R.color.accent : R.color.key));
        key.setBackground(shape);
        key.setOnClickListener(v -> action.run());
        key.setFocusable(false); // the text field must stay focused
        LayoutParams params = new LayoutParams(0, -1, weight);
        params.setMargins(dp(3), dp(3), dp(3), dp(3));
        row.addView(key, params);
        return key;
    }

    @SuppressLint("ClickableViewAccessibility") // returns false, so normal clicks still work
    private void repeatWhileHeld(TextView key) {
        Runnable repeat = new Runnable() {
            @Override
            public void run() {
                if (!key.isPressed()) return;
                listener.onBackspace();
                key.postDelayed(this, REPEAT_MS);
            }
        };
        key.setOnTouchListener((v, event) -> {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                v.postDelayed(repeat, REPEAT_START_MS);
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                v.removeCallbacks(repeat);
            }
            return false;
        });
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
