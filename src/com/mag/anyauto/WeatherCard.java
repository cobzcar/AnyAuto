package com.mag.anyauto;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ReplacementSpan;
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

    private static final float TEMP_SIZE = 0.24f;

    WeatherCard(Context c) {
        super(c);

        content = new LinearLayout(c);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setGravity(Gravity.CENTER_HORIZONTAL);
        content.setPadding(dp(8), dp(10), dp(16), dp(22));

        temp = Ui.text(c, "", 40, true, Color.WHITE);
        temp.setIncludeFontPadding(false);
        applySoftShadow(temp);
        content.addView(temp, wrap());

        icon = new DashViews.WeatherIcon(c);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(56), dp(56));
        ilp.topMargin = dp(10);
        ilp.gravity = Gravity.CENTER_HORIZONTAL;
        content.addView(icon, ilp);

        content.addView(new View(c), new LinearLayout.LayoutParams(1, 0, 1f));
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
        message.setPadding(dp(8), dp(12), dp(16), dp(12));
        applySoftShadow(message);
        addView(message, new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT,
                Gravity.END));
        message("");
    }

    void fit(int h) {
        temp.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, h * TEMP_SIZE);
        condition.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, h * 0.105f);
        condition.setMaxWidth(Math.round(h * 0.90f));
        message.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, h * 0.075f);
        LinearLayout.LayoutParams ilp = (LinearLayout.LayoutParams) icon.getLayoutParams();
        ilp.width = ilp.height = Math.round(h * 0.36f);
        ilp.topMargin = Math.round(h * 0.07f);
        icon.setLayoutParams(ilp);
        int side = Math.round(h * 0.07f);
        content.setPadding(side, Math.round(h * 0.075f), side, Math.round(h * 0.14f));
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

    /** Abaisse le symbole ° vers le haut du chiffre plutôt que de le laisser tout en haut. */
    private static CharSequence formatTempWithLowerDegree(String raw) {
        int idx = raw.indexOf('°');
        if (idx <= 0) return raw;
        SpannableString sb = new SpannableString(raw);
        sb.setSpan(new LowerDegreeSpan(), idx, raw.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return sb;
    }

    private static final class LowerDegreeSpan extends ReplacementSpan {
        @Override
        public int getSize(Paint paint, CharSequence text, int start, int end, Paint.FontMetricsInt fm) {
            Paint degPaint = new Paint(paint);
            degPaint.setTextSize(paint.getTextSize() * 0.65f);
            return Math.round(degPaint.measureText(text, start, end));
        }

        @Override
        public void draw(Canvas canvas, CharSequence text, int start, int end,
                         float x, int top, int y, int bottom, Paint paint) {
            Paint degPaint = new Paint(paint);
            degPaint.setTextSize(paint.getTextSize() * 0.65f);
            Paint.FontMetrics mainFm = paint.getFontMetrics();
            Paint.FontMetrics degFm = degPaint.getFontMetrics();
            // Aligne le haut du symbole ° légèrement en dessous du sommet des chiffres
            float targetTop = mainFm.top + (mainFm.descent - mainFm.ascent) * 0.14f;
            float degBaseline = targetTop - degFm.ascent;
            canvas.drawText(text, start, end, x, degBaseline, degPaint);
        }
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
