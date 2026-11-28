package com.mag.anyauto;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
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

    WeatherCard(Context c) {
        super(c);

        content = new LinearLayout(c);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setGravity(Gravity.CENTER_HORIZONTAL);
        content.setPadding(dp(8), dp(8), dp(14), dp(12));

        temp = Ui.text(c, "", 36, true, Color.WHITE);
        temp.setIncludeFontPadding(false);
        applySoftShadow(temp);
        content.addView(temp, wrap());

        // Espaceur supérieur pour centrer verticalement l'icône météo
        content.addView(new View(c), new LinearLayout.LayoutParams(1, 0, 1f));

        icon = new DashViews.WeatherIcon(c);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(44), dp(44));
        ilp.gravity = Gravity.CENTER_HORIZONTAL;
        content.addView(icon, ilp);

        // Espaceur inférieur pour garder l'icône centrée et Nuageux bien dans le cadre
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
        icon.setLayoutParams(ilp);
        int side = Math.round(h * 0.065f);
        content.setPadding(side, Math.round(h * 0.065f), side, Math.round(h * 0.065f));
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
        sb.setSpan(new LowerDegreeSpan(), idx, raw.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return sb;
    }

private static CharSequence formatTempWithLowerDegree(String raw) {
        int idx = raw.indexOf('°');
        if (idx <= 0) return raw;
        SpannableString sb = new SpannableString(raw);
        // Taille réduite pour le °
        sb.setSpan(new RelativeSizeSpan(0.62f), idx, raw.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        // Légère élévation / positionnement vers le haut du chiffre (sans le coller tout en haut)
        sb.setSpan(new SuperscriptSpan() {
            @Override
            public void updateDrawState(android.text.TextPaint tp) {
                tp.baselineShift += Math.round(tp.ascent() * -0.22f);
            }

            @Override
            public void updateMeasureState(android.text.TextPaint tp) {
                tp.baselineShift += Math.round(tp.ascent() * -0.22f);
            }
        }, idx, raw.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return sb;
    }

        @Override
        public void draw(Canvas canvas, CharSequence text, int start, int end,
                         float x, int top, int y, int bottom, Paint paint) {
            Paint degPaint = new Paint(paint);
            degPaint.setTextSize(paint.getTextSize() * 0.62f);
            Paint.FontMetrics mainFm = paint.getFontMetrics();
            Paint.FontMetrics degFm = degPaint.getFontMetrics();
            float targetTop = mainFm.top + (mainFm.descent - mainFm.ascent) * 0.12f;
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
