package me.aap.fermata.ui.fragment;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;
import android.widget.ImageView;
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
import me.aap.utils.ui.fragment.ActivityFragment;
import me.aap.utils.ui.view.ToolBarView;

/**
 * Seyir Auto ana ekranı: saat, hız göstergesi ve kartlar.
 * Ayrıca alt menü çubuğunu gizler ve diğer ekranlarda Geri / Ana Sayfa / Çıkış düğmelerini gösterir.
 */
public class HomeFragment extends MainActivityFragment implements LocationListener {
	private static final int GOLD = 0xFFD9B25E;
	private static final int TEXT_DIM = 0xFF8E8F95;
	private static final String[] NAMES =
			{"TV", "Medya", "YouTube", "Tarayıcı", "Favoriler", "Listeler", "Sesli Asistan", "Ayarlar"};
	private static final String[] SUBS =
			{"Canlı kanallar", "Müzik ve video", "Videolar", "İnternet", "Sevdikleriniz",
					"Çalma listeleri", "Sesle kontrol", "Uygulama ayarları"};
	private static final String[] ICONS =
			{"📺", "🎵", "▶️", "🌐", "⭐", "📋", "🎤", "⚙️"};
	private static final int[][] COLORS = {
			{0xFF00C6FF, 0xFF0072FF}, {0xFF8E2DE2, 0xFFB621FE}, {0xFFFF416C, 0xFFFF4B2B},
			{0xFF11998E, 0xFF38EF7D}, {0xFFF7971E, 0xFFFFC23E}, {0xFF4568DC, 0xFFB06AB3},
			{0xFF00B4DB, 0xFF0083B0}, {0xFF5B6573, 0xFF39424E}};

	// Çizim ikonları (24x24 ızgarada)
	private static final int IC_BACK = 0, IC_HOME = 1, IC_POWER = 2, IC_CHEVRON = 3;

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

	/** Ana ekranda üstteki "← Seyir Auto" çubuğu gizli: başlık zaten kartın üstünde. */
	@Override
	public ToolBarView.Mediator getToolBarMediator() {
		return ToolBarView.Mediator.Invisible.instance;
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
		root.setPadding(dp(16), dp(14), dp(16), dp(12));
		root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
				new int[]{0xFF0B0B0C, 0xFF121318, 0xFF0B0B0C}));

		root.addView(createHeader(ctx), new LinearLayout.LayoutParams(
				ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

		// Kartlar
		int cols = land ? 4 : 2;
		int rows = (NAMES.length + cols - 1) / cols;
		LinearLayout grid = new LinearLayout(ctx);
		grid.setOrientation(LinearLayout.VERTICAL);
		grid.setPadding(0, dp(10), 0, 0);
		for (int r = 0; r < rows; r++) {
			LinearLayout row = new LinearLayout(ctx);
			row.setOrientation(LinearLayout.HORIZONTAL);
			for (int c = 0; c < cols; c++) {
				int i = r * cols + c;
				if (i >= NAMES.length) break;
				var lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
				lp.setMargins(dp(6), dp(6), dp(6), dp(6));
				row.addView(createCard(ctx, i), lp);
			}
			grid.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
		}
		root.addView(grid, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
		return root;
	}

	@Override
	public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
		super.onViewCreated(view, state);
		view.post(() -> {
			if (getContext() != null) Dock.install(MainActivityDelegate.get(getContext()));
		});
	}

	// ---- Üst bölüm: saat, tarih, GPS, hız göstergesi, çıkış ----
	private View createHeader(Context ctx) {
		LinearLayout top = new LinearLayout(ctx);
		top.setOrientation(LinearLayout.HORIZONTAL);
		top.setGravity(Gravity.CENTER_VERTICAL);
		top.setPadding(dp(8), dp(4), dp(4), dp(4));

		LinearLayout left = new LinearLayout(ctx);
		left.setOrientation(LinearLayout.VERTICAL);
		TextClock clock = new TextClock(ctx);
		clock.setFormat24Hour("HH:mm");
		clock.setFormat12Hour("HH:mm");
		clock.setTextSize(52);
		clock.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
		clock.setTextColor(0xFFFFFFFF);
		clock.setIncludeFontPadding(false);
		TextClock date = new TextClock(ctx);
		date.setFormat24Hour("d MMMM yyyy, EEEE");
		date.setFormat12Hour("d MMMM yyyy, EEEE");
		date.setTextSize(14);
		date.setTextColor(TEXT_DIM);
		gps = new TextView(ctx);
		gps.setTextSize(12);
		gps.setPadding(0, dp(4), 0, 0);
		setGps("GPS bekleniyor", TEXT_DIM);
		left.addView(clock);
		left.addView(date);
		left.addView(gps);

		// Hız halkası
		FrameLayout ring = new FrameLayout(ctx);
		GradientDrawable ringBg = new GradientDrawable();
		ringBg.setShape(GradientDrawable.OVAL);
		ringBg.setColor(0x14D9B25E);
		ringBg.setStroke(dp(3), GOLD);
		ring.setBackground(ringBg);
		ring.setElevation(dp(6));
		LinearLayout sp = new LinearLayout(ctx);
		sp.setOrientation(LinearLayout.VERTICAL);
		sp.setGravity(Gravity.CENTER);
		speed = new TextView(ctx);
		speed.setText("0");
		speed.setTextSize(30);
		speed.setTypeface(Typeface.DEFAULT_BOLD);
		speed.setTextColor(0xFFFFFFFF);
		speed.setGravity(Gravity.CENTER);
		speed.setIncludeFontPadding(false);
		TextView unit = new TextView(ctx);
		unit.setText("km/s");
		unit.setTextSize(11);
		unit.setTextColor(GOLD);
		unit.setGravity(Gravity.CENTER);
		sp.addView(speed);
		sp.addView(unit);
		ring.addView(sp, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
				ViewGroup.LayoutParams.MATCH_PARENT));

		// Çıkış düğmesi
		View exit = roundIconButton(ctx, IC_POWER, dp(44));
		exit.setOnClickListener(v -> Dock.exit(MainActivityDelegate.get(v.getContext())));

		top.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
		top.addView(ring, new LinearLayout.LayoutParams(dp(96), dp(96)));
		var elp = new LinearLayout.LayoutParams(dp(44), dp(44));
		elp.setMargins(dp(12), 0, 0, 0);
		elp.gravity = Gravity.TOP;
		top.addView(exit, elp);
		return top;
	}

	private void setGps(String text, int dotColor) {
		if (gps == null) return;
		var s = new android.text.SpannableString("●  " + text);
		s.setSpan(new android.text.style.ForegroundColorSpan(dotColor), 0, 1, 0);
		gps.setTextColor(TEXT_DIM);
		gps.setText(s);
	}

	// ---- Kart ----
	private View createCard(Context ctx, int i) {
		LinearLayout card = new LinearLayout(ctx);
		card.setOrientation(LinearLayout.VERTICAL);
		card.setPadding(dp(16), dp(16), dp(14), dp(14));

		GradientDrawable base = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
				new int[]{0xFF1D1F26, 0xFF131419});
		base.setCornerRadius(dp(24));
		base.setStroke(dp(1), 0x22FFFFFF);
		GradientDrawable glow = new GradientDrawable();
		glow.setGradientType(GradientDrawable.RADIAL_GRADIENT);
		glow.setColors(new int[]{(COLORS[i][0] & 0x00FFFFFF) | 0x38000000, 0x00000000});
		glow.setGradientCenter(0.15f, 0.1f);
		glow.setGradientRadius(dp(170));
		glow.setCornerRadius(dp(24));
		card.setBackground(new LayerDrawable(new Drawable[]{base, glow}));
		card.setElevation(dp(8));

		// Üst satır: renkli ikon karesi + ok
		LinearLayout topRow = new LinearLayout(ctx);
		topRow.setOrientation(LinearLayout.HORIZONTAL);
		TextView icon = new TextView(ctx);
		icon.setText(ICONS[i]);
		icon.setTextSize(24);
		icon.setGravity(Gravity.CENTER);
		GradientDrawable tile = new GradientDrawable(GradientDrawable.Orientation.TL_BR, COLORS[i]);
		tile.setCornerRadius(dp(16));
		icon.setBackground(tile);
		icon.setElevation(dp(4));
		topRow.addView(icon, new LinearLayout.LayoutParams(dp(52), dp(52)));
		topRow.addView(new View(ctx), new LinearLayout.LayoutParams(0, 1, 1f));
		ImageView chev = new ImageView(ctx);
		chev.setImageDrawable(new LineIcon(IC_CHEVRON, 0x66FFFFFF, dp(2)));
		topRow.addView(chev, new LinearLayout.LayoutParams(dp(20), dp(20)));
		card.addView(topRow);

		card.addView(new View(ctx), new LinearLayout.LayoutParams(1, 0, 1f));

		TextView name = new TextView(ctx);
		name.setText(NAMES[i]);
		name.setTextSize(18);
		name.setTypeface(Typeface.DEFAULT_BOLD);
		name.setTextColor(0xFFFFFFFF);
		name.setSingleLine(true);
		TextView sub = new TextView(ctx);
		sub.setText(SUBS[i]);
		sub.setTextSize(12);
		sub.setTextColor(TEXT_DIM);
		sub.setSingleLine(true);
		card.addView(name);
		card.addView(sub);

		card.setOnClickListener(v -> open(i, MainActivityDelegate.get(v.getContext())));
		// Dokunma efekti: kart hafifçe yatar ve küçülür
		card.setOnTouchListener((v, e) -> {
			int a = e.getActionMasked();
			if (a == MotionEvent.ACTION_DOWN || a == MotionEvent.ACTION_MOVE) {
				float nx = (e.getX() / v.getWidth() - 0.5f) * 2f;
				float ny = (e.getY() / v.getHeight() - 0.5f) * 2f;
				v.animate().rotationY(nx * 6f).rotationX(-ny * 6f).scaleX(0.96f).scaleY(0.96f)
						.setDuration(80).start();
			} else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
				v.animate().rotationX(0f).rotationY(0f).scaleX(1f).scaleY(1f).setDuration(160).start();
			}
			return false;
		});
		card.setCameraDistance(dp(12000));
		return card;
	}

	private View roundIconButton(Context ctx, int icon, int size) {
		ImageView b = new ImageView(ctx);
		b.setImageDrawable(new LineIcon(icon, GOLD, dp(2)));
		int p = size / 4;
		b.setPadding(p, p, p, p);
		GradientDrawable bg = new GradientDrawable();
		bg.setShape(GradientDrawable.OVAL);
		bg.setColor(0xFF1A1B20);
		bg.setStroke(dp(1), 0x33D9B25E);
		b.setBackground(bg);
		b.setClickable(true);
		b.setFocusable(true);
		return b;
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

	/**
	 * Telefonun geri tuşu. MainActivityDelegate.onBackPressed() buradan geçer.
	 * true dönerse işlem tamam; false dönerse Fermata'nın kendi geri işlemi çalışır.
	 */
	public static boolean seyirBack(MainActivityDelegate a) {
		if (a.isVideoMode() || a.getActiveMenu() != null) return false;
		ActivityFragment f = a.getActiveFragment();
		if (f == null) return false;
		if (f instanceof HomeFragment) {
			Dock.exit(a);
			return true;
		}
		Dock.back(a);
		return true;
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
			setGps("GPS izni gerekli", 0xFFFF6B6B);
			requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION}, 77);
			return;
		}
		try {
			lm = (LocationManager) ctx.getSystemService(Context.LOCATION_SERVICE);
			lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000, 0, this);
			if (!lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) setGps("GPS kapalı", TEXT_DIM);
		} catch (SecurityException | IllegalArgumentException ex) {
			setGps("GPS kullanılamıyor", 0xFFFF6B6B);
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
		setGps("GPS aktif", 0xFF3DDC84);
	}

	@Override
	public void onStatusChanged(String provider, int status, Bundle extras) {
	}

	@Override
	public void onProviderEnabled(@NonNull String provider) {
		setGps("GPS bekleniyor", GOLD);
	}

	@Override
	public void onProviderDisabled(@NonNull String provider) {
		setGps("GPS kapalı", TEXT_DIM);
	}

	// =====================================================================
	// Alt menüyü gizleyen ve diğer ekranlarda Geri / Ana Sayfa / Çıkış gösteren çubuk
	// =====================================================================
	static final class Dock {
		private static final String TAG = "seyir_dock";
		private static long exitTapTime;

		static void install(MainActivityDelegate a) {
			ViewGroup content = a.findViewById(android.R.id.content);
			if (!(content instanceof FrameLayout fl) || fl.findViewWithTag(TAG) != null) return;
			Context ctx = fl.getContext();
			float d = ctx.getResources().getDisplayMetrics().density;

			LinearLayout dock = new LinearLayout(ctx);
			dock.setTag(TAG);
			dock.setOrientation(LinearLayout.HORIZONTAL);
			dock.setGravity(Gravity.CENTER_VERTICAL);
			int p = (int) (6 * d);
			dock.setPadding(p, p, p, p);
			GradientDrawable bg = new GradientDrawable();
			bg.setCornerRadius(30 * d);
			bg.setColor(0xF0141518);
			bg.setStroke((int) d, 0x40D9B25E);
			dock.setBackground(bg);
			dock.setElevation(14 * d);
			dock.setVisibility(View.GONE);

			dock.addView(item(ctx, d, IC_BACK, "Geri", v -> back(a)));
			dock.addView(item(ctx, d, IC_HOME, "Ana Sayfa", v -> home(a)));
			dock.addView(item(ctx, d, IC_POWER, "Çıkış", v -> exit(a)));

			var lp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
					ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.START);
			int m = (int) (14 * d);
			lp.setMargins(m, m, m, m);
			fl.addView(dock, lp);

			final boolean[] fbHiddenByUs = {false};
			ViewTreeObserver.OnGlobalLayoutListener l = () -> {
				ActivityFragment f = a.getActiveFragment();
				boolean home = f instanceof HomeFragment;
				boolean video = a.isVideoMode();

				// 1) Alt menü çubuğu her zaman gizli
				View nb = a.getNavBar();
				if (nb != null && nb.getVisibility() != View.GONE) nb.setVisibility(View.GONE);

				// 2) Ana ekranda Fermata'nın yuvarlak geri düğmesi kartların üstüne binmesin
				View fb = a.getFloatingButton();
				if (fb != null) {
					if (home && !video && fb.getVisibility() == View.VISIBLE) {
						fb.setVisibility(View.GONE);
						fbHiddenByUs[0] = true;
					} else if (!home && fbHiddenByUs[0]) {
						fbHiddenByUs[0] = false;
						fb.setVisibility(View.VISIBLE);
					}
				}

				// 3) Ana ekrandan çıkınca üst çubuk geri gelsin
				ToolBarView tb = a.getToolBar();
				if (!home && !video && !a.isBarsHidden() && tb != null && tb.getVisibility() == View.GONE
						&& tb.getMediator() != ToolBarView.Mediator.Invisible.instance) {
					tb.setVisibility(View.VISIBLE);
				}

				// 4) Geri / Ana Sayfa / Çıkış çubuğu: ana ekran ve video dışında görünür
				int vis = (f == null || home || video) ? View.GONE : View.VISIBLE;
				if (dock.getVisibility() != vis) dock.setVisibility(vis);

				// Oynatıcı paneli açıksa çubuk onun üstüne çıksın
				View cp = a.getControlPanel();
				int bottom = m + ((cp != null && cp.getVisibility() == View.VISIBLE) ? cp.getHeight() : 0);
				var dlp = (FrameLayout.LayoutParams) dock.getLayoutParams();
				if (dlp.bottomMargin != bottom) {
					dlp.bottomMargin = bottom;
					dock.setLayoutParams(dlp);
				}
			};
			fl.getViewTreeObserver().addOnGlobalLayoutListener(l);
			fl.requestLayout();
		}

		private static View item(Context ctx, float d, int icon, String label, View.OnClickListener c) {
			LinearLayout b = new LinearLayout(ctx);
			b.setOrientation(LinearLayout.VERTICAL);
			b.setGravity(Gravity.CENTER);
			int p = (int) (4 * d);
			b.setPadding(p, p, p, p);
			GradientDrawable press = new GradientDrawable();
			press.setCornerRadius(24 * d);
			press.setColor(0x00000000);
			b.setBackground(press);
			b.setClickable(true);
			b.setFocusable(true);
			b.setOnClickListener(c);
			b.setOnTouchListener((v, e) -> {
				int a = e.getActionMasked();
				if (a == MotionEvent.ACTION_DOWN) press.setColor(0x26D9B25E);
				else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL)
					press.setColor(0x00000000);
				return false;
			});

			ImageView iv = new ImageView(ctx);
			iv.setImageDrawable(new LineIcon(icon, icon == IC_POWER ? 0xFFFF7A7A : GOLD, (int) (2 * d)));
			b.addView(iv, new LinearLayout.LayoutParams((int) (26 * d), (int) (26 * d)));
			TextView t = new TextView(ctx);
			t.setText(label);
			t.setTextSize(10);
			t.setTextColor(0xFFDDDDDD);
			t.setGravity(Gravity.CENTER);
			t.setSingleLine(true);
			b.addView(t);
			return wrap(b, (int) (68 * d), (int) (54 * d));
		}

		private static View wrap(View v, int w, int h) {
			v.setLayoutParams(new LinearLayout.LayoutParams(w, h));
			return v;
		}

		static void back(MainActivityDelegate a) {
			if (a.getActiveMenu() != null && a.hideActiveMenu()) return;
			ToolBarView tb = a.getToolBar();
			if (tb != null && tb.onBackPressed()) return;
			ActivityFragment f = a.getActiveFragment();
			if (f != null && f.onBackPressed()) return;
			home(a);
		}

		static void home(MainActivityDelegate a) {
			a.hideActiveMenu();
			a.showFragment(R.id.home_fragment);
		}

		static void exit(MainActivityDelegate a) {
			long now = SystemClock.elapsedRealtime();
			if (now - exitTapTime < 2500) {
				a.finish();
			} else {
				exitTapTime = now;
				Toast.makeText(a.getContext().getApplicationContext(),
						"Çıkmak için tekrar dokunun", Toast.LENGTH_SHORT).show();
			}
		}
	}

	// Basit çizgi ikonlar (resim dosyası gerektirmez)
	static final class LineIcon extends Drawable {
		private final int type;
		private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
		private final Path path = new Path();

		LineIcon(int type, int color, int stroke) {
			this.type = type;
			paint.setColor(color);
			paint.setStyle(Paint.Style.STROKE);
			paint.setStrokeCap(Paint.Cap.ROUND);
			paint.setStrokeJoin(Paint.Join.ROUND);
			paint.setStrokeWidth(stroke);
		}

		@Override
		public void draw(@NonNull Canvas c) {
			Rect b = getBounds();
			float s = Math.min(b.width(), b.height()) / 24f;
			float ox = b.left + (b.width() - 24 * s) / 2f, oy = b.top + (b.height() - 24 * s) / 2f;
			path.reset();
			switch (type) {
				case IC_BACK -> {
					path.moveTo(20, 12); path.lineTo(4.5f, 12);
					path.moveTo(11, 5.5f); path.lineTo(4.5f, 12); path.lineTo(11, 18.5f);
				}
				case IC_HOME -> {
					path.moveTo(3, 11); path.lineTo(12, 3.5f); path.lineTo(21, 11);
					path.moveTo(5.5f, 9.5f); path.lineTo(5.5f, 20); path.lineTo(18.5f, 20);
					path.lineTo(18.5f, 9.5f);
					path.moveTo(10, 20); path.lineTo(10, 14.5f); path.lineTo(14, 14.5f); path.lineTo(14, 20);
				}
				case IC_POWER -> {
					path.addArc(new RectF(4.5f, 5, 19.5f, 20), -55, 290);
					path.moveTo(12, 3); path.lineTo(12, 11.5f);
				}
				default -> {
					path.moveTo(9, 5.5f); path.lineTo(15.5f, 12); path.lineTo(9, 18.5f);
				}
			}
			c.save();
			c.translate(ox, oy);
			c.scale(s, s);
			float w = paint.getStrokeWidth();
			paint.setStrokeWidth(w / s);
			c.drawPath(path, paint);
			paint.setStrokeWidth(w);
			c.restore();
		}

		@Override
		public void setAlpha(int alpha) {
			paint.setAlpha(alpha);
		}

		@Override
		public void setColorFilter(@Nullable ColorFilter cf) {
			paint.setColorFilter(cf);
		}

		@Override
		public int getOpacity() {
			return PixelFormat.TRANSLUCENT;
		}

		@Override
		public int getIntrinsicWidth() {
			return -1;
		}

		@Override
		public int getIntrinsicHeight() {
			return -1;
		}
	}
}
