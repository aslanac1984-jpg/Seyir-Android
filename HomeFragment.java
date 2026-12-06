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
import me.aap.fermata.media.lib.ItemContainer;
import me.aap.fermata.media.lib.MediaLib.BrowsableItem;
import me.aap.fermata.media.lib.MediaLib.Folders;
import me.aap.fermata.media.lib.MediaLib.Item;
import me.aap.fermata.ui.activity.MainActivityDelegate;
import me.aap.utils.async.FutureSupplier;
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
	private static final int IC_BACK = 0, IC_HOME = 1, IC_POWER = 2, IC_CHEVRON = 3,
			IC_SEARCH = 4, IC_ADD = 5, IC_DELETE = 6, IC_MIC = 7;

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
	// Alt çubuk: [Geri] Başlık [Ara] [Ekle] [Sil] [Mikrofon]   [Ana Sayfa]
	// Fermata'nın alt menüsü ve yuvarlak düğmesi gizlenir.
	// =====================================================================
	static final class Dock {
		private static final String TAG = "seyir_dock";
		private static long exitTapTime;

		static void install(MainActivityDelegate a) {
			ViewGroup content = a.findViewById(android.R.id.content);
			if (!(content instanceof FrameLayout fl) || fl.findViewWithTag(TAG) != null) return;
			Context ctx = fl.getContext();
			float d = ctx.getResources().getDisplayMetrics().density;
			int pad = (int) (10 * d);
			int pillH = (int) (60 * d);
			final int barH = pillH + 2 * pad;

			LinearLayout bar = new LinearLayout(ctx);
			bar.setTag(TAG);
			bar.setOrientation(LinearLayout.HORIZONTAL);
			bar.setGravity(Gravity.CENTER_VERTICAL);
			bar.setPadding(pad, pad, pad, pad);
			bar.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
					new int[]{0x000B0B0C, 0xF00B0B0C}));
			bar.setElevation(14 * d);
			bar.setVisibility(View.GONE);

			// Hap şeklindeki ana bölüm
			LinearLayout pill = new LinearLayout(ctx);
			pill.setOrientation(LinearLayout.HORIZONTAL);
			pill.setGravity(Gravity.CENTER_VERTICAL);
			int pp = (int) (6 * d);
			pill.setPadding(pp, pp, pp, pp);
			GradientDrawable pbg = new GradientDrawable();
			pbg.setCornerRadius(pillH / 2f);
			pbg.setColor(0xFF17181C);
			pbg.setStroke((int) d, 0xFF2C2D33);
			pill.setBackground(pbg);

			View back = circle(ctx, d, IC_BACK, 48, GOLD, 0xFF2A2418, GOLD, 2, v -> back(a));
			pill.addView(back);

			TextView title = new TextView(ctx);
			title.setTextSize(20);
			title.setTypeface(Typeface.DEFAULT_BOLD);
			title.setTextColor(0xFFFFFFFF);
			title.setSingleLine(true);
			title.setEllipsize(android.text.TextUtils.TruncateAt.END);
			title.setPadding((int) (14 * d), 0, (int) (6 * d), 0);
			pill.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

			View add = circle(ctx, d, IC_ADD, 44, GOLD, 0xFF1F2025, 0xFF34353B, 1, v -> add(a));
			View mic = circle(ctx, d, IC_MIC, 44, 0xFFFFFFFF, 0xFF1F2025, 0xFF34353B, 1,
					v -> a.startVoiceAssistant());
			for (View b : new View[]{add, mic}) {
				var lp = new LinearLayout.LayoutParams((int) (44 * d), (int) (44 * d));
				lp.setMargins((int) (4 * d), 0, 0, 0);
				pill.addView(b, lp);
			}
			bar.addView(pill, new LinearLayout.LayoutParams(0, pillH, 1f));

			View home = circle(ctx, d, IC_HOME, 60, 0xFFFFFFFF, 0xFF17181C, 0xFF2C2D33, 1, v -> home(a));
			var hlp = new LinearLayout.LayoutParams(pillH, pillH);
			hlp.setMargins((int) (8 * d), 0, 0, 0);
			bar.addView(home, hlp);

			fl.addView(bar, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
					ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));

			ViewTreeObserver.OnGlobalLayoutListener l = () -> {
				ActivityFragment f = a.getActiveFragment();
				boolean home0 = f instanceof HomeFragment;
				boolean video = a.isVideoMode();
				boolean show = (f != null) && !home0 && !video;

				// Fermata'nın alt menüsü her zaman gizli
				View nb = a.getNavBar();
				if (nb != null && nb.getVisibility() != View.GONE) nb.setVisibility(View.GONE);

				// Fermata'nın yuvarlak düğmesi: video dışında gizli (işini alt çubuk yapıyor)
				View fb = a.getFloatingButton();
				if (fb != null && !video && fb.getVisibility() == View.VISIBLE) fb.setVisibility(View.GONE);

				// Üst çubuk: liste ve ayar ekranlarında yalnız arama açıkken görünür
				ToolBarView tb = a.getToolBar();
				if (show && !a.isBarsHidden() && tb != null
						&& tb.getMediator() != ToolBarView.Mediator.Invisible.instance) {
					View filter = tb.findViewById(me.aap.utils.R.id.tool_bar_filter);
					boolean searching = filter != null && filter.getVisibility() == View.VISIBLE;
					boolean hideTb = (f instanceof MediaLibFragment || f instanceof SettingsFragment)
							&& !searching;
					int want = hideTb ? View.GONE : View.VISIBLE;
					if (tb.getVisibility() != want) tb.setVisibility(want);
				}

				if (bar.getVisibility() != (show ? View.VISIBLE : View.GONE))
					bar.setVisibility(show ? View.VISIBLE : View.GONE);

				// İçerik alt çubuğun altında kalmasın
				int reserve = show ? barH : 0;
				View cp = a.getControlPanel();
				if (cp != null) styleControlPanel(cp, d);
				int side = (int) (10 * d);
				int cpBottom = show ? reserve : side;
				if (cp != null && cp.getLayoutParams() instanceof
						androidx.constraintlayout.widget.ConstraintLayout.LayoutParams clp
						&& (clp.bottomMargin != cpBottom || clp.leftMargin != side)) {
					clp.bottomMargin = cpBottom;
					clp.leftMargin = side;
					clp.rightMargin = side;
					cp.setLayoutParams(clp);
				}
				View body = a.getBody();
				if (body != null && body.getLayoutParams() instanceof
						androidx.constraintlayout.widget.ConstraintLayout.LayoutParams blp
						&& blp.goneBottomMargin != reserve) {
					blp.goneBottomMargin = reserve;
					body.setLayoutParams(blp);
				}

				// Çubuğu telefonun alt gezinme tuşlarının üstüne taşı
				View main = (body != null) ? (View) body.getParent() : null;
				if (main != null) {
					int[] p1 = new int[2], p2 = new int[2];
					fl.getLocationInWindow(p1);
					main.getLocationInWindow(p2);
					int lift = Math.max(0, (p1[1] + fl.getHeight()) - (p2[1] + main.getHeight()))
							+ main.getPaddingBottom();
					var flp = (FrameLayout.LayoutParams) bar.getLayoutParams();
					if (flp.bottomMargin != lift) {
						flp.bottomMargin = lift;
						bar.setLayoutParams(flp);
					}
				}

				if (!show) return;
				CharSequence t = f.getTitle();
				if (t == null) t = "";
				if (!t.toString().contentEquals(title.getText())) title.setText(t);

				BrowsableItem root = rootParent(f);
				boolean tv = f.getClass().getSimpleName().startsWith("Tv");
				setVis(add, (root != null) && (tv || f instanceof FoldersFragment));
			};
			fl.getViewTreeObserver().addOnGlobalLayoutListener(l);
			fl.requestLayout();
		}

		/** Oynatıcı paneli: altta yüzen koyu "cam kart", altın oynat düğmesi, beyaz ikonlar. */
		private static void styleControlPanel(View cp, float d) {
			if ("seyir_cp".equals(cp.getTag())) return;
			cp.setTag("seyir_cp");
			GradientDrawable bg = new GradientDrawable();
			bg.setCornerRadius(20 * d);
			bg.setColor(0xE6141518);
			bg.setStroke((int) d, 0x59D9B25E);
			cp.setBackground(bg);
			cp.setElevation(12 * d);
			int p = (int) (6 * d);
			cp.setPadding(p, p, p, p);
			cp.setClipToOutline(true);
			tintTree(cp, d);
		}

		private static void tintTree(View v, float d) {
			if (v instanceof android.widget.SeekBar sb) {
				var gold = android.content.res.ColorStateList.valueOf(GOLD);
				sb.setProgressTintList(gold);
				sb.setThumbTintList(gold);
				sb.setProgressBackgroundTintList(
						android.content.res.ColorStateList.valueOf(0x55FFFFFF));
			} else if (v instanceof ImageView iv) {
				if (iv.getId() == R.id.control_play_pause) {
					GradientDrawable pill = new GradientDrawable();
					pill.setCornerRadius(18 * d);
					pill.setColor(GOLD);
					iv.setBackground(new android.graphics.drawable.InsetDrawable(pill,
							(int) (10 * d), 0, (int) (10 * d), 0));
					iv.setImageTintList(android.content.res.ColorStateList.valueOf(0xFF111111));
				} else {
					iv.setImageTintList(android.content.res.ColorStateList.valueOf(0xFFF2F2F2));
				}
			} else if (v instanceof TextView tv) {
				tv.setTextColor(0xFFCFCFCF);
			}
			if (v instanceof ViewGroup g) {
				for (int i = 0; i < g.getChildCount(); i++) tintTree(g.getChildAt(i), d);
			}
		}

		private static void setVis(View v, boolean visible) {
			int vis = visible ? View.VISIBLE : View.GONE;
			if (v.getVisibility() != vis) v.setVisibility(vis);
		}

		/** Liste ekranının en üst seviyesindeysek o seviyenin öğesini döndürür, değilse null. */
		@Nullable
		private static BrowsableItem rootParent(ActivityFragment f) {
			if (!(f instanceof MediaLibFragment mf)) return null;
			MediaLibFragment.ListAdapter ad = mf.getAdapter();
			if (ad == null) return null;
			BrowsableItem p = ad.getParent();
			return (p != null && p.getParent() == null) ? p : null;
		}

		private static View circle(Context ctx, float d, int icon, int sizeDp, int iconColor, int bgColor,
															 int strokeColor, int strokeDp, View.OnClickListener c) {
			ImageView b = new ImageView(ctx);
			b.setImageDrawable(new LineIcon(icon, iconColor, (int) (2 * d)));
			int p = (int) (sizeDp * d * 0.27f);
			b.setPadding(p, p, p, p);
			GradientDrawable bg = new GradientDrawable();
			bg.setShape(GradientDrawable.OVAL);
			bg.setColor(bgColor);
			bg.setStroke((int) (strokeDp * d), strokeColor);
			b.setBackground(bg);
			b.setClickable(true);
			b.setFocusable(true);
			b.setOnClickListener(c);
			b.setLayoutParams(new LinearLayout.LayoutParams((int) (sizeDp * d), (int) (sizeDp * d)));
			b.setOnTouchListener((v, e) -> {
				int act = e.getActionMasked();
				if (act == MotionEvent.ACTION_DOWN) v.animate().scaleX(0.9f).scaleY(0.9f).setDuration(70).start();
				else if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL)
					v.animate().scaleX(1f).scaleY(1f).setDuration(120).start();
				return false;
			});
			return b;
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

		static void search(MainActivityDelegate a) {
			ToolBarView tb = a.getToolBar();
			View btn = (tb == null) ? null : tb.findViewById(me.aap.utils.R.id.tool_bar_filter_button);
			if (btn == null) {
				toast(a, "Bu ekranda arama yok");
				return;
			}
			tb.setVisibility(View.VISIBLE);
			btn.performClick();
		}

		/** Ekle: TV'de IPTV kaynağı, Medya'da klasör. */
		static void add(MainActivityDelegate a) {
			ActivityFragment f = a.getActiveFragment();
			if (f instanceof FoldersFragment ff) {
				ff.addFolder();
				return;
			}
			if (f == null) return;
			a.getContextMenu().show(b -> {
				b.setTitle("IPTV kaynağı ekle");
				b.addItem(1, R.drawable.m3u, "Bağlantı ile liste ekle").setHandler(i -> tvAddSource(a, f));
				b.addItem(2, R.drawable.m3u, "M3U oynatma listesi").setHandler(i -> tvAddSource(a, f));
			});
		}

		private static boolean tvAddSource(MainActivityDelegate a, ActivityFragment f) {
			// TV eklentisi ayrı modülde; kendi "kaynak ekle" ekranını açıyoruz
			try {
				f.getClass().getMethod("addSource").invoke(f);
			} catch (Exception ex) {
				toast(a, "Kaynak ekleme açılamadı");
			}
			return true;
		}

		/** Sil: en üst seviyedeki listelerden birini seçip siler (onay sorar). */
		@SuppressWarnings({"unchecked", "rawtypes"})
		static void delete(MainActivityDelegate a) {
			ActivityFragment f = a.getActiveFragment();
			BrowsableItem root = rootParent(f);
			if (root == null) return;
			root.getUnsortedChildren().main().onSuccess(list -> {
				if (list == null || list.isEmpty()) {
					toast(a, "Silinecek bir şey yok");
					return;
				}
				a.getContextMenu().show(b -> {
					b.setTitle("Silinecek listeyi seçin");
					int id = 100;
					for (Object o : (java.util.List) list) {
						Item it = (Item) o;
						b.addItem(id++, R.drawable.delete, it.getName()).setHandler(mi -> {
							new android.os.Handler(android.os.Looper.getMainLooper())
									.postDelayed(() -> confirmDelete(a, f, root, it), 150);
							return true;
						});
					}
				});
			});
		}

		@SuppressWarnings({"unchecked", "rawtypes"})
		private static void confirmDelete(MainActivityDelegate a, ActivityFragment f, BrowsableItem root,
																			Item it) {
			a.getContextMenu().show(b -> {
				b.setTitle("\"" + it.getName() + "\" silinsin mi?");
				b.addItem(1, R.drawable.delete, "Evet, sil").setHandler(mi -> {
					FutureSupplier<Void> r;
					if (root instanceof ItemContainer) r = ((ItemContainer) root).removeItem(it);
					else if (root instanceof Folders fo) r = fo.removeItem(it);
					else return true;
					r.main().onSuccess(v -> {
						if (f instanceof MediaLibFragment mf && mf.getAdapter() != null) {
							MediaLibFragment.ListAdapter ad = mf.getAdapter();
							ad.setParent(root);
						}
						toast(a, "Silindi");
					});
					return true;
				});
				b.addItem(2, "Vazgeç").setHandler(mi -> true);
			});
		}

		private static void toast(MainActivityDelegate a, String msg) {
			Toast.makeText(a.getContext().getApplicationContext(), msg, Toast.LENGTH_SHORT).show();
		}

		static void exit(MainActivityDelegate a) {
			long now = SystemClock.elapsedRealtime();
			if (now - exitTapTime < 2500) {
				a.finish();
			} else {
				exitTapTime = now;
				toast(a, "Çıkmak için tekrar dokunun");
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
				case IC_SEARCH -> {
					path.addCircle(10.5f, 10.5f, 6, Path.Direction.CW);
					path.moveTo(15, 15); path.lineTo(20.5f, 20.5f);
				}
				case IC_ADD -> {
					path.moveTo(12, 4.5f); path.lineTo(12, 19.5f);
					path.moveTo(4.5f, 12); path.lineTo(19.5f, 12);
				}
				case IC_DELETE -> {
					path.moveTo(4, 6.5f); path.lineTo(20, 6.5f);
					path.moveTo(9.5f, 6.5f); path.lineTo(9.5f, 4); path.lineTo(14.5f, 4); path.lineTo(14.5f, 6.5f);
					path.moveTo(6, 6.5f); path.lineTo(7, 20); path.lineTo(17, 20); path.lineTo(18, 6.5f);
					path.moveTo(10, 10); path.lineTo(10, 16.5f);
					path.moveTo(14, 10); path.lineTo(14, 16.5f);
				}
				case IC_MIC -> {
					path.addRoundRect(new RectF(9, 3, 15, 14), 3, 3, Path.Direction.CW);
					path.addArc(new RectF(5.5f, 5.5f, 18.5f, 17.5f), 0, 180);
					path.moveTo(12, 17.5f); path.lineTo(12, 21);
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
