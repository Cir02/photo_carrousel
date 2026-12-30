package es.casa.carrusel;

import android.content.Context;
import android.graphics.SurfaceTexture;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Gravity;
import android.view.Surface;
import android.view.TextureView;
import android.widget.FrameLayout;

/** Reproduce un vídeo del NAS encima de la página. Todo se llama desde el hilo de la interfaz. */
final class VideoPlayer extends FrameLayout implements TextureView.SurfaceTextureListener {
    interface Source { SynoClient.Video open(String id) throws Exception; }
    interface Listener { void done(int token, boolean ok); }

    private static final long START_MS = 25000;
    private static final float HIDDEN = 0.01f; // con 0 Android no crearía la superficie
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final TextureView view;
    private final Source source;
    private final Listener listener;
    private final boolean sound;
    private Surface surface;
    private MediaPlayer player;
    private SynoClient.Video pending;
    private int token = -1;
    private boolean prepared, paused;
    private final Runnable timeout = () -> finish(false, "no arranca a tiempo");

    VideoPlayer(Context c, Source source, boolean sound, Listener listener) {
        super(c);
        this.source = source; this.sound = sound; this.listener = listener;
        view = new TextureView(c);
        view.setAlpha(HIDDEN);
        view.setSurfaceTextureListener(this);
        addView(view, new LayoutParams(-1, -1, Gravity.CENTER));
    }

    void play(String id, int newToken) {
        stop();
        token = newToken;
        ui.postDelayed(timeout, START_MS);
        new Thread(() -> {
            SynoClient.Video found = null;
            String why = null;
            try { found = source.open(id); } catch (Exception e) { why = String.valueOf(e.getMessage()); }
            final SynoClient.Video v = found;
            final String error = why;
            ui.post(() -> {
                if (token != newToken) return;
                if (v == null) { finish(false, error); return; }
                pending = v;
                open();
            });
        }, "video").start();
    }

    private void open() {
        if (pending == null || surface == null) return;
        SynoClient.Video v = pending;
        pending = null;
        final MediaPlayer p = player = new MediaPlayer();
        p.setOnErrorListener((m, what, extra) -> {
            if (m == player) finish(false, "error " + what + "/" + extra);
            return true;
        });
        p.setOnCompletionListener(m -> { if (m == player) finish(true, null); });
        p.setOnVideoSizeChangedListener((m, w, h) -> { if (m == player) fit(w, h); });
        p.setOnInfoListener((m, what, extra) -> {
            if (m == player && what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) {
                ui.removeCallbacks(timeout);
                Log.i("Carrusel", "Vídeo en marcha: " + m.getVideoWidth() + "x" + m.getVideoHeight()
                        + ", " + m.getDuration() / 1000 + " s");
                setBackgroundColor(0xFF000000);
                view.animate().alpha(1).setDuration(400);
            }
            return false;
        });
        p.setOnPreparedListener(m -> {
            if (m != player) return;
            prepared = true;
            if (!sound) m.setVolume(0, 0);
            if (paused) ui.removeCallbacks(timeout); else m.start();
        });
        try {
            p.setDataSource(getContext(), Uri.parse(v.url), v.headers);
            p.setSurface(surface);
            p.prepareAsync();
        } catch (Exception e) { finish(false, e.getClass().getSimpleName()); }
    }

    private void fit(int w, int h) {
        if (w == 0 || h == 0 || getWidth() == 0) return;
        float s = Math.min(getWidth() / (float) w, getHeight() / (float) h);
        view.setLayoutParams(new LayoutParams(Math.round(w * s), Math.round(h * s), Gravity.CENTER));
    }

    void pause(boolean on) {
        paused = on;
        if (player == null || !prepared) return;
        if (on) player.pause(); else player.start();
    }

    private void finish(boolean ok, String why) {
        int t = token;
        if (!ok) Log.w("Carrusel", "Vídeo no reproducido: " + why);
        stop();
        listener.done(t, ok);
    }

    void stop() {
        ui.removeCallbacks(timeout);
        token = -1;
        pending = null;
        prepared = paused = false;
        if (player != null) { player.release(); player = null; }
        view.animate().cancel();
        view.setAlpha(HIDDEN);
        setBackground(null);
    }

    @Override public void onSurfaceTextureAvailable(SurfaceTexture t, int w, int h) { surface = new Surface(t); open(); }
    @Override public void onSurfaceTextureSizeChanged(SurfaceTexture t, int w, int h) {}
    @Override public void onSurfaceTextureUpdated(SurfaceTexture t) {}
    @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture t) {
        stop();
        if (surface != null) { surface.release(); surface = null; }
        return true;
    }
}
