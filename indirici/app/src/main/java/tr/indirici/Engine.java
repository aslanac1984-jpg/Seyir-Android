package tr.indirici;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.net.HttpURLConnection;
import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** İndirme motoru: dosyayı parçalara bölüp aynı anda indirir; HLS parçalarını indirip tek videoya birleştirir. */
final class Engine {
	static final class Stop extends Exception {
		Stop() {
			super("durduruldu");
		}
	}

	private final Context ctx;
	private final Job j;
	private final AtomicBoolean stop;

	Engine(Context ctx, Job j, AtomicBoolean stop) {
		this.ctx = ctx.getApplicationContext();
		this.j = j;
		this.stop = stop;
	}

	void run() throws Exception {
		if (j.hls) hls();
		else direct();
	}

	private void check() throws Stop {
		if (stop.get()) throw new Stop();
	}

	// ---------------- Doğrudan dosya (mp4, webm, mkv…) ----------------

	private void direct() throws Exception {
		File data = new File(j.dir(ctx), "data.bin");
		boolean ranges = true;
		if (j.parts.length == 0) {
			// Boyutu ve parça parça indirmeye izin var mı öğren
			HttpURLConnection c = Net.open(j.url, j.hdr, "bytes=0-0");
			int code = c.getResponseCode();
			String cr = c.getHeaderField("Content-Range");
			String ct = c.getContentType();
			c.disconnect();
			if (code >= 400) throw new Exception("Sunucu hata verdi (" + code + ")");
			long total = -1;
			if ((code == 206) && (cr != null) && cr.contains("/")) {
				try {
					total = Long.parseLong(cr.substring(cr.lastIndexOf('/') + 1).trim());
				} catch (Exception ignore) {
				}
			}
			if (total <= 0) {
				ranges = false;
				HttpURLConnection c2 = Net.open(j.url, j.hdr, null);
				total = c2.getContentLengthLong();
				c2.disconnect();
			}
			if ((ct != null) && ct.contains("webm") && j.ext.equals("mp4")) j.ext = "webm";
			j.total = total;
			int cn = Prefs.conns(ctx);
			int n = (!ranges || total <= 0) ? 1 : (total > 64L << 20) ? cn : (total > 8L << 20) ? Math.min(4, cn) : 1;
			long[][] ps = new long[n][];
			if (total <= 0) ps[0] = new long[]{0, -1, 0};
			else {
				long per = total / n;
				for (int i = 0; i < n; i++) {
					long s = i * per, e = (i == n - 1) ? total - 1 : (s + per - 1);
					ps[i] = new long[]{s, e, s};
				}
			}
			synchronized (j) {
				j.parts = ps;
			}
			if (data.exists()) data.delete();
			if (total > 0) try (RandomAccessFile r = new RandomAccessFile(data, "rw")) {
				r.setLength(total);
			}
			Job.save(ctx);
		}
		final boolean single = (j.parts.length == 1) && ((j.parts[0][1] < 0) || !ranges);
		if (single) {
			// Parça desteklemeyen sunucu: baştan tek akış
			j.parts[0][2] = j.parts[0][0];
		}
		long sum = 0;
		for (long[] p : j.parts) sum += p[2] - p[0];
		j.done = sum;
		Thread[] ts = new Thread[j.parts.length];
		final Exception[] fail = new Exception[1];
		for (int i = 0; i < ts.length; i++) {
			final long[] p = j.parts[i];
			ts[i] = new Thread(() -> {
				try {
					part(data, p, single);
				} catch (Throwable e) {
					synchronized (fail) {
						if (fail[0] == null) fail[0] = (e instanceof Exception) ? (Exception) e : new Exception("Bellek yetmedi");
					}
					stop.set(true); // diğer parçalar da dursun, iş yeniden denenecek
				}
			}, "parca");
			ts[i].start();
		}
		for (Thread t : ts) t.join();
		if (fail[0] != null) throw fail[0];
		check();
		finish(data, j.ext);
	}

	private void part(File data, long[] p, boolean single) throws Exception {
		int retry = 0;
		while (true) {
			check();
			if ((p[1] >= 0) && (p[2] > p[1])) return; // bitti
			try (RandomAccessFile raf = new RandomAccessFile(data, "rw")) {
				String range = single ? null : ("bytes=" + p[2] + "-" + p[1]);
				HttpURLConnection c = Net.open(j.url, j.hdr, range);
				int code = c.getResponseCode();
				if (code >= 400) {
					c.disconnect();
					throw new Exception("Sunucu hata verdi (" + code + ")");
				}
				if (!single && code != 206) {
					c.disconnect();
					throw new Exception("Sunucu parça parça indirmeye izin vermedi");
				}
				raf.seek(p[2]);
				try (InputStream in = c.getInputStream()) {
					byte[] b = new byte[65536];
					int n;
					while ((n = in.read(b)) > 0) {
						check();
						long room = (p[1] >= 0) ? (p[1] - p[2] + 1) : n;
						int w = (int) Math.min(n, room);
						raf.write(b, 0, w);
						synchronized (j) {
							p[2] += w;
							j.done += w;
						}
						if ((p[1] >= 0) && (p[2] > p[1])) break;
					}
				} finally {
					c.disconnect();
				}
				if (p[1] < 0) { // boyutu bilinmeyen: akış bitti
					p[1] = p[2] - 1;
					j.total = p[2];
					return;
				}
				if (p[2] > p[1]) return;
				throw new Exception("Bağlantı yarıda kesildi");
			} catch (Stop s) {
				throw s;
			} catch (Exception e) {
				if (single && (p[1] < 0)) throw e;
				if (++retry > 6) throw e;
				Thread.sleep(Math.min(20000, 1500L * retry));
			}
		}
	}

	// ---------------- HLS (m3u8) ----------------

	private final Map<String, byte[]> keys = new HashMap<>();
	private long doneBytes;

	private void hls() throws Exception {
		String text = Net.text(j.url, j.hdr);
		if (Hls.isMaster(text)) { // en iyi kaliteyi seç
			java.util.List<Hls.Variant> vs = Hls.master(text, j.url);
			if (vs.isEmpty()) throw new Exception("Video listesi boş");
			j.url = vs.get(0).url;
			if ((j.audio == null || j.audio.isEmpty()) && vs.get(0).audio != null) j.audio = vs.get(0).audio;
			text = Net.text(j.url, j.hdr);
		}
		Hls.Media m = Hls.media(text, j.url);
		if (m.drm) throw new Exception("Bu video kopya korumalı (DRM), indirilemez");
		if (m.segs.isEmpty()) throw new Exception("Video parçası bulunamadı");
		// Ses ayrı akışta geliyorsa onu da indir
		Hls.Media am = null;
		if (j.audio != null && !j.audio.isEmpty()) {
			am = Hls.media(Net.text(j.audio, j.hdr), j.audio);
			if (am.drm) throw new Exception("Bu video kopya korumalı (DRM), indirilemez");
			if (am.segs.isEmpty()) am = null;
		}
		final File dir = j.dir(ctx);
		final int nv = m.segs.size(), na = (am == null) ? 0 : am.segs.size(), n = nv + na;
		j.segs = n;
		// Daha önce inenleri say
		int have = 0;
		long bytes = 0;
		for (int i = 0; i < n; i++) {
			File f = new File(dir, (i < nv) ? "s" + i : "a" + (i - nv));
			if (f.exists()) {
				have++;
				bytes += f.length();
			}
		}
		j.segsDone = have;
		j.done = bytes;
		doneBytes = bytes;
		if (j.segsDone > 0) j.total = j.done * n / j.segsDone;
		final Hls.Media fam = am;
		final AtomicInteger next = new AtomicInteger(0);
		final Exception[] fail = new Exception[1];
		Thread[] ts = new Thread[Math.min(Math.max(4, Prefs.conns(ctx)), n)];
		for (int t = 0; t < ts.length; t++) {
			ts[t] = new Thread(() -> {
				try {
					int i;
					while ((i = next.getAndIncrement()) < n) {
						check();
						boolean vid = i < nv;
						String name = vid ? "s" + i : "a" + (i - nv);
						File f = new File(dir, name);
						if (f.exists()) continue;
						File tmp = new File(dir, name + ".part");
						long len = seg(vid ? m.segs.get(i) : fam.segs.get(i - nv), tmp);
						tmp.renameTo(f);
						synchronized (j) {
							j.segsDone++;
							doneBytes += len;
							// Tahmin: yalnız biten parçaların ortalamasıyla (yarım parçalar şişirmesin)
							j.total = doneBytes * n / Math.max(1, j.segsDone);
						}
					}
				} catch (Throwable e) {
					synchronized (fail) {
						if (fail[0] == null) fail[0] = (e instanceof Exception) ? (Exception) e : new Exception("Bellek yetmedi");
					}
					stop.set(true);
				}
			}, "hls");
			ts[t].start();
		}
		for (Thread t : ts) t.join();
		if (fail[0] != null) throw fail[0];
		check();
		// Birleştir
		File vfile = join(m, "s", nv, new File(dir, (m.mapUri != null) ? "v.mp4" : "v.ts"));
		File afile = (am == null) ? null : join(am, "a", na, new File(dir, (am.mapUri != null) ? "a.mp4" : audioExt(am)));
		File mp4 = new File(dir, "out.mp4");
		String info = mux(vfile, afile, mp4);
		if (info != null) {
			vfile.delete();
			if (afile != null) afile.delete();
			j.note = info;
			finish(mp4, "mp4");
		} else {
			mp4.delete();
			// MP4'e çevrilemedi (ses biçimi desteklenmiyor olabilir): orijinal hâliyle, sesiyle birlikte kaydet
			if (afile != null) {
				String aext = afile.getName().substring(afile.getName().lastIndexOf('.') + 1);
				j.note = "Ses ayrı dosya olarak kaydedildi (" + aext + ")";
				finishExtra(afile, j.title + ".ses", aext);
			} else j.note = "Orijinal biçimde kaydedildi (.ts), VLC / MX Player ile açın";
			finish(vfile, (m.mapUri != null) ? "mp4" : "ts");
		}
	}

	private static String audioExt(Hls.Media am) {
		String u = am.segs.get(0).url.toLowerCase(java.util.Locale.ROOT).replaceAll("[?#].*$", "");
		return u.endsWith(".aac") ? "a.aac" : u.endsWith(".mp3") ? "a.mp3" : "a.ts";
	}

	/** Parçaları sırayla tek dosyada birleştir (fMP4 ise baş kısmı en öne). */
	private File join(Hls.Media m, String prefix, int count, File out) throws Exception {
		File dir = out.getParentFile();
		try (OutputStream o = new FileOutputStream(out)) {
			if (m.mapUri != null) o.write(get(m.mapUri, (m.mapLen > 0) ? ("bytes=" + m.mapOff + "-" + (m.mapOff + m.mapLen - 1)) : null));
			byte[] b = new byte[65536];
			for (int i = 0; i < count; i++) {
				check();
				try (InputStream in = new FileInputStream(new File(dir, prefix + i))) {
					int r;
					while ((r = in.read(b)) > 0) o.write(b, 0, r);
				}
			}
		}
		for (int i = 0; i < count; i++) new File(dir, prefix + i).delete();
		return out;
	}

	/** Bir HLS parçasını doğrudan dosyaya indir (gerekirse şifresini çöz); belleğe almaz. */
	private long seg(Hls.Seg s, File out) throws Exception {
		int retry = 0;
		while (true) {
			check();
			long got = 0;
			try {
				Cipher ci = null;
				if (s.keyUri != null) {
					byte[] k;
					synchronized (keys) {
						k = keys.get(s.keyUri);
					}
					if (k == null) {
						k = get(s.keyUri, null);
						synchronized (keys) {
							keys.put(s.keyUri, k);
						}
					}
					byte[] iv = s.iv;
					if (iv == null) {
						iv = new byte[16];
						long q = s.seq;
						for (int i = 15; i >= 8; i--) {
							iv[i] = (byte) (q & 0xff);
							q >>= 8;
						}
					}
					ci = Cipher.getInstance("AES/CBC/PKCS5Padding");
					ci.init(Cipher.DECRYPT_MODE, new SecretKeySpec(k, "AES"), new IvParameterSpec(iv));
				}
				String range = (s.brLen > 0) ? ("bytes=" + s.brOff + "-" + (s.brOff + s.brLen - 1)) : null;
				HttpURLConnection c = Net.open(s.url, j.hdr, range);
				try {
					int code = c.getResponseCode();
					if (code >= 400) throw new Exception("Sunucu hata verdi (" + code + ")");
					if (range != null && code != 206) throw new Exception("Sunucu parça parça indirmeye izin vermedi");
					InputStream in = c.getInputStream();
					if (ci != null) in = new javax.crypto.CipherInputStream(in, ci);
					try (InputStream is = in; OutputStream o = new FileOutputStream(out)) {
						byte[] b = new byte[65536];
						int n;
						while ((n = is.read(b)) > 0) {
							check();
							o.write(b, 0, n);
							got += n;
							synchronized (j) {
								j.done += n;
							}
						}
					}
				} finally {
					c.disconnect();
				}
				return got;
			} catch (Stop st) {
				throw st;
			} catch (Exception e) {
				synchronized (j) {
					j.done -= got; // yarım kalan sayılmasın
				}
				if (++retry > 6) throw e;
				Thread.sleep(Math.min(20000, 1500L * retry));
			}
		}
	}

	private byte[] get(String url, String range) throws Exception {
		HttpURLConnection c = Net.open(url, j.hdr, range);
		try {
			int code = c.getResponseCode();
			if (code >= 400) throw new Exception("Sunucu hata verdi (" + code + ")");
			try (InputStream in = c.getInputStream()) {
				ByteArrayOutputStream bo = new ByteArrayOutputStream(Math.max(65536, c.getContentLength()));
				byte[] b = new byte[65536];
				int n;
				while ((n = in.read(b)) > 0) {
					check();
					bo.write(b, 0, n);
				}
				return bo.toByteArray();
			}
		} finally {
			c.disconnect();
		}
	}

	/**
	 * Görüntü (ve varsa ayrı ses) dosyalarını tek MP4'te birleştir, yeniden sıkıştırmadan.
	 * Kareler geldiği sırayla yazılır (B-kareler atılmaz: atılınca video takılıyordu).
	 */
	static String mux(File video, File audio, File out) {
		MediaExtractor[] ex = new MediaExtractor[(audio == null) ? 1 : 2];
		MediaMuxer mx = null;
		boolean started = false;
		try {
			mx = new MediaMuxer(out.getPath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
			int maxIn = 4 << 20, added = 0, srcAudio = 0, addedAudio = 0;
			java.util.List<int[]> maps = new java.util.ArrayList<>();
			for (int k = 0; k < ex.length; k++) {
				ex[k] = new MediaExtractor();
				ex[k].setDataSource((k == 0) ? video.getPath() : audio.getPath());
				int n = ex[k].getTrackCount();
				int[] map = new int[n];
				boolean hasAudioFile = (k == 0) && (audio != null);
				for (int i = 0; i < n; i++) {
					map[i] = -1;
					MediaFormat f = ex[k].getTrackFormat(i);
					String mime = f.getString(MediaFormat.KEY_MIME);
					if (mime == null) continue;
					boolean v = mime.startsWith("video/"), au = mime.startsWith("audio/");
					if (!v && !au) continue;
					if (k == 0 && au && hasAudioFile) continue; // ses ayrı dosyadan gelecek
					if (k == 1 && !au) continue;
					if (au) srcAudio++;
					try {
						map[i] = mx.addTrack(f);
						ex[k].selectTrack(i);
						added++;
						if (au) addedAudio++;
						if (f.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) maxIn = Math.max(maxIn, f.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE));
					} catch (Exception ignore) {
					}
				}
				maps.add(map);
			}
			if (added == 0) return null;
			if (srcAudio > 0 && addedAudio == 0) return null; // ses biçimi MP4'e konamıyor: orijinal hâli kalsın
			mx.start();
			started = true;
			ByteBuffer buf = ByteBuffer.allocate(maxIn);
			MediaCodec.BufferInfo bi = new MediaCodec.BufferInfo();
			long[] base = new long[ex.length];
			java.util.Arrays.fill(base, Long.MIN_VALUE);
			boolean[] done = new boolean[ex.length];
			while (true) {
				// Zamanı en geride olan dosyadan oku (ses ve görüntü iç içe yazılsın)
				int pick = -1;
				long best = Long.MAX_VALUE;
				for (int k = 0; k < ex.length; k++) {
					if (done[k]) continue;
					if (ex[k].getSampleTrackIndex() < 0) {
						done[k] = true;
						continue;
					}
					long t = ex[k].getSampleTime();
					if (base[k] == Long.MIN_VALUE) base[k] = t;
					long rel = (k == 0) ? t : (t - base[1] + base[0]); // ayrı ses görüntünün başına hizalanır
					if (rel < best) {
						best = rel;
						pick = k;
					}
				}
				if (pick < 0) break;
				MediaExtractor e = ex[pick];
				int t = e.getSampleTrackIndex();
				int sz = e.readSampleData(buf, 0);
				if (sz < 0) {
					done[pick] = true;
					continue;
				}
				int dst = maps.get(pick)[t];
				long pts = (pick == 0) ? e.getSampleTime() : (e.getSampleTime() - base[1] + base[0]);
				if (dst >= 0 && pts >= 0) {
					bi.set(0, sz, pts, ((e.getSampleFlags() & MediaExtractor.SAMPLE_FLAG_SYNC) != 0) ? MediaCodec.BUFFER_FLAG_KEY_FRAME : 0);
					try {
						mx.writeSampleData(dst, buf, bi);
					} catch (IllegalArgumentException ignore) { // tek bozuk örnek: atla
					}
				}
				e.advance();
			}
			mx.stop();
			started = false;
			if (out.length() <= 0) return null;
			return (srcAudio == 0) ? "Bu videoda ses bulunamadı" : (audio != null) ? "Ses ayrı akıştan eklendi" : "Sesli";
		} catch (Throwable e) {
			return null;
		} finally {
			try {
				if (mx != null) {
					if (started) mx.stop();
					mx.release();
				}
			} catch (Throwable ignore) {
			}
			for (MediaExtractor e : ex) if (e != null) e.release();
		}
	}

	// ---------------- İndirilenler klasörüne koy ----------------

	private void finish(File f, String ext) throws Exception {
		String[] r = publish(ctx, f, Net.safeName(j.title), ext);
		j.outUri = r[0];
		j.outName = r[1];
		j.ext = ext;
		Job.deleteDir(j.dir(ctx));
	}

	/** Dosyayı İndirilenler/Video Indirici'ye koy; [adres, ad]. */
	static String[] publish(Context ctx, File f, String base, String ext) throws Exception {
		String name = base + "." + ext;
		String mime = ext.equals("srt") ? "application/x-subrip" : ext.equals("vtt") ? "text/vtt" : ext.equals("mp4") ? "video/mp4" : ext.equals("webm") ? "video/webm" : ext.equals("ts") ? "video/mp2t"
				: ext.equals("mkv") ? "video/x-matroska" : "video/*";
		if (Build.VERSION.SDK_INT >= 29) {
			ContentResolver cr = ctx.getContentResolver();
			ContentValues v = new ContentValues();
			v.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
			v.put(MediaStore.MediaColumns.MIME_TYPE, mime);
			v.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Video Indirici");
			v.put(MediaStore.MediaColumns.IS_PENDING, 1);
			Uri u = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
			if (u == null) throw new Exception("İndirilenler klasörüne yazılamadı");
			try (OutputStream o = cr.openOutputStream(u); InputStream in = new FileInputStream(f)) {
				copy(in, o);
			}
			v.clear();
			v.put(MediaStore.MediaColumns.IS_PENDING, 0);
			cr.update(u, v, null, null);
			return new String[]{u.toString(), name};
		} else {
			File d = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Video Indirici");
			d.mkdirs();
			File o = new File(d, name);
			try (OutputStream os = new FileOutputStream(o); InputStream in = new FileInputStream(f)) {
				copy(in, os);
			}
			return new String[]{Uri.fromFile(o).toString(), name};
		}
	}

	/** Ek dosya (ör. ayrı ses) İndirilenler'e. */
	private void finishExtra(File f, String title, String ext) {
		try {
			String name = Net.safeName(title) + "." + ext;
			if (Build.VERSION.SDK_INT >= 29) {
				ContentResolver cr = ctx.getContentResolver();
				ContentValues v = new ContentValues();
				v.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
				v.put(MediaStore.MediaColumns.MIME_TYPE, "audio/*");
				v.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Video Indirici");
				Uri u = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
				if (u != null) try (OutputStream o = cr.openOutputStream(u); InputStream in = new FileInputStream(f)) {
					copy(in, o);
				}
			}
			f.delete();
		} catch (Exception ignore) {
		}
	}

	static void copy(InputStream in, OutputStream o) throws Exception {
		byte[] b = new byte[131072];
		int n;
		while ((n = in.read(b)) > 0) o.write(b, 0, n);
	}
}
