package tr.indirici;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.graphics.PixelFormat;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

/**
 * Tarayıcı açıkken ekranın kenarında yüzen "İndir" düğmesi gösterir.
 * Yalnızca tarayıcının adres çubuğunu okur; düğmeye basınca o sayfa Video İndirici'de açılır ve video yakalanır.
 */
public class WatchService extends AccessibilityService {
	static volatile boolean on;
	private static final String[][] BROWSERS = {
			{"com.android.chrome", "com.android.chrome:id/url_bar"},
			{"com.chrome.beta", "com.chrome.beta:id/url_bar"},
			{"com.sec.android.app.sbrowser", "com.sec.android.app.sbrowser:id/location_bar_edit_text"},
			{"org.mozilla.firefox", "org.mozilla.firefox:id/mozac_browser_toolbar_url_view"},
			{"org.mozilla.fenix", "org.mozilla.fenix:id/mozac_browser_toolbar_url_view"},
			{"com.opera.browser", "com.opera.browser:id/url_field"},
			{"com.opera.gx", "com.opera.gx:id/url_field"},
			{"com.opera.mini.native", "com.opera.mini.native:id/url_field"},
			{"com.microsoft.emmx", "com.microsoft.emmx:id/url_bar"},
			{"com.brave.browser", "com.brave.browser:id/url_bar"},
			{"com.kiwibrowser.browser", "com.kiwibrowser.browser:id/url_bar"},
			{"com.vivaldi.browser", "com.vivaldi.browser:id/url_bar"},
			{"com.yandex.browser", "com.yandex.browser:id/bro_omnibar_address_title_text"},
			{"com.duckduckgo.mobile.android", "com.duckduckgo.mobile.android:id/omnibarTextInput"},
			{"com.mi.globalbrowser", "com.mi.globalbrowser:id/url"},
			{"com.huawei.browser", "com.huawei.browser:id/url_bar"},
			{"mark.via.gp", "mark.via.gp:id/address_bar"},
	};
	private final Handler h = new Handler(Looper.getMainLooper());
	private WindowManager wm;
	private TextView bubble;
	private WindowManager.LayoutParams lp;
	private String curUrl = "", curPkg = "";

	@Override
	protected void onServiceConnected() {
		on = true;
		wm = (WindowManager) getSystemService(WINDOW_SERVICE);
		// Tarayıcı zaten açıksa düğme hemen çıksın
		h.postDelayed(() -> {
			try {
				AccessibilityNodeInfo r = getRootInActiveWindow();
				if (r != null && r.getPackageName() != null && urlId(r.getPackageName().toString()) != null) {
					curPkg = r.getPackageName().toString();
					show();
				}
			} catch (Exception ignore) {
			}
		}, 800);
	}

	@Override
	public void onDestroy() {
		on = false;
		hide();
		super.onDestroy();
	}

	@Override
	public boolean onUnbind(Intent intent) {
		on = false;
		hide();
		return super.onUnbind(intent);
	}

	@Override
	public void onInterrupt() {
	}

	private static String urlId(String pkg) {
		for (String[] b : BROWSERS) if (b[0].equals(pkg)) return b[1];
		return null;
	}

	@Override
	public void onAccessibilityEvent(AccessibilityEvent e) {
		if (e.getPackageName() == null) return;
		// Olayın geldiği paket değil, ekranda gerçekten öndeki uygulama karar versin
		// (kenar paneli, klavye, bildirim gibi pencereler düğmeyi gizlemesin)
		String fp = frontPkg();
		if (fp == null) return;
		if (fp.equals(getPackageName()) || urlId(fp) == null) {
			curPkg = fp;
			hideSoon();
			return;
		}
		curPkg = fp;
		h.removeCallbacks(hideIfNotBrowser);
		String u = readUrl(curPkg);
		if (u != null && !u.isEmpty()) curUrl = u;
		// Adres çubuğu kaydırınca gizlenebiliyor: tarayıcı öndeyken düğme hep görünsün (yalnız sosyal medyada gizli)
		boolean bad = !curUrl.isEmpty() && (Net.blocked(curUrl) || curUrl.startsWith("chrome://"));
		if (!bad) show();
		else hide();
	}

	/** Adres çubuğu: bilinen kimlikle, olmazsa adı url/location/address/omnibox geçen alanlarda ara. */
	private AccessibilityNodeInfo urlNode(String pkg) {
		AccessibilityNodeInfo root = rootOf(pkg);
		if (root == null) return null;
		try {
			List<AccessibilityNodeInfo> l = root.findAccessibilityNodeInfosByViewId(urlId(pkg));
			if (l != null) for (AccessibilityNodeInfo n : l) if (n.getText() != null && n.getText().length() > 3) return n;
			return scan(root, 0);
		} catch (Exception e) {
			return null;
		}
	}

	private AccessibilityNodeInfo rootOf(String pkg) {
		try {
			for (android.view.accessibility.AccessibilityWindowInfo w : getWindows()) {
				if (w.getType() != android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION) continue;
				AccessibilityNodeInfo r = w.getRoot();
				if (r != null && r.getPackageName() != null && pkg.contentEquals(r.getPackageName())) return r;
			}
			AccessibilityNodeInfo r = getRootInActiveWindow();
			if (r != null && r.getPackageName() != null && pkg.contentEquals(r.getPackageName())) return r;
		} catch (Exception ignore) {
		}
		return null;
	}

	private AccessibilityNodeInfo scan(AccessibilityNodeInfo n, int depth) {
		if (n == null || depth > 25) return null;
		String id = n.getViewIdResourceName();
		CharSequence t = n.getText();
		if (id != null && t != null) {
			String li = id.toLowerCase(java.util.Locale.ROOT);
			if ((li.contains("url") || li.contains("location") || li.contains("address") || li.contains("omnibox"))
					&& !norm(t.toString()).isEmpty()) return n;
		}
		for (int i = 0; i < n.getChildCount(); i++) {
			AccessibilityNodeInfo r = scan(n.getChild(i), depth + 1);
			if (r != null) return r;
		}
		return null;
	}

	private String readUrl(String pkg) {
		AccessibilityNodeInfo n = urlNode(pkg);
		if (n == null || n.isFocused() || n.getText() == null) return null;
		String u = norm(n.getText().toString());
		return u.isEmpty() ? null : u;
	}

	/** Adres yalnız alan adıysa (ör. filmmakinesi.to) tam adres sayfanın kendisi değildir. */
	private static boolean hasPath(String u) {
		String x = u.replaceFirst("^https?://", "");
		int sl = x.indexOf('/');
		return sl > 0 && sl < x.length() - 1;
	}

	private static String norm(String t) {
		t = t.trim();
		if (t.contains(" ") || !t.contains(".")) return "";
		return t.startsWith("http") ? t : "https://" + t;
	}

	/** Cam daire düğme çizimi. */
	static final class GlassButton extends android.graphics.drawable.Drawable {
		private final float d;
		private final android.graphics.Paint fill = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG),
				ring = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG),
				ink = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
		private final android.graphics.Path arrow = new android.graphics.Path();

		GlassButton(float density) {
			d = density;
			fill.setColor(0xEBFFFFFF);
			fill.setShadowLayer(7 * d, 0, 3 * d, 0x400F172A);
			ring.setStyle(android.graphics.Paint.Style.STROKE);
			ring.setStrokeWidth(1.5f * d);
			ring.setColor(0xFFBFDBFE);
			ink.setStyle(android.graphics.Paint.Style.STROKE);
			ink.setStrokeWidth(2.4f * d);
			ink.setStrokeCap(android.graphics.Paint.Cap.ROUND);
			ink.setStrokeJoin(android.graphics.Paint.Join.ROUND);
			ink.setColor(Ui.ACCENT);
		}

		@Override
		public void draw(android.graphics.Canvas c) {
			android.graphics.Rect b = getBounds();
			float cx = b.exactCenterX(), cy = b.exactCenterY() - 1.5f * d, r = 26 * d;
			c.drawCircle(cx, cy, r, fill);
			c.drawCircle(cx, cy, r - 0.75f * d, ring);
			// 24'lük simge ızgarası, 22 dp boyutunda: ok + alt çizgi
			float u = 22 * d / 24f, ox = cx - 12 * u, oy = cy - 12 * u;
			arrow.reset();
			arrow.moveTo(ox + 12 * u, oy + 4 * u);
			arrow.lineTo(ox + 12 * u, oy + 15 * u);
			arrow.moveTo(ox + 7 * u, oy + 10 * u);
			arrow.lineTo(ox + 12 * u, oy + 15 * u);
			arrow.lineTo(ox + 17 * u, oy + 10 * u);
			arrow.moveTo(ox + 5 * u, oy + 20 * u);
			arrow.lineTo(ox + 19 * u, oy + 20 * u);
			c.drawPath(arrow, ink);
		}

		@Override
		public void setAlpha(int a) {
		}

		@Override
		public void setColorFilter(android.graphics.ColorFilter f) {
		}

		@Override
		public int getOpacity() {
			return android.graphics.PixelFormat.TRANSLUCENT;
		}
	}

	/** Düğmeyi kayıtlı kenara ve yükseklik oranına koy (dik ya da yatay ekrana göre). */
	private void place() {
		if (lp == null) return;
		android.content.SharedPreferences sp = getSharedPreferences("ayar", MODE_PRIVATE);
		int sw = getResources().getDisplayMetrics().widthPixels, sh = getResources().getDisplayMetrics().heightPixels;
		int side = sp.getInt("bside", 1);
		float frac = sp.getFloat("bfrac", 0.5f);
		int m = Ui.dp(this, 4);
		lp.x = (side == 0) ? m : sw - lp.width - m;
		lp.y = Math.max(m, Math.min(sh - lp.height - m, Math.round(frac * (sh - lp.height))));
		if (bubble != null && bubble.getParent() != null) try {
			wm.updateViewLayout(bubble, lp);
		} catch (Exception ignore) {
		}
	}

	@Override
	public void onConfigurationChanged(android.content.res.Configuration c) {
		super.onConfigurationChanged(c);
		h.postDelayed(this::place, 300); // ekran döndü: kenara yeniden yerleş
	}

	private void show() {
		if (bubble != null || wm == null) return;
		bubble = new TextView(this);
		bubble.setContentDescription("İndir");
		// Tasarım D · Cam daire: yarı saydam beyaz daire, ince mavi kenar, mavi indirme oku, yumuşak gölge
		bubble.setLayerType(View.LAYER_TYPE_SOFTWARE, null);
		bubble.setBackground(new GlassButton(getResources().getDisplayMetrics().density));
		int sz = Ui.dp(this, 64);
		lp = new WindowManager.LayoutParams(sz, sz, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
				WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
				PixelFormat.TRANSLUCENT);
		lp.gravity = Gravity.TOP | Gravity.START;
		android.content.SharedPreferences sp = getSharedPreferences("ayar", MODE_PRIVATE);
		place();
		bubble.setOnTouchListener(new View.OnTouchListener() {
			float dx, dy, sx, sy;
			boolean moved;

			@Override
			public boolean onTouch(View v, MotionEvent ev) {
				switch (ev.getActionMasked()) {
					case MotionEvent.ACTION_DOWN:
						sx = ev.getRawX();
						sy = ev.getRawY();
						dx = lp.x - sx;
						dy = lp.y - sy;
						moved = false;
						return true;
					case MotionEvent.ACTION_MOVE:
						if (Math.abs(ev.getRawX() - sx) + Math.abs(ev.getRawY() - sy) > Ui.dp(WatchService.this, 8)) moved = true;
						if (moved) {
							lp.x = (int) (ev.getRawX() + dx);
							lp.y = (int) (ev.getRawY() + dy);
							try {
								wm.updateViewLayout(bubble, lp);
							} catch (Exception ignore) {
							}
						}
						return true;
					case MotionEvent.ACTION_UP:
						if (moved) {
							// Bırakılınca en yakın kenara yapışsın; kenar ve yükseklik oranı saklanır
							// (telefon yan çevrilince de kenarda kalır)
							int sw = getResources().getDisplayMetrics().widthPixels, sh = getResources().getDisplayMetrics().heightPixels;
							int side = (lp.x + lp.width / 2 < sw / 2) ? 0 : 1;
							float frac = Math.max(0f, Math.min(1f, lp.y / (float) Math.max(1, sh - lp.height)));
							sp.edit().putInt("bside", side).putFloat("bfrac", frac).apply();
							place();
						} else open();
						return true;
				}
				return false;
			}
		});
		try {
			wm.addView(bubble, lp);
		} catch (Exception e) {
			bubble = null;
		}
	}

	/** Ekranda öndeki uygulama penceresinin paketi. */
	private String frontPkg() {
		try {
			for (android.view.accessibility.AccessibilityWindowInfo w : getWindows()) {
				if (w.getType() != android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION) continue;
				if (!w.isActive() && !w.isFocused()) continue;
				AccessibilityNodeInfo r = w.getRoot();
				if (r != null && r.getPackageName() != null) return r.getPackageName().toString();
			}
			AccessibilityNodeInfo r = getRootInActiveWindow();
			return (r == null || r.getPackageName() == null) ? null : r.getPackageName().toString();
		} catch (Exception e) {
			return null;
		}
	}

	private final Runnable hideIfNotBrowser = () -> {
		String fp = frontPkg();
		if (fp == null || fp.equals(getPackageName()) || urlId(fp) == null) hide();
	};

	/** Kısa geçişlerde titremesin: yarım saniye sonra hâlâ tarayıcı değilse gizle. */
	private void hideSoon() {
		h.removeCallbacks(hideIfNotBrowser);
		h.postDelayed(hideIfNotBrowser, 600);
	}

	private void hide() {
		if (bubble == null) return;
		try {
			wm.removeView(bubble);
		} catch (Exception ignore) {
		}
		bubble = null;
	}

	private void open() {
		String u = readUrl(curPkg);
		if (u != null && !u.isEmpty()) curUrl = u;
		if (!curUrl.isEmpty() && !hasPath(curUrl)) {
			// Tarayıcı yalnız alan adını gösteriyor: adres çubuğuna dokunup tam adresi oku, sonra geri çık
			AccessibilityNodeInfo n = urlNode(curPkg);
			if (n != null && n.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
				h.postDelayed(() -> {
					String full = null;
					try {
						AccessibilityNodeInfo root = getRootInActiveWindow();
						AccessibilityNodeInfo f = (root == null) ? null : root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
						if (f != null && f.getText() != null) full = norm(f.getText().toString());
					} catch (Exception ignore) {
					}
					performGlobalAction(GLOBAL_ACTION_BACK); // klavye / düzenleme kapansın
					if (full != null && hasPath(full)) curUrl = full;
					h.postDelayed(this::launch, 350);
				}, 500);
				return;
			}
		}
		launch();
	}

	private void launch() {
		if (curUrl.isEmpty()) {
			Toast.makeText(this, "Sayfa adresi okunamadı. Tarayıcıda Paylaş → Video İndirici'yi deneyin.", Toast.LENGTH_LONG).show();
			return;
		}
		if (Net.blocked(curUrl)) {
			Toast.makeText(this, "Sosyal medya sitelerinden indirme yapılmaz.", Toast.LENGTH_SHORT).show();
			return;
		}
		hide();
		Toast.makeText(this, "Açılıyor: " + curUrl, Toast.LENGTH_SHORT).show();
		Intent i = new Intent(this, GrabActivity.class).putExtra("url", curUrl)
				.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
		startActivity(i);
	}
}
