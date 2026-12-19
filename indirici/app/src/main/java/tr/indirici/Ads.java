package tr.indirici;

import android.webkit.WebResourceResponse;

import java.io.ByteArrayInputStream;

/** Uygulama içi tarayıcı için basit reklam engelleyici: bilinen reklam sunucuları ve bahis afişleri. */
final class Ads {
	private static final String[] HOSTS = {
			"doubleclick.net", "googlesyndication.com", "googleadservices.com", "adservice.google.com", "pagead2.googlesyndication.com",
			"google-analytics.com", "googletagmanager.com", "googletagservices.com", "imasdk.googleapis.com",
			"adnxs.com", "adsrvr.org", "criteo.com", "criteo.net", "pubmatic.com", "rubiconproject.com", "openx.net", "adform.net",
			"smartadserver.com", "casalemedia.com", "teads.tv", "taboola.com", "outbrain.com", "mgid.com", "revcontent.com",
			"popads.net", "popcash.net", "propellerads.com", "propellerclick.com", "onclickads.net", "onclkds.com", "exoclick.com",
			"exdynsrv.com", "juicyads.com", "adsterra.com", "adsterratools.com", "a-ads.com", "hilltopads.net", "clickadu.com",
			"admaven.com", "monetag.com", "trafficjunky.net", "trafficstars.com", "adcash.com", "yllix.com", "bidvertiser.com",
			"ad-maven.com", "highperformanceformat.com", "profitablegatecpm.com", "effectivegatecpm.com", "dolohen.com",
			"adskeeper.com", "adspyglass.com", "zeroredirect1.com", "realsrv.com", "tsyndicate.com", "displayvertising.com",
			"adfox.ru", "an.yandex.ru", "mc.yandex.ru", "yandexadexchange.net", "facebook.net", "connect.facebook.net",
			"hotjar.com", "scorecardresearch.com", "quantserve.com", "amazon-adsystem.com", "moatads.com", "adsafeprotected.com",
			"2mdn.net", "serving-sys.com", "spotxchange.com", "springserve.com", "vidoomy.com", "aniview.com", "admatic.com.tr",
			"ad.admatic.com.tr", "reklamstore.com", "adhood.com", "reklamaction.com", "adgager.com"};

	static boolean isAd(String url) {
		String h = Net.host(url);
		if (h.isEmpty()) return false;
		for (String a : HOSTS) if (h.equals(a) || h.endsWith("." + a)) return true;
		return false;
	}

	static WebResourceResponse empty() {
		return new WebResourceResponse("text/plain", "utf-8", new ByteArrayInputStream(new byte[0]));
	}

	/** Bahis / casino afişlerini ve reklam çerçevelerini gizle (sayfa değiştikçe tekrar çalışır). */
	static final String HIDE_JS = "(function(){if(window.__vdAds)return;window.__vdAds=1;"
			+ "var re=/(bet|bahis|casino|kumar|slot|zlot|bonus|deneme-bonusu|1xbet|rulet)/i;var me=location.hostname;"
			+ "function hide(e){try{e.style.setProperty('display','none','important')}catch(x){}}"
			+ "function run(){document.querySelectorAll('a[href]').forEach(function(a){var h=a.getAttribute('href')||'';"
			+ "var host='';try{host=new URL(h,location.href).hostname}catch(x){}"
			+ "if(host&&host!=me&&(re.test(host)||re.test(h))&&(a.querySelector('img,video,iframe')||a.textContent.length<120)){"
			+ "var p=a;for(var i=0;i<2&&p.parentElement&&p.parentElement.children.length==1;i++)p=p.parentElement;hide(p);}});"
			+ "document.querySelectorAll('iframe').forEach(function(f){var s=f.src||'';if(re.test(s)&&!/player|embed|video/i.test(s))hide(f);});"
			+ "document.querySelectorAll('ins.adsbygoogle,[id^=div-gpt-ad],[class*=reklam],[id*=reklam]').forEach(hide);}"
			+ "run();new MutationObserver(function(){clearTimeout(window.__vdT);window.__vdT=setTimeout(run,400)})"
			+ ".observe(document.documentElement,{childList:true,subtree:true});})()";
}
