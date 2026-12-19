package io.github.gofishygo.superstack;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.inputmethod.EditorInfo;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

/** Where you say who you are on Substack, or add one publication by its address. */
final class SetupView extends ScrollView {
    interface Listener {
        void add(String typed);
        void done();
        void setup();
    }

    private final TextView status, list;
    private final EditText box;

    SetupView(Context c, Prefs prefs, Listener on) {
        super(c);
        setBackgroundColor(0xFFFFFFFF);
        setFillViewport(true);
        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(120, 110, 120, 80);
        addView(col);

        col.addView(words(c, "SuperStack", 92, 700, true), gap(0));
        col.addView(words(c, "Your Substack name", 44, 700, false), gap(70));
        col.addView(words(c, "Type the name from your profile's address, the part after the @ in substack.com/@yourname. "
                + "SuperStack reads the list of publications shown on your public profile. It never signs in, "
                + "so subscriptions you've hidden from your profile aren't found; add those below by address.", 36, 400, true), gap(16));

        box = new EditText(c);
        box.setTypeface(Ink.face(500, false));
        box.setTextSize(TypedValue.COMPLEX_UNIT_PX, 44);
        box.setTextColor(Ink.INK);
        box.setSingleLine(true);
        box.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS | InputType.TYPE_TEXT_VARIATION_URI);
        box.setImeOptions(EditorInfo.IME_ACTION_DONE);
        box.setHint("yourname   or   newsletter.substack.com");
        box.setText(prefs.handle());
        box.setPadding(36, 30, 36, 30);
        box.setBackground(frame(false));
        col.addView(box, gap(40));

        LinearLayout row = new LinearLayout(c);
        TextView go = button(c, "Find my publications", true);
        go.setOnClickListener(v -> on.add(box.getText().toString()));
        row.addView(go);
        TextView done = button(c, "Back to posts", false);
        done.setOnClickListener(v -> on.done());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = 40;
        row.addView(done, lp);
        col.addView(row, gap(40));

        status = words(c, "", 36, 600, false);
        col.addView(status, gap(40));
        col.addView(words(c, "Reading font", 44, 700, false), gap(60));
        col.addView(words(c, "The typeface articles are set in. Atkinson Hyperlegible is drawn so that similar letters are easy to tell apart; "
                + "OpenDyslexic has weighted letter shapes that some readers with dyslexia find easier to follow.", 36, 400, true), gap(16));
        LinearLayout fonts = null;
        for (int i = 0; i < Ink.FONTS.length; i++) {   // two to a row
            final int which = i;
            TextView pick = button(c, Ink.FONTS[i], i == Ink.font);
            pick.setTypeface(Ink.reading(i), android.graphics.Typeface.BOLD);
            pick.setOnClickListener(v -> {
                prefs.font(which);
                Ink.font = which;
                on.setup();   // drawn afresh, in case every word is in this font
            });
            if (i % 2 == 0) {
                fonts = new LinearLayout(c);
                fonts.setBaselineAligned(false);   // different typefaces, different baselines: line the boxes up, not the letters
                col.addView(fonts, gap(40));
            }
            LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            fp.rightMargin = 40;
            fonts.addView(pick, fp);
        }
        col.addView(check(c, "Use this font for every word in the app, not only in articles", Ink.everywhere, yes -> {
            prefs.on("everywhere", yes);
            Ink.everywhere = yes;
            on.setup();
        }), gap(40));
        col.addView(words(c, "Reading", 44, 700, false), gap(60));
        col.addView(check(c, "Keep the navigation bar at the foot of the page while reading", ReaderView.keepBar, yes -> {
            prefs.on("keepbar", yes);
            ReaderView.keepBar = yes;
        }), gap(16));
        col.addView(check(c, "Leave out posts that take under a minute to read (any on your reading list stay)",
                prefs.on("skipbrief"), yes -> prefs.on("skipbrief", yes)), gap(0));
        col.addView(words(c, "A single publication", 44, 700, false), gap(60));
        col.addView(words(c, "To follow one more, type its address in the same box (for example newsletter.substack.com) and tap the button.", 36, 400, true), gap(16));
        list = words(c, "", 32, 500, false);
        list.setLineSpacing(0, 1.25f);
        col.addView(list, gap(60));
        pubs(prefs.pubs());
    }

    void status(String s) {
        status.setText(s);
    }

    void pubs(List<Pub> pubs) {
        StringBuilder sb = new StringBuilder();
        if (!pubs.isEmpty()) sb.append("Following ").append(pubs.size()).append(":  ");
        for (int i = 0; i < pubs.size(); i++) sb.append(i > 0 ? "  ·  " : "").append(pubs.get(i).name);
        list.setText(sb);
    }

    private static TextView words(Context c, String s, int px, int weight, boolean serif) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTypeface(Ink.face(weight, serif));
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, px);
        t.setTextColor(Ink.INK);
        t.setLineSpacing(0, 1.15f);
        return t;
    }

    private static TextView button(Context c, String s, boolean solid) {
        TextView t = words(c, s, 40, 700, false);
        t.setGravity(Gravity.CENTER);
        t.setPadding(50, 0, 50, 0);
        t.setMinHeight(120);
        t.setTextColor(solid ? 0xFFFFFFFF : Ink.INK);
        t.setBackground(frame(solid));
        pen(t);
        return t;
    }

    private static CheckBox check(Context c, String s, boolean on, final java.util.function.Consumer<Boolean> then) {
        final CheckBox b = new CheckBox(c);
        b.setText(s);
        b.setTypeface(Ink.face(500, false));
        b.setTextSize(TypedValue.COMPLEX_UNIT_PX, 38);
        b.setTextColor(Ink.INK);
        b.setButtonTintList(android.content.res.ColorStateList.valueOf(Ink.INK));
        b.setPadding(24, 20, 0, 20);
        b.setChecked(on);
        b.setOnClickListener(v -> then.accept(b.isChecked()));
        pen(b);
        return b;
    }

    /** Buttons take their taps through Touch, so the pen's slips are forgiven here as on the other screens. */
    private static void pen(final android.view.View v) {
        final Touch t = new Touch();
        v.setOnTouchListener((x, e) -> {
            if (t.read(e) == Touch.TAP) v.performClick();
            return true;
        });
    }

    private static GradientDrawable frame(boolean solid) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(solid ? Ink.INK : 0xFFFFFFFF);
        g.setStroke(4, Ink.INK);
        g.setCornerRadius(16);
        return g;
    }

    private static LinearLayout.LayoutParams gap(int top) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = top;
        return lp;
    }
}
