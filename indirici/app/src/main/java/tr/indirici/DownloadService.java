package tr.indirici;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/** Arka planda indirir; bildirimde ilerleme gösterir. Bağlantı koparsa bekleyip kaldığı yerden sürdürür. */
public class DownloadService extends Service {
	static final String CH = "indir", CH_DONE = "bitti";
	private static final Map<Long, AtomicBoolean> running = new HashMap<>();
	private final Handler h = new Handler(Looper.getMainLooper());
	private PowerManager.WakeLock wl;
	private long lastSave;

	static void kick(Context c) {
		try {
			Intent i = new Intent(c, DownloadService.class);
			if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i);
			else c.startService(i);
		} catch (Throwable ignore) { // arka plandan başlatılamadı: uygulama açılınca sürer
		}
	}

	static void add(Context c, Job j) {
		Job.load(c);
		j.id = System.currentTimeMillis();
		j.state = Job.QUEUED;
		if (Prefs.night(c)) { // gece indirme: seçilen saatte başlasın
			j.startAt = Prefs.nextNight(c);
			j.state = Job.PAUSED;
			j.err = WAIT_NIGHT + Prefs.nightText(c);
			NightReceiver.arm(c, j.startAt);
		}
		synchronized (Job.ALL) {
			Job.ALL.add(0, j);
		}
		Job.save(c);
		kick(c);
	}

	static void pause(Context c, Job j) {
		j.state = Job.PAUSED;
		synchronized (running) {
			AtomicBoolean f = running.get(j.id);
			if (f != null) f.set(true);
		}
		Job.save(c);
	}

	static void resume(Context c, Job j) {
		j.startAt = 0;
		j.state = Job.QUEUED;
		j.err = "";
		j.tries = 0;
		Job.save(c);
		kick(c);
	}

	static void remove(Context c, Job j) {
		pause(c, j);
		synchronized (Job.ALL) {
			Job.ALL.remove(j);
		}
		new Thread(() -> {
			try {
				Thread.sleep(1500);
			} catch (InterruptedException ignore) {
			}
			Job.deleteDir(j.dir(c));
		}).start();
		Job.save(c);
	}

	static volatile DownloadService inst;

	void poke() {
		h.removeCallbacks(tick);
		h.post(tick);
	}

	@Override
	public void onCreate() {
		super.onCreate();
		inst = this;
		NotificationManager nm = getSystemService(NotificationManager.class);
		if (Build.VERSION.SDK_INT >= 26) {
			nm.createNotificationChannel(new NotificationChannel(CH, "İndirmeler", NotificationManager.IMPORTANCE_LOW));
			nm.createNotificationChannel(new NotificationChannel(CH_DONE, "Biten indirmeler", NotificationManager.IMPORTANCE_DEFAULT));
		}
		PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
		wl = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "indirici:dl");
		wl.setReferenceCounted(false);
	}

	@Override
	public int onStartCommand(Intent intent, int flags, int startId) {
		Job.load(this);
		Notification n = progressNote();
		if (Build.VERSION.SDK_INT >= 29) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
		else startForeground(1, n);
		h.removeCallbacks(tick);
		h.post(tick);
		return START_STICKY;
	}

	private long prevDone, prevAt;

	private final Runnable tick = new Runnable() {
		@Override
		public void run() {
			schedule();
			long now = System.currentTimeMillis();
			long sum = 0;
			boolean any = false;
			synchronized (Job.ALL) {
				for (Job j : Job.ALL) {
					if (j.state == Job.RUNNING || j.state == Job.QUEUED || waiting(j)) any = true;
					if (j.state == Job.RUNNING) sum += j.done;
				}
			}
			// Hız: her işin kendi hızı
			synchronized (Job.ALL) {
				for (Job j : Job.ALL) {
					if (j.state != Job.RUNNING) {
						j.speed = 0;
						continue;
					}
					Long p = lastDone.get(j.id);
					if (p != null) j.speed = Math.max(0, (j.done - p));
					lastDone.put(j.id, j.done);
				}
			}
			if (now - lastSave > 3000) {
				lastSave = now;
				Job.save(DownloadService.this);
			}
			// İnen varken telefon uyumasın; yalnız bekliyorsa (gece / Wi-Fi) pil harcamasın
			boolean active = !running.isEmpty();
			if (active && !wl.isHeld()) wl.acquire(6 * 3600 * 1000L);
			else if (!active && wl.isHeld()) wl.release();
			if (!any && running.isEmpty()) {
				Job.save(DownloadService.this);
				stopForeground(true);
				if (wl.isHeld()) wl.release();
				stopSelf();
				return;
			}
			getSystemService(NotificationManager.class).notify(1, progressNote());
			h.postDelayed(this, 1000);
		}
	};
	private final Map<Long, Long> lastDone = new HashMap<>();

	/** Sırada bekleyenleri başlat (aynı anda en çok 2). */
	/** Ölçülmeyen (Wi-Fi gibi) bağlantı var mı? */
	static boolean onWifi(Context c) {
		try {
			android.net.ConnectivityManager cm = c.getSystemService(android.net.ConnectivityManager.class);
			android.net.NetworkCapabilities nc = cm.getNetworkCapabilities(cm.getActiveNetwork());
			return nc != null && (nc.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI)
					|| nc.hasTransport(android.net.NetworkCapabilities.TRANSPORT_ETHERNET));
		} catch (Exception e) {
			return true;
		}
	}

	static final String WAIT_WIFI = "Wi-Fi bekleniyor…";
	static final String WAIT_NIGHT = "Gece başlayacak · ";

	private void schedule() {
		boolean wo = Prefs.wifi(this), wifi = !wo || onWifi(this);
		long now = System.currentTimeMillis();
		synchronized (Job.ALL) {
			for (Job j : Job.ALL) {
				if (j.state == Job.PAUSED && j.err != null && j.err.startsWith(WAIT_NIGHT)) {
					if (now >= j.startAt) {
						j.state = Job.QUEUED;
						j.err = "";
						j.startAt = 0;
					}
					continue;
				}
				if (!wifi && j.state == Job.QUEUED) { // mobil veride bekle
					j.state = Job.PAUSED;
					j.err = WAIT_WIFI;
				} else if (wifi && j.state == Job.PAUSED && WAIT_WIFI.equals(j.err)) {
					j.state = Job.QUEUED;
					j.err = "";
				}
			}
		}
		if (!wifi) { // inen varsa durdur, Wi-Fi gelince kaldığı yerden sürer
			synchronized (running) {
				for (Map.Entry<Long, AtomicBoolean> e : running.entrySet()) {
					Job j = Job.find(e.getKey());
					if (j != null) {
						j.state = Job.PAUSED;
						j.err = WAIT_WIFI;
					}
					e.getValue().set(true);
				}
			}
			return;
		}
		synchronized (running) {
			int busy = running.size();
			synchronized (Job.ALL) {
				int max = Prefs.atOnce(this);
				for (int i = Job.ALL.size() - 1; i >= 0 && busy < max; i--) {
					Job j = Job.ALL.get(i);
					if (j.state != Job.QUEUED || running.containsKey(j.id)) continue;
					start(j);
					busy++;
				}
			}
		}
	}

	private void start(Job j) {
		AtomicBoolean stop = new AtomicBoolean(false);
		running.put(j.id, stop);
		j.state = Job.RUNNING;
		new Thread(() -> {
			String err = null;
			try {
				new Engine(this, j, stop).run();
			} catch (Throwable e) {
				err = (e.getMessage() == null) ? e.toString() : e.getMessage();
			}
			final String fe = err;
			h.post(() -> {
				synchronized (running) {
					running.remove(j.id);
				}
				if (j.state == Job.PAUSED || !Job.ALL.contains(j)) { // kullanıcı durdurdu / sildi
					Job.save(this);
					return;
				}
				if (fe == null) {
					j.state = Job.DONE;
					j.speed = 0;
					doneNote(j);
				} else if (fe.contains("DRM") || fe.contains("izin vermedi") || fe.contains("(403)") || fe.contains("(404)") || fe.contains("(410)")) {
					// Kalıcı hata: link süresi dolmuş olabilir
					j.state = Job.ERROR;
					j.err = fe;
				} else if (++j.tries <= 30) {
					// Geçici hata (internet koptu vb.): biraz bekleyip kaldığı yerden sürdür
					j.state = Job.PAUSED;
					j.err = "Bağlantı bekleniyor… (" + fe + ")";
					h.postDelayed(() -> {
						if (waiting(j)) j.state = Job.QUEUED; // servis açık kalıyor, sıradaki turda başlar
					}, Math.min(60000, 5000L * j.tries));
				} else {
					j.state = Job.ERROR;
					j.err = fe;
				}
				Job.save(this);
			});
		}, "indir-" + j.id).start();
	}

	static boolean waiting(Job j) {
		return j.state == Job.PAUSED && j.err != null
				&& (j.err.startsWith("Bağlantı bekleniyor") || WAIT_WIFI.equals(j.err) || j.err.startsWith(WAIT_NIGHT));
	}

	private Notification progressNote() {
		int cnt = 0;
		long done = 0, total = 0, sp = 0;
		String title = "";
		synchronized (Job.ALL) {
			for (Job j : Job.ALL) {
				if (j.state != Job.RUNNING && j.state != Job.QUEUED) continue;
				cnt++;
				done += j.done;
				total += Math.max(j.total, j.done);
				sp += j.speed;
				if (title.isEmpty()) title = j.title;
			}
		}
		Notification.Builder b = (Build.VERSION.SDK_INT >= 26) ? new Notification.Builder(this, CH) : new Notification.Builder(this);
		b.setSmallIcon(R.drawable.ic_stat).setOngoing(true).setOnlyAlertOnce(true)
				.setContentIntent(PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE));
		if (cnt == 0) {
			String w = "Hazırlanıyor…";
			synchronized (Job.ALL) {
				for (Job j : Job.ALL) if (waiting(j)) w = j.err;
			}
			return b.setContentTitle("Video İndirici").setContentText(w).build();
		}
		int pct = (total > 0) ? (int) (done * 100 / total) : 0;
		b.setContentTitle((cnt > 1) ? cnt + " video iniyor" : title)
				.setContentText("%" + pct + " · " + Net.size(done) + " / " + Net.size(total) + " · " + Net.size(sp) + "/sn")
				.setProgress(100, pct, total <= 0);
		return b.build();
	}

	private void doneNote(Job j) {
		Notification.Builder b = (Build.VERSION.SDK_INT >= 26) ? new Notification.Builder(this, CH_DONE) : new Notification.Builder(this);
		Intent open = new Intent(this, MainActivity.class).putExtra("open", j.id);
		b.setSmallIcon(R.drawable.ic_stat).setAutoCancel(true).setContentTitle("İndirme bitti").setContentText(j.outName)
				.setContentIntent(PendingIntent.getActivity(this, (int) (j.id & 0xffff), open,
						PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
		getSystemService(NotificationManager.class).notify((int) (j.id & 0x7fffffff), b.build());
	}

	@Override
	public void onDestroy() {
		inst = null;
		h.removeCallbacks(tick);
		if (wl != null && wl.isHeld()) wl.release();
		super.onDestroy();
	}

	@Override
	public IBinder onBind(Intent intent) {
		return null;
	}
}
