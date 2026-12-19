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
		String pkg = e.getPackageName().toString();
		if (pkg.equals(getPackageName())) { // kendi ekranımızda düğme gösterme
			if (e.getEventType() == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
				curPkg = pkg;
				hide();
			}
			return;
		}
		if (e.getEventType() == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
			boolean br = urlId(pkg) != null;
			// Klavye, bildirim perdesi gibi pencereler düğmeyi gizlemesin
			if (!br && (pkg.contains("inputmethod") || pkg.contains("keyboard") || pkg.equals("com.android.systemui"))) return;
			curPkg = pkg;
			if (!br) {
				hide();
				return;
			}
		}
		if (urlId(curPkg) == null) return;
		String u = readUrl(curPkg);
		if (u != null && !u.isEmpty()) curUrl = u;
		// Adres çubuğu kaydırınca gizlenebiliyor: tarayıcı öndeyken düğme hep görünsün (yalnız sosyal medyada gizli)
		boolean bad = !curUrl.isEmpty() && (Net.blocked(curUrl) || curUrl.startsWith("chrome://"));
		if (!bad) show();
		else hide();
	}

	private String readUrl(String pkg) {
		AccessibilityNodeInfo root = getRootInActiveWindow();
		if (root == null) return null;
		try {
			if (root.getPackageName() == null || !pkg.contentEquals(root.getPackageName())) return null;
			String id = urlId(pkg);
			List<AccessibilityNodeInfo> l = root.findAccessibilityNodeInfosByViewId(id);
			if (l != null) for (AccessibilityNodeInfo n : l) {
				CharSequence t = n.getText();
				if (t != null && t.length() > 3 && !n.isFocused()) {
					String u = norm(t.toString());
					if (!u.isEmpty()) return u;
				}
			}
		} catch (Exception ignore) {
		}
		return null;
	}

	private static String norm(String t) {
		t = t.trim();
		if (t.contains(" ") || !t.contains(".")) return "";
		return t.startsWith("http") ? t : "https://" + t;
	}

	private void show() {
		if (bubble != null || wm == null) return;
		bubble = new TextView(this);
		bubble.setText("⬇");
		bubble.setTextSize(24);
		bubble.setTextColor(0xFFFFFFFF);
		bubble.setGravity(Gravity.CENTER);
		bubble.setBackground(Ui.round(this, 0xE62196F3, 30));
		bubble.setElevation(Ui.dp(this, 6));
		int sz = Ui.dp(this, 56);
		lp = new WindowManager.LayoutParams(sz, sz, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
				WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
				PixelFormat.TRANSLUCENT);
		lp.gravity = Gravity.TOP | Gravity.START;
		android.content.SharedPreferences sp = getSharedPreferences("ayar", MODE_PRIVATE);
		int sw = getResources().getDisplayMetrics().widthPixels, sh = getResources().getDisplayMetrics().heightPixels;
		lp.x = sp.getInt("bx", sw - sz - Ui.dp(this, 8));
		lp.y = sp.getInt("by", sh / 2);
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
						if (moved) sp.edit().putInt("bx", lp.x).putInt("by", lp.y).apply();
						else open();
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
