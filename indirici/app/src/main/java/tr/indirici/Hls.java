package tr.indirici;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** HLS (m3u8) listelerini okur: kalite seçenekleri ve parçalar. */
final class Hls {
	static final class Variant {
		String url, name, audio;
		long bw;
		int h;
	}

	static final class Seg {
		String url, keyUri;
		byte[] iv;
		long seq;
		long brLen = -1, brOff = -1; // EXT-X-BYTERANGE: büyük tek dosyanın bir parçası
	}

	static final class Media {
		final List<Seg> segs = new ArrayList<>();
		String mapUri;
		long mapLen = -1, mapOff = -1;
		boolean drm;
		double dur;
	}

	static boolean isMaster(String t) {
		return t.contains("#EXT-X-STREAM-INF");
	}

	private static String attr(String line, String key) {
		Matcher m = Pattern.compile("(?:^|[,:])" + key + "=(\"[^\"]*\"|[^,]*)").matcher(line);
		if (!m.find()) return null;
		String v = m.group(1);
		if (v.startsWith("\"")) v = v.substring(1, v.length() - 1);
		return v;
	}

	static List<Variant> master(String t, String base) {
		List<Variant> out = new ArrayList<>();
		String[] ls = t.split("\\r?\\n");
		// Ayrı ses akışları: grup → adres (varsayılan ya da Türkçe olan tercih)
		java.util.Map<String, String> aud = new java.util.HashMap<>();
		java.util.Map<String, Integer> audScore = new java.util.HashMap<>();
		for (String raw : ls) {
			String l = raw.trim();
			if (!l.startsWith("#EXT-X-MEDIA:") || !"AUDIO".equals(attr(l, "TYPE"))) continue;
			String g = attr(l, "GROUP-ID"), u = attr(l, "URI");
			if (g == null || u == null) continue;
			String lang = attr(l, "LANGUAGE");
			int sc = ("YES".equals(attr(l, "DEFAULT")) ? 2 : 0) + ((lang != null && lang.toLowerCase(Locale.ROOT).startsWith("tr")) ? 3 : 0);
			Integer old = audScore.get(g);
			if (old == null || sc > old) {
				aud.put(g, Net.abs(base, u));
				audScore.put(g, sc);
			}
		}
		for (int i = 0; i < ls.length; i++) {
			String l = ls[i].trim();
			if (!l.startsWith("#EXT-X-STREAM-INF")) continue;
			String u = null;
			for (int k = i + 1; k < ls.length; k++) {
				String n = ls[k].trim();
				if (n.isEmpty() || n.startsWith("#")) continue;
				u = n;
				break;
			}
			if (u == null) continue;
			Variant v = new Variant();
			v.url = Net.abs(base, u);
			try {
				v.bw = Long.parseLong(attr(l, "BANDWIDTH"));
			} catch (Exception ignore) {
			}
			String res = attr(l, "RESOLUTION");
			if (res != null && res.contains("x")) {
				try {
					v.h = Integer.parseInt(res.substring(res.indexOf('x') + 1));
				} catch (Exception ignore) {
				}
			}
			v.name = (v.h > 0) ? v.h + "p" : (v.bw > 0) ? (v.bw / 1000) + " kbps" : "Video";
			String ag = attr(l, "AUDIO");
			if (ag != null) v.audio = aud.get(ag);
			out.add(v);
		}
		out.sort((a, b) -> (a.h != b.h) ? Integer.compare(b.h, a.h) : Long.compare(b.bw, a.bw));
		return out;
	}

	static Media media(String t, String base) {
		Media m = new Media();
		String keyUri = null;
		byte[] iv = null;
		long seq = 0;
		long brLen = -1, brOff = -1;
		java.util.Map<String, Long> lastEnd = new java.util.HashMap<>();
		for (String raw : t.split("\\r?\\n")) {
			String l = raw.trim();
			if (l.isEmpty()) continue;
			if (l.startsWith("#EXT-X-MEDIA-SEQUENCE:")) {
				try {
					seq = Long.parseLong(l.substring(22).trim());
				} catch (Exception ignore) {
				}
			} else if (l.startsWith("#EXT-X-KEY:") || l.startsWith("#EXT-X-SESSION-KEY:")) {
				String method = attr(l, "METHOD");
				String fmt = attr(l, "KEYFORMAT");
				String mu = (method == null) ? "" : method.toUpperCase(Locale.ROOT);
				if (mu.equals("NONE")) {
					keyUri = null;
					iv = null;
				} else if (mu.equals("AES-128") && (fmt == null || fmt.equals("identity"))) {
					String u = attr(l, "URI");
					keyUri = (u == null) ? null : Net.abs(base, u);
					String ivs = attr(l, "IV");
					iv = (ivs == null) ? null : hex(ivs);
				} else {
					m.drm = true; // SAMPLE-AES / Widevine / FairPlay: kopya korumalı
				}
			} else if (l.startsWith("#EXT-X-BYTERANGE:")) {
				String v = l.substring(17).trim();
				try {
					int at = v.indexOf('@');
					brLen = Long.parseLong((at >= 0) ? v.substring(0, at) : v);
					brOff = (at >= 0) ? Long.parseLong(v.substring(at + 1)) : -2; // -2: öncekinin bittiği yer
				} catch (Exception ignore) {
					brLen = -1;
				}
			} else if (l.startsWith("#EXT-X-MAP:")) {
				String u = attr(l, "URI");
				if (u != null) m.mapUri = Net.abs(base, u);
				String br = attr(l, "BYTERANGE");
				if (br != null) try {
					int at = br.indexOf('@');
					m.mapLen = Long.parseLong((at >= 0) ? br.substring(0, at) : br);
					m.mapOff = (at >= 0) ? Long.parseLong(br.substring(at + 1)) : 0;
				} catch (Exception ignore) {
				}
			} else if (l.startsWith("#EXTINF:")) {
				try {
					String d = l.substring(8);
					int c = d.indexOf(',');
					m.dur += Double.parseDouble((c >= 0) ? d.substring(0, c) : d);
				} catch (Exception ignore) {
				}
			} else if (!l.startsWith("#")) {
				Seg s = new Seg();
				s.url = Net.abs(base, l);
				s.keyUri = keyUri;
				s.iv = iv;
				s.seq = seq++;
				if (brLen > 0) {
					s.brLen = brLen;
					Long prev = lastEnd.get(s.url);
					s.brOff = (brOff >= 0) ? brOff : ((prev == null) ? 0 : prev);
					lastEnd.put(s.url, s.brOff + s.brLen);
					brLen = -1;
					brOff = -1;
				}
				m.segs.add(s);
			}
		}
		return m;
	}

	private static byte[] hex(String s) {
		s = s.trim();
		if (s.startsWith("0x") || s.startsWith("0X")) s = s.substring(2);
		while (s.length() < 32) s = "0" + s;
		byte[] b = new byte[16];
		for (int i = 0; i < 16; i++) b[i] = (byte) Integer.parseInt(s.substring(i * 2, i * 2 + 2), 16);
		return b;
	}
}
