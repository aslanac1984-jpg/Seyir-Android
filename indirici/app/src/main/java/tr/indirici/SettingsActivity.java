package tr.indirici;

import android.app.Activity;
import android.app.TimePickerDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/** Ayarlar: bütün seçenekler bir arada. */
public class SettingsActivity extends Activity {
	private LinearLayout col;

	@Override
	protected void onCreate(Bundle b) {
		super.onCreate(b);
		getWindow().setStatusBarColor(Ui.BG);
		getWindow().setNavigationBarColor(Ui.BG);
		ScrollView sv = new ScrollView(this);
		sv.setBackgroundColor(Ui.BG);
		col = new LinearLayout(this);
		col.setOrientation(LinearLayout.VERTICAL);
		int p = Ui.dp(this, 16);
		col.setPadding(p, p, p, p);
		sv.addView(col);
		setContentView(sv);
	}

	@Override
	protected void onResume() {
		super.onResume();
		build();
	}

	private void build() {
		col.removeAllViews();
		LinearLayout top = new LinearLayout(this);
		top.setGravity(Gravity.CENTER_VERTICAL);
		TextView back = Ui.text(this, "←", 24, Ui.TEXT, true);
		back.setPadding(0, 0, Ui.dp(this, 14), 0);
		back.setOnClickListener(v -> finish());
		top.addView(back);
		top.addView(Ui.text(this, "Ayarlar", 24, Ui.TEXT, true));
		col.addView(top);
		SharedPreferences sp = Prefs.sp(this);

		section("Tarayıcı");
		if (WatchService.on) {
			row("Yüzen ⬇ düğmesi", "Açık · tarayıcıda kenarda görünür", "Değiştir", v -> openA11y());
		} else {
			row("Yüzen ⬇ düğmesi", "Kapalı · açmak için: Erişilebilirlik → Yüklü uygulamalar → Video İndirici → Aç", "Aç", v -> openA11y());
		}
		toggle("Reklamları engelle", "İndiricinin tarayıcısında reklam ve bahis afişlerini gizler", sp, "ads", true);

		section("İndirme");
		toggle("Altyazıyı da indir", "Sitede altyazı bulunursa videoyla birlikte iner (varsayılan seçim)", sp, "subs", true);
		toggle("Yalnız Wi-Fi'de indir", "Mobil veride bekler, Wi-Fi gelince kaldığı yerden sürer", sp, "wifi", false);
		int at = Prefs.atOnce(this);
		row("Aynı anda indirme", at + " video", "Değiştir", v -> {
			sp.edit().putInt("atOnce", (at % 3) + 1).apply();
			build();
		});
		int cn = Prefs.conns(this);
		row("Bağlantı sayısı (hız)", cn + " bağlantı · çok olursa daha hızlı, bazı siteler sınırlayabilir", "Değiştir", v -> {
			sp.edit().putInt("conns", (cn == 4) ? 8 : (cn == 8) ? 16 : 4).apply();
			build();
		});

		section("Gece indirme");
		toggle("Gece indir", "Açıkken yeni indirmeler seçtiğiniz saatte başlar (listede \"Devam\" ile hemen başlatılabilir)", sp, "night", false);
		row("Başlama saati", Prefs.nightText(this), "Seç", v -> new TimePickerDialog(this, (tp, h, m) -> {
			sp.edit().putInt("nightH", h).putInt("nightM", m).apply();
			build();
		}, Prefs.nightH(this), Prefs.nightM(this), true).show());

		section("Kayıt");
		row("Kayıt yeri", "İndirilenler / Video Indirici", null, null);

		section("Hakkında");
		TextView ab = Ui.text(this, "Video İndirici · sürüm " + version() + "\nSosyal medya sitelerinden (YouTube, Instagram, TikTok, Facebook, X…) indirme yapılmaz. Kopya korumalı (DRM) videolar indirilemez.", 13, Ui.DIM, false);
		ab.setPadding(0, Ui.dp(this, 6), 0, 0);
		col.addView(ab);
	}

	private String version() {
		try {
			return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
		} catch (Exception e) {
			return "?";
		}
	}

	private void openA11y() {
		try {
			startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
		} catch (Exception e) {
			Toast.makeText(this, "Ayarlar açılamadı", Toast.LENGTH_SHORT).show();
		}
	}

	private void section(String t) {
		TextView s = Ui.text(this, t.toUpperCase(new java.util.Locale("tr")), 13, Ui.ACCENT, true);
		s.setPadding(0, Ui.dp(this, 22), 0, Ui.dp(this, 4));
		col.addView(s);
	}

	private LinearLayout base(String title, String sub) {
		LinearLayout r = new LinearLayout(this);
		r.setGravity(Gravity.CENTER_VERTICAL);
		int p = Ui.dp(this, 12);
		r.setPadding(p, p, p, p);
		r.setBackground(Ui.round(this, Ui.CARD, 12));
		LinearLayout tx = new LinearLayout(this);
		tx.setOrientation(LinearLayout.VERTICAL);
		tx.addView(Ui.text(this, title, 15, Ui.TEXT, true));
		if (sub != null) tx.addView(Ui.text(this, sub, 12.5f, Ui.DIM, false));
		r.addView(tx, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
		LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
		lp.topMargin = Ui.dp(this, 6);
		col.addView(r, lp);
		return r;
	}

	private void row(String title, String sub, String btn, View.OnClickListener l) {
		LinearLayout r = base(title, sub);
		if (btn != null) {
			TextView b = Ui.text(this, btn, 14, Ui.ACCENT, true);
			b.setPadding(Ui.dp(this, 12), Ui.dp(this, 6), Ui.dp(this, 4), Ui.dp(this, 6));
			b.setOnClickListener(l);
			r.addView(b);
			r.setOnClickListener(l);
		}
	}

	private void toggle(String title, String sub, SharedPreferences sp, String key, boolean def) {
		LinearLayout r = base(title, sub);
		android.widget.Switch sw = new android.widget.Switch(this);
		sw.setChecked(sp.getBoolean(key, def));
		sw.setOnCheckedChangeListener((x, on) -> {
			sp.edit().putBoolean(key, on).apply();
			if (key.equals("wifi")) DownloadService.kick(this);
		});
		r.addView(sw);
		r.setOnClickListener(v -> sw.toggle());
	}
}
