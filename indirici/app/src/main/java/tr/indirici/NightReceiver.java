package tr.indirici;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Gece indirme saati geldi: telefon uyuyor olsa da indirme servisini dürt. */
public class NightReceiver extends BroadcastReceiver {
	static void arm(Context c, long at) {
		try {
			AlarmManager am = c.getSystemService(AlarmManager.class);
			PendingIntent pi = PendingIntent.getBroadcast(c, 7, new Intent(c, NightReceiver.class), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
			am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
		} catch (Exception ignore) {
		}
	}

	@Override
	public void onReceive(Context c, Intent i) {
		DownloadService s = DownloadService.inst;
		if (s != null) s.poke();
		else DownloadService.kick(c);
	}
}
