package tr.indirici;

import android.app.Activity;
import android.content.SharedPreferences;
import android.media.MediaFormat;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.MediaController;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.VideoView;

import java.io.InputStream;

/** Uygulama içi oynatıcı: kaldığı yerden devam eder, varsa altyazıyı (.vtt) gösterir. */
public class PlayerActivity extends Activity {
	private VideoView vv;
	private String key;
	private final Handler h = new Handler(Looper.getMainLooper());
	private SharedPreferences pos;

	@Override
	protected void onCreate(Bundle b) {
		super.onCreate(b);
		getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
		FrameLayout root = new FrameLayout(this);
		root.setBackgroundColor(0xFF000000);
		vv = new VideoView(this);
		root.addView(vv, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
		TextView title = Ui.text(this, getIntent().getStringExtra("title"), 15, 0xFFFFFFFF, true);
		title.setPadding(Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 14), 0);
		title.setShadowLayer(6, 0, 0, 0xFF000000);
		root.addView(title, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));
		setContentView(root);
		getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
				| View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);

		String u = getIntent().getStringExtra("uri");
		if (u == null) {
			finish();
			return;
		}
		key = u;
		pos = getSharedPreferences("konum", MODE_PRIVATE);
		MediaController mc = new MediaController(this);
		mc.setAnchorView(vv);
		vv.setMediaController(mc);
		vv.setVideoURI(Uri.parse(u));
		String sub = getIntent().getStringExtra("sub");
		if (sub != null) try {
			InputStream in = getContentResolver().openInputStream(Uri.parse(sub));
			vv.addSubtitleSource(in, MediaFormat.createSubtitleFormat("text/vtt", "tr"));
		} catch (Exception ignore) {
		}
		vv.setOnPreparedListener(mp -> {
			int at = pos.getInt(key, 0);
			int dur = vv.getDuration();
			if (at > 10000 && (dur <= 0 || at < dur - 10000)) {
				vv.seekTo(at);
				Toast.makeText(this, "Kaldığı yerden devam ediyor", Toast.LENGTH_SHORT).show();
			}
			vv.start();
			mc.show(3000);
			h.post(save);
		});
		vv.setOnCompletionListener(mp -> {
			pos.edit().remove(key).apply();
			finish();
		});
		vv.setOnErrorListener((mp, w, x) -> {
			Toast.makeText(this, "Bu dosya burada oynatılamadı, başka oynatıcıyla açın (VLC / MX Player)", Toast.LENGTH_LONG).show();
			finish();
			return true;
		});
		root.setOnClickListener(v -> mc.show(3000));
	}

	private final Runnable save = new Runnable() {
		@Override
		public void run() {
			if (vv != null && vv.isPlaying()) pos.edit().putInt(key, vv.getCurrentPosition()).apply();
			h.postDelayed(this, 5000);
		}
	};

	@Override
	protected void onPause() {
		if (vv != null && pos != null && key != null) pos.edit().putInt(key, vv.getCurrentPosition()).apply();
		super.onPause();
	}

	@Override
	protected void onDestroy() {
		h.removeCallbacksAndMessages(null);
		super.onDestroy();
	}
}
