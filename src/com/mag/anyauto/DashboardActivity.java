package com.mag.anyauto;

import android.app.Activity;
import android.appwidget.AppWidgetHost;
import android.appwidget.AppWidgetHostView;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.ComponentName;
import android.graphics.Color;
import android.graphics.Outline;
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
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The dashboard on the car display, laid out like Android Auto's own: the live map on the left,
 * the clock over the Poweramp widget in the middle, the weather over the speed on the right. It
 * is an ordinary activity: DisplayService starts it on the virtual display, the display draws it
 * into the car, and the car's taps reach it as touches.
 * <p>
 * The map is not a picture of an app: the service makes a second virtual display ("map display",
 * {@link IDisplayService#showMap}) that draws into the {@link SurfaceView} of the left card, and
 * the map app runs on it. The system composes that surface into this window, so the car sees it
 * with no further work; touches on the surface are passed on to the map display, which makes the
 * map pan and zoom. The speed comes from the phone's GPS, the weather from Open-Meteo for the
 * phone's position. Everything is chosen on the phone, in {@link DashboardSetupActivity}.
 * Exported because the shell user starts it (a non-exported activity would be refused).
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
    // the distance driven since the car session started (Prefs.resetTrip), counted while the
    // dashboard is on the car screen; saved now and then so it outlives the activity
    private float tripMeters;
    private Location prevFix;
    private long lastTripSave;

    private final Handler ui = new Handler(Looper.getMainLooper());
    // calls to the display service: slow and blocking, so off the main thread, in order; touches
    // have a queue of their own so a slow launch never holds a finger back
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
            // the distance: only fixes that are precise and moving, and no jump from a lost signal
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
            // the first fix, when there was no position for the weather yet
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
            // the next minute, so the time never lags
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
        // the preview on the phone: landscape, like the car screen
        if (preview) setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
        host = new AppWidgetHost(this, Widgets.HOST_ID);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setBackgroundColor(Color.BLACK);
        row.setPadding(dp(10), dp(10), dp(10), dp(10));

        // left: the live map, the whole column
        mapBox = card(0xFF111418);
        buildMap();
        LinearLayout left = column();
        left.addView(mapBox, cell());
        row.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 56f));

        // right: the clock and the weather in one card, and under it the music and the speed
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

        // the widget gets the room it has here, so it picks the layout that fits
        musicBox.addOnLayoutChangeListener((v, l, t, r, bt, ol, ot, or, ob) -> size(musicBox, musicView));
    }

    @Override
    protected void onStart() {
        super.onStart();
        host.startListening(); // without it the widget never updates
        musicView = placeWidget(musicBox); // also when coming back: what was changed on the phone shows
        // our own card on top of the widget: it shows only while a player has something to show
        if (musicCard == null) musicCard = new MusicCard(this);
        musicBox.addView(musicCard, matchParent());
        musicCard.start();
        ui.post(clockTick);
        tripMeters = Prefs.tripMeters(this);
        prevFix = null; // nothing was counted while the dashboard was away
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
        if (preview) { // no live map in the preview: it runs on the car's display only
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
        // the map display has the size of this surface, so a touch here is a touch there
        map.setOnTouchListener((v, e) -> {
            forwardTouch(e);
            return true;
        });
        mapBox.addView(map, matchParent());

        // above the surface (a view under it would be cut out), shown only when the map can't be
        mapNote = Ui.text(this, "", 14, false, TEXT2);
        mapNote.setGravity(Gravity.CENTER);
        mapNote.setPadding(dp(16), dp(16), dp(16), dp(16));
        mapNote.setVisibility(View.GONE);
        mapBox.addView(mapNote, matchParent());
    }

    /** Set by the dashboard settings' preview button: shown on the phone, without the live map. */
    static final String EXTRA_PREVIEW = "preview";
    private boolean preview;

    /** The clock face's height as a part of the clock card's (the marks, the drop and the hands follow). */
    private static final float FACE_HEIGHT = 0.97f;

    /** Map density compared with the dashboard's (smaller = smaller indications, more map). */
    private static final float MAP_SCALE = 0.85f;

    /** Gives the map display this surface and starts the map app on it (an app already there just comes to the front). */
    private void startMap(Surface surface, int w, int h) {
        ComponentName app = Dash.mapApp(this);
        if (app == null) {
            note("No navigation app found.\nInstall Google Maps, or choose one:\n⋮ → Dashboard");
            return;
        }
        // a lower density than the dashboard's: the map app sees a bigger screen (in dp), so its
        // banners and buttons take less of the card and more of the map shows. 1 = same as the dashboard.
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

    /** The dashboard leaves the screen: the map stops drawing, the app on it keeps running (a route keeps guiding). */
    private void stopMap() {
        io.execute(() -> {
            IDisplayService s = Shell.service();
            if (s == null) return;
            try {
                s.showMap(null, 0, 0, 0);
            } catch (RemoteException ignore) {
                // the service is gone: nothing is drawing any more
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
                // the service is gone: the touch is lost
            } finally {
                copy.recycle();
            }
        });
    }

    /** A message over the map (null hides it). */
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

    /**
     * The clock and weather card, on the red background picture: the time and the date on
     * the left, the MG logo clock in the middle, the weather on the right.
     */
    private FrameLayout clockCard() {
        // the background picture (res/drawable-nodpi/clock_bg.jpg), cropped to fill the card; a
        // red gradient without it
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

        DashViews.AnalogClock face = new DashViews.AnalogClock(this);
        box.addView(face, new FrameLayout.LayoutParams(dp(160), dp(150), Gravity.CENTER));
        // the face: FACE_HEIGHT of the card's height, the logo's width for that height (at most
        // half the card's width)
        box.addOnLayoutChangeListener((v, l, t, r, bt, ol, ot, or, ob) -> {
            int h = Math.round((bt - t) * FACE_HEIGHT);
            int w = Math.round(Math.min(h * DashViews.AnalogClock.ASPECT, (r - l) * 0.50f));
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
        timeText.setTypeface(timeText.getTypeface(), android.graphics.Typeface.BOLD);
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
        applySoftShadow(dayText);
        applySoftShadow(dateText);
        dayText.setIncludeFontPadding(false);
        dateText.setIncludeFontPadding(false);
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

        // text sizes follow the card's height (not the screen's density), so the card keeps the
        // same look on any car screen: time and temperature 25 % of the height, date 10.5 %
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

    /**
     * Puts the font res/font/NAME.ttf (or .otf) on the text when the file is there: clock_time for
     * the time, clock_date for the day and date. Without it the text keeps the system font.
     */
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
    tv.setShadowLayer(4f, 0f, 2f, 0x55000000);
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

    // ------------------------------------------------------------------ the speed

    /** The segmented speed gauge (digital number, "KM/H" and the distance driven since the car started). */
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
        if (!Dash.preciseAllowed(this)) return; // the card shows "--"; the phone's setup asks for it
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

    /** Shows the last answer at once, and fetches a new one when it is old and a position is known. */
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

    /** A rounded card that clips what it holds (a widget's corners included). */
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

    /** A cell in a row: its share of the width, the whole height. */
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
