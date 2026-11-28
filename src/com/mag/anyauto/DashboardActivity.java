package com.mag.anyauto;

import android.app.Activity;
import android.appwidget.AppWidgetHost;
import android.appwidget.AppWidgetHostView;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.ComponentName;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.RemoteException;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.Surface;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The dashboard on the car display, laid out like Android Auto's own: the live map on the left,
 * the clock over the Poweramp widget in the middle, the weather over the speed on the right. It
 * is an ordinary activity: DisplayService starts it on the virtual display, the display draws it
 * into the car, and the car's taps reach it as touches.
 */
public final class DashboardActivity extends Activity {
    private static final int TEXT2 = Color.rgb(170, 176, 188);
    private static final long WEATHER_EVERY_MS = 30 * 60 * 1000L;

    private AppWidgetHost host;
    private FrameLayout musicBox, mapBox;
    private AppWidgetHostView musicView;
    private MusicCard musicCard;
    private SurfaceView map;
    private TextView mapNote;
    private TextView timeText, ampmText, dayText, dateText;
    private WeatherCard weatherCard;
    private DashViews.SpeedGauge gauge;
    private float tripMeters;
    private Location prevFix;
    private long lastTripSave;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final ExecutorService touchIo = Executors.newSingleThreadExecutor();
    private final ExecutorService weatherIo = Executors.newSingleThreadExecutor();
    private boolean weatherLoading, weatherShown;
    private boolean locating;

    private final LocationListener locationListener = new LocationListener() {
        @Override
        public void onLocationChanged(Location l) {
            float kmh = l.hasSpeed() ? l.getSpeed() * 3.6f : 0f;
            gauge.setSpeed(kmh < 1f ? 0f : kmh);
            if (prevFix != null && l.hasAccuracy() && l.getAccuracy() <= 40f && kmh >= 3f) {
                float d = prevFix.distanceTo(l);
                if (d > 1f && d < 300f) tripMeters += d;
            }
            prevFix = l;
            gauge.setTrip(tripMeters / 1000f);
            long now = System.currentTimeMillis();
            if (now - lastTripSave > 10_000L) {
                lastTripSave = now;
                if (!preview) Prefs.setTripMeters(DashboardActivity.this, tripMeters);
            }
            if (!weatherShown) loadWeather();
        }

        @Override
        public void onProviderEnabled(String provider) {
        }

        @Override
        public void onProviderDisabled(String provider) {
            gauge.setSpeed(-1f);
        }

        @Override
        @SuppressWarnings("deprecation")
        public void onStatusChanged(String provider, int status, Bundle extras) {
        }
    };

    private final Runnable clockTick = new Runnable() {
        @Override
        public void run() {
            updateClockText();
            ui.postDelayed(this, 60_000L - System.currentTimeMillis() % 60_000L + 50L);
        }
    };

    private final Runnable weatherTick = new Runnable() {
        @Override
        public void run() {
            loadWeather();
            ui.postDelayed(this, WEATHER_EVERY_MS);
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        preview = getIntent().getBooleanExtra(EXTRA_PREVIEW, false);
        if (preview) setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
        host = new AppWidgetHost(this, Widgets.HOST_ID);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setBackgroundColor(Color.BLACK);
        row.setPadding(dp(10), dp(10), dp(10), dp(10));

        mapBox = card(0xFF111418);
        buildMap();
        LinearLayout left = column();
        left.addView(mapBox, cell());
        row.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 56f));

        musicBox = card(0xFF26222E);
        weatherCard = new WeatherCard(this);
        LinearLayout right = column();
        right.addView(clockCard(), cell());
        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        bottom.addView(musicBox, cellAcross(27.3f));
        bottom.addView(speedCard(), cellAcross(14.7f));
        right.addView(bottom, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        row.addView(right, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 42f));

        setContentView(row);

        musicBox.addOnLayoutChangeListener((v, l, t, r, bt, ol, ot, or, ob) -> size(musicBox, musicView));
    }

    @Override
    protected void onStart() {
        super.onStart();
        host.startListening();
        musicView = placeWidget(musicBox);
        if (musicCard == null) musicCard = new MusicCard(this);
        musicBox.addView(musicCard, matchParent());
        musicCard.start();
        ui.post(clockTick);
        tripMeters = Prefs.tripMeters(this);
        prevFix = null;
        gauge.setTrip(tripMeters / 1000f);
        startLocation();
        ui.post(weatherTick);
    }

    @Override
    protected void onStop() {
        host.stopListening();
        if (musicCard != null) musicCard.stop();
        ui.removeCallbacks(clockTick);
        ui.removeCallbacks(weatherTick);
        stopLocation();
        if (!preview) Prefs.setTripMeters(this, tripMeters);
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        io.shutdown();
        touchIo.shutdown();
        weatherIo.shutdown();
        super.onDestroy();
    }

    // ------------------------------------------------------------------ the live map

    private void buildMap() {
        if (preview) {
            TextView t = Ui.text(this, "Carte (en voiture)", 16, true, 0x99FFFFFF);
            t.setGravity(Gravity.CENTER);
            mapBox.addView(t, matchParent());
            return;
        }
        map = new SurfaceView(this);
        map.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View v, Outline o) {
                o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), radius());
            }
        });
        map.setClipToOutline(true);
        map.getHolder().addCallback(new SurfaceHolder.Callback() {
            @Override
            public void surfaceCreated(SurfaceHolder holder) {
            }

            @Override
            public void surfaceChanged(SurfaceHolder holder, int format, int w, int h) {
                startMap(holder.getSurface(), w, h);
            }

            @Override
            public void surfaceDestroyed(SurfaceHolder holder) {
                stopMap();
            }
        });
        map.setOnTouchListener((v, e) -> {
            forwardTouch(e);
            return true;
        });
        mapBox.addView(map, matchParent());

        mapNote = Ui.text(this, "", 14, false, TEXT2);
        mapNote.setGravity(Gravity.CENTER);
        mapNote.setPadding(dp(16), dp(16), dp(16), dp(16));
        mapNote.setVisibility(View.GONE);
        mapBox.addView(mapNote, matchParent());
    }

    static final String EXTRA_PREVIEW = "preview";
    private boolean preview;
    private static final float FACE_HEIGHT = 0.97f;
    private static final float MAP_SCALE = 0.85f;

    private void startMap(Surface surface, int w, int h) {
        ComponentName app = Dash.mapApp(this);
        if (app == null) {
            note("No navigation app found.\nInstall Google Maps, or choose one:\n⋮ → Dashboard");
            return;
        }
        int dpi = Math.round(getResources().getDisplayMetrics().densityDpi * MAP_SCALE);
        io.execute(() -> {
            IDisplayService s = Shell.service();
            if (s == null) {
                note("The map needs the display service.\nOpen AnyAuto on the phone.");
                return;
            }
            try {
                if (s.showMap(surface, w, h, dpi) < 0) {
                    note("Can't show the map.\n" + s.lastError());
                    return;
                }
                String r = s.launchOnMap(app);
                note("ok".equals(r) ? null : "Can't open the map app.\n" + r);
            } catch (RemoteException e) {
                note("Can't reach the display service.");
            }
        });
    }

    private void stopMap() {
        io.execute(() -> {
            IDisplayService s = Shell.service();
            if (s == null) return;
            try {
                s.showMap(null, 0, 0, 0);
            } catch (RemoteException ignore) {
            }
        });
    }

    private void forwardTouch(MotionEvent e) {
        MotionEvent copy = MotionEvent.obtain(e);
        copy.setSource(InputDevice.SOURCE_TOUCHSCREEN);
        touchIo.execute(() -> {
            try {
                IDisplayService s = Shell.service();
                if (s != null) s.touchMap(copy);
            } catch (RemoteException ignore) {
            } finally {
                copy.recycle();
            }
        });
    }

    private void note(String text) {
        runOnUiThread(() -> {
            mapNote.setText(text);
            mapNote.setVisibility(text == null ? View.GONE : View.VISIBLE);
        });
    }

    // ------------------------------------------------------------------ the Poweramp widget

    private AppWidgetHostView placeWidget(FrameLayout box) {
        box.removeAllViews();
        int id = Prefs.widgetId(this, Widgets.MUSIC);
        AppWidgetProviderInfo info = id == -1 ? null : AppWidgetManager.getInstance(this).getAppWidgetInfo(id);
        if (info == null) {
            box.addView(hintView("Poweramp widget"), matchParent());
            return null;
        }
        try {
            AppWidgetHostView v = host.createView(this, id, info);
            box.addView(v, matchParent());
            box.post(() -> size(box, v));
            return v;
        } catch (RuntimeException e) {
            box.addView(hintView("Can't show the Poweramp widget"), matchParent());
            return null;
        }
    }

    private void size(FrameLayout box, AppWidgetHostView v) {
        if (v == null || box.getWidth() <= 0 || box.getHeight() <= 0) return;
        float d = getResources().getDisplayMetrics().density;
        int w = Math.round(box.getWidth() / d), h = Math.round(box.getHeight() / d);
        v.updateAppWidgetSize(null, w, h, w, h);
    }

    // ------------------------------------------------------------------ the clock

    private FrameLayout clockCard() {
        GradientDrawable bg = new GradientDrawable();
        bg.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        bg.setColors(new int[]{0xFFC81E24, 0xFF8A1519, 0xFF4A1214});
        bg.setGradientCenter(0.55f, 1f);
        bg.setGradientRadius(dp(300));
        bg.setCornerRadius(radius());
        FrameLayout box = new FrameLayout(this);
        box.setBackground(bg);
        box.setClipToOutline(true);
        int bgId = getResources().getIdentifier("clock_bg", "drawable", getPackageName());
        if (bgId != 0) {
            ImageView pic = new ImageView(this);
            pic.setScaleType(ImageView.ScaleType.CENTER_CROP);
            pic.setImageResource(bgId);
            box.addView(pic, matchParent());
        }

        CustomHandsClock face = new CustomHandsClock(this);
        box.addView(face, new FrameLayout.LayoutParams(dp(160), dp(150), Gravity.CENTER));
        box.addOnLayoutChangeListener((v, l, t, r, bt, ol, ot, or, ob) -> {
            int h = Math.round((bt - t) * FACE_HEIGHT);
            int w = Math.round(Math.min(h * CustomHandsClock.ASPECT, (r - l) * 0.50f));
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) face.getLayoutParams();
            if (h > 0 && (lp.width != w || lp.height != h)) {
                lp.width = w;
                lp.height = h;
                face.setLayoutParams(lp);
            }
            bg.setGradientRadius(Math.max(r - l, bt - t) * 0.9f);
        });

        LinearLayout time = new LinearLayout(this);
        time.setGravity(Gravity.BOTTOM);
        timeText = Ui.text(this, "", 36, true, Color.WHITE);
        useFont(timeText, "clock_time");
        timeText.setTypeface(timeText.getTypeface(), Typeface.BOLD);
        timeText.setIncludeFontPadding(false);
        applySoftShadow(timeText);

        ampmText = Ui.text(this, "", 13, false, 0xCCFFFFFF);
        ampmText.setPadding(dp(4), 0, 0, dp(4));
        applySoftShadow(ampmText);

        time.addView(timeText);
        time.addView(ampmText);
        box.addView(time, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.START));
        time.setPadding(dp(18), dp(14), 0, 0);

        LinearLayout date = new LinearLayout(this);
        date.setOrientation(LinearLayout.VERTICAL);
        dayText = Ui.text(this, "", 16, true, Color.WHITE);
        dateText = Ui.text(this, "", 16, true, Color.WHITE);
        useFont(dayText, "clock_date");
        useFont(dateText, "clock_date");
        dayText.setIncludeFontPadding(false);
        dateText.setIncludeFontPadding(false);
        dateText.setMaxLines(1);
        applySoftShadow(dayText);
        applySoftShadow(dateText);

        LinearLayout.LayoutParams dayLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dayLp.topMargin = dp(2);
        date.addView(dayText, dayLp);
        date.addView(dateText);
        date.setPadding(dp(18), 0, 0, dp(12));
        box.addView(date, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.START));

        box.addView(weatherCard, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.MATCH_PARENT, Gravity.END));

        box.addOnLayoutChangeListener((v, l, t, r, bt, ol, ot, or, ob) -> {
            int h = bt - t;
            if (h <= 0 || h == (ob - ot)) return;
            v.post(() -> {
                px(timeText, h * 0.25f);
                px(ampmText, h * 0.08f);
                px(dayText, h * 0.105f);
                px(dateText, h * 0.105f);
                int side = Math.round(h * 0.075f);
                time.setPadding(side, Math.round(h * 0.09f), 0, 0);
                date.setPadding(side, 0, 0, Math.round(h * 0.075f));
                weatherCard.fit(h);
            });
        });
        updateClockText();
        return box;
    }

    private static void px(TextView v, float size) {
        v.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, size);
    }

    private void useFont(TextView v, String name) {
        try {
            int id = getResources().getIdentifier(name, "font", getPackageName());
            if (id != 0) v.setTypeface(getResources().getFont(id));
        } catch (RuntimeException ignored) {
        }
    }

    private static void applySoftShadow(TextView tv) {
        tv.setShadowLayer(6f, 0f, 3f, 0xAA000000);
    }

    private void updateClockText() {
        Date now = new Date();
        boolean h24 = DateFormat.is24HourFormat(this);
        Locale l = Locale.getDefault();
        timeText.setText(new SimpleDateFormat(h24 ? "HH:mm" : "h:mm", l).format(now));
        ampmText.setText(h24 ? "" : new SimpleDateFormat("a", l).format(now));
        dayText.setText(capital(new SimpleDateFormat("EEEE", l).format(now)));
        dateText.setText(capital(new SimpleDateFormat("d MMMM", l).format(now)));
    }

    private static String capital(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    /**
     * Cadran avec effet gooey des secondes intact et aiguilles tracées par code :
     * aiguille des minutes plus fine avec un cercle évidé/transparent à son extrémité
     * qui laisse voir le fond et chevauche l'aiguille des heures.
     */
    private static final class CustomHandsClock extends View {
        static final float ASPECT = 659f / 638f;
        private static final float[] TRACK = {
                0.6821f, 0.0564f, 0.7303f, 0.0984f, 0.8965f, 0.2674f, 0.9439f, 0.3166f, 0.9549f, 0.5000f,
                0.9439f, 0.6818f, 0.8986f, 0.7359f, 0.7310f, 0.9056f, 0.6813f, 0.9428f, 0.4980f, 0.9539f,
                0.3156f, 0.9420f, 0.2659f, 0.9030f, 0.0980f, 0.7339f, 0.0561f, 0.6850f, 0.0432f, 0.5000f,
                0.0546f, 0.3182f, 0.0988f, 0.2655f, 0.2671f, 0.0972f, 0.3164f, 0.0564f, 0.4980f, 0.0458f};
        private static final float[] MARKS = {
                0.4980f, 0.0458f, 0.7303f, 0.0984f, 0.8965f, 0.2674f, 0.9549f, 0.5000f, 0.8986f, 0.7359f,
                0.7310f, 0.9056f, 0.4980f, 0.9539f, 0.2659f, 0.9030f, 0.0980f, 0.7339f, 0.0432f, 0.5000f,
                0.0988f, 0.2655f, 0.2671f, 0.0972f};
        private static final float BIG = 0.032f, SMALL = 0.018f, DROP_R = 0.034f;
        private static final int MARK = 0x66FFFFFF, DROP = 0xFF4DA3FF;
        private static final int HANDS_ALPHA = 150;
        private static final int N = TRACK.length / 2;

        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint clearPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path oct = new Path();
        private final Path goo = new Path();
        private final float[] vx = new float[N], vy = new float[N];
        private final float[] mx = new float[12], my = new float[12];
        private final float[] pt = new float[2];
        private final Drawable logo;
        private float lw;

        CustomHandsClock(Context c) {
            super(c);
            int id = c.getResources().getIdentifier("clock_face", "drawable", c.getPackageName());
            logo = id != 0 ? c.getDrawable(id) : null;
            clearPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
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
            p.setShadowLayer(6f, 0f, 3f, 0xAA000000);
            if (logo != null) {
                logo.draw(cv);
            } else {
                p.setColor(0x26FFFFFF);
                cv.drawPath(oct, p);
            }

            Calendar t = Calendar.getInstance();
            float sec = t.get(Calendar.SECOND) + t.get(Calendar.MILLISECOND) / 1000f;
            float min = t.get(Calendar.MINUTE) + sec / 60f;
            float hr = t.get(Calendar.HOUR) + min / 60f;

            float sr = a * DROP_R;
            onTrack(sec * 6);
            float sx = cx + pt[0], sy = cy + pt[1];
            for (int i = 0; i < 12; i++) {
                float x = mx[i], y = my[i], dr = a * (i % 3 == 0 ? BIG : SMALL);
                float near = 0f;
                if (bridge(sx, sy, sr, x, y, dr)) {
                    p.clearShadowLayer();
                    p.setColor(DROP);
                    cv.drawPath(goo, p);
                    float d = (float) Math.hypot(x - sx, y - sy);
                    near = Math.max(0f, Math.min(1f, 1f - (d - sr) / (dr * 4f)));
                }
                p.setShadowLayer(6f, 0f, 3f, 0xAA000000);
                p.setColor(mix(MARK, DROP, near));
                cv.drawCircle(x, y, dr, p);
            }
            p.clearShadowLayer();
            p.setColor(DROP);
            cv.drawCircle(sx, sy, sr, p);

            // Aiguilles : heure plus épaisse, minute plus fine avec cercle évidé/transparent à l'extrémité
            int layer = cv.saveLayerAlpha(0, 0, getWidth(), getHeight(), HANDS_ALPHA);
            p.clearShadowLayer();
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
            p.setColor(0xFFFFFFFF);

            // Aiguille des heures
            p.setStrokeWidth(a * 0.055f);
            hand(cv, cx, cy, hr * 30f, 0, a * 0.25f);

            // Aiguille des minutes plus fine + rond transparent à l'extrémité (chevauchant l'aiguille des heures)
            float minAngle = min * 6f;
            float minLen = a * 0.36f;
            float ringRadius = a * 0.042f;
            float ringStroke = a * 0.020f;
            double mRad = Math.toRadians(minAngle);
            float ms = (float) Math.sin(mRad), mc = (float) Math.cos(mRad);
            float endX = cx + ms * minLen;
            float endY = cy - mc * minLen;

            p.setStrokeWidth(a * 0.032f);
            hand(cv, cx, cy, minAngle, 0, Math.max(0f, minLen - ringRadius * 0.7f));

            // Anneau à l'extrémité avec centre évidé (CLEAR) pour laisser voir le fond bordeaux
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(ringStroke);
            cv.drawCircle(endX, endY, ringRadius, p);
            clearPaint.setStyle(Paint.Style.FILL);
            cv.drawCircle(endX, endY, Math.max(1f, ringRadius - ringStroke * 0.5f), clearPaint);

            cv.restoreToCount(layer);

            postInvalidateDelayed(33);
        }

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

    // ------------------------------------------------------------------ the speed

    private FrameLayout speedCard() {
        FrameLayout box = card(0xFF2A2D33);
        gauge = new DashViews.SpeedGauge(this);
        gauge.setPadding(dp(6), dp(6), dp(6), dp(6));
        box.addView(gauge, matchParent());
        gauge.setTrip(tripMeters / 1000f);
        return box;
    }

    private void startLocation() {
        gauge.setSpeed(-1f);
        if (!Dash.preciseAllowed(this)) return;
        LocationManager lm = (LocationManager) getSystemService(LOCATION_SERVICE);
        if (lm == null) return;
        try {
            lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, locationListener,
                    Looper.getMainLooper());
            locating = true;
        } catch (SecurityException | IllegalArgumentException e) {
            locating = false;
        }
    }

    private void stopLocation() {
        if (!locating) return;
        LocationManager lm = (LocationManager) getSystemService(LOCATION_SERVICE);
        if (lm != null) lm.removeUpdates(locationListener);
        locating = false;
    }

    // ------------------------------------------------------------------ the weather

    private void loadWeather() {
        Weather.Data cached = Weather.cached(this);
        if (cached != null) {
            weatherShown = true;
            weatherCard.show(cached);
            if (System.currentTimeMillis() - cached.fetched < Weather.FRESH_MS) return;
        }
        if (!Dash.locationAllowed(this)) {
            if (cached == null) {
                weatherCard.message(Weather.tr("Autorise la localisation sur le téléphone",
                        "Allow location on the phone"));
            }
            return;
        }
        Location l = Dash.lastLocation(this);
        if (l == null) {
            if (cached == null) weatherCard.message(Weather.tr("En attente du GPS…", "Waiting for the GPS…"));
            return;
        }
        if (weatherLoading) return;
        weatherLoading = true;
        double lat = l.getLatitude(), lon = l.getLongitude();
        weatherIo.execute(() -> {
            try {
                String json = Weather.fetch(lat, lon);
                Weather.Data d = Weather.parse(json);
                Weather.save(this, json);
                runOnUiThread(() -> {
                    weatherLoading = false;
                    weatherShown = true;
                    weatherCard.show(d);
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    weatherLoading = false;
                    if (!weatherShown) weatherCard.message(Weather.tr("Météo indisponible", "Weather unavailable"));
                });
            }
        });
    }

    // ------------------------------------------------------------------ layout helpers

    private int radius() {
        return dp(26);
    }

    private FrameLayout card(int color) {
        FrameLayout f = new FrameLayout(this);
        f.setBackground(Ui.round(color, radius()));
        f.setClipToOutline(true);
        return f;
    }

    private LinearLayout column() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        return c;
    }

    private LinearLayout.LayoutParams cell() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        lp.setMargins(dp(5), dp(5), dp(5), dp(5));
        return lp;
    }

    private LinearLayout.LayoutParams cellAcross(float weight) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, weight);
        lp.setMargins(dp(5), dp(5), dp(5), dp(5));
        return lp;
    }

    private FrameLayout.LayoutParams matchParent() {
        return new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
    }

    private TextView hintView(String what) {
        TextView t = Ui.text(this, what + "\nChoose it on the phone:\n⋮ → Dashboard", 14, false, TEXT2);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(12), dp(12), dp(12), dp(12));
        return t;
    }

    private int dp(float v) {
        return Ui.dp(this, v);
    }
}
