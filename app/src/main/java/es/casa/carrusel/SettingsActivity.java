package es.casa.carrusel;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.text.InputType;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

public class SettingsActivity extends Activity {
    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("carrusel", Context.MODE_PRIVATE); }

    private LinearLayout box;
    private volatile boolean searching;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        final SharedPreferences p = prefs(this);
        box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (48 * getResources().getDisplayMetrics().density);
        box.setPadding(pad, pad / 2, pad, pad / 2);

        String[] saved = AlbumLink.split(p.getString("link", ""));
        final EditText address = field("Dirección del NAS: IP o dominio (ej. 192.168.1.10 o nas.midominio.com)",
                saved[0], InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);

        final Button search = button("Buscar NAS en la red");
        box.addView(search);
        final EditText[] codeField = new EditText[1];
        final TextView status = new TextView(this);
        box.addView(status);
        final LinearLayout found = new LinearLayout(this);
        found.setOrientation(LinearLayout.HORIZONTAL);
        box.addView(found);
        search.setOnClickListener(v -> {
            if (searching) return;
            searching = true;
            found.removeAllViews();
            status.setText("Buscando en la red local…");
            new Thread(() -> {
                List<String> nas;
                try { nas = NasFinder.find(); } catch (InterruptedException e) { return; }
                final List<String> result = nas;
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
                        codeField[0].requestFocus();
                        return;
                    }
                    status.setText("He encontrado varios NAS. Elige el tuyo:");
                    for (final String ip : result) {
                        Button b = button(ip);
                        b.setOnClickListener(x -> {
                            address.setText(ip.replaceFirst(":" + NasFinder.PORT + "$", ""));
                            status.setText("NAS elegido: " + ip);
                            found.removeAllViews();
                            search.requestFocus();
                        });
                        found.addView(b);
                    }
                    found.getChildAt(0).requestFocus();
                });
            }, "nas-finder").start();
        });

        final EditText code = field("Código del álbum compartido: lo que va tras /sharing/ en el enlace "
                + "(también puedes pegar el enlace entero)", saved[1], InputType.TYPE_CLASS_TEXT);
        codeField[0] = code;
        final EditText pass = field("Contraseña del enlace (vacío si no tiene)",
                p.getString("password", ""), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        final EditText secs = field("Segundos por foto",
                "" + p.getInt("seconds", 10), InputType.TYPE_CLASS_NUMBER);
        final CheckBox random = check("Orden aleatorio", p.getBoolean("random", true));
        final CheckBox info = check("Mostrar fecha y lugar", p.getBoolean("info", true));
        final CheckBox zoom = check("Movimiento suave", p.getBoolean("zoom", true));
        final TextView error = new TextView(this);
        error.setTextColor(0xFFFF9A8A);
        box.addView(error);

        Button save = button("Guardar y ver las fotos");
        save.setOnClickListener(v -> {
            String url;
            try {
                url = AlbumLink.build(address.getText().toString(), code.getText().toString());
                new SynoClient(url, "");
            } catch (IllegalArgumentException e) { error.setText(e.getMessage()); return; }
            int s;
            try { s = Integer.parseInt(secs.getText().toString().trim()); } catch (NumberFormatException e) { s = 10; }
            p.edit().putString("link", url).putString("password", pass.getText().toString())
                    .putInt("seconds", Math.max(3, Math.min(3600, s)))
                    .putBoolean("random", random.isChecked()).putBoolean("info", info.isChecked())
                    .putBoolean("zoom", zoom.isChecked()).apply();
            finish();
        });
        box.addView(save);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(box);
        setContentView(scroll);
        // Sin dirección guardada, el foco empieza en Buscar: así no se abre el teclado nada más entrar.
        if (saved[0].isEmpty()) search.requestFocus();
    }

    /** Atrás sin haber configurado nada: cerrar la app en vez de volver aquí en bucle. */
    @Override public void onBackPressed() {
        if (prefs(this).getString("link", "").isEmpty()) finishAffinity(); else finish();
    }

    /** Botón que se ve claramente cuando tiene el foco del mando. */
    private Button button(String text) { return tvButton(this, text); }

    static Button tvButton(Context ctx, String text) {
        Button b = new Button(ctx);
        b.setText(text);
        int[][] states = {{android.R.attr.state_focused}, {}};
        b.setBackgroundTintList(new ColorStateList(states, new int[] {0xFFD9A441, 0xFF5A5A5A}));
        b.setTextColor(new ColorStateList(states, new int[] {0xFF1E2B3C, 0xFFFFFFFF}));
        return b;
    }

    private EditText field(String label, String value, int type) {
        TextView t = new TextView(this);
        t.setText(label);
        box.addView(t);
        EditText e = new EditText(this);
        e.setInputType(type);
        e.setSingleLine(true);
        e.setText(value);
        box.addView(e);
        return e;
    }

    private CheckBox check(String label, boolean on) {
        CheckBox c = new CheckBox(this);
        c.setText(label);
        c.setChecked(on);
        box.addView(c);
        return c;
    }
}
