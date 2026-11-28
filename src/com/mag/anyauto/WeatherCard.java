package com.mag.anyauto;

import android.content.Context;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * The weather, on the right of the clock card (no background of its own): the temperature at the
 * top, the icon under it, the condition at the bottom, centred on one another.
 */
final class WeatherCard extends FrameLayout {
    private final LinearLayout content;
    private final TextView message, temp, condition;
    private final DashViews.WeatherIcon icon;

    /** The temperature's text size as a part of the clock card's height. */
    private static final float TEMP_SIZE = 0.20f;

    WeatherCard(Context c) {
        super(c);

        content = new LinearLayout(c);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setGravity(Gravity.CENTER_HORIZONTAL); // temperature, icon and condition centred on one another
        content.setPadding(dp(8), dp(12), dp(18), dp(14));

        temp = Ui.text(c, "", 36, true, Color.WHITE);
        temp.setIncludeFontPadding(false);
        applySoftShadow(temp);
        content.addView(temp, wrap());

        icon = new DashViews.WeatherIcon(c);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(46), dp(46));
        ilp.topMargin = dp(8);
        ilp.gravity = Gravity.CENTER_HORIZONTAL;
        content.addView(icon, ilp);

        content.addView(new View(c), new LinearLayout.LayoutParams(1, 0, 1f)); // spacer
        condition = Ui.text(c, "", 15, true, Color.WHITE);
        condition.setGravity(Gravity.CENTER_HORIZONTAL);
        condition.setMaxLines(2);
        applySoftShadow(condition);
        content.addView(condition, wrap());
        addView(content, new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT,
                Gravity.END));

        message = Ui.text(c, "", 12, false, 0xDDFFFFFF);
        message.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        message.setMaxWidth(dp(120));
        message.setPadding(dp(8), dp(12), dp(18), dp(12));
        applySoftShadow(message);
        addView(message, new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT,
                Gravity.END));
        message("");
    }

    /** Sizes everything from the clock card's height {@code h}, in pixels. */
    void fit(int h) {
        temp.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, h * TEMP_SIZE);
        condition.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, h * 0.10f);
        condition.setMaxWidth(Math.round(h * 0.85f)); // a long one ("Partiellement nuageux") goes on 2 lines
        message.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, h * 0.075f);
        LinearLayout.LayoutParams ilp = (LinearLayout.LayoutParams) icon.getLayoutParams();
        ilp.width = ilp.height = Math.round(h * 0.30f);
        ilp.topMargin = Math.round(h * 0.03f);
        icon.setLayoutParams(ilp);
        int side = Math.round(h * 0.075f);
        content.setPadding(side, Math.round(h * 0.09f), side, Math.round(h * 0.085f));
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

    private static void applySoftShadow(TextView tv) {
        tv.setShadowLayer(4f, 0f, 2f, 0x55000000);
    }

    /**
     * Its own width (not the column's, which a vertical LinearLayout gives by default: the
     * condition was then cut to the width of the icon, "Nuag" for "Nuageux"), centred.
     */
    private static LinearLayout.LayoutParams wrap() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.CENTER_HORIZONTAL;
        return lp;
    }

    private int dp(float v) {
        return Ui.dp(getContext(), v);
    }
}
