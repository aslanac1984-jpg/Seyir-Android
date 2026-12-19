package tr.indirici;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ClipDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.widget.TextView;

/** Ortak renkler ve küçük görünüm yardımcıları. Tasarım: "B · Açık ve ferah" (beyaz + mavi). */
final class Ui {
	static final int BG = 0xFFF4F6FA, CARD = 0xFFFFFFFF, LINE = 0xFFE2E8F0, TEXT = 0xFF0F172A, DIM = 0xFF64748B,
			ACCENT = 0xFF2563EB, GREEN = 0xFF047857, RED = 0xFFDC2626, AMBER = 0xFFB45309,
			FIELD = 0xFFF1F5F9, SOFT_BLUE = 0xFFEFF6FF, SOFT_GREEN = 0xFFECFDF5, TRACK = 0xFFEEF2F7, SEL = 0xFFDBEAFE;

	static int dp(Context c, float v) {
		return Math.round(v * c.getResources().getDisplayMetrics().density);
	}

	static GradientDrawable round(Context c, int color, float r) {
		GradientDrawable g = new GradientDrawable();
		g.setColor(color);
		g.setCornerRadius(dp(c, r));
		return g;
	}

	/** Kenarlıklı yuvarlak zemin. */
	static GradientDrawable outline(Context c, int fill, int stroke, float r) {
		GradientDrawable g = round(c, fill, r);
		g.setStroke(dp(c, 1), stroke);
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

	/** Hap şeklinde dolu düğme. */
	static TextView button(Context c, String s, int color) {
		TextView t = text(c, s, 15, Color.WHITE, true);
		t.setGravity(Gravity.CENTER);
		t.setMinHeight(dp(c, 44));
		t.setPadding(dp(c, 20), dp(c, 10), dp(c, 20), dp(c, 10));
		t.setBackground(round(c, color, 22));
		t.setClickable(true);
		return t;
	}

	/** Hap şeklinde yumuşak düğme / sekme. */
	static TextView chip(Context c, String s, int fill, int ink) {
		TextView t = text(c, s, 13, ink, true);
		t.setGravity(Gravity.CENTER);
		t.setMinHeight(dp(c, 40));
		t.setPadding(dp(c, 16), dp(c, 8), dp(c, 16), dp(c, 8));
		t.setBackground(round(c, fill, 20));
		t.setClickable(true);
		return t;
	}

	/** Yuvarlak uçlu ilerleme çubuğu zemini. */
	static Drawable bar(Context c, int color) {
		LayerDrawable ld = new LayerDrawable(new Drawable[]{round(c, TRACK, 4),
				new ClipDrawable(round(c, color, 4), Gravity.START, ClipDrawable.HORIZONTAL)});
		ld.setId(0, android.R.id.background);
		ld.setId(1, android.R.id.progress);
		return ld;
	}

	/** Açık zemin: durum ve gezinme çubuğu simgeleri koyu olsun. */
	static void lightBars(Activity a, int color) {
		a.getWindow().setStatusBarColor(color);
		a.getWindow().setNavigationBarColor(color);
		int f = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
		if (Build.VERSION.SDK_INT >= 26) f |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
		a.getWindow().getDecorView().setSystemUiVisibility(f);
	}
}
