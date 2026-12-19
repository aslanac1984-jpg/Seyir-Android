package tr.indirici;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Locale;

/** Ağ yardımcıları ve sosyal medya engeli. */
final class Net {
	static final String UA = "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Mobile Safari/537.36";

	/** Sosyal medya siteleri ve sunucuları: buralardan indirme yok. */
	private static final String[] BLOCK = {
			"youtube.com", "youtu.be", "youtube-nocookie.com", "googlevideo.com", "ytimg.com",
			"instagram.com", "cdninstagram.com", "facebook.com", "fb.com", "fb.watch", "fbcdn.net", "messenger.com",
			"tiktok.com", "tiktokcdn.com", "tiktokv.com", "byteoversea.com", "ibytedtos.com", "musical.ly",
			"twitter.com", "x.com", "twimg.com", "t.co", "threads.net",
			"snapchat.com", "sc-cdn.net", "pinterest.com", "pinimg.com", "reddit.com", "redd.it", "redditmedia.com",
			"linkedin.com", "licdn.com", "tumblr.com", "twitch.tv", "ttvnw.net", "jtvnw.net",
			"vk.com", "vk.me", "userapi.com", "ok.ru", "telegram.org", "t.me", "whatsapp.com", "whatsapp.net",
			"likee.video", "kwai.com", "kuaishou.com", "bilibili.com", "weibo.com", "douyin.com"};

	static String host(String url) {
		try {
			String h = new URL(url).getHost();
			return (h == null) ? "" : h.toLowerCase(Locale.ROOT);
		} catch (Exception e) {
			return "";
		}
	}

	static boolean blocked(String url) {
		String h = host(url);
		if (h.isEmpty()) return false;
		for (String b : BLOCK) if (h.equals(b) || h.endsWith("." + b)) return true;
		return false;
	}

	static HttpURLConnection open(String url, Job.Hdr h, String range) throws Exception {
		String u = url;
		for (int i = 0; i < 6; i++) {
			HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection();
			c.setInstanceFollowRedirects(false);
			c.setConnectTimeout(15000);
			c.setReadTimeout(25000);
			c.setRequestProperty("User-Agent", (h != null && h.ua != null && !h.ua.isEmpty()) ? h.ua : UA);
			c.setRequestProperty("Accept", "*/*");
			c.setRequestProperty("Accept-Encoding", "identity");
			if (h != null) {
				if (h.referer != null && !h.referer.isEmpty()) c.setRequestProperty("Referer", h.referer);
				if (h.origin != null && !h.origin.isEmpty()) c.setRequestProperty("Origin", h.origin);
				if (h.cookie != null && !h.cookie.isEmpty()) c.setRequestProperty("Cookie", h.cookie);
			}
			if (range != null) c.setRequestProperty("Range", range);
			int code = c.getResponseCode();
			if ((code >= 300) && (code < 400)) {
				String loc = c.getHeaderField("Location");
				c.disconnect();
				if (loc == null) throw new Exception("Yönlendirme hatalı");
				u = new URL(new URL(u), loc).toString();
				continue;
			}
			return c;
		}
		throw new Exception("Çok fazla yönlendirme");
	}

	static String text(String url, Job.Hdr h) throws Exception {
		HttpURLConnection c = open(url, h, null);
		try {
			if (c.getResponseCode() >= 400) throw new Exception("HTTP " + c.getResponseCode());
			try (InputStream in = c.getInputStream()) {
				ByteArrayOutputStream bo = new ByteArrayOutputStream();
				byte[] b = new byte[16384];
				int n;
				while ((n = in.read(b)) > 0) {
					bo.write(b, 0, n);
					if (bo.size() > 8_000_000) break;
				}
				return bo.toString("UTF-8");
			}
		} finally {
			c.disconnect();
		}
	}

	static String abs(String base, String rel) {
		try {
			return new URL(new URL(base), rel.trim()).toString();
		} catch (Exception e) {
			return rel;
		}
	}

	static String size(long b) {
		if (b <= 0) return "?";
		if (b < 1024 * 1024) return String.format(Locale.ROOT, "%.0f KB", b / 1024.0);
		if (b < 1024L * 1024 * 1024) return String.format(Locale.ROOT, "%.1f MB", b / 1048576.0);
		return String.format(Locale.ROOT, "%.2f GB", b / 1073741824.0);
	}

	static String safeName(String s) {
		if (s == null) s = "";
		s = s.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", " ").replaceAll("\\s+", " ").trim();
		if (s.length() > 80) s = s.substring(0, 80).trim();
		return s.isEmpty() ? "video" : s;
	}
}
