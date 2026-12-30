package es.casa.carrusel;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import java.util.List;

public class SettingsActivity extends Activity {
    private static final int[] SECONDS = {3, 5, 8, 10, 15, 20, 30, 45, 60, 120, 300, 600, 1800, 3600};

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("carrusel", Context.MODE_PRIVATE); }

    private LinearLayout card;
    private volatile boolean searching;
    private int seconds;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        final SharedPreferences p = prefs(this);
        String[] saved = AlbumLink.split(p.getString("link", ""));
        LinearLayout cards = Ui.column(this);
        cards.setPadding(0, Ui.dp(this, 28), Ui.dp(this, 48), Ui.dp(this, 28));

        card(cards, "Conexión");
        final EditText address = field("Dirección del NAS", "IP o dominio, p. ej. 192.168.1.10",
                saved[0], InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        final Button search = Ui.button(this, "Buscar NAS en la red", R.drawable.ic_search);
        card.addView(search, Ui.lp(this, -2, -2, 10));
        final TextView status = Ui.text(this, "", 13, Ui.SOFT, false);
        status.setVisibility(View.GONE);
        card.addView(status, Ui.lp(this, -1, -2, 6));
        final LinearLayout found = new LinearLayout(this);
        card.addView(found, Ui.lp(this, -1, -2, 0));
        final EditText code = field("Código del álbum compartido",
                "Lo que va tras /sharing/, o el enlace entero", saved[1], InputType.TYPE_CLASS_TEXT);
        final EditText pass = field("Contraseña del enlace", "Vacía si no tiene",
                p.getString("password", ""), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        search.setOnClickListener(v -> search(address, code, search, status, found));

        card(cards, "Presentación");
        seconds = p.getInt("seconds", 10);
        secondsRow();
        final Switch random = toggle("Orden aleatorio", "Mezcla el álbum en cada vuelta", p.getBoolean("random", true));
        final Switch info = toggle("Fecha y lugar", "Se muestran abajo a la izquierda", p.getBoolean("info", true));
        final Switch zoom = toggle("Movimiento suave", "Acerca o aleja despacio cada foto", p.getBoolean("zoom", true));

        card(cards, "Vídeos");
        final Switch videos = toggle("Mostrar vídeos del álbum", "Se ven enteros, mezclados con las fotos",
                p.getBoolean("videos", false));
        final Switch sound = toggle("Sonido de los vídeos", "Desactívalo para verlos en silencio",
                p.getBoolean("sound", true));

        // Panel izquierdo, siempre visible: marca, Guardar y errores.
        LinearLayout side = Ui.column(this);
        side.setGravity(Gravity.CENTER_VERTICAL);
        side.setPadding(Ui.dp(this, 48), 0, Ui.dp(this, 32), 0);
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.mipmap.ic_launcher);
        side.addView(logo, Ui.lp(this, Ui.dp(this, 88), Ui.dp(this, 88), 0));
        side.addView(Ui.text(this, "Carrusel", 30, Ui.TEXT, true), Ui.lp(this, -1, -2, 14));
        side.addView(Ui.text(this, "Tu álbum de Synology Photos en la tele", 14, Ui.SOFT, false),
                Ui.lp(this, -1, -2, 4));
        final Button save = Ui.button(this, "Guardar y ver", R.drawable.ic_play);
        save.setId(View.generateViewId());
        side.addView(save, Ui.lp(this, -2, -2, 24));
        final TextView error = Ui.text(this, "", 14, Ui.ERROR, false);
        side.addView(error, Ui.lp(this, -1, -2, 12));
        ((View) sound.getParent()).setNextFocusDownId(save.getId());

        save.setOnClickListener(v -> {
            String url;
            try {
                url = AlbumLink.build(address.getText().toString(), code.getText().toString());
                new SynoClient(url, "");
            } catch (IllegalArgumentException e) { error.setText(e.getMessage()); return; }
            p.edit().putString("link", url).putString("password", pass.getText().toString())
                    .putInt("seconds", seconds)
                    .putBoolean("random", random.isChecked()).putBoolean("info", info.isChecked())
                    .putBoolean("zoom", zoom.isChecked()).putBoolean("videos", videos.isChecked())
                    .putBoolean("sound", sound.isChecked()).apply();
            finish();
        });

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.addView(cards);
        LinearLayout root = new LinearLayout(this);
        root.setBackgroundColor(Ui.BG);
        root.addView(side, new LinearLayout.LayoutParams(Ui.dp(this, 310), -1));
        root.addView(scroll, new LinearLayout.LayoutParams(0, -1, 1));
        setContentView(root);
        // El foco nunca empieza en un campo de texto: así no se abre el teclado nada más entrar.
        if (saved[0].isEmpty()) search.requestFocus(); else save.requestFocus();
    }

    /** Atrás sin haber configurado nada: cerrar la app en vez de volver aquí en bucle. */
    @Override public void onBackPressed() {
        if (prefs(this).getString("link", "").isEmpty()) finishAffinity(); else finish();
    }

    private void search(EditText address, EditText code, Button search, TextView status, LinearLayout found) {
        if (searching) return;
        searching = true;
        found.removeAllViews();
        status.setVisibility(View.VISIBLE);
        status.setText("Buscando en la red local…");
        new Thread(() -> {
            final List<String> result;
            try { result = NasFinder.find(); } catch (InterruptedException e) { return; }
            runOnUiThread(() -> {
                searching = false;
                if (isFinishing()) return;
                if (result.isEmpty()) {
                    status.setText("No he encontrado ningún NAS. Comprueba que está encendido y escribe su IP.");
                    return;
                }
                if (result.size() == 1) {
                    address.setText(result.get(0).replaceFirst(":" + NasFinder.PORT + "$", ""));
                    status.setText("NAS encontrado: " + result.get(0));
                    ((View) code.getParent()).requestFocus();
                    return;
                }
                status.setText("He encontrado varios NAS. Elige el tuyo:");
                for (final String ip : result) {
                    Button b = Ui.button(this, ip, 0);
                    b.setOnClickListener(x -> {
                        address.setText(ip.replaceFirst(":" + NasFinder.PORT + "$", ""));
                        status.setText("NAS elegido: " + ip);
                        search.requestFocus();
                        found.removeAllViews();
                    });
                    LinearLayout.LayoutParams lp = Ui.lp(this, -2, -2, 6);
                    lp.rightMargin = Ui.dp(this, 8);
                    found.addView(b, lp);
                }
                found.getChildAt(0).requestFocus();
            });
        }, "nas-finder").start();
    }

    private void card(LinearLayout parent, String title) {
        card = Ui.column(this);
        int pad = Ui.dp(this, 16);
        card.setPadding(pad, pad, pad, pad);
        card.setBackground(Ui.shape(this, Ui.CARD, 20, 0));
        card.addView(Ui.text(this, title, 14, Ui.PRIMARY, true));
        parent.addView(card, Ui.lp(this, -1, -2, parent.getChildCount() == 0 ? 0 : 16));
    }

    private EditText field(String label, String hint, String value, int type) {
        card.addView(Ui.text(this, label, 13, Ui.SOFT, false), Ui.lp(this, -1, -2, 12));
        final Field e = new Field(this);
        e.setInputType(type);
        e.setSingleLine(true);
        e.setImeOptions(EditorInfo.IME_ACTION_DONE);
        e.setText(value);
        e.setHint(hint);
        e.setTextSize(16);
        e.setTextColor(Ui.TEXT);
        e.setHintTextColor(0xFF8F8675);
        e.setBackground(null);
        e.setPadding(Ui.dp(this, 16), Ui.dp(this, 10), Ui.dp(this, 16), Ui.dp(this, 10));
        e.setFocusable(false);
        e.setOnEditorActionListener((v, action, key) -> { e.leave(); return true; });
        FrameLayout frame = new FrameLayout(this);
        frame.setBackground(Ui.focusable(this, Ui.FIELD, Ui.FOCUS, 12, Ui.PRIMARY));
        frame.setAddStatesFromChildren(true);
        frame.setFocusable(true);
        frame.setClickable(true);
        frame.setOnClickListener(v -> e.enter());
        frame.addView(e, new FrameLayout.LayoutParams(-1, -2));
        card.addView(frame, Ui.lp(this, -1, -2, 4));
        return e;
    }

    /**
     * Un EditText con foco atrapa las flechas del mando en Fire OS. Por eso el foco lo lleva su recuadro
     * y el campo solo lo toma mientras se escribe: del centro hasta Aceptar o Atrás.
     */
    private static final class Field extends EditText {
        Field(Context c) { super(c); }

        void enter() {
            setFocusableInTouchMode(true);
            requestFocus();
            setSelection(length());
            getContext().getSystemService(InputMethodManager.class).showSoftInput(this, 0);
        }

        void leave() {
            getContext().getSystemService(InputMethodManager.class).hideSoftInputFromWindow(getWindowToken(), 0);
            ((View) getParent()).requestFocus();
            setFocusable(false);
        }

        @Override public boolean onKeyPreIme(int key, KeyEvent e) {
            if (key != KeyEvent.KEYCODE_BACK) return super.onKeyPreIme(key, e);
            if (e.getAction() == KeyEvent.ACTION_UP) leave();
            return true;
        }
    }

    private Switch toggle(String title, String help, boolean on) {
        final Switch s = new Switch(this);
        s.setChecked(on);
        s.setFocusable(false);
        s.setClickable(false);
        LinearLayout row = Ui.row(this, title, help, s);
        row.setOnClickListener(v -> s.toggle());
        card.addView(row, Ui.lp(this, -1, -2, 4));
        return s;
    }

    /** Los segundos se cambian con izquierda y derecha, sin teclado. */
    private void secondsRow() {
        final TextView value = Ui.text(this, "", 17, Ui.PRIMARY, true);
        final Runnable paint = () -> value.setText("‹   " + (seconds < 60 || seconds % 60 != 0
                ? seconds + " s" : seconds / 60 + " min") + "   ›");
        paint.run();
        LinearLayout row = Ui.row(this, "Tiempo por foto", "Cámbialo con izquierda y derecha", value);
        row.setOnKeyListener((v, key, e) -> {
            if (key != KeyEvent.KEYCODE_DPAD_LEFT && key != KeyEvent.KEYCODE_DPAD_RIGHT) return false;
            if (e.getAction() == KeyEvent.ACTION_DOWN) {
                seconds = step(seconds, key == KeyEvent.KEYCODE_DPAD_RIGHT);
                paint.run();
            }
            return true;
        });
        card.addView(row, Ui.lp(this, -1, -2, 8));
    }

    static int step(int now, boolean up) {
        if (up) { for (int s : SECONDS) if (s > now) return s; }
        else for (int i = SECONDS.length - 1; i >= 0; i--) if (SECONDS[i] < now) return SECONDS[i];
        return now;
    }
}
