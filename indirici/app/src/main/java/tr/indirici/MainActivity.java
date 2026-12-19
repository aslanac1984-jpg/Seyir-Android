package tr.indirici;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Ana ekran: adres yaz / yapıştır, yüzen düğmeyi aç, indirilenler listesi. */
public class MainActivity extends Activity {
	private final Handler h = new Handler(Looper.getMainLooper());
	private LinearLayout list, setup;
	private EditText url;
	private TextView clipHint;
	private final Map<Long, View> rows = new HashMap<>();
	private final java.util.LinkedHashSet<Long> sel = new java.util.LinkedHashSet<>();
	private LinearLayout selBar;
	private TextView selText;

	@Override
	protected void onCreate(Bundle b) {
		super.onCreate(b);
		Job.load(this);
		getWindow().setStatusBarColor(Ui.BG);
		getWindow().setNavigationBarColor(Ui.BG);
		ScrollView sv = new ScrollView(this);
		sv.setBackgroundColor(Ui.BG);
		LinearLayout col = new LinearLayout(this);
		col.setOrientation(LinearLayout.VERTICAL);
		int p = Ui.dp(this, 16);
		col.setPadding(p, p, p, p);
		sv.addView(col);
		setContentView(sv);

		LinearLayout head = new LinearLayout(this);
		head.setGravity(Gravity.CENTER_VERTICAL);
		head.addView(Ui.text(this, "Video İndirici", 26, Ui.TEXT, true), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
		TextView gear = Ui.text(this, "⚙", 26, Ui.TEXT, false);
		gear.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 4), 0);
		gear.setContentDescription("Ayarlar");
		gear.setOnClickListener(v -> startActivity(new Intent(this, SettingsActivity.class)));
		head.addView(gear);
		col.addView(head);
		TextView sub = Ui.text(this, "Film ve video sitelerindeki videoları indirir. Sosyal medya siteleri desteklenmez.", 14, Ui.DIM, false);
		sub.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 14));
		col.addView(sub);

		// Adres kutusu
		LinearLayout box = new LinearLayout(this);
		box.setGravity(Gravity.CENTER_VERTICAL);
		url = new EditText(this);
		url.setHint("Sayfa adresini yapıştırın");
		url.setSingleLine(true);
		url.setTextColor(Ui.TEXT);
		url.setHintTextColor(Ui.DIM);
		url.setInputType(InputType.TYPE_TEXT_VARIATION_URI);
		url.setImeOptions(EditorInfo.IME_ACTION_GO);
		url.setBackground(Ui.round(this, Ui.CARD, 12));
		url.setPadding(Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12));
		url.setOnEditorActionListener((v, id, e) -> {
			openPage(url.getText().toString());
			return true;
		});
		box.addView(url, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
		TextView go = Ui.button(this, "Aç", Ui.ACCENT);
		go.setOnClickListener(v -> openPage(url.getText().toString()));
		LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
		gl.leftMargin = Ui.dp(this, 8);
		box.addView(go, gl);
		col.addView(box);
		clipHint = Ui.text(this, "", 14, Ui.ACCENT, true);
		clipHint.setPadding(Ui.dp(this, 4), Ui.dp(this, 8), 0, 0);
		clipHint.setVisibility(View.GONE);
		col.addView(clipHint);

		// Kurulum kartları
		setup = new LinearLayout(this);
		setup.setOrientation(LinearLayout.VERTICAL);
		setup.setPadding(0, Ui.dp(this, 14), 0, 0);
		col.addView(setup);

		TextView lh = Ui.text(this, "İndirilenler", 19, Ui.TEXT, true);
		lh.setPadding(0, Ui.dp(this, 18), 0, Ui.dp(this, 4));
		col.addView(lh);
		selBar = new LinearLayout(this);
		selBar.setGravity(Gravity.CENTER_VERTICAL);
		selBar.setPadding(Ui.dp(this, 12), Ui.dp(this, 8), Ui.dp(this, 12), Ui.dp(this, 8));
		selBar.setBackground(Ui.round(this, 0xFF1E3A5F, 12));
		selText = Ui.text(this, "", 14, Ui.TEXT, true);
		selBar.addView(selText, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
		TextView mg = Ui.button(this, "Birleştir", Ui.GREEN);
		mg.setOnClickListener(v -> merge());
		selBar.addView(mg);
		TextView cn = Ui.text(this, "İptal", 14, Ui.TEXT, true);
		cn.setPadding(Ui.dp(this, 14), Ui.dp(this, 6), Ui.dp(this, 4), Ui.dp(this, 6));
		cn.setOnClickListener(v -> {
			sel.clear();
			rows.clear();
			render();
		});
		selBar.addView(cn);
		selBar.setVisibility(View.GONE);
		col.addView(selBar);
		TextView hint = Ui.text(this, "Parçalı bölümleri birleştirmek için bitmiş bir videoya basılı tutun.", 12, Ui.DIM, false);
		hint.setPadding(0, 0, 0, Ui.dp(this, 2));
		col.addView(hint);
		list = new LinearLayout(this);
		list.setOrientation(LinearLayout.VERTICAL);
		col.addView(list);

		if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
			requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
		if (Build.VERSION.SDK_INT < 29 && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED)
			requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, 2);
		// Yarım kalan indirmeler varsa sürdür
		boolean pending = false;
		synchronized (Job.ALL) {
			for (Job j : Job.ALL) if (j.state == Job.QUEUED) pending = true;
		}
		if (pending) DownloadService.kick(this);
		handleOpen(getIntent());
		// Önceki çökme kaydı: göster (hata bulmak için), sonra sil
		java.io.File cf = new java.io.File(getFilesDir(), "crash.txt");
		if (cf.exists()) {
			try {
				String txt = new String(java.nio.file.Files.readAllBytes(cf.toPath()));
				cf.delete();
				if (txt.length() > 1500) txt = txt.substring(0, 1500);
				TextView ct = Ui.text(this, "Son çökme kaydı (ekran görüntüsü alıp gönderin):\n" + txt, 11, Ui.AMBER, false);
				ct.setTextIsSelectable(true);
				ct.setPadding(0, Ui.dp(this, 12), 0, 0);
				col.addView(ct, 3);
			} catch (Exception ignore) {
			}
		}
	}

	@Override
	protected void onNewIntent(Intent i) {
		super.onNewIntent(i);
		handleOpen(i);
	}

	private void handleOpen(Intent i) {
		long id = (i == null) ? 0 : i.getLongExtra("open", 0);
		if (id == 0) return;
		Job j = Job.find(id);
		if (j != null) play(j);
	}

	@Override
	protected void onResume() {
		super.onResume();
		buildSetup();
		h.post(refresh);
		h.postDelayed(this::checkClip, 400); // pano ancak pencere odaklanınca okunabiliyor
	}

	@Override
	protected void onPause() {
		h.removeCallbacks(refresh);
		super.onPause();
	}

	private void checkClip() {
		try {
			ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
			ClipData cd = cm.getPrimaryClip();
			if (cd == null || cd.getItemCount() == 0) return;
			CharSequence t = cd.getItemAt(0).getText();
			if (t == null) return;
			String s = t.toString().trim();
			if (!s.startsWith("http") || s.contains(" ")) return;
			if (Net.blocked(s)) return;
			clipHint.setText("📋 Kopyalanan link: " + (s.length() > 60 ? s.substring(0, 60) + "…" : s) + "  · Aç");
			clipHint.setVisibility(View.VISIBLE);
			clipHint.setOnClickListener(v -> openPage(s));
		} catch (Exception ignore) {
		}
	}

	private void openPage(String u) {
		u = u.trim();
		if (u.isEmpty()) {
			Toast.makeText(this, "Önce bir adres yazın ya da yapıştırın", Toast.LENGTH_SHORT).show();
			return;
		}
		if (Net.blocked(u.startsWith("http") ? u : "https://" + u)) {
			Toast.makeText(this, "Sosyal medya sitelerinden indirme yapılmaz.", Toast.LENGTH_LONG).show();
			return;
		}
		startActivity(new Intent(this, GrabActivity.class).putExtra("url", u));
	}

	private void buildSetup() {
		setup.removeAllViews();
		if (!WatchService.on) {
			setup.addView(card("Yüzen ⬇ düğmesi kapalı",
					"Tarayıcıda kenarda ⬇ çıkması için açın: Erişilebilirlik → Yüklü uygulamalar → Video İndirici → Aç. (Güncellemeden sonra kapanabiliyor.)",
					"Aç", v -> {
						try {
							startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
						} catch (Exception e) {
							Toast.makeText(this, "Ayarlar açılamadı", Toast.LENGTH_SHORT).show();
						}
					}));
		}
		TextView tip = Ui.text(this, "Tarayıcıda kenardaki ⬇'ya ya da Paylaş → Video İndirici'ye basın. Ayarlar için sağ üstteki ⚙.", 13, Ui.DIM, false);
		tip.setPadding(0, Ui.dp(this, 8), 0, 0);
		setup.addView(tip);
	}

	private View toggle(String title, String sub, android.content.SharedPreferences sp, String key, boolean def) {
		LinearLayout r = new LinearLayout(this);
		r.setGravity(Gravity.CENTER_VERTICAL);
		r.setPadding(0, Ui.dp(this, 10), 0, 0);
		LinearLayout tx = new LinearLayout(this);
		tx.setOrientation(LinearLayout.VERTICAL);
		tx.addView(Ui.text(this, title, 15, Ui.TEXT, true));
		tx.addView(Ui.text(this, sub, 12, Ui.DIM, false));
		r.addView(tx, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
		android.widget.Switch sw = new android.widget.Switch(this);
		sw.setChecked(sp.getBoolean(key, def));
		sw.setOnCheckedChangeListener((b, on) -> {
			sp.edit().putBoolean(key, on).apply();
			if (key.equals("wifi")) DownloadService.kick(this); // bekleyenler yeniden değerlendirilsin
		});
		r.addView(sw);
		return r;
	}

	private View card(String title, String body, String btn, View.OnClickListener l) {
		LinearLayout c = new LinearLayout(this);
		c.setOrientation(LinearLayout.VERTICAL);
		int p = Ui.dp(this, 14);
		c.setPadding(p, p, p, p);
		c.setBackground(Ui.round(this, Ui.CARD, 14));
		c.addView(Ui.text(this, title, 16, Ui.TEXT, true));
		TextView bt = Ui.text(this, body, 14, Ui.DIM, false);
		bt.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 10));
		c.addView(bt);
		TextView b = Ui.button(this, btn, Ui.ACCENT);
		b.setOnClickListener(l);
		c.addView(b, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
		return c;
	}

	private final Runnable refresh = new Runnable() {
		@Override
		public void run() {
			render();
			h.postDelayed(this, 1000);
		}
	};

	private void render() {
		List<Job> l;
		synchronized (Job.ALL) {
			l = new ArrayList<>(Job.ALL);
		}
		if (l.isEmpty()) {
			list.removeAllViews();
			rows.clear();
			TextView e = Ui.text(this, "Henüz indirme yok. Bir sayfa açıp videoyu oynatın, altta \"İndir\" çıkar.", 14, Ui.DIM, false);
			e.setPadding(0, Ui.dp(this, 8), 0, 0);
			list.addView(e);
			return;
		}
		// Sıra değiştiyse baştan kur
		boolean rebuild = list.getChildCount() != l.size() || rows.size() != l.size();
		if (!rebuild) for (int i = 0; i < l.size(); i++) if (rows.get(l.get(i).id) != list.getChildAt(i)) rebuild = true;
		if (rebuild) {
			list.removeAllViews();
			rows.clear();
			for (Job j : l) {
				View r = row(j);
				rows.put(j.id, r);
				list.addView(r);
			}
		}
		for (Job j : l) update(j, rows.get(j.id));
		selBar.setVisibility(sel.isEmpty() ? View.GONE : View.VISIBLE);
		selText.setText(sel.size() + " video seçildi");
	}

	private View row(Job j) {
		LinearLayout c = new LinearLayout(this);
		c.setOrientation(LinearLayout.VERTICAL);
		int p = Ui.dp(this, 12);
		c.setPadding(p, p, p, p);
		c.setBackground(Ui.round(this, Ui.CARD, 14));
		LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
		lp.topMargin = Ui.dp(this, 8);
		c.setLayoutParams(lp);
		TextView t = Ui.text(this, (j.sub ? "Altyazı: " : "") + j.title, j.sub ? 14 : 16, Ui.TEXT, true);
		t.setMaxLines(2);
		c.addView(t);
		ProgressBar pb = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
		pb.setMax(1000);
		pb.setTag("pb");
		c.addView(pb, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 14)));
		LinearLayout bot = new LinearLayout(this);
		bot.setGravity(Gravity.CENTER_VERTICAL);
		TextView st = Ui.text(this, "", 13, Ui.DIM, false);
		st.setTag("st");
		bot.addView(st, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
		TextView act = Ui.text(this, "", 14, Ui.ACCENT, true);
		act.setTag("act");
		act.setPadding(Ui.dp(this, 12), Ui.dp(this, 6), Ui.dp(this, 12), Ui.dp(this, 6));
		bot.addView(act);
		TextView del = Ui.text(this, "Sil", 14, Ui.RED, true);
		del.setPadding(Ui.dp(this, 12), Ui.dp(this, 6), Ui.dp(this, 4), Ui.dp(this, 6));
		del.setOnClickListener(v -> new AlertDialog.Builder(this)
				.setMessage((j.state == Job.DONE) ? "Listeden kaldırılsın mı? (İndirilen dosya silinmez)" : "İndirme iptal edilsin mi?")
				.setPositiveButton("Evet", (d, w) -> {
					DownloadService.remove(this, j);
					render();
				}).setNegativeButton("Hayır", null).show());
		bot.addView(del);
		c.addView(bot);
		c.setOnLongClickListener(v -> {
			if (j.state != Job.DONE || j.sub) return false;
			toggleSel(j);
			return true;
		});
		c.setOnClickListener(v -> {
			if (!sel.isEmpty() && j.state == Job.DONE && !j.sub) toggleSel(j);
		});
		return c;
	}

	private void toggleSel(Job j) {
		if (!sel.remove(j.id)) sel.add(j.id);
		render();
	}

	/** Seçilen parçaları ada göre sıralayıp tek videoda birleştir. */
	private void merge() {
		List<Job> ps = new ArrayList<>();
		for (Long id : sel) {
			Job j = Job.find(id);
			if (j != null && j.state == Job.DONE && !j.outUri.isEmpty()) ps.add(j);
		}
		if (ps.size() < 2) {
			Toast.makeText(this, "En az 2 parça seçin", Toast.LENGTH_SHORT).show();
			return;
		}
		ps.sort((a, b) -> natural(a.title, b.title));
		String t = ps.get(0).title.replaceAll("(?i)\\s*\\d+\\s*\\.?\\s*par[çc]a.*$", "").trim();
		if (t.isEmpty()) t = ps.get(0).title;
		EditText name = new EditText(this);
		name.setSingleLine(true);
		name.setText(t + " (birleşik)");
		StringBuilder order = new StringBuilder();
		for (Job j : ps) order.append("• ").append(j.title).append("\n");
		new AlertDialog.Builder(this).setTitle("Birleştir: " + ps.size() + " parça")
				.setMessage("Sıra:\n" + order)
				.setView(name)
				.setPositiveButton("Birleştir", (d, w) -> {
					String title = name.getText().toString();
					Toast.makeText(this, "Birleştiriliyor… biraz sürebilir", Toast.LENGTH_LONG).show();
					new Thread(() -> {
						try {
							Job n = Merge.run(this, ps, title);
							synchronized (Job.ALL) {
								Job.ALL.add(0, n);
							}
							Job.save(this);
							h.post(() -> {
								sel.clear();
								rows.clear();
								Toast.makeText(this, "Birleştirildi: " + n.outName, Toast.LENGTH_LONG).show();
							});
						} catch (Exception e) {
							h.post(() -> Toast.makeText(this, e.getMessage(), Toast.LENGTH_LONG).show());
						}
					}).start();
				}).setNegativeButton("Vazgeç", null).show();
	}

	/** "2. Parça" "10. Parça"dan önce gelsin. */
	private static int natural(String a, String b) {
		java.util.regex.Matcher ma = java.util.regex.Pattern.compile("(\\d+)").matcher(a), mb = java.util.regex.Pattern.compile("(\\d+)").matcher(b);
		java.util.List<Long> na = new ArrayList<>(), nb = new ArrayList<>();
		while (ma.find()) try {
			na.add(Long.parseLong(ma.group(1)));
		} catch (Exception ignore) {
		}
		while (mb.find()) try {
			nb.add(Long.parseLong(mb.group(1)));
		} catch (Exception ignore) {
		}
		// Farklı olan son sayıyı karşılaştır (bölüm aynı, parça farklı)
		for (int i = Math.min(na.size(), nb.size()) - 1; i >= 0; i--) {
			if (!na.get(i).equals(nb.get(i))) return Long.compare(na.get(i), nb.get(i));
		}
		return a.compareTo(b);
	}

	private void update(Job j, View r) {
		if (r == null) return;
		r.setBackground(Ui.round(this, sel.contains(j.id) ? 0xFF1E3A5F : Ui.CARD, 14));
		ProgressBar pb = r.findViewWithTag("pb");
		TextView st = r.findViewWithTag("st"), act = r.findViewWithTag("act");
		long tot = Math.max(j.total, j.done);
		int pm = (tot > 0) ? (int) (j.done * 1000 / tot) : 0;
		String s;
		switch (j.state) {
			case Job.DONE:
				pm = 1000;
				s = "✓ Bitti · " + Net.size(Math.max(j.total, j.done)) + " · İndirilenler/Video Indirici"
						+ ((j.note == null || j.note.isEmpty()) ? "" : "\n" + j.note);
				act.setText(j.sub ? "" : "Oynat");
				act.setOnClickListener(j.sub ? null : v -> play(j));
				act.setOnLongClickListener(j.sub ? null : v -> {
					playExternal(j);
					return true;
				});
				break;
			case Job.RUNNING:
				s = (j.hls && j.segs > 0 ? "%" + (j.segsDone * 100 / j.segs) : "%" + (pm / 10)) + " · " + Net.size(j.done)
						+ (j.total > 0 ? " / " + Net.size(tot) : "") + " · " + Net.size(j.speed) + "/sn";
				if (j.hls && j.segs > 0) pm = j.segsDone * 1000 / j.segs;
				if (j.hls && j.segs > 0 && j.segsDone == j.segs) s = "Video birleştiriliyor…";
				act.setText("Durdur");
				act.setOnClickListener(v -> DownloadService.pause(this, j));
				break;
			case Job.QUEUED:
				s = "Sırada…";
				act.setText("Durdur");
				act.setOnClickListener(v -> DownloadService.pause(this, j));
				break;
			case Job.ERROR:
				s = "Hata: " + j.err;
				act.setText("Tekrar dene");
				act.setOnClickListener(v -> DownloadService.resume(this, j));
				break;
			default:
				s = (j.err != null && !j.err.isEmpty()) ? j.err : "Durduruldu · " + Net.size(j.done);
				act.setText("Devam");
				act.setOnClickListener(v -> DownloadService.resume(this, j));
		}
		pb.setProgress(pm);
		st.setText(s);
	}

	/** Uygulama içi oynatıcı (kaldığı yer, altyazı). Oynat'a basılı tutunca başka uygulama. */
	private void play(Job j) {
		if (j.outUri == null || j.outUri.isEmpty()) return;
		String sub = null;
		synchronized (Job.ALL) {
			for (Job s : Job.ALL)
				if (s.sub && s.state == Job.DONE && "vtt".equals(s.ext) && s.title.startsWith(j.title) && !s.outUri.isEmpty()) sub = s.outUri;
		}
		startActivity(new Intent(this, PlayerActivity.class).putExtra("uri", j.outUri).putExtra("title", j.title).putExtra("sub", sub));
	}

	private void playExternal(Job j) {
		if (j.outUri == null || j.outUri.isEmpty()) return;
		try {
			Intent i = new Intent(Intent.ACTION_VIEW);
			String mime = j.ext.equals("ts") ? "video/mp2t" : j.ext.equals("webm") ? "video/webm" : "video/mp4";
			i.setDataAndType(Uri.parse(j.outUri), mime);
			i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
			startActivity(Intent.createChooser(i, "Oynat"));
		} catch (Exception e) {
			Toast.makeText(this, "Dosya: İndirilenler/Video Indirici/" + j.outName, Toast.LENGTH_LONG).show();
		}
	}
}
