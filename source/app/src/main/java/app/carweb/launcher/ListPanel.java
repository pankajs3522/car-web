// Originally written by Pankaj Sharma - https://theencryptedone.com
package app.carweb.launcher;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

/** Covers the page with a list of large rows: the menu, tabs, history or bookmarks. */
class ListPanel extends LinearLayout {

    /** The remove action may be null. */
    record Row(String title, String subtitle, boolean highlighted, Runnable open, Runnable remove) {}

    private final TextView title;
    private final TextView action;
    private final ScrollView scroll;
    private final LinearLayout list;

    ListPanel(Context context) {
        super(context);
        setOrientation(VERTICAL);
        setBackgroundColor(context.getColor(R.color.background));
        setPadding(dp(16), dp(12), dp(16), 0);
        setClickable(true); // touches must not reach the page underneath
        setVisibility(GONE);

        LinearLayout top = new LinearLayout(context);
        top.setGravity(Gravity.CENTER_VERTICAL);
        title = text(26, R.color.text);
        top.addView(title, new LayoutParams(0, -2, 1f));
        action = button();
        top.addView(action, new LayoutParams(-2, dp(64)));
        TextView close = button();
        close.setText(R.string.close);
        close.setOnClickListener(v -> hide());
        LayoutParams closeParams = new LayoutParams(-2, dp(64));
        closeParams.leftMargin = dp(10);
        top.addView(close, closeParams);
        addView(top);

        list = new LinearLayout(context);
        list.setOrientation(VERTICAL);
        list.setPadding(0, dp(6), 0, dp(12));
        scroll = new ScrollView(context);
        scroll.addView(list);
        addView(scroll, new LayoutParams(-1, 0, 1f));
    }

    boolean isShowing() {
        return getVisibility() == VISIBLE;
    }

    void hide() {
        setVisibility(GONE);
        list.removeAllViews();
    }

    /** An empty list shows the note instead. The action button is optional (0 for none). */
    void show(int titleText, List<Row> rows, int emptyNote, int actionText, Runnable onAction) {
        String newTitle = getContext().getString(titleText);
        boolean sameList = isShowing() && newTitle.contentEquals(title.getText());
        title.setText(newTitle);
        action.setVisibility(actionText == 0 ? GONE : VISIBLE);
        if (actionText != 0) action.setText(actionText);
        action.setOnClickListener(v -> onAction.run());
        list.removeAllViews();
        for (Row row : rows) list.addView(rowView(row));
        if (rows.isEmpty()) {
            TextView note = text(22, R.color.dim);
            note.setText(emptyNote);
            note.setPadding(0, dp(24), 0, 0);
            list.addView(note);
        }
        if (!sameList) scroll.scrollTo(0, 0);
        setVisibility(VISIBLE);
    }

    private View rowView(Row row) {
        LinearLayout view = new LinearLayout(getContext());
        LayoutParams rowParams = new LayoutParams(-1, -2);
        rowParams.topMargin = dp(8);
        view.setLayoutParams(rowParams);

        LinearLayout main = new LinearLayout(getContext());
        main.setOrientation(VERTICAL);
        main.setGravity(Gravity.CENTER_VERTICAL);
        main.setMinimumHeight(dp(68));
        main.setPadding(dp(18), dp(8), dp(18), dp(8));
        main.setBackground(rounded(row.highlighted() ? R.color.accent : R.color.key));
        TextView name = text(24, row.highlighted() ? R.color.on_accent : R.color.text);
        oneLine(name, row.title());
        main.addView(name);
        if (row.subtitle() != null) {
            TextView detail = text(18, row.highlighted() ? R.color.on_accent : R.color.dim);
            oneLine(detail, row.subtitle());
            main.addView(detail);
        }
        main.setOnClickListener(v -> row.open().run());
        view.addView(main, new LayoutParams(0, -1, 1f));

        if (row.remove() != null) {
            TextView remove = button();
            remove.setText("\u2715");
            remove.setContentDescription(getContext().getString(R.string.remove, row.title()));
            remove.setOnClickListener(v -> row.remove().run());
            LayoutParams params = new LayoutParams(dp(68), -1);
            params.leftMargin = dp(8);
            view.addView(remove, params);
        }
        return view;
    }

    private static void oneLine(TextView view, String text) {
        view.setText(text);
        view.setSingleLine(true);
        view.setEllipsize(TextUtils.TruncateAt.END);
    }

    private TextView button() {
        TextView view = text(22, R.color.text);
        view.setGravity(Gravity.CENTER);
        view.setPadding(dp(20), 0, dp(20), 0);
        view.setMinHeight(dp(64));
        view.setBackground(rounded(R.color.key));
        return view;
    }

    private TextView text(int size, int color) {
        TextView view = new TextView(getContext());
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, size);
        view.setTextColor(getContext().getColor(color));
        return view;
    }

    private GradientDrawable rounded(int color) {
        GradientDrawable shape = new GradientDrawable();
        shape.setCornerRadius(dp(16));
        shape.setColor(getContext().getColor(color));
        return shape;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
