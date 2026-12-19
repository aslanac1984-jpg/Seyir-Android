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
			int n = (!ranges || total <= 0) ? 1 : (total > 64L << 20) ? 8 : (total > 8L << 20) ? 4 : 1;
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
			text = Net.text(j.url, j.hdr);
		}
		Hls.Media m = Hls.media(text, j.url);
		if (m.drm) throw new Exception("Bu video kopya korumalı (DRM), indirilemez");
		if (m.segs.isEmpty()) throw new Exception("Video parçası bulunamadı");
		final File dir = j.dir(ctx);
		final int n = m.segs.size();
		j.segs = n;
		if (m.mapUri != null) j.ext = "mp4";
		// Daha önce inenleri say
		int have = 0;
		long bytes = 0;
		for (int i = 0; i < n; i++) {
			File f = new File(dir, "s" + i);
			if (f.exists()) {
				have++;
				bytes += f.length();
			}
		}
		j.segsDone = have;
		j.done = bytes;
		doneBytes = bytes;
		if (j.segsDone > 0) j.total = j.done * n / j.segsDone;
		final AtomicInteger next = new AtomicInteger(0);
		final Exception[] fail = new Exception[1];
		Thread[] ts = new Thread[Math.min(6, n)];
		for (int t = 0; t < ts.length; t++) {
			ts[t] = new Thread(() -> {
				try {
					int i;
					while ((i = next.getAndIncrement()) < n) {
						check();
						File f = new File(dir, "s" + i);
						if (f.exists()) continue;
						File tmp = new File(dir, "s" + i + ".part");
						long len = seg(m.segs.get(i), tmp);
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
		File all = new File(dir, (m.mapUri != null) ? "all.mp4" : "all.ts");
		try (OutputStream o = new FileOutputStream(all)) {
			if (m.mapUri != null) o.write(get(m.mapUri, (m.mapLen > 0) ? ("bytes=" + m.mapOff + "-" + (m.mapOff + m.mapLen - 1)) : null));
			byte[] b = new byte[65536];
			for (int i = 0; i < n; i++) {
				check();
				try (InputStream in = new FileInputStream(new File(dir, "s" + i))) {
					int r;
					while ((r = in.read(b)) > 0) o.write(b, 0, r);
				}
			}
		}
		for (int i = 0; i < n; i++) new File(dir, "s" + i).delete();
		if (m.mapUri == null) {
			File mp4 = new File(dir, "out.mp4");
			if (remux(all, mp4)) {
				all.delete();
				finish(mp4, "mp4");
			} else {
				mp4.delete();
				finish(all, "ts");
			}
		} else finish(all, "mp4");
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

	/** TS dosyasını MP4'e çevir (yeniden sıkıştırmadan, saniyeler sürer). */
	static boolean remux(File in, File out) {
		MediaExtractor ex = new MediaExtractor();
		MediaMuxer mx = null;
		boolean started = false;
		try {
			ex.setDataSource(in.getPath());
			int n = ex.getTrackCount();
			int[] map = new int[n];
			mx = new MediaMuxer(out.getPath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
			int maxIn = 4 << 20, added = 0;
			for (int i = 0; i < n; i++) {
				map[i] = -1;
				MediaFormat f = ex.getTrackFormat(i);
				String mime = f.getString(MediaFormat.KEY_MIME);
				if (mime == null || !(mime.startsWith("video/") || mime.startsWith("audio/"))) continue;
				try {
					map[i] = mx.addTrack(f);
					ex.selectTrack(i);
					added++;
					if (f.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) maxIn = Math.max(maxIn, f.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE));
				} catch (Exception ignore) {
				}
			}
			if (added == 0) return false;
			mx.start();
			started = true;
			ByteBuffer buf = ByteBuffer.allocate(maxIn);
			MediaCodec.BufferInfo bi = new MediaCodec.BufferInfo();
			long[] last = new long[n];
			java.util.Arrays.fill(last, -1);
			while (true) {
				int t = ex.getSampleTrackIndex();
				if (t < 0) break;
				int sz = ex.readSampleData(buf, 0);
				if (sz < 0) break;
				long pts = ex.getSampleTime();
				if ((map[t] >= 0) && (pts >= 0) && (pts >= last[t])) {
					bi.set(0, sz, pts, ((ex.getSampleFlags() & MediaExtractor.SAMPLE_FLAG_SYNC) != 0) ? MediaCodec.BUFFER_FLAG_KEY_FRAME : 0);
					mx.writeSampleData(map[t], buf, bi);
					last[t] = pts;
				}
				ex.advance();
			}
			mx.stop();
			started = false;
			return out.length() > 0;
		} catch (Throwable e) {
			return false;
		} finally {
			try {
				if (mx != null) {
					if (started) mx.stop();
					mx.release();
				}
			} catch (Throwable ignore) {
			}
			ex.release();
		}
	}

	// ---------------- İndirilenler klasörüne koy ----------------

	private void finish(File f, String ext) throws Exception {
		String name = Net.safeName(j.title) + "." + ext;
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
			j.outUri = u.toString();
		} else {
			File d = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Video Indirici");
			d.mkdirs();
			File o = new File(d, name);
			try (OutputStream os = new FileOutputStream(o); InputStream in = new FileInputStream(f)) {
				copy(in, os);
			}
			j.outUri = Uri.fromFile(o).toString();
		}
		j.outName = name;
		j.ext = ext;
		Job.deleteDir(j.dir(ctx));
	}

	private void copy(InputStream in, OutputStream o) throws Exception {
		byte[] b = new byte[131072];
		int n;
		while ((n = in.read(b)) > 0) o.write(b, 0, n);
	}
}
