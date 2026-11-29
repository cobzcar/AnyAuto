package com.mag.anyauto;

import android.content.Context;
import android.graphics.Color;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.style.RelativeSizeSpan;
import android.text.style.SuperscriptSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

final class WeatherCard extends FrameLayout {
    private final LinearLayout content;
    private final TextView message, temp, condition;
    private final DashViews.WeatherIcon icon;

    private static final float TEMP_SIZE = 0.22f;
    /** How far the ° goes up, as a part of its own ascent (more: higher). */
    private static final float DEGREE_RAISE = 0.45f;
    /** Space under "Nuageux" and under the icon, as parts of the card's height (more: higher). */
    private static final float CONDITION_LIFT = 0.055f, ICON_LIFT = 0.028f;

    WeatherCard(Context c) {
        super(c);

        content = new LinearLayout(c);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setGravity(Gravity.CENTER_HORIZONTAL);
        content.setPadding(dp(8), dp(12), dp(18), dp(14));

        temp = Ui.text(c, "", 36, true, Color.WHITE);
        temp.setIncludeFontPadding(true);
        applySoftShadow(temp);
        content.addView(temp, wrap());

        content.addView(new View(c), new LinearLayout.LayoutParams(1, 0, 1f));

        icon = new DashViews.WeatherIcon(c);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(44), dp(44));
        ilp.gravity = Gravity.CENTER_HORIZONTAL;
        content.addView(icon, ilp);

        content.addView(new View(c), new LinearLayout.LayoutParams(1, 0, 1f));

        condition = Ui.text(c, "", 14, true, Color.WHITE);
        condition.setGravity(Gravity.CENTER_HORIZONTAL);
        condition.setMaxLines(1);
        applySoftShadow(condition);
        content.addView(condition, wrap());

        addView(content, new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT,
                Gravity.END));

        message = Ui.text(c, "", 12, false, 0xDDFFFFFF);
        message.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        message.setMaxWidth(dp(120));
        message.setPadding(dp(8), dp(12), dp(16), dp(12));
        applySoftShadow(message);
        addView(message, new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT,
                Gravity.END));
        message("");
    }

    void fit(int h) {
        temp.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, h * TEMP_SIZE);
        condition.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, h * 0.095f);
        condition.setMaxWidth(Math.round(h * 0.85f));
        message.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, h * 0.075f);
        LinearLayout.LayoutParams ilp = (LinearLayout.LayoutParams) icon.getLayoutParams();
        ilp.width = ilp.height = Math.round(h * 0.29f);
        ilp.bottomMargin = Math.round(h * ICON_LIFT);
        icon.setLayoutParams(ilp);
        int side = Math.round(h * 0.065f);
        content.setPadding(side, Math.round(h * 0.065f), side, Math.round(h * CONDITION_LIFT));
    }

    void message(String text) {
        message.setText(text);
        message.setVisibility(text.isEmpty() ? GONE : VISIBLE);
        content.setVisibility(text.isEmpty() ? VISIBLE : GONE);
    }

    void show(Weather.Data d) {
        message("");
        icon.setKind(d.kind);
        temp.setText(formatTempWithLowerDegree(d.temp + "°"));
        condition.setText(Weather.describe(d.code));
    }

    private static CharSequence formatTempWithLowerDegree(String raw) {
        int idx = raw.indexOf('°');
        if (idx <= 0) return raw;
        SpannableString sb = new SpannableString(raw);
        sb.setSpan(new RelativeSizeSpan(0.62f), idx, raw.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        sb.setSpan(new SuperscriptSpan() {
            // up (ascent is negative), so the top of the small ° meets the top of the digits
            @Override
            public void updateDrawState(TextPaint tp) {
                tp.baselineShift += Math.round(tp.ascent() * DEGREE_RAISE);
            }

            @Override
            public void updateMeasureState(TextPaint tp) {
                tp.baselineShift += Math.round(tp.ascent() * DEGREE_RAISE);
            }
        }, idx, raw.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return sb;
    }

    private static void applySoftShadow(TextView tv) {
        tv.setShadowLayer(6f, 0f, 3f, 0xAA000000);
    }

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
