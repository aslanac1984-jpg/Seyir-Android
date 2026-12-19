package me.aap.fermata.addon.web;

import static me.aap.utils.ui.activity.ActivityListener.FRAGMENT_CONTENT_CHANGED;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;

import java.io.ByteArrayInputStream;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.WeakHashMap;

import androidx.annotation.NonNull;
import androidx.webkit.WebResourceErrorCompat;
import androidx.webkit.WebViewClientCompat;
import androidx.webkit.WebViewCompat;
import androidx.webkit.WebViewFeature;

import me.aap.fermata.addon.web.yt.YoutubeFragment;
import me.aap.fermata.ui.activity.MainActivityDelegate;
import me.aap.utils.async.Completed;
import me.aap.utils.async.FutureSupplier;
import me.aap.utils.async.Promise;
import me.aap.utils.function.BooleanConsumer;
import me.aap.utils.log.Log;

/**
 * @author Andrey Pavlenko
 */
public class FermataWebClient extends WebViewClientCompat {
	BooleanConsumer loading;

	@Override
	public void onPageStarted(WebView view, String url, Bitmap favicon) {
		// Seyir: kayitli son adres intent:// gibi acilamayan bir adresse, web surumune don
		if (isExternalUrl(url)) {
			view.stopLoading();
			recoverFrom(view, url);
			return;
		}
		if (seyirMusicUa(view, url)) return;
		if (isMusic(url)) musicViews.add(view);
		else if ((url != null) && url.startsWith("http")) musicViews.remove(view);
		installAdBlock(view);
		if (loading != null) {
			loading.accept(true);
		} else {
			MainActivityDelegate.getActivityDelegate(view.getContext())
					.onSuccess(a -> a.setContentLoading(new Promise<>()));
		}
		super.onPageStarted(view, url, favicon);
	}

	@Override
	public void onPageFinished(WebView view, String url) {
		FermataWebView v = (FermataWebView) view;
		FutureSupplier<MainActivityDelegate> f =
				MainActivityDelegate.getActivityDelegate(v.getContext());
		f.onSuccess(a -> a.setContentLoading(Completed.completedVoid()));
		// Seyir: acilamayan adresi "son sayfa" olarak kaydetme
		if (isExternalUrl(url)) return;

		if (loading != null) {
			loading.accept(false);
			loading = null;
		}

		super.onPageFinished(view, url);
		if ((url != null) && url.startsWith("http")) lastGood.put(view, url);
		view.evaluateJavascript(AD_JS, null);
		((FermataWebView) view).hideKeyboard();
		v.pageLoaded(url);
		f.onSuccess(a -> a.fireBroadcastEvent(FRAGMENT_CONTENT_CHANGED));
	}

	@Override
	public void doUpdateVisitedHistory(WebView view, String url, boolean isReload) {
		super.doUpdateVisitedHistory(view, url, isReload);
		((FermataWebView) view).urlChanged(url);
	}

	@Override
	public boolean shouldOverrideUrlLoading(@NonNull WebView view,
																					@NonNull WebResourceRequest request) {
		// Seyir: Haritalar'da "Başlat" / "Yol tarifi" navigasyonu web'de yapılamıyor:
		// gerçek Google Haritalar navigasyonunu (Android Auto'da kendi ekranı) aç
		if (me.aap.fermata.ui.fragment.HomeFragment.seyirNav(view, request.getUrl())) return true;
		// Seyir: intent://, tel:, market: gibi adresleri uygulamada ac
		String scheme = request.getUrl().getScheme();
		if (scheme != null && !scheme.equals("http") && !scheme.equals("https")) {
			// Seyir: YouTube Muzik sarkiya dokununca uygulamaya yonlendirmek istiyor: sayfada kal
			if (isMusic(view.getUrl())) return true;
			return openExternal(view, request.getUrl().toString());
		}

		if (isYoutubeUri(request.getUrl())) {
			try {
				MainActivityDelegate a =
						MainActivityDelegate.getActivityDelegate(view.getContext()).peek();
				if (a == null) return false;
				if (!(a.showFragment(me.aap.fermata.R.id.youtube_fragment) instanceof YoutubeFragment f))
					return false;
				f.loadUrl(request.getUrl().toString());
				return true;
			} catch (IllegalArgumentException ex) {
				Log.d(ex);
			}
		}

		return false;
	}

	private static boolean openExternal(WebView view, String url) {
		Context ctx = view.getContext();
		try {
			Intent i = url.startsWith("intent:")
					? Intent.parseUri(url, Intent.URI_INTENT_SCHEME)
					: new Intent(Intent.ACTION_VIEW, Uri.parse(url));
			i.addCategory(Intent.CATEGORY_BROWSABLE);
			i.setComponent(null);
			i.setSelector(null);
			i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
			// Seyir: Haritalar'a giden bağlantı, Haritalar telefonda kapalıyken de açılsın
			if (me.aap.fermata.ui.fragment.HomeFragment.seyirOpenMapsLink(ctx, i)) return true;
			try {
				ctx.startActivity(i);
			} catch (ActivityNotFoundException ex) {
				String fb = i.getStringExtra("browser_fallback_url");
				if (fb != null) view.loadUrl(fb);
			}
		} catch (Exception ex) {
			Log.d(ex);
		}
		return true;
	}

	private static boolean isExternalUrl(String url) {
		if (url == null) return false;
		String scheme = Uri.parse(url).getScheme();
		if (scheme == null) return false;
		scheme = scheme.toLowerCase();
		return !scheme.equals("http") && !scheme.equals("https") && !scheme.equals("about") &&
				!scheme.equals("data") && !scheme.equals("javascript") && !scheme.equals("file") &&
				!scheme.equals("blob");
	}

	private static void recoverFrom(WebView view, String url) {
		String fb = null;
		try {
			if (url.startsWith("intent:")) {
				fb = Intent.parseUri(url, Intent.URI_INTENT_SCHEME).getStringExtra("browser_fallback_url");
			}
		} catch (Exception ex) {
			Log.d(ex);
		}
		// Seyir: geri donulecek adres yoksa bir onceki sayfada kal (eskiden hep Haritalar aciliyordu)
		String prev = lastGood.get(view);
		String target = (fb != null && !isExternalUrl(fb)) ? fb
				: (prev != null) ? prev : "https://www.google.com/maps";
		view.post(() -> view.loadUrl(target));
	}

	public static boolean isYoutubeUri(Uri uri) {
		String host = uri.getHost();
		// Seyir: YouTube Muzik normal tarayicida acilsin, YouTube ekranina yonlendirilmesin
		return ((host != null) && ((host.endsWith("youtube.com") && !host.endsWith("tv.youtube.com") &&
				!host.endsWith("music.youtube.com")) ||
				host.equals("youtu.be")));
	}

	@Override
	public void onReceivedError(@NonNull WebView view, @NonNull WebResourceRequest request,
															@NonNull WebResourceErrorCompat error) {
		if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_RESOURCE_ERROR_GET_DESCRIPTION)) {
			Log.e("Web error received: " + error.getDescription());
		} else {
			Log.e("Web error received");
		}

		if (request.isForMainFrame() && isExternalUrl(request.getUrl().toString())) {
			recoverFrom(view, request.getUrl().toString());
			return;
		}

		super.onReceivedError(view, request, error);
	}

	// ---------------------------------------------------------------------------------------
	// Seyir: reklam engelleyici
	//  1) Bilinen reklam / izleme sunucularına giden istekler boş yanıtla kesilir.
	//  2) YouTube ve YouTube Müzik'te reklam bilgisi sayfaya ulaşmadan silinir, yine de çıkan
	//     reklam atlanır ("Reklamı atla" düğmesine basılır, reklam videosu sona sarılır),
	//     reklam kutuları ve Premium tanıtımları gizlenir.
	//  3) "Yaptığınız değişiklikler kaydedilmemiş olabilir" uyarısı kapatılır; YouTube Müzik
	//     açıkken Web / Haritalar'a geçince sayfa takılı kalmaz.
	// ---------------------------------------------------------------------------------------

	private static final String[] AD_HOSTS = {
			"doubleclick.net", "googlesyndication.com", "googleadservices.com",
			"adservice.google.com", "imasdk.googleapis.com", "googletagservices.com",
			"amazon-adsystem.com", "adnxs.com", "taboola.com", "outbrain.com", "criteo.com",
			"criteo.net", "adsrvr.org", "pubmatic.com", "rubiconproject.com", "openx.net",
			"casalemedia.com", "smartadserver.com", "scorecardresearch.com", "moatads.com",
			"adform.net", "yandexadexchange.net", "an.yandex.ru", "popads.net", "propellerads.com",
			"admatic.com.tr", "adhood.com", "mgid.com", "teads.tv", "33across.com", "sharethrough.com",
			"zedo.com", "adcolony.com", "unityads.unity3d.com", "applovin.com", "inmobi.com"
	};

	private static final String[] AD_YT_PATHS = {
			"/pagead/", "/api/stats/ads", "/get_midroll_", "/ptracking", "/youtubei/v1/log_event",
			"/generate_204?ad", "/api/stats/qoe?adformat"
	};

	// Seyir: her web sayfasinin son duzgun acilan adresi (acilamayan adreste buraya donulur)
	private static final java.util.Map<WebView, String> lastGood = new WeakHashMap<>();

	// Seyir: YouTube Muzik masaustu surumuyle acilir. Telefon surumu sarkiya dokununca
	// "uygulamada ac"a yonlendirip calmiyordu; masaustu surumu sayfanin icinde calar.
	private static final String DESKTOP_UA = "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 "
			+ "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";
	private static final java.util.Map<WebView, String> origUa = new WeakHashMap<>();
	// Seyir: YouTube Muzik acik olan sayfalar. Bunlarda hicbir istek engellenmez: engellenen bir
	// istek yuzunden YouTube sarkiyi ~40. saniyede kesip basa sariyordu. Reklamlar yine sessiz ve hizli gecer.
	private static final java.util.Set<WebView> musicViews =
			java.util.Collections.synchronizedSet(java.util.Collections.newSetFromMap(new WeakHashMap<>()));

	static boolean isMusic(String url) {
		if (url == null) return false;
		String host = Uri.parse(url).getHost();
		return (host != null) && host.endsWith("music.youtube.com");
	}

	// Seyir: tabii de masaustu surumuyle acilir; telefon surumu "izle"ye basinca uygulamayi indirmeye yonlendiriyordu
	static boolean needsDesktop(String url) {
		if (isMusic(url)) return true;
		if (url == null) return false;
		String host = Uri.parse(url).getHost();
		return (host != null) && (host.equals("tabii.com") || host.endsWith(".tabii.com"));
	}

	/** Gerekirse tarayici kimligini degistirip sayfayi yeniden acar; true: yeniden aciliyor. */
	private static boolean seyirMusicUa(WebView v, String url) {
		try {
			if (v.getClass() != FermataWebView.class) return false;
			WebSettings s = v.getSettings();
			String cur = s.getUserAgentString();
			boolean desk = DESKTOP_UA.equals(cur);
			if (needsDesktop(url) && !desk) {
				origUa.put(v, cur);
				s.setUserAgentString(DESKTOP_UA);
			} else if (!needsDesktop(url) && desk && url.startsWith("http")) {
				String o = origUa.remove(v);
				s.setUserAgentString(o);
			} else {
				return false;
			}
			v.stopLoading();
			v.post(() -> v.loadUrl(url));
			return true;
		} catch (Throwable ex) {
			Log.d(ex);
			return false;
		}
	}

	private static final Set<WebView> adInstalled =
			Collections.newSetFromMap(new WeakHashMap<>());

	static final String AD_JS = """
			(function(){
			if (window.__seyirAB) return; window.__seyirAB = 1;
			try {
			  var yt = /(^|\\.)youtube\\.com$/.test(location.hostname);
			  var ael = EventTarget.prototype.addEventListener;
			  EventTarget.prototype.addEventListener = function(t, l, o) {
			    if (t === 'beforeunload') return;
			    if (yt && (t === 'visibilitychange' || t === 'webkitvisibilitychange' || t === 'pagehide')) return;
			    return ael.call(this, t, l, o);
			  };
			  Object.defineProperty(window, 'onbeforeunload', {configurable: true, get: function(){return null;}, set: function(){}});
			} catch (e) {}
			if (!/(^|\\.)youtube\\.com$/.test(location.hostname)) return;
			// Ana sayfaya gecince YouTube "sayfa gizlendi" deyip durdurmasin (kucuk ekranda calsin)
			try {
			  Object.defineProperty(document, 'hidden', {configurable: true, get: function(){return false;}});
			  Object.defineProperty(document, 'visibilityState', {configurable: true, get: function(){return 'visible';}});
			  Object.defineProperty(document, 'webkitHidden', {configurable: true, get: function(){return false;}});
			} catch (e) {}
			// YouTube Muzik: reklam bilgisini cevaptan silmek sarkilari ~40. saniyede durduruyor / atlatiyordu
			// (YouTube reklamsiz cevapta yayini kesiyor). Orada yalnizca reklam sessiz + hizli gecilir.
			var ytm = location.hostname === 'music.youtube.com';
			var KEYS = ytm ? [] : ['adPlacements', 'playerAds', 'adSlots', 'adBreakHeartbeatParams'];
			function strip(o) {
			  try {
			    if (o && typeof o === 'object') {
			      for (var i = 0; i < KEYS.length; i++) if (KEYS[i] in o) delete o[KEYS[i]];
			      if (o.playerResponse) strip(o.playerResponse);
			    }
			  } catch (e) {}
			  return o;
			}
			if (!ytm) {
			try { var jp = JSON.parse; JSON.parse = function() { return strip(jp.apply(this, arguments)); }; } catch (e) {}
			try { var rj = Response.prototype.json; Response.prototype.json = function() { return rj.call(this).then(strip); }; } catch (e) {}
			}
			if (!ytm) try {
			  var ipr = strip(window.ytInitialPlayerResponse);
			  Object.defineProperty(window, 'ytInitialPlayerResponse', {configurable: true,
			    get: function(){return ipr;}, set: function(x){ipr = strip(x);}});
			} catch (e) {}
			var CSS = 'ytd-ad-slot-renderer,ad-slot-renderer,ytm-promoted-sparkles-web-renderer,' +
			  'ytd-promoted-sparkles-web-renderer,ytm-companion-ad-renderer,ytm-promoted-video-renderer,' +
			  'ytd-banner-promo-renderer,#masthead-ad,.ytp-ad-overlay-container,.ytp-ad-image-overlay,' +
			  'ytmusic-mealbar-promo-renderer,ytm-mealbar-promo-renderer,ytd-mealbar-promo-renderer,' +
			  'ytm-statement-banner-renderer,ytd-display-ad-renderer,ytm-in-feed-ad-layout-renderer,' +
			  'ytd-in-feed-ad-layout-renderer,ytm-ad-slot-renderer,ytmusic-statement-banner-renderer' +
			  '{display:none!important}' +
			  // Kacan reklam bir an bile gorunmesin: reklam suresince video saydam
			  '.ad-showing video,.ad-interrupting video,.ytp-ad-player-overlay,.ytp-ad-module{opacity:0!important}' +
			  // Seyir bolunmus ekran: video solda (%62), sayfa / siradaki videolar sagda
			  'html.seyir-split #player-container-id,html.seyir-split .player-container,' +
			  'html.seyir-split ytm-single-column-watch-next-results-renderer ~ #player-container-id' +
			  '{position:fixed!important;left:0!important;top:0!important;width:62vw!important;' +
			  'height:100vh!important;max-height:100vh!important;z-index:9!important;background:#000!important;' +
			  'padding:0!important;margin:0!important}' +
			  'html.seyir-split #player-container-id *,html.seyir-split .player-container .html5-video-player,' +
			  'html.seyir-split .player-container .html5-video-container' +
			  '{max-height:100vh!important}' +
			  'html.seyir-split .html5-video-player,html.seyir-split .html5-video-container,' +
			  'html.seyir-split #player,html.seyir-split .player-size' +
			  '{width:100%!important;height:100%!important;padding:0!important}' +
			  'html.seyir-split video{width:100%!important;height:100%!important;left:0!important;' +
			  'top:0!important;object-fit:contain!important}' +
			  'html.seyir-split body,html.seyir-split ytm-app{margin-left:62vw!important;' +
			  'width:38vw!important;max-width:38vw!important}' +
			  'html.seyir-split ytm-mobile-topbar-renderer,html.seyir-split #header-bar,' +
			  'html.seyir-split ytm-pivot-bar-renderer{left:62vw!important;width:38vw!important}' +
			  'html.seyir-split .player-placeholder,html.seyir-split #player-placeholder{display:none!important}' +
			  // Seyir ana sayfa kucuk ekrani: yalnizca video, tum alani kaplasin
			  'html.seyir-mini #player-container-id,html.seyir-mini .player-container' +
			  '{position:fixed!important;left:0!important;top:0!important;width:100vw!important;' +
			  'height:100vh!important;max-height:100vh!important;z-index:2147483646!important;' +
			  'background:#000!important;padding:0!important;margin:0!important}' +
			  'html.seyir-mini .html5-video-player,html.seyir-mini .html5-video-container,' +
			  'html.seyir-mini #player,html.seyir-mini .player-size' +
			  '{width:100%!important;height:100%!important;max-height:100vh!important;padding:0!important}' +
			  'html.seyir-mini video{width:100%!important;height:100%!important;left:0!important;' +
			  'top:0!important;object-fit:contain!important}' +
			  'html.seyir-mini ytm-mobile-topbar-renderer,html.seyir-mini #header-bar,' +
			  'html.seyir-mini ytm-pivot-bar-renderer,html.seyir-mini .player-controls-content' +
			  '{display:none!important}' +
			  'html.seyir-mini,html.seyir-mini body{overflow:hidden!important}';
			var muted = null;
			function tick() {
			  if (!document.getElementById('seyir-ab') && (document.head || document.documentElement)) {
			    var s = document.createElement('style'); s.id = 'seyir-ab'; s.textContent = CSS;
			    (document.head || document.documentElement).appendChild(s);
			  }
			  var btns = document.querySelectorAll('.ytp-ad-skip-button,.ytp-ad-skip-button-modern,' +
			    '.ytp-skip-ad-button,.ytm-ad-skip-button,button[id^="skip-button"]');
			  for (var i = 0; i < btns.length; i++) { try { btns[i].click(); } catch (e) {} }
			  var ad = document.querySelector('.ad-showing,.ad-interrupting');
			  if (ad) {
			    var v = ad.querySelector('video') || document.querySelector('video');
			    if (v) {
			      if (muted === null) { muted = v; }
			      // YouTube Muzik: reklam normal hizda (sessiz) oynasin; hizlandirilinca YouTube sarkiyi ~40. saniyede kesiyordu
			      v.muted = true; try { v.playbackRate = ytm ? 1 : 16; } catch (e) {}
			      // YouTube Muzik'te reklamin sonuna atlamak oynaticiyi kilitliyordu: orada yalnizca hizli + sessiz
			      if (!ytm && isFinite(v.duration) && v.duration > 0 && v.currentTime < v.duration - 0.2) v.currentTime = v.duration;
			      if (ytm && v.paused && !v.ended) { try { v.play(); } catch (e) {} }
			    }
			  } else if (muted) {
			    try { muted.muted = false; muted.playbackRate = 1; } catch (e) {}
			    muted = null;
			  }
			}
			setInterval(tick, 150);
			try { document.addEventListener('playing', tick, true); document.addEventListener('loadedmetadata', tick, true); } catch (e) {}
			})();
			""";

	static void installAdBlock(WebView view) {
		try {
			if (!adInstalled.add(view)) return;
			if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
				Set<String> all = new HashSet<>();
				all.add("*");
				WebViewCompat.addDocumentStartJavaScript(view, AD_JS, all);
			}
		} catch (Throwable ex) {
			Log.d(ex);
		}
		view.evaluateJavascript(AD_JS, null);
	}

	private static boolean isAdRequest(Uri u) {
		String host = u.getHost();
		if (host == null) return false;
		host = host.toLowerCase();
		for (String h : AD_HOSTS) {
			if (host.equals(h) || host.endsWith("." + h)) return true;
		}
		if (host.endsWith("youtube.com")) {
			String rest = u.getEncodedPath();
			String q = u.getEncodedQuery();
			if (q != null) rest = rest + "?" + q;
			if (rest != null) for (String p : AD_YT_PATHS) if (rest.contains(p)) return true;
		}
		return false;
	}

	/**
	 * YouTube Muzik'in kendi istatistik / izleme istekleri engellenmez: engellenince YouTube
	 * sarkiyi bir sure sonra durduruyordu. Reklam sunuculari (doubleclick vb.) yine engellenir.
	 */
	private static boolean musicTracking(WebResourceRequest r) {
		try {
			String host = r.getUrl().getHost();
			if ((host == null) || !host.toLowerCase().endsWith("youtube.com")) return false;
			if (host.toLowerCase().startsWith("music.")) return true;
			java.util.Map<String, String> h = r.getRequestHeaders();
			if (h == null) return false;
			for (java.util.Map.Entry<String, String> e : h.entrySet()) {
				if ("referer".equalsIgnoreCase(e.getKey()) && (e.getValue() != null)
						&& e.getValue().contains("music.youtube.com")) return true;
			}
		} catch (Throwable ignore) {
		}
		return false;
	}

	@Override
	public WebResourceResponse shouldInterceptRequest(@NonNull WebView view,
																										@NonNull WebResourceRequest request) {
		try {
			if (!request.isForMainFrame() && !musicViews.contains(view) && isAdRequest(request.getUrl())
					&& !musicTracking(request)) {
				return new WebResourceResponse("text/plain", "utf-8",
						new ByteArrayInputStream(new byte[0]));
			}
		} catch (Throwable ex) {
			Log.d(ex);
		}
		return super.shouldInterceptRequest(view, request);
	}
}
