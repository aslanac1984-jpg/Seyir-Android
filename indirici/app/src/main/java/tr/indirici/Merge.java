package tr.indirici;

import android.content.Context;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import android.net.Uri;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.util.List;

/** Parçalı bölümleri (1. Parça, 2. Parça…) tek videoda birleştirir. */
final class Merge {
	/** Başarılıysa yeni işi döner; olmazsa hata atar. */
	static Job run(Context c, List<Job> parts, String title) throws Exception {
		File dir = new File(c.getCacheDir(), "birlestir");
		Job.deleteDir(dir);
		dir.mkdirs();
		File out = new File(dir, "out.mp4");
		boolean allTs = true;
		for (Job j : parts) if (!"ts".equals(j.ext)) allTs = false;
		String ext;
		if (!allTs && muxConcat(c, parts, out)) {
			ext = "mp4";
		} else if (allTs) {
			// TS dosyaları uç uca eklenince de oynar
			out = new File(dir, "out.ts");
			try (OutputStream o = new FileOutputStream(out)) {
				for (Job j : parts) try (InputStream in = c.getContentResolver().openInputStream(Uri.parse(j.outUri))) {
					Engine.copy(in, o);
				}
			}
			ext = "ts";
		} else {
			throw new Exception("Bu parçalar birleştirilemedi (farklı biçimlerde olabilir)");
		}
		String[] r = Engine.publish(c, out, Net.safeName(title), ext);
		Job.deleteDir(dir);
		Job n = new Job();
		n.id = System.currentTimeMillis();
		n.title = Net.safeName(title);
		n.ext = ext;
		n.state = Job.DONE;
		n.outUri = r[0];
		n.outName = r[1];
		long sum = 0;
		for (Job j : parts) sum += Math.max(j.total, j.done);
		n.total = n.done = sum;
		n.note = parts.size() + " parça birleştirildi";
		return n;
	}

	private static boolean muxConcat(Context c, List<Job> parts, File out) {
		MediaMuxer mx = null;
		boolean started = false;
		try {
			mx = new MediaMuxer(out.getPath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
			int vt = -1, at = -1;
			// İzleri ilk parçadan al
			MediaExtractor e0 = new MediaExtractor();
			e0.setDataSource(c, Uri.parse(parts.get(0).outUri), null);
			for (int i = 0; i < e0.getTrackCount(); i++) {
				MediaFormat f = e0.getTrackFormat(i);
				String m = f.getString(MediaFormat.KEY_MIME);
				if (m == null) continue;
				if (m.startsWith("video/") && vt < 0) vt = mx.addTrack(f);
				else if (m.startsWith("audio/") && at < 0) at = mx.addTrack(f);
			}
			e0.release();
			if (vt < 0 && at < 0) return false;
			mx.start();
			started = true;
			ByteBuffer buf = ByteBuffer.allocate(8 << 20);
			MediaCodec.BufferInfo bi = new MediaCodec.BufferInfo();
			long offset = 0;
			for (Job j : parts) {
				MediaExtractor e = new MediaExtractor();
				e.setDataSource(c, Uri.parse(j.outUri), null);
				int[] map = new int[e.getTrackCount()];
				for (int i = 0; i < map.length; i++) {
					map[i] = -1;
					String m = e.getTrackFormat(i).getString(MediaFormat.KEY_MIME);
					if (m == null) continue;
					if (m.startsWith("video/") && vt >= 0) map[i] = vt;
					else if (m.startsWith("audio/") && at >= 0) map[i] = at;
					if (map[i] >= 0) e.selectTrack(i);
				}
				long first = -1, last = 0;
				while (true) {
					int t = e.getSampleTrackIndex();
					if (t < 0) break;
					int sz = e.readSampleData(buf, 0);
					if (sz < 0) break;
					long pts = e.getSampleTime();
					if (first < 0) first = pts;
					long p = pts - first + offset;
					if (map[t] >= 0 && p >= 0) {
						bi.set(0, sz, p, ((e.getSampleFlags() & MediaExtractor.SAMPLE_FLAG_SYNC) != 0) ? MediaCodec.BUFFER_FLAG_KEY_FRAME : 0);
						mx.writeSampleData(map[t], buf, bi);
					}
					last = Math.max(last, p);
					e.advance();
				}
				e.release();
				offset = last + 40000; // bir kare sonrası
			}
			mx.stop();
			started = false;
			return out.length() > 0;
		} catch (Throwable t) {
			return false;
		} finally {
			try {
				if (mx != null) {
					if (started) mx.stop();
					mx.release();
				}
			} catch (Throwable ignore) {
			}
		}
	}
}
