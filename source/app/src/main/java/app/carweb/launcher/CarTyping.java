// Originally written by Pankaj Sharma - https://theencryptedone.com
package app.carweb.launcher;

import android.app.Activity;
import android.app.KeyguardManager;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Display;
import android.view.KeyCharacterMap;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.webkit.WebView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Typing in the car: a large keyboard on the car screen, and a typing screen on the phone. */
class CarTyping {

    interface Host {
        WebView web();
        boolean canType();
        void onTypingChanged(boolean typing);
    }

    /** Describes the active text field: its kind, and the text before the cursor. */
    private static final String FIELD_JS = """
            (function () {
              var e = document.activeElement;
              while (e && e.shadowRoot && e.shadowRoot.activeElement) e = e.shadowRoot.activeElement;
              if (!e) return null;
              var type = e.tagName === 'TEXTAREA' || e.isContentEditable ? 'multiline' : e.type || '';
              var text = '';
              if (type !== 'password' && typeof e.value === 'string') {
                var end = null;
                try { end = e.selectionStart; } catch (x) {}
                text = end === null ? e.value : e.value.slice(0, end);
              }
              return [type, text];
            })()
            """;

    private final Activity activity;
    private final Host host;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable checkField = this::checkField;
    final CarKeyboard keyboard;

    CarTyping(Activity activity, Host host) {
        this.activity = activity;
        this.host = host;
        keyboard = new CarKeyboard(activity, keyboardListener());
        keyboard.setVisibility(View.GONE);
    }

    boolean isShowing() {
        return keyboard.getVisibility() == View.VISIBLE;
    }

    /** Hides the keyboard and leaves the text field. */
    void stop() {
        host.web().evaluateJavascript(
                "document.activeElement && document.activeElement.blur()", null);
        hide();
    }

    void close() {
        hide();
        handler.removeCallbacksAndMessages(null);
    }

    boolean isOnCarScreen() {
        Display display = activity.getDisplay();
        return display != null && display.getDisplayId() != Display.DEFAULT_DISPLAY;
    }

    /** The normal keyboard is used on the phone, and never opens on the car screen. */
    void chooseKeyboard() {
        if (isOnCarScreen()) {
            activity.getWindow().addFlags(WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM);
        } else {
            activity.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM);
            hide();
        }
    }

    void onTouch(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_UP && isOnCarScreen()
                && keyboard.getVisibility() != View.VISIBLE) {
            // Pages can take a moment to open their search box, so look more than once.
            handler.removeCallbacks(checkField);
            for (int delay : new int[] {200, 600, 1200}) handler.postDelayed(checkField, delay);
        }
    }

    /** Shows the car keyboard while a text field is active, and hides it afterwards. */
    private void checkField() {
        boolean typing = isOnCarScreen() && host.canType() && host.web().onCheckIsTextEditor();
        boolean visible = keyboard.getVisibility() == View.VISIBLE;
        if (typing && !visible) {
            keyboard.reset();
            keyboard.setVisibility(View.VISIBLE);
            host.onTypingChanged(true);
            handler.postDelayed(() -> host.web().evaluateJavascript(
                    "document.activeElement && document.activeElement.scrollIntoView({block:'center'})",
                    null), 200);
            openPhoneInput(false);
        } else if (!typing && visible) {
            hide();
        }
        if (typing) {
            handler.removeCallbacks(checkField);
            handler.postDelayed(checkField, 500);
        }
    }

    void hide() {
        handler.removeCallbacks(checkField);
        if (isShowing()) {
            keyboard.setVisibility(View.GONE);
            host.onTypingChanged(false);
        }
        PhoneInputActivity.close();
    }

    private void openPhoneInput(boolean askedFor) {
        if (activity.getSystemService(KeyguardManager.class).isKeyguardLocked()) {
            if (askedFor) Toast.makeText(activity, R.string.unlock_phone, Toast.LENGTH_LONG).show();
            return;
        }
        host.web().evaluateJavascript(FIELD_JS, result -> {
            if (keyboard.getVisibility() != View.VISIBLE) return;
            String type = "";
            String text = "";
            try {
                JSONArray field = new JSONArray(result);
                type = field.getString(0);
                text = field.getString(1);
            } catch (JSONException e) {
                // No details, for example inside an embedded page: start with an empty line.
            }
            PhoneInputActivity.open(activity, phoneTarget, text, inputType(type));
        });
    }

    private static int inputType(String type) {
        int text = InputType.TYPE_CLASS_TEXT;
        return switch (type) {
            case "password" -> text | InputType.TYPE_TEXT_VARIATION_PASSWORD;
            case "email" -> text | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS;
            case "url" -> text | InputType.TYPE_TEXT_VARIATION_URI;
            case "number" -> InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL
                    | InputType.TYPE_NUMBER_FLAG_SIGNED;
            case "tel" -> InputType.TYPE_CLASS_PHONE;
            case "multiline" -> text | InputType.TYPE_TEXT_FLAG_MULTI_LINE;
            default -> text;
        };
    }

    private final PhoneInputActivity.Target phoneTarget = new PhoneInputActivity.Target() {
        @Override
        public void replace(int deleteCount, String text) {
            for (int i = 0; i < deleteCount; i++) press(KeyEvent.KEYCODE_DEL);
            type(text);
        }

        @Override
        public void enter() {
            press(KeyEvent.KEYCODE_ENTER);
        }
    };

    private CarKeyboard.Listener keyboardListener() {
        return new CarKeyboard.Listener() {
            @Override
            public void onText(String text) {
                PhoneInputActivity.close(); // its copy of the text would be out of date
                type(text);
            }

            @Override
            public void onBackspace() {
                PhoneInputActivity.close();
                press(KeyEvent.KEYCODE_DEL);
            }

            @Override
            public void onEnter() {
                press(KeyEvent.KEYCODE_ENTER);
            }

            @Override
            public void onHide() {
                stop();
            }

            @Override
            public void onUsePhone() {
                openPhoneInput(true);
            }
        };
    }

    private void press(int keyCode) {
        host.web().dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, keyCode));
        host.web().dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, keyCode));
    }

    private void type(String text) {
        if (text.isEmpty()) return;
        KeyEvent[] events = KeyCharacterMap.load(KeyCharacterMap.VIRTUAL_KEYBOARD)
                .getEvents(text.toCharArray());
        if (events != null) {
            for (KeyEvent event : events) host.web().dispatchKeyEvent(event);
        } else { // Hindi, emoji and other text that has no keys
            host.web().evaluateJavascript(
                    "document.execCommand('insertText', false, " + JSONObject.quote(text) + ")", null);
        }
    }
}
