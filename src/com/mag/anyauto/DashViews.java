package com.mag.anyauto;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;

import java.util.Calendar;

/** The drawn parts of the dashboard cards: the analog clock, the speed ring and the weather icons. */
final class DashViews {
    private DashViews() {
    }

    /**
     * The clock face: the MG logo (res/drawable-nodpi/clock_face.png, its hour dots removed), or a
     * plain see-through octagon without it. The twelve hour marks are drawn on the logo's ring
     * where the picture had its dots; the seconds are a blue drop that glides exactly along the
     * ring's middle and, like a liquid ("gooey"), stretches to each mark it nears, swallows it and
     * lets go. Two white hands in the middle.
     */
    static final class AnalogClock extends View {
        /** The logo's width / height. */
        static final float ASPECT = 659f / 638f;
        /** The middle of the logo's ring, clockwise from the top: x, y as parts of the logo's size. */
        private static final float[] TRACK = {
                0.6821f, 0.0564f, 0.7303f, 0.0984f, 0.8965f, 0.2674f, 0.9439f, 0.3166f, 0.9549f, 0.5000f,
                0.9439f, 0.6818f, 0.8986f, 0.7359f, 0.7310f, 0.9056f, 0.6813f, 0.9428f, 0.4980f, 0.9539f,
                0.3156f, 0.9420f, 0.2659f, 0.9030f, 0.0980f, 0.7339f, 0.0561f, 0.6850f, 0.0432f, 0.5000f,
                0.0546f, 0.3182f, 0.0988f, 0.2655f, 0.2671f, 0.0972f, 0.3164f, 0.0564f, 0.4980f, 0.0458f};
        /** The twelve hour marks, from 12 o'clock, as parts of the logo's size (on the track). */
        private static final float[] MARKS = {
                0.4980f, 0.0458f, 0.7303f, 0.0984f, 0.8965f, 0.2674f, 0.9549f, 0.5000f, 0.8986f, 0.7359f,
                0.7310f, 0.9056f, 0.4980f, 0.9539f, 0.2659f, 0.9030f, 0.0980f, 0.7339f, 0.0432f, 0.5000f,
                0.0988f, 0.2655f, 0.2671f, 0.0972f};
        /** Mark radius (12, 3, 6 and 9 o'clock are bigger), drop radius: parts of the logo's width. */
        private static final float BIG = 0.032f, SMALL = 0.018f, DROP_R = 0.034f;
        private static final int MARK = 0x66FFFFFF, DROP = 0xFF4DA3FF;
        /** The hands' opacity, 0 to 255. */
        private static final int HANDS_ALPHA = 150;
        private static final int N = TRACK.length / 2;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path oct = new Path();
        private final Path goo = new Path();
        private final float[] vx = new float[N], vy = new float[N]; // the track, from the centre, in pixels
        private final float[] mx = new float[12], my = new float[12];
        private final float[] pt = new float[2];
        private final android.graphics.drawable.Drawable logo;
        private float lw; // the logo's width in pixels

        AnalogClock(Context c) {
            super(c);
            int id = c.getResources().getIdentifier("clock_face", "drawable", c.getPackageName());
            logo = id != 0 ? c.getDrawable(id) : null;
        }

        @Override
        protected void onSizeChanged(int w, int h, int ow, int oh) {
            float lh = Math.min(h, w / ASPECT);
            lw = lh * ASPECT;
            float left = (w - lw) / 2f, top = (h - lh) / 2f, cx = w / 2f, cy = h / 2f;
            oct.reset();
            for (int i = 0; i < N; i++) {
                float x = left + TRACK[2 * i] * lw, y = top + TRACK[2 * i + 1] * lh;
                vx[i] = x - cx;
                vy[i] = y - cy;
                if (i == 0) oct.moveTo(x, y);
                else oct.lineTo(x, y);
            }
            oct.close();
            for (int i = 0; i < 12; i++) {
                mx[i] = left + MARKS[2 * i] * lw;
                my[i] = top + MARKS[2 * i + 1] * lh;
            }
            if (logo != null) {
                logo.setBounds(Math.round(left), Math.round(top), Math.round(left + lw), Math.round(top + lh));
            }
        }

        /** The point of the track in the direction of {@code deg} (clock degrees: 0 = 12 o'clock), from the centre. */
        private void onTrack(double deg) {
            double r = Math.toRadians(deg);
            float dx = (float) Math.sin(r), dy = (float) -Math.cos(r);
            float best = Float.MAX_VALUE;
            for (int i = 0; i < N; i++) {
                float px = vx[i], py = vy[i], ex = vx[(i + 1) % N] - px, ey = vy[(i + 1) % N] - py;
                float den = dx * ey - dy * ex;
                if (Math.abs(den) < 1e-6f) continue;
                float t = (px * ey - py * ex) / den, u = (px * dy - py * dx) / den;
                if (t > 0 && u >= -1e-4f && u <= 1.0001f && t < best) best = t;
            }
            if (best == Float.MAX_VALUE) best = 0;
            pt[0] = dx * best;
            pt[1] = dy * best;
        }

        @Override
        protected void onDraw(Canvas cv) {
            float cx = getWidth() / 2f, cy = getHeight() / 2f, a = lw;
            if (a <= 0) return;

            p.setStyle(Paint.Style.FILL);
            if (logo != null) {
                logo.draw(cv);
            } else {
                p.setColor(0x26FFFFFF);
                cv.drawPath(oct, p);
            }

            Calendar t = Calendar.getInstance();
            float sec = t.get(Calendar.SECOND) + t.get(Calendar.MILLISECOND) / 1000f; // smooth glide
            float min = t.get(Calendar.MINUTE) + sec / 60f;
            float hr = t.get(Calendar.HOUR) + min / 60f; // Calendar.HOUR is 0 to 11

            float sr = a * DROP_R;
            onTrack(sec * 6);
            float sx = cx + pt[0], sy = cy + pt[1];
            for (int i = 0; i < 12; i++) {
                float x = mx[i], y = my[i], dr = a * (i % 3 == 0 ? BIG : SMALL);
                float near = 0f;
                if (bridge(sx, sy, sr, x, y, dr)) {
                    p.setColor(DROP);
                    cv.drawPath(goo, p);
                    float d = (float) Math.hypot(x - sx, y - sy);
                    near = Math.max(0f, Math.min(1f, 1f - (d - sr) / (dr * 4f)));
                }
                p.setColor(mix(MARK, DROP, near));
                cv.drawCircle(x, y, dr, p);
            }
            p.setColor(DROP);
            cv.drawCircle(sx, sy, sr, p);

// Aiguilles sans ombre (avec leur propre transparence gérée par HANDS_ALPHA)
            int layer = cv.saveLayerAlpha(0, 0, getWidth(), getHeight(), HANDS_ALPHA);
            p.clearShadowLayer();
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
            p.setStrokeWidth(a * 0.075f); // un peu plus épaisses comme sur la version désirée
            p.setColor(0xFFFFFFFF);
            hand(cv, cx, cy, hr * 30f, 0, a * 0.24f);   // aiguille des heures
            hand(cv, cx, cy, min * 6f, 0, a * 0.34f);   // aiguille des minutes
            // Petit pivot discret assorti à l'épaisseur des aiguilles (ou supprime cette ligne si tu n'en veux pas)
            p.setStyle(Paint.Style.FILL);
            cv.drawCircle(cx, cy, a * 0.032f, p);
            cv.restoreToCount(layer);

            postInvalidateDelayed(33); // about 30 images a second, for the drop's glide
        }

        /**
         * The liquid bridge between the drop (1) and a dot (2) in {@link #goo}, false when they are
         * too far apart (the metaball curve: two tangent points on each circle joined by curves).
         */
        private boolean bridge(float x1, float y1, float r1, float x2, float y2, float r2) {
            float dx = x2 - x1, dy = y2 - y1, d = (float) Math.hypot(dx, dy);
            if (d > r1 + r2 * 4f || d <= Math.abs(r1 - r2)) return false;
            double u1 = 0, u2 = 0;
            if (d < r1 + r2) {
                u1 = Math.acos(clamp((r1 * r1 + d * d - r2 * r2) / (2 * r1 * d)));
                u2 = Math.acos(clamp((r2 * r2 + d * d - r1 * r1) / (2 * r2 * d)));
            }
            double v = 0.5, ab = Math.atan2(dy, dx), spread = Math.acos(clamp((r1 - r2) / d));
            double a1 = ab + u1 + (spread - u1) * v, a2 = ab - u1 - (spread - u1) * v;
            double a3 = ab + Math.PI - u2 - (Math.PI - u2 - spread) * v;
            double a4 = ab - Math.PI + u2 + (Math.PI - u2 - spread) * v;
            float p1x = x1 + r1 * (float) Math.cos(a1), p1y = y1 + r1 * (float) Math.sin(a1);
            float p2x = x1 + r1 * (float) Math.cos(a2), p2y = y1 + r1 * (float) Math.sin(a2);
            float p3x = x2 + r2 * (float) Math.cos(a3), p3y = y2 + r2 * (float) Math.sin(a3);
            float p4x = x2 + r2 * (float) Math.cos(a4), p4y = y2 + r2 * (float) Math.sin(a4);
            float total = r1 + r2;
            float k = (float) Math.min(v * 2.4, Math.hypot(p1x - p3x, p1y - p3y) / total) * Math.min(1f, d * 2 / total);
            float h1 = r1 * k, h2 = r2 * k;
            double q = Math.PI / 2;
            goo.reset();
            goo.moveTo(p1x, p1y);
            goo.cubicTo(p1x + h1 * (float) Math.cos(a1 - q), p1y + h1 * (float) Math.sin(a1 - q),
                    p3x + h2 * (float) Math.cos(a3 + q), p3y + h2 * (float) Math.sin(a3 + q), p3x, p3y);
            goo.lineTo(p4x, p4y);
            goo.cubicTo(p4x + h2 * (float) Math.cos(a4 - q), p4y + h2 * (float) Math.sin(a4 - q),
                    p2x + h1 * (float) Math.cos(a2 + q), p2y + h1 * (float) Math.sin(a2 + q), p2x, p2y);
            goo.close();
            return true;
        }

        private static double clamp(double x) {
            return Math.max(-1, Math.min(1, x));
        }

        private static int mix(int a, int b, float f) {
            int r = 0;
            for (int sh = 0; sh <= 24; sh += 8) {
                int ca = (a >>> sh) & 0xFF, cb = (b >>> sh) & 0xFF;
                r |= (Math.round(ca + (cb - ca) * f) & 0xFF) << sh;
            }
            return r;
        }

        private void hand(Canvas cv, float cx, float cy, float deg, float from, float to) {
            double a = Math.toRadians(deg);
            float s = (float) Math.sin(a), c = (float) Math.cos(a);
            cv.drawLine(cx + s * from, cy - c * from, cx + s * to, cy - c * to, p);
        }
    }

    /**
     * The speed card, like a digital racing gauge: an arc of red blocks of one even thickness that
     * light up with the speed, with a soft red glow around the lit ones; the speed in the digital
     * font res/font/technology.ttf with the same glow, "km/h", and the distance driven since the
     * car started.
     */
    static final class SpeedGauge extends View {
        private static final float MAX = 180f;          // km/h with every block lit
        private static final int BLOCKS = 20;
        private static final float START = 128f, SWEEP = 224f; // degrees, 0 = right, clockwise
        private static final int OFF = (Dash.ACCENT & 0x00FFFFFF) | 0x26000000; // unlit: faint red
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private static final int GLOW = (Dash.ACCENT & 0x00FFFFFF) | 0x99000000;
        private final Typeface digital;
        private android.graphics.BlurMaskFilter glow;
        private final android.graphics.drawable.Drawable km; // res/drawable-nodpi/unit_km.png, or null
        private final android.graphics.Rect bounds = new android.graphics.Rect();
        private float kmh = -1;  // below 0: no speed known
        private float tripKm = -1;

        SpeedGauge(Context c) {
            super(c);
            Typeface tf = null;
            try {
                int id = c.getResources().getIdentifier("technology", "font", c.getPackageName());
                if (id != 0) tf = c.getResources().getFont(id);
            } catch (RuntimeException ignored) {
            }
            digital = tf != null ? tf : Typeface.create(Typeface.MONOSPACE, Typeface.BOLD);
            int kmId = c.getResources().getIdentifier("unit_km", "drawable", c.getPackageName());
            km = kmId != 0 ? c.getDrawable(kmId) : null;
        }

        @Override
        protected void onSizeChanged(int w, int h, int ow, int oh) {
            float s = Math.min(w, h);
            glow = s > 0 ? new android.graphics.BlurMaskFilter(s * 0.035f, android.graphics.BlurMaskFilter.Blur.OUTER) : null;
        }

        void setSpeed(float v) {
            int old = kmh < 0 ? -1 : Math.round(kmh);
            kmh = v;
            if (old != (v < 0 ? -1 : Math.round(v))) invalidate();
        }

        void setTrip(float km) {
            int old = Math.round(tripKm * 10);
            tripKm = km;
            if (old != Math.round(km * 10)) invalidate();
        }

        @Override
        protected void onDraw(Canvas cv) {
            float w = getWidth() - getPaddingLeft() - getPaddingRight();
            float h = getHeight() - getPaddingTop() - getPaddingBottom();
            float s = Math.min(w, h);
            // the gauge in the upper part of the card, the distance driven at the bottom
            float cx = getPaddingLeft() + w / 2f, cy = getPaddingTop() + Math.min(h * 0.42f, s * 0.5f + (h - s) * 0.2f);
            p.setStyle(Paint.Style.FILL);

            // the blocks: one even thickness all along the arc; the lit ones have a soft outer glow
            float outer = s * 0.47f, band = s * 0.12f, gap = 1.8f;
            int lit = kmh <= 0 ? 0 : Math.max(1, Math.min(BLOCKS, Math.round(kmh / MAX * BLOCKS)));
            float step = SWEEP / BLOCKS;
            for (int pass = 0; pass < 2; pass++) {
                p.setMaskFilter(pass == 0 ? glow : null);
                for (int i = 0; i < BLOCKS; i++) {
                    if (pass == 0 && i >= lit) break;
                    float a0 = START + i * step + gap / 2, a1 = START + (i + 1) * step - gap / 2;
                    path.reset();
                    for (int k = 0; k <= 4; k++) edge(cx, cy, outer, a0 + (a1 - a0) * k / 4f, k == 0);
                    for (int k = 4; k >= 0; k--) edge(cx, cy, outer - band, a0 + (a1 - a0) * k / 4f, false);
                    path.close();
                    p.setColor(pass == 0 ? GLOW : i < lit ? Dash.ACCENT : OFF);
                    cv.drawPath(path, p);
                }
            }
            p.setMaskFilter(null);

            // the speed in the digital font, red with the same glow
            String v = kmh < 0 ? "--" : String.valueOf(Math.min(999, Math.round(kmh)));
            p.setTypeface(digital);
            p.setTextAlign(Paint.Align.CENTER);
            p.setTextSize(s * 0.30f);
            float base = cy + s * 0.08f;
            p.setMaskFilter(glow);
            p.setColor(GLOW);
            cv.drawText(v, cx, base, p);
            p.setMaskFilter(null);
            p.setColor(Dash.ACCENT);
            cv.drawText(v, cx, base, p);

            p.setTypeface(Typeface.DEFAULT);
            p.setTextSize(s * 0.10f);
            p.setColor(0xB3FFFFFF);
            cv.drawText("km/h", cx, cy + s * 0.22f, p);

            if (tripKm >= 0) {
                String t = tripKm >= 100 ? String.valueOf(Math.min(99999, Math.round(tripKm)))
                        : String.format(java.util.Locale.US, "%.1f", tripKm);
                // big, centred on the card's width by the digits' ink (not their advance), at the bottom
                float size = Math.min(w * 0.19f, h * 0.13f);
                p.setTypeface(digital);
                p.setTextSize(size);
                p.setTextAlign(Paint.Align.LEFT);
                p.getTextBounds(t, 0, t.length(), bounds);
                float inkL = bounds.left, tw = bounds.width();
                p.getTextBounds("8", 0, 1, bounds);
                float digitH = bounds.height();
                float y = getPaddingTop() + h - h * 0.07f;
                float uw = km != null ? digitH * km.getIntrinsicWidth() / (float) km.getIntrinsicHeight() : 0;
                if (km == null) {
                    p.setTypeface(Typeface.DEFAULT_BOLD);
                    uw = p.measureText("km");
                    p.setTypeface(digital);
                }
                float space = size * 0.25f, x0 = cx - (tw + space + uw) / 2f;
                p.setColor(0xF2FFFFFF);
                cv.drawText(t, x0 - inkL, y, p);
                float ux = x0 + tw + space;
                if (km != null) {
                    km.setBounds(Math.round(ux), Math.round(y - digitH), Math.round(ux + uw), Math.round(y));
                    km.draw(cv);
                } else {
                    p.setTypeface(Typeface.DEFAULT_BOLD);
                    cv.drawText("km", ux, y, p);
                }
            }
        }

        /** One point of a block's edge, {@code rad} from the centre on the ray at {@code deg}. */
        private void edge(float cx, float cy, float rad, float deg, boolean first) {
            double a = Math.toRadians(deg);
            float x = cx + rad * (float) Math.cos(a), y = cy + rad * (float) Math.sin(a);
            if (first) path.moveTo(x, y);
            else path.lineTo(x, y);
        }
    }

    /** A flat white weather icon: sun, clouds, rain, snow, storm or fog. */
    static final class WeatherIcon extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final RectF rect = new RectF();
        private int kind = Weather.CLOUDY;

        WeatherIcon(Context c) {
            super(c);
        }

        void setKind(int k) {
            if (k != kind) {
                kind = k;
                invalidate();
            }
        }

        @Override
        protected void onDraw(Canvas cv) {
            float u = Math.min(getWidth(), getHeight());
            float cx = getWidth() / 2f, cy = getHeight() / 2f;
            switch (kind) {
                case Weather.CLEAR:
                    sun(cv, cx, cy, u * 0.19f, u);
                    break;
                case Weather.PARTLY:
                    sun(cv, cx + u * 0.14f, cy - u * 0.14f, u * 0.14f, u * 0.8f);
                    cloud(cv, cx - u * 0.04f, cy + u * 0.08f, u);
                    break;
                case Weather.FOG:
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeCap(Paint.Cap.ROUND);
                    p.setStrokeWidth(u * 0.06f);
                    p.setColor(0xCCFFFFFF);
                    for (int i = -1; i <= 1; i++) {
                        cv.drawLine(cx - u * 0.30f, cy + i * u * 0.17f, cx + u * 0.30f, cy + i * u * 0.17f, p);
                    }
                    break;
                case Weather.RAIN:
                    cloud(cv, cx, cy - u * 0.12f, u);
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeCap(Paint.Cap.ROUND);
                    p.setStrokeWidth(u * 0.05f);
                    p.setColor(0xFF8CCBFF);
                    for (int i = -1; i <= 1; i++) {
                        float x = cx + i * u * 0.2f;
                        cv.drawLine(x + u * 0.03f, cy + u * 0.22f, x - u * 0.03f, cy + u * 0.36f, p);
                    }
                    break;
                case Weather.SNOW:
                    cloud(cv, cx, cy - u * 0.12f, u);
                    p.setStyle(Paint.Style.FILL);
                    p.setColor(0xFFFFFFFF);
                    for (int i = -1; i <= 1; i++) cv.drawCircle(cx + i * u * 0.2f, cy + u * 0.32f, u * 0.04f, p);
                    break;
                case Weather.STORM:
                    cloud(cv, cx, cy - u * 0.12f, u);
                    p.setStyle(Paint.Style.FILL);
                    p.setColor(0xFFFFD54F);
                    path.reset();
                    path.moveTo(cx + u * 0.04f, cy + u * 0.12f);
                    path.lineTo(cx - u * 0.07f, cy + u * 0.32f);
                    path.lineTo(cx, cy + u * 0.32f);
                    path.lineTo(cx - u * 0.05f, cy + u * 0.48f);
                    path.lineTo(cx + u * 0.10f, cy + u * 0.25f);
                    path.lineTo(cx + u * 0.02f, cy + u * 0.25f);
                    path.close();
                    cv.drawPath(path, p);
                    break;
                default:
                    cloud(cv, cx, cy, u);
            }
        }

        private void sun(Canvas cv, float cx, float cy, float r, float u) {
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFFFFD54F);
            cv.drawCircle(cx, cy, r, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeWidth(u * 0.05f);
            for (int i = 0; i < 8; i++) {
                double a = Math.toRadians(i * 45);
                float s = (float) Math.sin(a), c = (float) Math.cos(a);
                cv.drawLine(cx + s * r * 1.45f, cy - c * r * 1.45f, cx + s * r * 1.95f, cy - c * r * 1.95f, p);
            }
        }

        private void cloud(Canvas cv, float cx, float cy, float u) {
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFFFFFFFF);
            rect.set(cx - u * 0.40f, cy - u * 0.02f, cx + u * 0.40f, cy + u * 0.26f);
            cv.drawRoundRect(rect, u * 0.13f, u * 0.13f, p);
            cv.drawCircle(cx - u * 0.14f, cy - u * 0.04f, u * 0.20f, p);
            cv.drawCircle(cx + u * 0.12f, cy - u * 0.09f, u * 0.25f, p);
        }
    }
}
