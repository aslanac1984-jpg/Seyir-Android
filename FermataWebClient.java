package me.aap.fermata.addon.web;

import static me.aap.utils.ui.activity.ActivityListener.FRAGMENT_CONTENT_CHANGED;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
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

	@Override
	public void onPageStarted(WebView view, String url, Bitmap favicon) {
		// Seyir: kayitli son adres intent:// gibi acilamayan bir adresse, web surumune don
		if (isExternalUrl(url)) {
			view.stopLoading();
			recoverFrom(view, url);
			return;
		}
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
		if (view.getVisibility() != android.view.View.VISIBLE) view.setVisibility(android.view.View.VISIBLE);
		// Seyir: ana ekrandaki karttan yeni acildiysa eski gecmisi sil
		String reset = System.getProperty("seyir.web.reset");
		if (reset != null) {
			System.clearProperty("seyir.web.reset");
			try {
				if (android.os.SystemClock.elapsedRealtime() - Long.parseLong(reset) < 30000) {
					view.clearHistory();
				}
			} catch (NumberFormatException ignore) {
			}
		}
		((FermataWebView) view).hideKeyboard();
		v.pageLoaded(url);
		f.onSuccess(a -> a.fireBroadcastEvent(FRAGMENT_CONTENT_CHANGED));
	}

	@Override
	public void onPageCommitVisible(@NonNull WebView view, @NonNull String url) {
		super.onPageCommitVisible(view, url);
		// Seyir: yeni sayfa çizilmeye başladı, gizlenen tarayıcıyı göster
		if (view.getVisibility() != android.view.View.VISIBLE) view.setVisibility(android.view.View.VISIBLE);
	}

	@Override
	public void doUpdateVisitedHistory(WebView view, String url, boolean isReload) {
		super.doUpdateVisitedHistory(view, url, isReload);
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
		// Seyir: yedek adres yoksa yalnizca harita adreslerinde Haritalar web'e git;
		// digerlerinde (or. geri tusuyla gelinen) bir onceki sayfaya don.
		String target = (fb != null && !isExternalUrl(fb)) ? fb
				: (url.contains("maps") || url.startsWith("geo:")) ? "https://www.google.com/maps" : null;
		view.post(() -> {
			if (target != null) view.loadUrl(target);
			else if (view.canGoBack()) view.goBack();
		});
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
