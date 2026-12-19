package tr.indirici;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.widget.TextView;

/** Ortak renkler ve küçük görünüm yardımcıları. */
final class Ui {
	static final int BG = 0xFF101318, CARD = 0xFF1B2029, LINE = 0xFF2A313D, TEXT = 0xFFEFF2F6, DIM = 0xFF98A2B3,
			ACCENT = 0xFF2196F3, GREEN = 0xFF22C55E, RED = 0xFFEF4444, AMBER = 0xFFF5B301;

	static int dp(Context c, float v) {
		return Math.round(v * c.getResources().getDisplayMetrics().density);
	}

	static GradientDrawable round(Context c, int color, float r) {
		GradientDrawable g = new GradientDrawable();
		g.setColor(color);
		g.setCornerRadius(dp(c, r));
		return g;
	}

	static TextView text(Context c, String s, float size, int color, boolean bold) {
		TextView t = new TextView(c);
		t.setText(s);
		t.setTextSize(size);
		t.setTextColor(color);
		if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
		return t;
	}

	static TextView button(Context c, String s, int color) {
		TextView t = text(c, s, 15, Color.WHITE, true);
		t.setGravity(Gravity.CENTER);
		t.setPadding(dp(c, 16), dp(c, 10), dp(c, 16), dp(c, 10));
		t.setBackground(round(c, color, 12));
		t.setClickable(true);
		return t;
	}
}
