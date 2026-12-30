package es.casa.carrusel;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Material 3 oscuro hecho con vistas de Android: sin bibliotecas y con el foco del mando bien visible. */
final class Ui {
    static final int BG = 0xFF15130F, CARD = 0xFF211E18, FIELD = 0xFF2E2A22, FOCUS = 0xFF3D372B,
            PRIMARY = 0xFFF2BF57, ON_PRIMARY = 0xFF3F2E00, TEXT = 0xFFECE1D4, SOFT = 0xFFCFC5B4, ERROR = 0xFFFFB4AB;

    static int dp(Context c, float v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }

    static GradientDrawable shape(Context c, int color, float radius, int stroke) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(c, radius));
        if (stroke != 0) d.setStroke(dp(c, 2), stroke);
        return d;
    }

    static Drawable focusable(Context c, int normal, int focused, float radius, int focusStroke) {
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[] {android.R.attr.state_focused}, shape(c, focused, radius, focusStroke));
        s.addState(new int[0], shape(c, normal, radius, 0));
        return s;
    }

    static TextView text(Context c, String value, float sp, int color, boolean strong) {
        TextView t = new TextView(c);
        t.setText(value);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (strong) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return t;
    }

    /** Botón en forma de píldora; dorado cuando tiene el foco. */
    static Button button(Context c, String label, int icon) {
        Button b = new Button(c);
        b.setText(label);
        b.setAllCaps(false);
        b.setStateListAnimator(null);
        b.setTextSize(15);
        b.setMinHeight(dp(c, 44));
        b.setMinimumHeight(dp(c, 44));
        b.setBackground(focusable(c, FIELD, PRIMARY, 22, 0));
        b.setPadding(dp(c, 20), 0, dp(c, 24), 0);
        ColorStateList ink = new ColorStateList(new int[][] {{android.R.attr.state_focused}, {}},
                new int[] {ON_PRIMARY, TEXT});
        b.setTextColor(ink);
        b.setCompoundDrawableTintList(ink);
        b.setCompoundDrawablePadding(dp(c, 8));
        b.setGravity(Gravity.CENTER);
        icon(b, icon);
        return b;
    }

    static void icon(Button b, int icon) { b.setCompoundDrawablesRelativeWithIntrinsicBounds(icon, 0, 0, 0); }

    static LinearLayout.LayoutParams lp(Context c, int w, int h, float top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.topMargin = dp(c, top);
        return p;
    }

    static LinearLayout column(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    /** Fila de ajuste: título, explicación y un control a la derecha. El foco lo recibe la fila entera. */
    static LinearLayout row(Context c, String title, String help, View control) {
        LinearLayout r = new LinearLayout(c);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setBackground(focusable(c, 0, FOCUS, 14, PRIMARY));
        r.setPadding(dp(c, 16), dp(c, 9), dp(c, 16), dp(c, 9));
        r.setFocusable(true);
        r.setClickable(true);
        LinearLayout words = column(c);
        words.addView(text(c, title, 16, TEXT, false));
        words.addView(text(c, help, 12, SOFT, false));
        r.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
        r.addView(control);
        return r;
    }

    private Ui() {}
}
