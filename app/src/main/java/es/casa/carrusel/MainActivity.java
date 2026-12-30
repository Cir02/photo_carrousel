package es.casa.carrusel;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

public class MainActivity extends Activity {
    // Dirección ficticia: ninguna petición sale a Internet, todas las responde Router.
    private static final String HOST = "carrusel.invalid";
    private static final long MENU_MS = 8000;
    private WebView web;
    private LinearLayout menu;
    private Button pauseButton;
    private VideoPlayer video;
    private boolean paused;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Runnable hideMenu = this::hideMenu;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }

    @Override protected void onStart() {
        super.onStart();
        SharedPreferences p = SettingsActivity.prefs(this);
        String link = p.getString("link", "");
        if (link.isEmpty()) { startActivity(new Intent(this, SettingsActivity.class)); return; }
        String config = "{\"seconds\":" + p.getInt("seconds", 10)
                + ",\"random\":" + p.getBoolean("random", true)
                + ",\"info\":" + p.getBoolean("info", true)
                + ",\"zoom\":" + p.getBoolean("zoom", true)
                + ",\"videos\":" + p.getBoolean("videos", false) + "}";
        final Router router = new Router(name -> getAssets().open(name), config, link, p.getString("password", ""));

        web = new WebView(this);
        web.setBackgroundColor(Color.BLACK);
        web.setFocusable(false);
        web.getSettings().setJavaScriptEnabled(true);
        video = new VideoPlayer(this, router::video, p.getBoolean("sound", true),
                (token, ok) -> js("carrusel.videoDone(" + token + "," + ok + ")"));
        web.addJavascriptInterface(new Bridge(video), "tv");
        web.setWebViewClient(new WebViewClient() {
            @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest req) {
                Uri u = req.getUrl();
                Router.Result r;
                if (HOST.equals(u.getHost())) {
                    Map<String, String> q = new HashMap<>();
                    for (String k : u.getQueryParameterNames()) q.put(k, u.getQueryParameter(k));
                    r = router.handle(u.getPath(), q);
                } else {
                    r = new Router.Result(404, "text/plain", new byte[0]);
                }
                return new WebResourceResponse(r.mime, r.mime.startsWith("image/") ? null : "utf-8", r.status,
                        r.status == 200 ? "OK" : "Error",
                        Collections.singletonMap("Cache-Control", "no-store"), r.body);
            }
        });
        paused = false;
        FrameLayout root = new FrameLayout(this);
        root.addView(web, new FrameLayout.LayoutParams(-1, -1));
        root.addView(video, new FrameLayout.LayoutParams(-1, -1));
        root.addView(buildMenu(), new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        setContentView(root);
        web.setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        web.loadUrl("https://" + HOST + "/");
    }

    @Override protected void onStop() {
        super.onStop();
        hideMenu();
        if (video != null) { video.stop(); video = null; }
        if (web != null) { setContentView(new View(this)); web.destroy(); web = null; }
    }

    /** Lo que la página puede pedirle a la app. Solo se carga nuestra página, así que nadie más lo usa. */
    private final class Bridge {
        private final VideoPlayer v;
        Bridge(VideoPlayer v) { this.v = v; }
        private void run(Runnable r) { ui.post(() -> { if (v == video) r.run(); }); }
        @JavascriptInterface public void play(String id, int token) { run(() -> v.play(id, token)); }
        @JavascriptInterface public void pause(boolean on) { run(() -> v.pause(on)); }
        @JavascriptInterface public void stop() { run(v::stop); }
    }

    /** Barra inferior que abre el botón central del mando. */
    private View buildMenu() {
        float dp = getResources().getDisplayMetrics().density;
        menu = new LinearLayout(this);
        menu.setOrientation(LinearLayout.HORIZONTAL);
        menu.setGravity(Gravity.END | Gravity.CENTER_VERTICAL); // a la izquierda van la fecha y el lugar
        menu.setPadding(0, (int) (56 * dp), (int) (40 * dp), (int) (28 * dp));
        menu.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,
                new int[] {0xE6000000, 0x00000000}));
        // Anterior y Siguiente dejan la barra abierta para poder pulsar varias veces seguidas.
        menuButton("Anterior", R.drawable.ic_prev, () -> js("carrusel.move(-1)"));
        pauseButton = menuButton("Pausa", R.drawable.ic_pause, () -> { togglePause(); hideMenu(); });
        menuButton("Siguiente", R.drawable.ic_next, () -> js("carrusel.move(1)"));
        menuButton("Configuración", R.drawable.ic_settings, this::openSettings);
        menu.setVisibility(View.GONE);
        return menu;
    }

    private Button menuButton(String label, int icon, Runnable action) {
        Button b = Ui.button(this, label, icon);
        b.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams lp = Ui.lp(this, -2, -2, 0);
        lp.leftMargin = lp.rightMargin = Ui.dp(this, 8);
        menu.addView(b, lp);
        return b;
    }

    private void showMenu() {
        if (menu == null) return;
        pauseButton.setText(paused ? "Reanudar" : "Pausa");
        Ui.icon(pauseButton, paused ? R.drawable.ic_play : R.drawable.ic_pause);
        menu.setVisibility(View.VISIBLE);
        pauseButton.requestFocus();
        keepMenu();
    }

    private void keepMenu() { ui.removeCallbacks(hideMenu); ui.postDelayed(hideMenu, MENU_MS); }

    private void hideMenu() {
        ui.removeCallbacks(hideMenu);
        if (menu != null) menu.setVisibility(View.GONE);
    }

    private boolean menuShown() { return menu != null && menu.getVisibility() == View.VISIBLE; }

    private void openSettings() { hideMenu(); startActivity(new Intent(this, SettingsActivity.class)); }

    private void togglePause() {
        paused = !paused;
        js("carrusel.toggle()");
    }

    private void js(String call) { if (web != null) web.evaluateJavascript("window.carrusel&&" + call, null); }

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        int key = e.getKeyCode();
        boolean press = e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0;
        if (menuShown()) {
            keepMenu();
            if (key == KeyEvent.KEYCODE_BACK) { if (e.getAction() == KeyEvent.ACTION_UP) hideMenu(); return true; }
            if (key == KeyEvent.KEYCODE_MENU) { if (press) openSettings(); return true; }
            if (key == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) { if (press) { togglePause(); showMenu(); } return true; }
            return super.dispatchKeyEvent(e); // izquierda/derecha y centro mueven y pulsan los botones
        }
        switch (key) {
            case KeyEvent.KEYCODE_DPAD_RIGHT: case KeyEvent.KEYCODE_MEDIA_FAST_FORWARD:
                if (press) js("carrusel.move(1)"); return true;
            case KeyEvent.KEYCODE_DPAD_LEFT: case KeyEvent.KEYCODE_MEDIA_REWIND:
                if (press) js("carrusel.move(-1)"); return true;
            case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER:
                // Se abre al soltar: si se abriera al pulsar, el mismo "soltar" activaría el botón con foco.
                if (e.getAction() == KeyEvent.ACTION_UP && !e.isCanceled()) showMenu();
                return true;
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
                if (press) togglePause(); return true;
            case KeyEvent.KEYCODE_MENU:
                if (press) openSettings(); return true;
            default: return super.dispatchKeyEvent(e);
        }
    }
}
