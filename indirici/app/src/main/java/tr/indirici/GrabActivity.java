package tr.indirici;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.webkit.CookieManager;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.net.HttpURLConnection;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Mini tarayıcı: sayfayı açar, sayfanın oynattığı videoları (mp4, webm, m3u8…) yakalar ve altta listeler.
 * Videoyu oynatınca adresi yakalanır; "İndir" ile indirilenlere eklenir.
 */
public class GrabActivity extends Activity {
	private WebView web;
	private EditText addr;
	private TextView bar, blockNote;
	private LinearLayout list;
	private ScrollView listBox;
	private final Handler h = new Handler(Looper.getMainLooper());
	private final Set<String> seen = new HashSet<>();
	private final List<Found> found = new ArrayList<>();
	private String pageUrl = "", pageTitle = "";
	private View fullView;
	private WebChromeClient.CustomViewCallback fullCb;
	private FrameLayout root;
	private android.widget.ProgressBar prog;

	static final class Found {
		String url, label, detail;
		boolean hls;
		long size;
		String referer, audio;
	}

	private static final Pattern MEDIA = Pattern.compile(
			"\\.(m3u8|mp4|webm|mkv|mov|m4v|flv|3gp)(\\?|#|$)|[?&](mime|type)=video|/manifest\\.m3u8|\\.m3u8", Pattern.CASE_INSENSITIVE);
	private static final Pattern SUB = Pattern.compile("\\.(vtt|srt)(\\?|#|$)", Pattern.CASE_INSENSITIVE);
	private boolean adBlock = true;
	private final List<String[]> subs = new ArrayList<>(); // [adres, dil, uzantı]
	private static final Pattern NOT_MEDIA = Pattern.compile("\\.(ts|m4s|aac|m4a|vtt|srt|jpg|png|gif|webp|js|css)(\\?|$)", Pattern.CASE_INSENSITIVE);

	@SuppressLint("SetJavaScriptEnabled")
	@Override
	protected void onCreate(Bundle b) {
		super.onCreate(b);
		Ui.lightBars(this, Ui.BG);
		root = new FrameLayout(this);
		LinearLayout col = new LinearLayout(this);
		col.setOrientation(LinearLayout.VERTICAL);
		col.setBackgroundColor(Ui.BG);
		root.addView(col);

		// Üst çubuk: geri · adres · kapat
		LinearLayout top = new LinearLayout(this);
		top.setGravity(Gravity.CENTER_VERTICAL);
		int p = Ui.dp(this, 6);
		top.setPadding(p, p, p, p);
		TextView back = Ui.text(this, "←", 22, Ui.TEXT, true);
		back.setPadding(Ui.dp(this, 10), 0, Ui.dp(this, 10), 0);
		back.setOnClickListener(v -> {
			if (web.canGoBack()) web.goBack();
			else finish();
		});
		top.addView(back);
		addr = new EditText(this);
		addr.setSingleLine(true);
		addr.setTextSize(14);
		addr.setTextColor(Ui.TEXT);
		addr.setHintTextColor(Ui.DIM);
		addr.setHint("Sayfa adresi");
		addr.setInputType(InputType.TYPE_TEXT_VARIATION_URI);
		addr.setImeOptions(EditorInfo.IME_ACTION_GO);
		addr.setBackground(Ui.round(this, Ui.CARD, 10));
		addr.setPadding(Ui.dp(this, 10), Ui.dp(this, 8), Ui.dp(this, 10), Ui.dp(this, 8));
		addr.setOnEditorActionListener((v, id, e) -> {
			go(addr.getText().toString());
			return true;
		});
		top.addView(addr, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
		TextView close = Ui.text(this, "✕", 20, Ui.TEXT, true);
		close.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 8), 0);
		close.setOnClickListener(v -> finish());
		top.addView(close);
		col.addView(top);

		blockNote = Ui.text(this, "", 14, Color.WHITE, true);
		blockNote.setBackgroundColor(Ui.RED);
		blockNote.setPadding(Ui.dp(this, 12), Ui.dp(this, 8), Ui.dp(this, 12), Ui.dp(this, 8));
		blockNote.setVisibility(View.GONE);
		col.addView(blockNote);

		prog = new android.widget.ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
		prog.setMax(100);
		col.addView(prog, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 4)));
		web = new WebView(this);
		web.setBackgroundColor(Color.WHITE);
		col.addView(web, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

		// İnen videolar: tarayıcıdan çıkmadan ilerleme görünsün (dokununca İndirilenler açılır)
		dlBox = new LinearLayout(this);
		dlBox.setOrientation(LinearLayout.VERTICAL);
		dlBox.setBackgroundColor(Ui.SOFT_BLUE);
		dlBox.setPadding(Ui.dp(this, 14), Ui.dp(this, 6), Ui.dp(this, 14), Ui.dp(this, 6));
		dlBox.setVisibility(View.GONE);
		dlBox.setOnClickListener(v -> startActivity(new Intent(this, MainActivity.class)
				.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)));
		col.addView(dlBox);
		h.post(dlTick);

		// Alt: bulunan videolar
		bar = Ui.text(this, "Videoyu oynatın, burada \"İndir\" çıkacak", 15, Ui.TEXT, true);
		bar.setGravity(Gravity.CENTER);
		bar.setPadding(p * 2, p * 2, p * 2, p * 2);
		bar.setBackgroundColor(Ui.CARD);
		bar.setOnClickListener(v -> listBox.setVisibility((listBox.getVisibility() == View.VISIBLE) ? View.GONE : View.VISIBLE));
		col.addView(bar);
		listBox = new ScrollView(this);
		listBox.setBackgroundColor(Ui.CARD);
		list = new LinearLayout(this);
		list.setOrientation(LinearLayout.VERTICAL);
		list.setPadding(p, 0, p, p);
		listBox.addView(list);
		listBox.setVisibility(View.GONE);
		col.addView(listBox, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 230)));
		setContentView(root);

		adBlock = Prefs.ads(this);
		WebSettings s = web.getSettings();
		s.setJavaScriptEnabled(true);
		// Sayfanın içindeki gömülü oynatıcılar (başka siteden iframe) da yakalansın:
		// her çerçevede, sayfa yüklenmeden önce çalışan küçük bir dinleyici; akış listesi (#EXTM3U)
		// adresinde .m3u8 yazmasa bile içeriğinden tanınır.
		web.addJavascriptInterface(new Bridge(), "VIBridge");
		try {
			if (androidx.webkit.WebViewFeature.isFeatureSupported(androidx.webkit.WebViewFeature.DOCUMENT_START_SCRIPT))
				androidx.webkit.WebViewCompat.addDocumentStartJavaScript(web, HOOK_JS, java.util.Collections.singleton("*"));
		} catch (Throwable ignore) {
		}
		s.setDomStorageEnabled(true);
		s.setMediaPlaybackRequiresUserGesture(true);
		s.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);
		s.setSupportMultipleWindows(false); // açılır reklam pencereleri açılmasın
		s.setJavaScriptCanOpenWindowsAutomatically(false);
		s.setLoadWithOverviewMode(true);
		s.setUseWideViewPort(true);
		// Bazı siteler uygulama içi tarayıcıya (WebView) sayfayı göstermiyor: normal Chrome gibi görün
		String ua = s.getUserAgentString().replace("; wv)", ")").replaceAll("Version/[\\d.]+ ", "");
		s.setUserAgentString(ua);
		CookieManager.getInstance().setAcceptCookie(true);
		CookieManager.getInstance().setAcceptThirdPartyCookies(web, true);
		web.setWebViewClient(new WebViewClient() {
			@Override
			public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
				String u = r.getUrl().toString();
				// Uygulama / mağaza yönlendirmeleri (reklam) açılmasın
				return !(u.startsWith("http://") || u.startsWith("https://"));
			}

			@Override
			public void onPageStarted(WebView v, String url, Bitmap fav) {
				pageUrl = url;
				addr.setText(url);
				checkBlock(url);
			}

			@Override
			public void onReceivedError(WebView v, WebResourceRequest r, android.webkit.WebResourceError e) {
				if (r.isForMainFrame()) {
					bar.setText("Sayfa açılamadı: " + e.getDescription());
					bar.setBackgroundColor(Ui.RED);
				}
			}

			@Override
			public void onPageFinished(WebView v, String url) {
				pageUrl = url;
				pageTitle = v.getTitle();
				if (adBlock) v.evaluateJavascript(Ads.HIDE_JS, null);
			}

			@Override
			public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
				String u = r.getUrl().toString();
				if (adBlock && Ads.isAd(u)) return Ads.empty();
				if (SUB.matcher(u).find()) {
					String ref = r.getRequestHeaders().get("Referer");
					h.post(() -> subtitle(u, ref));
					return null;
				}
				if (MEDIA.matcher(u).find() && !NOT_MEDIA.matcher(u).find()) {
					String ref = r.getRequestHeaders().get("Referer");
					h.post(() -> candidate(u, ref));
				}
				return null;
			}
		});
		web.setWebChromeClient(new WebChromeClient() {
			@Override
			public void onReceivedTitle(WebView v, String t) {
				pageTitle = t;
			}

			@Override
			public void onProgressChanged(WebView v, int p) {
				prog.setProgress(p);
				prog.setVisibility((p >= 100) ? View.INVISIBLE : View.VISIBLE);
			}

			@Override
			public void onShowCustomView(View view, CustomViewCallback cb) {
				fullView = view;
				fullCb = cb;
				root.addView(view, new FrameLayout.LayoutParams(-1, -1));
			}

			@Override
			public void onHideCustomView() {
				if (fullView != null) root.removeView(fullView);
				fullView = null;
				if (fullCb != null) fullCb.onCustomViewHidden();
				fullCb = null;
			}
		});
		h.postDelayed(scan, 2500);
		handle(getIntent());
	}

	@Override
	protected void onNewIntent(Intent i) {
		super.onNewIntent(i);
		handle(i);
	}

	private void handle(Intent i) {
		String u = null;
		if (i != null) {
			if (Intent.ACTION_SEND.equals(i.getAction())) {
				String t = i.getStringExtra(Intent.EXTRA_TEXT);
				if (t != null) {
					Matcher m = Pattern.compile("https?://\\S+").matcher(t);
					if (m.find()) u = m.group();
				}
			} else u = i.getStringExtra("url");
		}
		if (u != null && !u.trim().isEmpty()) go(u);
		else if (web.getUrl() == null) {
			Toast.makeText(this, "Sayfa adresi gelmedi. Adresi yukarıya yazın ya da tarayıcıda Paylaş'ı kullanın.", Toast.LENGTH_LONG).show();
			addr.requestFocus();
		}
	}

	private void go(String u) {
		u = u.trim();
		if (u.isEmpty()) return;
		if (!u.startsWith("http")) u = u.contains(".") && !u.contains(" ") ? "https://" + u
				: "https://duckduckgo.com/?q=" + Uri.encode(u);
		seen.clear();
		found.clear();
		subs.clear();
		list.removeAllViews();
		updateBar();
		addr.setText(u);
		if (checkBlock(u)) return;
		web.loadUrl(u);
	}

	private boolean checkBlock(String u) {
		boolean b = Net.blocked(u);
		blockNote.setText("Sosyal medya sitelerinden indirme yapılmaz.");
		blockNote.setVisibility(b ? View.VISIBLE : View.GONE);
		if (b) {
			web.stopLoading();
			found.clear();
			list.removeAllViews();
			updateBar();
		}
		return b;
	}

	/** Sayfadaki <video> etiketlerinden de adres topla (ağda görünmeyenler için). */
	private final Runnable scan = new Runnable() {
		@Override
		public void run() {
			h.postDelayed(this, 2500);
			if (web == null) return;
			web.evaluateJavascript("(function(){var o=[];document.querySelectorAll('video,video source').forEach(function(v){"
					+ "var s=v.currentSrc||v.src||'';if(s&&s.indexOf('http')==0)o.push(s);});return o.join('\\n');})()", r -> {
				if (r == null || r.length() < 3) return;
				String s = r.substring(1, r.length() - 1).replace("\\n", "\n").replace("\\/", "/");
				for (String u : s.split("\n")) if (u.startsWith("http")) candidate(u, pageUrl);
			});
		}
	};

	private final Set<String> hlsHint = new HashSet<>();

	/** Çerçevelerdeki dinleyiciden gelen video / akış adresleri. */
	final class Bridge {
		@android.webkit.JavascriptInterface
		public void media(String u, String ref, int hls) {
			if (u == null || !u.startsWith("http")) return;
			if (hls == 1) {
				synchronized (hlsHint) {
					hlsHint.add(u);
				}
			}
			if (SUB.matcher(u).find()) return;
			if (NOT_MEDIA.matcher(u).find() && !u.toLowerCase(Locale.ROOT).contains("m3u8")) return;
			h.post(() -> candidate(u, ref));
		}
	}

	private static final String HOOK_JS = "(function(){if(window.__vi)return;window.__vi=1;"
			+ "var R=function(u,h){try{if(u&&typeof u==='string'&&window.VIBridge){u=new URL(u,location.href).href;VIBridge.media(u,location.href,h?1:0);}}catch(e){}};"
			+ "var C=function(u,t){if(typeof t==='string'&&t.slice(0,7)==='#EXTM3U')R(u,1);};"
			+ "var M=/mpegurl|m3u/i,S=/image|font|css|javascript|html/i;"
			+ "var of=window.fetch;if(of){window.fetch=function(){var a=arguments;return of.apply(this,a).then(function(r){try{"
			+ "var u=r.url||(a[0]&&a[0].url)||a[0];var ct=r.headers.get('content-type')||'';var ln=+(r.headers.get('content-length')||0);"
			+ "if(M.test(ct))R(u,1);else if(/^video\\//i.test(ct))R(u);else if(!S.test(ct)&&ln<2000000){r.clone().text().then(function(t){C(u,t)}).catch(function(){});}"
			+ "}catch(e){}return r;});};}"
			+ "var X=XMLHttpRequest.prototype,oo=X.open,os=X.send;"
			+ "X.open=function(m,u){this.__u=u;return oo.apply(this,arguments);};"
			+ "X.send=function(){var x=this;x.addEventListener('load',function(){try{var u=x.responseURL||x.__u;var ct=x.getResponseHeader('content-type')||'';"
			+ "if(M.test(ct)){R(u,1);return;}if(x.responseType===''||x.responseType==='text')C(u,x.responseText);}catch(e){}});return os.apply(this,arguments);};"
			+ "setInterval(function(){try{document.querySelectorAll('video,source').forEach(function(v){var s=v.currentSrc||v.src;if(s&&s.indexOf('http')===0)R(s);});}catch(e){}},3000);"
			+ "})();";

	private void candidate(String u, String ref) {
		if (Net.blocked(u) || Net.blocked(pageUrl)) return;
		String key = u.replaceAll("[?#].*$", "");
		if (!seen.add(key)) return;
		final String referer = (ref != null && !ref.isEmpty()) ? ref : pageUrl;
		final String cookie = CookieManager.getInstance().getCookie(u);
		final String ua = web.getSettings().getUserAgentString();
		boolean hinted;
		synchronized (hlsHint) {
			hinted = hlsHint.contains(u);
		}
		boolean m3u8 = hinted || u.toLowerCase(Locale.ROOT).contains("m3u8");
		new Thread(() -> {
			Job.Hdr hd = hdr(referer, cookie, ua);
			try {
				if (m3u8) {
					String t = Net.text(u, hd);
					if (!t.startsWith("#EXTM3U")) return;
					if (Hls.isMaster(t)) {
						for (Hls.Variant v : Hls.master(t, u)) {
							Found f = new Found();
							f.url = v.url;
							f.audio = v.audio;
							f.hls = true;
							f.label = v.name;
							f.detail = "Akış (HLS)";
							f.referer = referer;
							add(f, cookie, ua);
						}
					} else {
						Hls.Media md = Hls.media(t, u);
						if (md.segs.isEmpty()) return;
						// Varyantın kendisi zaten listede varsa (ana listeden) tekrar ekleme
						Found f = new Found();
						f.url = u;
						f.hls = true;
						f.label = md.drm ? "Korumalı video" : "Video";
						f.detail = md.drm ? "Kopya korumalı (DRM), indirilemez" : "Akış · " + dur(md.dur);
						f.referer = referer;
						add(f, cookie, ua);
					}
				} else {
					HttpURLConnection c = Net.open(u, hd, "bytes=0-0");
					int code = c.getResponseCode();
					String ct = c.getContentType();
					String cr = c.getHeaderField("Content-Range");
					long len = c.getContentLengthLong();
					c.disconnect();
					if (code >= 400) return;
					if (ct != null && !(ct.startsWith("video/") || ct.contains("octet-stream") || ct.contains("mp4"))) return;
					if (cr != null && cr.contains("/")) {
						try {
							len = Long.parseLong(cr.substring(cr.lastIndexOf('/') + 1).trim());
						} catch (Exception ignore) {
						}
					}
					if (len > 0 && len < 300 * 1024) return; // çok küçük: reklam / önizleme
					Found f = new Found();
					f.url = u;
					f.size = len;
					String ext = u.replaceAll("[?#].*$", "");
					ext = ext.contains(".") ? ext.substring(ext.lastIndexOf('.') + 1).toUpperCase(Locale.ROOT) : "MP4";
					if (ext.length() > 4) ext = "MP4";
					f.label = ext + " video";
					f.detail = Net.size(len);
					f.referer = referer;
					add(f, cookie, ua);
				}
			} catch (Exception ignore) {
			}
		}).start();
	}

	/** Altyazı dosyası yakalandı (.vtt / .srt). */
	private void subtitle(String u, String ref) {
		if (Net.blocked(u)) return;
		for (String[] x : subs) if (x[0].equals(u)) return;
		String low = u.toLowerCase(Locale.ROOT);
		String lang = (low.matches(".*(\\btr\\b|tur|turk|türk|_tr[._]|-tr[._]|/tr/).*")) ? "tr"
				: (low.matches(".*(\\ben\\b|eng|english|_en[._]|-en[._]|/en/).*")) ? "en" : "";
		String ext = low.contains(".srt") ? "srt" : "vtt";
		subs.add(new String[]{u, lang, ext, (ref == null || ref.isEmpty()) ? pageUrl : ref});
		updateBar();
	}

	private static Job.Hdr hdr(String referer, String cookie, String ua) {
		Job.Hdr hd = new Job.Hdr();
		hd.referer = (referer == null) ? "" : referer;
		try {
			Uri r = Uri.parse(hd.referer);
			if (r.getScheme() != null && r.getHost() != null) hd.origin = r.getScheme() + "://" + r.getHost();
		} catch (Exception ignore) {
		}
		hd.cookie = (cookie == null) ? "" : cookie;
		hd.ua = (ua == null) ? "" : ua;
		return hd;
	}

	private static String dur(double s) {
		if (s <= 0) return "";
		int t = (int) s;
		return (t >= 3600) ? String.format(Locale.ROOT, "%d:%02d:%02d", t / 3600, (t / 60) % 60, t % 60)
				: String.format(Locale.ROOT, "%d:%02d", t / 60, t % 60);
	}

	private void add(Found f, String cookie, String ua) {
		h.post(() -> {
			for (Found x : found) if (x.url.equals(f.url)) {
				if (f.audio == null || x.audio != null) return;
				found.remove(x); // ana listeden gelen (sesli) sürüm yerine geçsin
				break;
			}
			found.add(f);
			// Büyükten küçüğe (asıl film genelde en büyüğü; reklamlar küçük)
			found.sort((a, b) -> Long.compare(b.size, a.size));
			list.removeAllViews();
			for (Found x : found) list.addView(row(x, cookie, ua));
			updateBar();
		});
	}

	private View row(Found f, String cookie, String ua) {
		LinearLayout r = new LinearLayout(this);
		r.setGravity(Gravity.CENTER_VERTICAL);
		int p = Ui.dp(this, 10);
		r.setPadding(p, p, p, p);
		r.setBackground(Ui.round(this, Ui.BG, 12));
		LinearLayout tx = new LinearLayout(this);
		tx.setOrientation(LinearLayout.VERTICAL);
		tx.addView(Ui.text(this, f.label, 16, Ui.TEXT, true));
		TextView d = Ui.text(this, f.detail, 13, Ui.DIM, false);
		tx.addView(d);
		r.addView(tx, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
		boolean drm = f.detail.contains("DRM");
		TextView dl = Ui.button(this, drm ? "Olmaz" : "İndir", drm ? Ui.LINE : Ui.GREEN);
		if (!drm) dl.setOnClickListener(v -> ask(f, cookie, ua));
		r.addView(dl);
		LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
		lp.topMargin = Ui.dp(this, 8);
		r.setLayoutParams(lp);
		return r;
	}

	private void updateBar() {
		int n = 0;
		for (Found f : found) if (!f.detail.contains("DRM")) n++;
		if (found.isEmpty()) {
			bar.setText("Videoyu oynatın, burada \"İndir\" çıkacak");
			bar.setBackgroundColor(Ui.CARD);
			listBox.setVisibility(View.GONE);
		} else {
			bar.setText("⬇  " + n + " video bulundu" + (subs.isEmpty() ? "" : " · " + subs.size() + " altyazı") + " · indirmek için dokunun");
			bar.setBackgroundColor(n > 0 ? 0xFF15803D : Ui.CARD);
			if (listBox.getVisibility() != View.VISIBLE) listBox.setVisibility(View.VISIBLE);
		}
	}

	private void ask(Found f, String cookie, String ua) {
		EditText name = new EditText(this);
		name.setSingleLine(true);
		String t = (pageTitle == null || pageTitle.isEmpty() || pageTitle.startsWith("http")) ? "video" : pageTitle;
		if (f.hls && f.label.endsWith("p")) t = t + " " + f.label;
		name.setText(Net.safeName(t));
		LinearLayout box = new LinearLayout(this);
		box.setOrientation(LinearLayout.VERTICAL);
		int pd = Ui.dp(this, 20);
		box.setPadding(pd, Ui.dp(this, 8), pd, 0);
		box.addView(name);
		android.widget.CheckBox withSubs = new android.widget.CheckBox(this);
		withSubs.setText("Altyazıyı da indir (" + subs.size() + ")");
		withSubs.setChecked(Prefs.subs(this));
		if (!subs.isEmpty()) box.addView(withSubs);
		new AlertDialog.Builder(this)
				.setTitle("Dosya adı")
				.setView(box)
				.setPositiveButton("İndir", (dlg, w) -> {
					Job j = new Job();
					j.url = f.url;
					j.hls = f.hls;
					j.audio = (f.audio == null) ? "" : f.audio;
					j.title = Net.safeName(name.getText().toString());
					j.ext = f.hls ? "mp4" : f.label.split(" ")[0].toLowerCase(Locale.ROOT);
					j.hdr = hdr(f.referer, cookie, ua);
					DownloadService.add(this, j);
					int ns = 0;
					if (withSubs.isChecked()) for (String[] sb : subs) {
						Job sj = new Job();
						sj.url = sb[0];
						sj.ext = sb[2];
						// Oynatıcılar aynı adlı altyazıyı kendiliğinden açar: "Film.tr.srt"
						String tag = sb[1].isEmpty() ? ((subs.size() > 1) ? String.valueOf(++ns) : "") : sb[1];
						sj.title = j.title + (tag.isEmpty() ? "" : "." + tag);
						sj.hdr = hdr(sb[3], CookieManager.getInstance().getCookie(sb[0]), ua);
						sj.sub = true;
						DownloadService.add(this, sj);
					}
					Toast.makeText(this, "İndirme başladı: " + j.title, Toast.LENGTH_SHORT).show();
				})
				.setNegativeButton("Vazgeç", null)
				.show();
	}

	@Override
	public boolean onKeyDown(int code, KeyEvent e) {
		if (code == KeyEvent.KEYCODE_BACK) {
			if (fullView != null) {
				web.getWebChromeClient().onHideCustomView();
				return true;
			}
			if (web.canGoBack()) {
				web.goBack();
				return true;
			}
		}
		return super.onKeyDown(code, e);
	}

	private LinearLayout dlBox;

	/** Saniyede bir: inen / sıradaki videoları başlık, yüzde ve hızla göster. */
	private final Runnable dlTick = new Runnable() {
		@Override
		public void run() {
			if (dlBox == null) return;
			List<Job> act = new ArrayList<>();
			synchronized (Job.ALL) {
				for (Job j : Job.ALL)
					if (!j.sub && (j.state == Job.RUNNING || j.state == Job.QUEUED)) act.add(j);
			}
			if (act.isEmpty()) {
				dlBox.setVisibility(View.GONE);
			} else {
				while (dlBox.getChildCount() > act.size()) dlBox.removeViewAt(dlBox.getChildCount() - 1);
				for (int i = 0; i < act.size(); i++) {
					if (i >= 3) break; // en çok 3 satır
					View r = (i < dlBox.getChildCount()) ? dlBox.getChildAt(i) : null;
					if (r == null) {
						r = dlRow();
						dlBox.addView(r);
					}
					Job j = act.get(i);
					long tot = Math.max(j.total, j.done);
					int pm = (j.hls && j.segs > 0) ? j.segsDone * 1000 / j.segs : (tot > 0 ? (int) (j.done * 1000 / tot) : 0);
					((TextView) r.findViewWithTag("t")).setText(j.title);
					((TextView) r.findViewWithTag("p")).setText((j.state == Job.QUEUED) ? "Sırada"
							: (pm / 10) + "% · " + Net.size(j.speed) + "/sn");
					((android.widget.ProgressBar) r.findViewWithTag("b")).setProgress(pm);
				}
				dlBox.setVisibility(View.VISIBLE);
			}
			h.postDelayed(this, 1000);
		}
	};

	private View dlRow() {
		LinearLayout r = new LinearLayout(this);
		r.setOrientation(LinearLayout.VERTICAL);
		r.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 4));
		LinearLayout top = new LinearLayout(this);
		top.setGravity(Gravity.CENTER_VERTICAL);
		TextView t = Ui.text(this, "", 13, Ui.TEXT, true);
		t.setTag("t");
		t.setSingleLine(true);
		t.setEllipsize(android.text.TextUtils.TruncateAt.END);
		top.addView(Ui.text(this, "⬇ ", 13, Ui.ACCENT, true));
		top.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
		TextView pc = Ui.text(this, "", 12, Ui.ACCENT, true);
		pc.setTag("p");
		pc.setPadding(Ui.dp(this, 8), 0, 0, 0);
		top.addView(pc);
		r.addView(top);
		android.widget.ProgressBar pb = new android.widget.ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
		pb.setMax(1000);
		pb.setTag("b");
		pb.setProgressDrawable(Ui.bar(this, Ui.ACCENT));
		LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 5));
		lp.topMargin = Ui.dp(this, 4);
		r.addView(pb, lp);
		return r;
	}

	@Override
	protected void onDestroy() {
		h.removeCallbacksAndMessages(null);
		if (web != null) {
			web.stopLoading();
			web.destroy();
			web = null;
		}
		super.onDestroy();
	}
}
