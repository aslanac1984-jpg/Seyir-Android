package me.aap.fermata.ui.fragment;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.TextClock;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import me.aap.fermata.R;
import me.aap.fermata.addon.AddonManager;
import me.aap.fermata.addon.FermataAddon;
import me.aap.fermata.addon.FermataFragmentAddon;
import me.aap.fermata.ui.activity.MainActivityDelegate;

/** Seyir Auto ana ekranı: saat, hız ve 3D kartlar. */
public class HomeFragment extends MainActivityFragment implements LocationListener {
	private static final int ACCENT = 0xFF00E5FF;
	private static final String[] NAMES =
			{"TV", "Medya", "YouTube", "Tarayıcı", "Favoriler", "Listeler", "Sesli Asistan", "Ayarlar"};
	private static final String[] ICONS =
			{"📺", "🎵", "▶️", "🌐", "⭐", "📋", "🎤", "⚙️"};
	private static final int[][] COLORS = {
			{0xFF00C6FF, 0xFF0072FF}, {0xFF7F00FF, 0xFFB621FE}, {0xFFFF416C, 0xFFFF4B2B},
			{0xFF11998E, 0xFF38EF7D}, {0xFFF7971E, 0xFFFFB347}, {0xFF4568DC, 0xFFB06AB3},
			{0xFF00B4DB, 0xFF0083B0}, {0xFF485563, 0xFF29323C}};

	private TextView speed;
	private TextView gps;
	private LocationManager lm;

	@Override
	public int getFragmentId() {
		return R.id.home_fragment;
	}

	@Override
	public CharSequence getTitle() {
		return "Seyir Auto";
	}

	@Nullable
	@Override
	public View onCreateView(@NonNull LayoutInflater inf, @Nullable ViewGroup parent,
													 @Nullable Bundle state) {
		Context ctx = inf.getContext();
		var dm = getResources().getDisplayMetrics();
		boolean land = dm.widthPixels > dm.heightPixels;

		LinearLayout root = new LinearLayout(ctx);
		root.setOrientation(LinearLayout.VERTICAL);
		root.setPadding(dp(14), dp(10), dp(14), dp(10));
		root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
				new int[]{0xFF0B111E, 0xFF1A2742}));

		// Üst şerit: saat + tarih solda, hız sağda
		LinearLayout top = new LinearLayout(ctx);
		top.setOrientation(LinearLayout.HORIZONTAL);
		top.setGravity(Gravity.CENTER_VERTICAL);

		LinearLayout left = new LinearLayout(ctx);
		left.setOrientation(LinearLayout.VERTICAL);
		TextClock clock = new TextClock(ctx);
		clock.setFormat24Hour("HH:mm");
		clock.setFormat12Hour("HH:mm");
		clock.setTextSize(40);
		clock.setTypeface(Typeface.DEFAULT_BOLD);
		clock.setTextColor(0xFFFFFFFF);
		TextClock date = new TextClock(ctx);
		date.setFormat24Hour("d MMMM yyyy, EEEE");
		date.setFormat12Hour("d MMMM yyyy, EEEE");
		date.setTextSize(13);
		date.setTextColor(0xFF8FA3C4);
		left.addView(clock);
		left.addView(date);

		LinearLayout right = new LinearLayout(ctx);
		right.setOrientation(LinearLayout.VERTICAL);
		right.setGravity(Gravity.END);
		speed = new TextView(ctx);
		speed.setText("0");
		speed.setTextSize(40);
		speed.setTypeface(Typeface.DEFAULT_BOLD);
		speed.setTextColor(ACCENT);
		speed.setGravity(Gravity.END);
		gps = new TextView(ctx);
		gps.setText("km/s  •  GPS bekleniyor");
		gps.setTextSize(12);
		gps.setTextColor(0xFF8FA3C4);
		gps.setGravity(Gravity.END);
		right.addView(speed);
		right.addView(gps);

		top.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
		top.addView(right, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
		root.addView(top, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
				ViewGroup.LayoutParams.WRAP_CONTENT));

		// Kartlar
		int cols = land ? 4 : 2;
		int rows = (NAMES.length + cols - 1) / cols;
		LinearLayout grid = new LinearLayout(ctx);
		grid.setOrientation(LinearLayout.VERTICAL);
		for (int r = 0; r < rows; r++) {
			LinearLayout row = new LinearLayout(ctx);
			row.setOrientation(LinearLayout.HORIZONTAL);
			for (int c = 0; c < cols; c++) {
				int i = r * cols + c;
				if (i >= NAMES.length) break;
				var lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
				lp.setMargins(dp(7), dp(7), dp(7), dp(7));
				row.addView(createCard(ctx, i), lp);
			}
			grid.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
		}
		root.addView(grid, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
		return root;
	}

	private View createCard(Context ctx, int i) {
		LinearLayout card = new LinearLayout(ctx);
		card.setOrientation(LinearLayout.VERTICAL);
		card.setGravity(Gravity.CENTER);
		GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR, COLORS[i]);
		bg.setCornerRadius(dp(26));
		bg.setStroke(dp(1), 0x55FFFFFF);
		card.setBackground(bg);
		card.setElevation(dp(14));
		card.setCameraDistance(dp(12000));

		TextView icon = new TextView(ctx);
		icon.setText(ICONS[i]);
		icon.setTextSize(38);
		icon.setGravity(Gravity.CENTER);
		TextView name = new TextView(ctx);
		name.setText(NAMES[i]);
		name.setTextSize(17);
		name.setTypeface(Typeface.DEFAULT_BOLD);
		name.setTextColor(0xFFFFFFFF);
		name.setGravity(Gravity.CENTER);
		card.addView(icon);
		card.addView(name);

		card.setOnClickListener(v -> open(i, MainActivityDelegate.get(v.getContext())));
		// 3D dokunma efekti: kart dokunulan noktaya doğru yatar
		card.setOnTouchListener((v, e) -> {
			int a = e.getActionMasked();
			if (a == MotionEvent.ACTION_DOWN || a == MotionEvent.ACTION_MOVE) {
				float nx = (e.getX() / v.getWidth() - 0.5f) * 2f;
				float ny = (e.getY() / v.getHeight() - 0.5f) * 2f;
				v.animate().rotationY(nx * 12f).rotationX(-ny * 12f).scaleX(0.95f).scaleY(0.95f)
						.setDuration(80).start();
			} else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
				v.animate().rotationX(0f).rotationY(0f).scaleX(1f).scaleY(1f).setDuration(160).start();
			}
			return false;
		});
		return card;
	}

	private void open(int i, MainActivityDelegate a) {
		switch (i) {
			case 0 -> openAddon("tv", a);
			case 1 -> a.showFragment(R.id.folders_fragment);
			case 2 -> openAddon("youtube", a);
			case 3 -> openAddon("web", a);
			case 4 -> a.showFragment(R.id.favorites_fragment);
			case 5 -> a.showFragment(R.id.playlists_fragment);
			case 6 -> a.startVoiceAssistant();
			default -> a.showFragment(R.id.settings_fragment);
		}
	}

	private void openAddon(String key, MainActivityDelegate a) {
		for (FermataAddon ad : AddonManager.get().getAddons()) {
			if (ad instanceof FermataFragmentAddon f &&
					ad.getClass().getSimpleName().toLowerCase().contains(key)) {
				a.showFragment(f.getFragmentId());
				return;
			}
		}
		Toast.makeText(requireContext(), key + " eklentisi bulunamadı", Toast.LENGTH_SHORT).show();
	}

	private int dp(int v) {
		return Math.round(v * getResources().getDisplayMetrics().density);
	}

	// ---- GPS hız ----
	@Override
	public void onStart() {
		super.onStart();
		startGps();
	}

	@Override
	public void onStop() {
		super.onStop();
		if (lm != null) lm.removeUpdates(this);
	}

	private void startGps() {
		Context ctx = requireContext();
		if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION)
				!= PackageManager.PERMISSION_GRANTED) {
			gps.setText("km/s  •  GPS izni gerekli");
			requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION}, 77);
			return;
		}
		try {
			lm = (LocationManager) ctx.getSystemService(Context.LOCATION_SERVICE);
			lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000, 0, this);
		} catch (SecurityException | IllegalArgumentException ex) {
			gps.setText("km/s  •  GPS kullanılamıyor");
		}
	}

	@Override
	public void onRequestPermissionsResult(int code, @NonNull String[] perms, @NonNull int[] res) {
		super.onRequestPermissionsResult(code, perms, res);
		if (code == 77 && res.length > 0 && res[0] == PackageManager.PERMISSION_GRANTED) startGps();
	}

	@Override
	public void onLocationChanged(@NonNull Location l) {
		speed.setText(String.valueOf(Math.round(l.hasSpeed() ? l.getSpeed() * 3.6f : 0f)));
		gps.setText("km/s  •  GPS aktif");
	}

	@Override
	public void onStatusChanged(String provider, int status, Bundle extras) {
	}

	@Override
	public void onProviderEnabled(@NonNull String provider) {
	}

	@Override
	public void onProviderDisabled(@NonNull String provider) {
		gps.setText("km/s  •  GPS kapalı");
	}
}
