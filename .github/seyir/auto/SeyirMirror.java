package me.aap.fermata.auto;

import static android.os.SystemClock.uptimeMillis;

import android.content.Context;
import android.graphics.Point;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.projection.MediaProjection;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.Display;
import android.view.MotionEvent;
import android.view.Surface;
import android.view.WindowManager;

import me.aap.fermata.FermataApplication;
import me.aap.utils.log.Log;

/**
 * Seyir: telefonun ekranını (ör. Google Haritalar navigasyonu) ana sayfadaki bir kartın içinde
 * gösterir. Fermata Mirror'ın ekran paylaşımı (MediaProjection) ve dokunma iletimi altyapısını
 * kullanır; ama telefonu Fermata'nın uygulama başlatıcısına geçirmez, ekranı karartmaz.
 */
public final class SeyirMirror {
	private static MediaProjection mp;
	private static VirtualDisplay vd;
	private static Surface surface;
	private static int sw, sh, sdpi;
	private static boolean starting;
	private static PowerManager.WakeLock wakeLock;
	private static int savedAccel = -1, savedRot = -1;
	private static long downTime;
	private static Runnable onState;

	private SeyirMirror() {
	}

	/** Durum değişince (başladı / durdu) çağrılır. */
	public static void setListener(Runnable r) {
		onState = r;
	}

	public static boolean isRunning() {
		return mp != null;
	}

	public static boolean isStarting() {
		return starting;
	}

	/** Kartın yüzeyi hazır: yansıtmayı buraya çiz, gerekirse ekran paylaşımını başlat. */
	public static void attach(Surface s, int w, int h, int dpi) {
		surface = s;
		sw = Math.max(1, w);
		sh = Math.max(1, h);
		sdpi = Math.max(1, dpi);
		if (vd != null) {
			try {
				vd.setSurface(s);
				vd.resize(sw, sh, sdpi);
				return;
			} catch (Throwable err) {
				Log.d(err);
			}
		}
		if (mp != null) {
			createVd();
			return;
		}
		start();
	}

	public static void detach(Surface s) {
		if (surface != s) return;
		surface = null;
		if (vd != null) {
			try {
				vd.setSurface(null);
			} catch (Throwable ignore) {
			}
		}
	}

	private static void start() {
		if (starting) return;
		starting = true;
		notifyState();
		ProjectionService.start().onCompletion((m, err) -> FermataApplication.get().getHandler().post(() -> {
			starting = false;
			if ((err != null) || (m == null)) {
				if (err != null) Log.e(err, "Seyir: ekran paylaşımı başlatılamadı");
				notifyState();
				return;
			}
			mp = m;
			mp.registerCallback(new MediaProjection.Callback() {
				@Override
				public void onStop() {
					FermataApplication.get().getHandler().post(SeyirMirror::cleanUp);
				}
			}, FermataApplication.get().getHandler());
			createVd();
			keepScreen(true);
			rotate(true);
			notifyState();
		}));
	}

	private static void createVd() {
		if ((mp == null) || (vd != null)) return;
		try {
			vd = mp.createVirtualDisplay("Seyir", sw, sh, sdpi,
					DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY, surface, null, null);
		} catch (Throwable err) {
			Log.e(err, "Seyir: sanal ekran oluşturulamadı");
			stop();
		}
	}

	/** Yansıtmayı bitirir: ekran paylaşımı durur, telefonun dönmesi ve ekranı eski haline gelir. */
	public static void stop() {
		if (mp != null) {
			try {
				mp.stop();
			} catch (Throwable ignore) {
			}
		}
		cleanUp();
	}

	private static void cleanUp() {
		if (vd != null) {
			try {
				vd.release();
			} catch (Throwable ignore) {
			}
			vd = null;
		}
		mp = null;
		starting = false;
		keepScreen(false);
		rotate(false);
		try {
			ProjectionService.stop();
		} catch (Throwable ignore) {
		}
		notifyState();
	}

	private static void notifyState() {
		Runnable r = onState;
		if (r != null) r.run();
	}

	/** Karttaki dokunuşu telefonun ekranına iletir (Erişilebilirlik / Shizuku / root). */
	public static boolean touch(MotionEvent e) {
		if ((mp == null) || (e.getPointerCount() != 1)) return false;
		int act = e.getActionMasked();
		if ((act != MotionEvent.ACTION_DOWN) && (act != MotionEvent.ACTION_MOVE)
				&& (act != MotionEvent.ACTION_UP) && (act != MotionEvent.ACTION_CANCEL)) return false;
		if (act == MotionEvent.ACTION_DOWN) downTime = uptimeMillis();
		Context ctx = FermataApplication.get();
		Display d = ((WindowManager) ctx.getSystemService(Context.WINDOW_SERVICE)).getDefaultDisplay();
		Point size = new Point();
		d.getRealSize(size);
		float dw = size.x, dh = size.y;
		// Telefon ekranı kartın içine en-boy oranı korunarak sığdırılıyor (kenarlarda boşluk)
		float scale = dw / sw, ox = 0f, oy = 0f;
		if (dh / scale <= sh) {
			oy = (sh - dh / scale) / 2f;
		} else {
			scale = dh / sh;
			ox = (sw - dw / scale) / 2f;
		}
		float x = (e.getX() - ox) * scale, y = (e.getY() - oy) * scale;
		if ((x < 0) || (y < 0) || (x > dw) || (y > dh)) {
			if (act != MotionEvent.ACTION_UP) return true;
			x = Math.max(0, Math.min(dw - 1, x));
			y = Math.max(0, Math.min(dh - 1, y));
		}
		if (act == MotionEvent.ACTION_CANCEL) act = MotionEvent.ACTION_UP;
		try {
			return EventDispatcher.get().motionEvent(downTime, uptimeMillis(), act, x, y);
		} catch (Throwable err) {
			Log.d(err);
			return false;
		}
	}

	public static boolean back() {
		try {
			return EventDispatcher.get().back();
		} catch (Throwable err) {
			return false;
		}
	}

	@SuppressWarnings("deprecation")
	private static void keepScreen(boolean on) {
		try {
			if (on) {
				if (wakeLock != null) return;
				var pm = (PowerManager) FermataApplication.get().getSystemService(Context.POWER_SERVICE);
				wakeLock = pm.newWakeLock(PowerManager.SCREEN_DIM_WAKE_LOCK | PowerManager.ACQUIRE_CAUSES_WAKEUP,
						"Seyir:Mirror");
				wakeLock.acquire(12 * 3600000L);
			} else if (wakeLock != null) {
				wakeLock.release();
				wakeLock = null;
			}
		} catch (Throwable ignore) {
		}
	}

	/** Kart yatay: telefonu da yatay çevir (izin varsa), bitince eski haline döndür. */
	private static void rotate(boolean land) {
		try {
			var cr = FermataApplication.get().getContentResolver();
			if (!Settings.System.canWrite(FermataApplication.get())) return;
			if (land) {
				if (savedAccel == -1) {
					savedAccel = Settings.System.getInt(cr, Settings.System.ACCELEROMETER_ROTATION, 1);
					savedRot = Settings.System.getInt(cr, Settings.System.USER_ROTATION, Surface.ROTATION_0);
				}
				Settings.System.putInt(cr, Settings.System.ACCELEROMETER_ROTATION, 0);
				Settings.System.putInt(cr, Settings.System.USER_ROTATION, Surface.ROTATION_90);
			} else if (savedAccel != -1) {
				Settings.System.putInt(cr, Settings.System.USER_ROTATION, (savedRot == -1) ? Surface.ROTATION_0 : savedRot);
				Settings.System.putInt(cr, Settings.System.ACCELEROMETER_ROTATION, savedAccel);
				savedAccel = savedRot = -1;
			}
		} catch (Throwable ignore) {
		}
	}
}
