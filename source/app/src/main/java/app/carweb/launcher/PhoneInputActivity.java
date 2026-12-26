// Originally written by Pankaj Sharma - https://theencryptedone.com
package app.carweb.launcher;

import android.app.Activity;
import android.app.ActivityOptions;
import android.content.Intent;
import android.graphics.Insets;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Display;
import android.view.Gravity;
import android.view.WindowInsets;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Shown on the phone while a text field is active in the car. Text typed here appears there. */
public class PhoneInputActivity extends Activity {

    interface Target {
        /** Removes characters before the cursor, then types the text. */
        void replace(int deleteCount, String text);
        void enter();
    }

    private static final String TEXT = "text";
    private static final String INPUT_TYPE = "inputType";

    private static Target target;
    private static PhoneInputActivity current;

    private EditText field;
    private String sent;

    static void open(Activity from, Target newTarget, String text, int inputType) {
        close();
        target = newTarget;
        Intent intent = new Intent(from, PhoneInputActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra(TEXT, text)
                .putExtra(INPUT_TYPE, inputType);
        from.startActivity(intent, ActivityOptions.makeBasic()
                .setLaunchDisplayId(Display.DEFAULT_DISPLAY).toBundle());
    }

    static void close() {
        target = null;
        if (current != null) current.finishAndRemoveTask();
        current = null;
    }

    static boolean isOpen() {
        return target != null;
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (target == null) { // the car moved on before this screen opened
            finishAndRemoveTask();
            return;
        }
        current = this;

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setGravity(Gravity.BOTTOM);
        layout.setBackgroundColor(getColor(R.color.background));
        layout.setOnApplyWindowInsetsListener((v, insets) -> {
            Insets i = insets.getInsets(WindowInsets.Type.systemBars()
                    | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
            v.setPadding(i.left + dp(20), i.top + dp(20), i.right + dp(20), i.bottom + dp(20));
            return WindowInsets.CONSUMED;
        });

        TextView title = new TextView(this);
        title.setText(R.string.phone_input_title);
        title.setTextSize(22);
        title.setTextColor(getColor(R.color.text));
        layout.addView(title);

        field = new EditText(this);
        field.setInputType(getIntent().getIntExtra(INPUT_TYPE, InputType.TYPE_CLASS_TEXT));
        field.setImeOptions(EditorInfo.IME_ACTION_GO);
        field.setTextSize(22);
        field.setTextColor(getColor(R.color.text));
        field.setImportantForAutofill(EditText.IMPORTANT_FOR_AUTOFILL_NO);
        sent = state == null ? getIntent().getStringExtra(TEXT) : state.getString(TEXT);
        field.setText(sent);
        field.setSelection(field.length());
        field.setSaveEnabled(false);
        field.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable text) {
                send(text.toString());
            }
        });
        field.setOnEditorActionListener((v, action, event) -> {
            if (action != EditorInfo.IME_ACTION_GO) return false;
            enter();
            return true;
        });
        LinearLayout.LayoutParams fieldParams = new LinearLayout.LayoutParams(-1, -2);
        fieldParams.setMargins(0, dp(12), 0, dp(12));
        layout.addView(field, fieldParams);

        LinearLayout buttons = new LinearLayout(this);
        buttons.setGravity(Gravity.END);
        Button done = new Button(this);
        done.setText(R.string.phone_input_close);
        done.setOnClickListener(v -> close());
        buttons.addView(done);
        Button go = new Button(this);
        go.setText(R.string.key_enter);
        go.setOnClickListener(v -> enter());
        buttons.addView(go);
        layout.addView(buttons);

        setContentView(layout);
        field.requestFocus();
    }

    /** Sends only the difference, so autocorrect, swiping and voice typing all work. */
    private void send(String text) {
        if (target == null) return;
        int same = 0;
        int limit = Math.min(sent.length(), text.length());
        while (same < limit && sent.charAt(same) == text.charAt(same)) same++;
        if (same > 0 && Character.isHighSurrogate(text.charAt(same - 1))) same--;
        int deleteCount = sent.codePointCount(same, sent.length());
        String added = text.substring(same);
        sent = text;
        if (deleteCount > 0 || !added.isEmpty()) target.replace(deleteCount, added);
    }

    private void enter() {
        if (target != null) target.enter();
        close();
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        if (sent != null) state.putString(TEXT, sent);
    }

    @Override
    protected void onDestroy() {
        if (current == this) {
            current = null;
            if (isFinishing()) target = null;
        }
        super.onDestroy();
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
