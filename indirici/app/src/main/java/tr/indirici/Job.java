package tr.indirici;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/** Bir indirme: ne, nereden, ne kadarı indi. Uygulama kapansa da kaldığı yerden sürsün diye diske yazılır. */
final class Job {
	static final int QUEUED = 0, RUNNING = 1, PAUSED = 2, DONE = 3, ERROR = 4;

	static final class Hdr {
		String referer = "", origin = "", cookie = "", ua = "";

		JSONObject json() throws Exception {
			return new JSONObject().put("r", referer).put("o", origin).put("c", cookie).put("u", ua);
		}

		static Hdr of(JSONObject o) {
			Hdr h = new Hdr();
			if (o != null) {
				h.referer = o.optString("r");
				h.origin = o.optString("o");
				h.cookie = o.optString("c");
				h.ua = o.optString("u");
			}
			return h;
		}
	}

	long id;
	String url = "", title = "", ext = "mp4", audio = "";
	boolean hls, sub;
	Hdr hdr = new Hdr();
	volatile int state = QUEUED;
	volatile long total, done;
	volatile long speed; // bayt/sn
	String err = "", outUri = "", outName = "", note = "";
	int tries;
	long startAt; // gece indirme: bu andan önce başlamasın
	/** Doğrudan dosya: parçalar [başlangıç, bitiş, şimdiki konum]. */
	long[][] parts = new long[0][];
	/** HLS: parça sayısı ve biten parça sayısı. */
	int segs, segsDone;

	File dir(Context c) {
		File d = new File(c.getFilesDir(), "jobs/" + id);
		d.mkdirs();
		return d;
	}

	JSONObject json() throws Exception {
		JSONObject o = new JSONObject();
		o.put("id", id).put("url", url).put("title", title).put("ext", ext).put("hls", hls).put("sub", sub).put("audio", audio).put("hdr", hdr.json())
				.put("state", (state == RUNNING) ? QUEUED : state).put("total", total).put("done", done).put("err", err)
				.put("note", note).put("startAt", startAt).put("outUri", outUri).put("outName", outName).put("segs", segs).put("segsDone", segsDone);
		JSONArray pa = new JSONArray();
		synchronized (this) {
			for (long[] p : parts) pa.put(new JSONArray().put(p[0]).put(p[1]).put(p[2]));
		}
		o.put("parts", pa);
		return o;
	}

	static Job of(JSONObject o) {
		Job j = new Job();
		j.id = o.optLong("id");
		j.url = o.optString("url");
		j.title = o.optString("title");
		j.ext = o.optString("ext", "mp4");
		j.hls = o.optBoolean("hls");
		j.sub = o.optBoolean("sub");
		j.audio = o.optString("audio");
		j.hdr = Hdr.of(o.optJSONObject("hdr"));
		j.state = o.optInt("state");
		j.total = o.optLong("total");
		j.done = o.optLong("done");
		j.err = o.optString("err");
		j.outUri = o.optString("outUri");
		j.note = o.optString("note");
		j.startAt = o.optLong("startAt");
		j.outName = o.optString("outName");
		j.segs = o.optInt("segs");
		j.segsDone = o.optInt("segsDone");
		JSONArray pa = o.optJSONArray("parts");
		if (pa != null) {
			j.parts = new long[pa.length()][];
			for (int i = 0; i < pa.length(); i++) {
				JSONArray p = pa.optJSONArray(i);
				j.parts[i] = new long[]{p.optLong(0), p.optLong(1), p.optLong(2)};
			}
		}
		return j;
	}

	// ---- Liste ----
	static final List<Job> ALL = new ArrayList<>();
	private static boolean loaded;

	static synchronized void load(Context c) {
		if (loaded) return;
		loaded = true;
		final Context app = c.getApplicationContext();
		final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
		Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
			try (java.io.PrintWriter w = new java.io.PrintWriter(new File(app.getFilesDir(), "crash.txt"))) {
				e.printStackTrace(w);
			} catch (Exception ignore) {
			}
			if (prev != null) prev.uncaughtException(t, e);
		});
		try {
			File f = new File(c.getFilesDir(), "jobs.json");
			if (!f.exists()) return;
			JSONArray a = new JSONArray(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8));
			synchronized (ALL) {
				for (int i = 0; i < a.length(); i++) ALL.add(of(a.getJSONObject(i)));
			}
		} catch (Exception ignore) {
		}
	}

	static void save(Context c) {
		try {
			JSONArray a = new JSONArray();
			synchronized (ALL) {
				for (Job j : ALL) a.put(j.json());
			}
			File t = new File(c.getFilesDir(), "jobs.tmp");
			try (FileOutputStream o = new FileOutputStream(t)) {
				o.write(a.toString().getBytes(StandardCharsets.UTF_8));
			}
			t.renameTo(new File(c.getFilesDir(), "jobs.json"));
		} catch (Exception ignore) {
		}
	}

	static Job find(long id) {
		synchronized (ALL) {
			for (Job j : ALL) if (j.id == id) return j;
		}
		return null;
	}

	static void deleteDir(File f) {
		File[] l = f.listFiles();
		if (l != null) for (File x : l) deleteDir(x);
		f.delete();
	}
}
