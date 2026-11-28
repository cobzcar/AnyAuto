package com.mag.anyauto;

import android.content.Context;
import android.graphics.Color;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * The weather, on the right of the clock card (no background of its own): the temperature at the
 * top, the icon under it, the condition at the bottom, all aligned right.
 */
final class WeatherCard extends FrameLayout {
    private final LinearLayout content;
    private final TextView message, temp, condition;
    private final DashViews.WeatherIcon icon;

    WeatherCard(Context c) {
        super(c);

        content = new LinearLayout(c);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setGravity(Gravity.END);
        content.setPadding(dp(8), dp(12), dp(18), dp(14));

        temp = Ui.text(c, "", 36, true, Color.WHITE);
        temp.setIncludeFontPadding(false);
        content.addView(temp);

        icon = new DashViews.WeatherIcon(c);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(46), dp(46));
        ilp.topMargin = dp(8);
        ilp.gravity = Gravity.END;
        content.addView(icon, ilp);

        content.addView(new View(c), new LinearLayout.LayoutParams(1, 0, 1f)); // spacer
        condition = Ui.text(c, "", 15, true, Color.WHITE);
        condition.setGravity(Gravity.END);
        condition.setMaxLines(2);
        condition.setEllipsize(TextUtils.TruncateAt.END);
        content.addView(condition);
        addView(content, new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT,
                Gravity.END));

        message = Ui.text(c, "", 12, false, 0xDDFFFFFF);
        message.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        message.setMaxWidth(dp(120));
        message.setPadding(dp(8), dp(12), dp(18), dp(12));
        addView(message, new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT,
                Gravity.END));
        message("");
    }

    /** Shows a short message instead of the weather (waiting for the GPS, location not allowed, ...). */
    void message(String text) {
        message.setText(text);
        message.setVisibility(text.isEmpty() ? GONE : VISIBLE);
        content.setVisibility(text.isEmpty() ? VISIBLE : GONE);
    }

    void show(Weather.Data d) {
        message("");
        icon.setKind(d.kind);
        temp.setText(d.temp + "°");
        condition.setText(Weather.describe(d.code));
    }

    private int dp(float v) {
        return Ui.dp(getContext(), v);
    }
}
