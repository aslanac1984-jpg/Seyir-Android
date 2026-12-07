package me.aap.fermata.addon.web;

import static me.aap.utils.ui.activity.ActivityListener.FRAGMENT_CONTENT_CHANGED;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.view.View;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;

import androidx.annotation.NonNull;
import androidx.webkit.WebResourceErrorCompat;
import androidx.webkit.WebViewClientCompat;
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

	// ---- Seyir: ana sayfadan Web / YouTube Muzik / Haritalar acilinca
	// onceki sayfa gorunmesin; yeni sayfa gelene kadar tarayici gizli kalir. ----
	private static String seyirHost;
	private static String seyirPath;
	private static boolean seyirClearHistory;
	private static boolean seyirStarted;

	public static void seyirHideUntilLoaded(View root, String url) {
		Uri u = Uri.parse(url);
		seyirHost = trimWww(u.getHost());
		String path = u.getPath();
		seyirPath = (path == null) ? "" : (path.endsWith("/") ? path.substring(0, path.length() - 1) : path);
		seyirClearHistory = true;
		seyirStarted = false;
		if (root == null) return;
		View v = root.findViewById(R.id.browserWebView);
		if (!(v instanceof WebView wv)) return;
		wv.setVisibility(View.INVISIBLE);
		wv.removeCallbacks(SEYIR_SHOW);
		SEYIR_SHOW.view = wv;
		wv.postDelayed(SEYIR_SHOW, 7000); // ne olursa olsun 7 sn sonra goster
	}

	private static final ShowTask SEYIR_SHOW = new ShowTask();

	private static final class ShowTask implements Runnable {
		WebView view;

		@Override
		public void run() {
			WebView v = view;
			view = null;
			if (v != null) v.setVisibility(View.VISIBLE);
		}
	}

	private static String trimWww(String h) {
		if (h == null) return "";
		h = h.toLowerCase();
		return h.startsWith("www.") ? h.substring(4) : h;
	}

	private static boolean isSeyirTarget(String url) {
		if ((seyirHost == null) || (url == null)) return false;
		Uri u = Uri.parse(url);
		String h = trimWww(u.getHost());
		if (!h.equals(seyirHost) && !h.endsWith("." + seyirHost)) return false;
		String p = u.getPath();
		return seyirPath.isEmpty() || ((p != null) && p.startsWith(seyirPath));
	}

	private static void seyirPageReady(WebView view, String url, boolean finished) {
		if (!seyirStarted || !isSeyirTarget(url)) return;
		if (view.getVisibility() != View.VISIBLE) {
			view.removeCallbacks(SEYIR_SHOW);
			SEYIR_SHOW.view = null;
			view.setVisibility(View.VISIBLE);
		}
		if (finished && seyirClearHistory) {
			// Geri tusu eski siteye (ornegin Haritalar -> YouTube Muzik) donmesin
			seyirClearHistory = false;
			view.clearHistory();
		}
	}

	@Override
	public void onPageStarted(WebView view, String url, Bitmap favicon) {
		// Seyir: kayitli son adres intent:// gibi acilamayan bir adresse, web surumune don
		if (isExternalUrl(url)) {
			view.stopLoading();
			recoverFrom(view, url);
			return;
		}
		if (isSeyirTarget(url)) seyirStarted = true;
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
		seyirPageReady(view, url, true);
		((FermataWebView) view).hideKeyboard();
		v.pageLoaded(url);
		f.onSuccess(a -> a.fireBroadcastEvent(FRAGMENT_CONTENT_CHANGED));
	}

	@Override
	public void doUpdateVisitedHistory(WebView view, String url, boolean isReload) {
		super.doUpdateVisitedHistory(view, url, isReload);
		seyirPageReady(view, url, false);
		((FermataWebView) view).urlChanged(url);
	}

	@Override
	public boolean shouldOverrideUrlLoading(@NonNull WebView view,
																					@NonNull WebResourceRequest request) {
		// Seyir: intent://, tel:, market: gibi adresleri uygulamada ac
		String scheme = request.getUrl().getScheme();
		if (scheme != null && !scheme.equals("http") && !scheme.equals("https")) {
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
		String target = (fb != null && !isExternalUrl(fb)) ? fb : "https://www.google.com/maps";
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
}
