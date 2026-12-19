package tr.indirici;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Calendar;
import java.util.Locale;

/** Bütün ayarlar tek yerde. */
final class Prefs {
	static SharedPreferences sp(Context c) {
		return c.getApplicationContext().getSharedPreferences("ayar", Context.MODE_PRIVATE);
	}

	static boolean ads(Context c) {
		return sp(c).getBoolean("ads", true);
	}

	static boolean subs(Context c) {
		return sp(c).getBoolean("subs", true);
	}

	static boolean wifi(Context c) {
		return sp(c).getBoolean("wifi", false);
	}

	/** Aynı anda kaç video insin (1–3). */
	static int atOnce(Context c) {
		return Math.max(1, Math.min(3, sp(c).getInt("atOnce", 2)));
	}

	/** Bir video için aynı anda kaç bağlantı (4 / 8 / 16). */
	static int conns(Context c) {
		int v = sp(c).getInt("conns", 8);
		return (v == 4 || v == 8 || v == 16) ? v : 8;
	}

	static boolean night(Context c) {
		return sp(c).getBoolean("night", false);
	}

	static int nightH(Context c) {
		return sp(c).getInt("nightH", 2);
	}

	static int nightM(Context c) {
		return sp(c).getInt("nightM", 0);
	}

	static String nightText(Context c) {
		return String.format(Locale.ROOT, "%02d:%02d", nightH(c), nightM(c));
	}

	/** Gece indirme saatinin bir sonraki geldiği an. */
	static long nextNight(Context c) {
		Calendar k = Calendar.getInstance();
		k.set(Calendar.HOUR_OF_DAY, nightH(c));
		k.set(Calendar.MINUTE, nightM(c));
		k.set(Calendar.SECOND, 0);
		k.set(Calendar.MILLISECOND, 0);
		if (k.getTimeInMillis() <= System.currentTimeMillis()) k.add(Calendar.DAY_OF_MONTH, 1);
		return k.getTimeInMillis();
	}
}
