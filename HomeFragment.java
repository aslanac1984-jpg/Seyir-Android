package me.aap.fermata.ui.fragment;

import android.Manifest;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.ColorDrawable;
import android.util.TypedValue;
import android.widget.BaseAdapter;
import android.widget.GridView;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.RadialGradient;
import android.graphics.Shader;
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
import me.aap.fermata.media.lib.MediaLib.PlayableItem;
import me.aap.fermata.media.engine.MediaEngine;
import me.aap.fermata.ui.view.BodyLayout;
import me.aap.fermata.ui.view.VideoView;
import me.aap.fermata.ui.activity.MainActivityDelegate;
import me.aap.utils.async.FutureSupplier;
import me.aap.utils.ui.fragment.ActivityFragment;
import me.aap.utils.ui.view.ToolBarView;

/**
 * Seyir Auto ana ekranı: saat, hız göstergesi ve kartlar.
 * Ayrıca alt menü çubuğunu gizler ve diğer ekranlarda Geri / Ana Sayfa / Çıkış düğmelerini gösterir.
 */
public class HomeFragment extends MainActivityFragment implements LocationListener {
	private static int GOLD = 0xFFD9B25E;
	private static int TEXT_DIM = 0xFF9A9BA1;
	// Tasarım B · Karbon (koyu, araçta göz yormayan)
	private static int AMBER = 0xFFE0A34A;
	private static int CARD = 0xFF1A1B1F;
	private static int CARD_STROKE = 0xFF2B2C31;
	private static int TEXT = 0xFFE6E6E8;

	// ---- Temalar: renkler + ana sayfa düzeni (Ana sayfayı düzenle > TEMA) ----
	static final String[] THEME_NAMES = {"Karbon", "Neon Gece", "Kokpit", "Okyanus", "Büyük düğmeler", "Kaydırmalı",
			"Elektrik Mavisi", "Analog Gösterge", "Spor", "Gösterge Paneli", "Görev çubuğu"};
	static final String[] THEME_SUBS = {"Kartlar · altın", "Kartlar · neon", "Ortada hız göstergesi",
			"Yan menü", "6 dev düğme", "Yana kaydırmalı kartlar", "Parçalı mavi halka", "İbreli kadran",
			"Hız + pusula", "Hız · harita · yolculuk", "Pencereler · baloncuk"};
	// bg, kart, çerçeve, vurgu, metin, soluk metin
	static final int[][] THEME_COLORS = {
			{0xFF111214, 0xFF1A1B1F, 0xFF2B2C31, 0xFFE0A34A, 0xFFE6E6E8, 0xFF9A9BA1},
			{0xFF070B1A, 0xFF0C1330, 0xFF1D4E6B, 0xFF22D3EE, 0xFFEAF2FF, 0xFF8C9BC0},
			{0xFF0A0A0A, 0xFF151515, 0xFF2A2A2A, 0xFFEF4444, 0xFFF5F5F5, 0xFF9B9B9B},
			{0xFF06262B, 0xFF0B343A, 0xFF15505A, 0xFF2DD4BF, 0xFFE8FBF8, 0xFF86B3AD},
			{0xFF000000, 0xFF141414, 0xFF2E2E2E, 0xFFFACC15, 0xFFFFFFFF, 0xFFBDBDBD},
			{0xFF0F0E1F, 0xFF1A1833, 0xFF2C2950, 0xFFA78BFA, 0xFFF3F1FF, 0xFFA29FC2},
			{0xFF05080F, 0xFF0B1220, 0xFF1C2A44, 0xFF3B82F6, 0xFFEAF2FF, 0xFF8496B8},
			{0xFF0E0D0B, 0xFF191714, 0xFF2E2A23, 0xFFD4A84B, 0xFFF4EBD9, 0xFFA89A80},
			{0xFF0B0B0B, 0xFF161616, 0xFF2B2B2B, 0xFFF97316, 0xFFFAFAFA, 0xFF9CA3AF},
			{0xFF0A0F2E, 0xFF151C4A, 0xFF2E3A7A, 0xFF8B7CF6, 0xFFF4F5FF, 0xFF9AA3D0},
			{0xFF0D0E10, 0xFF1A1B20, 0xFF2B2D33, 0xFFF2B227, 0xFFF1F1F1, 0xFF8D9097}};
	static final int L_CARDS = 0, L_COCKPIT = 1, L_SIDE = 2, L_BIG = 3, L_CAROUSEL = 4, L_DASH = 5, L_TASK = 6;
	static final int[] THEME_LAYOUT = {L_CARDS, L_CARDS, L_COCKPIT, L_SIDE, L_BIG, L_CAROUSEL,
			L_COCKPIT, L_COCKPIT, L_COCKPIT, L_DASH, L_TASK};
	/** Kokpit göstergesi: 0 düz halka, 1 parçalı halka, 2 ibreli kadran, 3 halka + pusula. */
	static final int[] THEME_GAUGE = {0, 0, 0, 0, 0, 0, 1, 2, 3, 4, 0};

	static boolean cockpit() {
		return THEME_LAYOUT[themeId] == L_COCKPIT;
	}
	static int themeId;
	/** Kullanıcının seçtiği kart kenarlığı ve oynatıcı rengi (0 = temanın rengi). */
	static int PLAYER = 0xFFE0A34A;
	static final int[] PICK_COLORS = {0, 0xFFEF4444, 0xFFF97316, 0xFFE0A34A, 0xFFFACC15, 0xFF22C55E,
			0xFF22D3EE, 0xFF3B82F6, 0xFFA78BFA, 0xFFF472B6, 0xFFE5E7EB};
	static final String[] PICK_NAMES = {"Tema", "Kırmızı", "Turuncu", "Altın", "Sarı", "Yeşil",
			"Turkuaz", "Mavi", "Mor", "Pembe", "Beyaz"};

	static int prefTheme(Context ctx) {
		return Math.max(0, Math.min(THEME_NAMES.length - 1, homePrefs(ctx).getInt("theme", 2)));
	}

	/** Seçili temanın renklerini bütün Seyir ekranlarına uygular (yeni açılan ekranlar). */
	static void applyTheme(Context ctx) {
		themeId = prefTheme(ctx);
		int[] c = THEME_COLORS[themeId];
		CARD = c[1];
		CARD_STROKE = c[2];
		AMBER = c[3];
		GOLD = (themeId == 0) ? 0xFFD9B25E : c[3];
		TEXT = c[4];
		TEXT_DIM = c[5];
		SharedPreferences hp = homePrefs(ctx);
		int border = hp.getInt("border_color", 0);
		if (border != 0) CARD_STROKE = (border & 0x00FFFFFF) | 0xB3000000;
		// Vurgu rengi: bütün Seyir düğmeleri, simgeleri, çizgileri ve ayar ekranları
		int acc = hp.getInt("accent_color", 0);
		ACCENT_USER = acc;
		if (acc != 0) {
			AMBER = acc;
			GOLD = acc;
		}
		// Kart rengi: kartlar ve paneller seçilen rengin koyu tonunda
		int card = hp.getInt("card_color", 0);
		if (card != 0) {
			CARD = mixC(card, 0xFF121316, 0.80f);
			if (hp.getInt("border_color", 0) == 0) CARD_STROKE = mixC(card, 0xFF121316, 0.60f);
		}
		int player = hp.getInt("player_color", 0);
		PLAYER = (player != 0) ? player : AMBER;
	}

	/** Kullanıcının seçtiği vurgu rengi (0: temanın rengi). */
	static int ACCENT_USER;

	static int mixC(int a, int b, float t) {
		int r = (int) (((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
		int g = (int) (((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
		int bl = (int) ((a & 255) * (1 - t) + (b & 255) * t);
		return 0xFF000000 | (r << 16) | (g << 8) | bl;
	}

	/**
	 * Fermata'nın kendi ekranları (ayarlar, listeler, menüler) altın renkle derlenmiş. Vurgu rengi seçildiyse
	 * ekrandaki altın yazı ve simgeleri seçilen renge boyar.
	 */
	static final class Recolor {
		private static final int OLD = 0xFFD9B25E;
		private static final java.util.WeakHashMap<View, Boolean> HOOKED = new java.util.WeakHashMap<>();

		static void attach(MainActivityDelegate a) {
			View root = a.findViewById(android.R.id.content);
			if ((root == null) || HOOKED.containsKey(root)) return;
			HOOKED.put(root, Boolean.TRUE);
			final boolean[] queued = {false};
			Runnable run = () -> {
				queued[0] = false;
				if (ACCENT_USER != 0) walk(root, ACCENT_USER);
			};
			root.getViewTreeObserver().addOnGlobalLayoutListener(() -> {
				if (queued[0] || (ACCENT_USER == 0)) return;
				queued[0] = true;
				root.postDelayed(run, 250);
			});
		}

		private static boolean gold(int c) {
			int r = (c >> 16) & 255, g = (c >> 8) & 255, b = c & 255;
			return (Math.abs(r - 0xD9) < 12) && (Math.abs(g - 0xB2) < 12) && (Math.abs(b - 0x5E) < 14);
		}

		private static boolean gold(android.content.res.ColorStateList l) {
			return (l != null) && gold(l.getDefaultColor());
		}

		private static void walk(View v, int acc) {
			try {
				if (v instanceof TextView t) {
					if (gold(t.getCurrentTextColor())) t.setTextColor((t.getCurrentTextColor() & 0xFF000000) | (acc & 0xFFFFFF));
					if (gold(t.getCompoundDrawableTintList()))
						t.setCompoundDrawableTintList(android.content.res.ColorStateList.valueOf(acc));
				}
				if (v instanceof android.widget.CompoundButton cb && gold(cb.getButtonTintList()))
					cb.setButtonTintList(android.content.res.ColorStateList.valueOf(acc));
				if (v instanceof ImageView iv && gold(iv.getImageTintList()))
					iv.setImageTintList(android.content.res.ColorStateList.valueOf(acc));
				if (v instanceof android.widget.ProgressBar pb && gold(pb.getProgressTintList())) {
					pb.setProgressTintList(android.content.res.ColorStateList.valueOf(acc));
					if (pb instanceof android.widget.SeekBar sb) sb.setThumbTintList(android.content.res.ColorStateList.valueOf(acc));
				}
				if (gold(v.getBackgroundTintList())) v.setBackgroundTintList(android.content.res.ColorStateList.valueOf(acc));
				if (v instanceof ViewGroup g) for (int i = 0; i < g.getChildCount(); i++) walk(g.getChildAt(i), acc);
			} catch (Throwable ignore) {
			}
		}
	}
	// Kart simge rengi ve simge dairesi zemini (NAMES ile aynı sırada)
	private static final int[] TILE_FG = {0xFF6FA8DC, 0xFFA98BE0, 0xFFE07A72, 0xFF6CC49A, 0xFFE0A34A, 0xFF8FA3E8,
			0xFF5FC3D9, 0xFFA3A5AD, 0xFFD98BC8, 0xFFE58BC0, 0xFFE07A72, 0xFF6CC49A, 0xFFF0B04A, 0xFF7FB2F0, 0xFF6CC49A, 0xFF7FB2F0};
	private static final int[] TILE_BG = {0xFF1C2A38, 0xFF2A2238, 0xFF3A2222, 0xFF1E3229, 0xFF382D1C, 0xFF1F2538,
			0xFF1A2F35, 0xFF26272C, 0xFF33202F, 0xFF352030, 0xFF3A2222, 0xFF1E3229, 0xFF382D1C, 0xFF1C2A38, 0xFF1E3229, 0xFF1C2A38};
	private static final String[] NAMES =
			{"TV", "Radyo", "YouTube", "Web", "Favoriler", "Listeler", "Asistan", "Ayarlar", "Uygulamalar",
					"Müzik", "YouTube Müzik", "Haritalar", "Benzinlik", "Arabam nerede", "Telefon", "Mesajlar"};
	private static final String[] SUBS =
			{"Canlı kanallar", "Canlı radyo", "Videolar", "İnternet", "Sevdikleriniz",
					"Çalma listeleri", "Sesle kontrol", "Uygulama ayarları", "Telefon uygulamaları",
					"MP3 çalar", "Şarkılar ve listeler", "Google Haritalar", "En yakın istasyonlar",
					"Park yeri", "Arama ve kişiler", "WhatsApp ve SMS"};
	private static final int[][] COLORS = {
			{0xFF00C6FF, 0xFF0072FF}, {0xFF8E2DE2, 0xFFB621FE}, {0xFFFF416C, 0xFFFF4B2B},
			{0xFF11998E, 0xFF38EF7D}, {0xFFF7971E, 0xFFFFC23E}, {0xFF4568DC, 0xFFB06AB3},
			{0xFF00B4DB, 0xFF0083B0}, {0xFF5B6573, 0xFF39424E}, {0xFFFC5C7D, 0xFF6A82FB},
			{0xFFF953C6, 0xFFB91D73}, {0xFFFF3B30, 0xFFB3001B}, {0xFF34A853, 0xFF1A73E8},
			{0xFFF7971E, 0xFFE8501A}, {0xFF4568DC, 0xFF1A73E8}, {0xFF11998E, 0xFF1D9E75}, {0xFF2F80ED, 0xFF56CCF2}};

	// Çizim ikonları (24x24 ızgarada)
	private static final int IC_BACK = 0, IC_HOME = 1, IC_POWER = 2, IC_CHEVRON = 3,
			IC_SEARCH = 4, IC_ADD = 5, IC_DELETE = 6, IC_MIC = 7,
			IC_TV = 8, IC_RADIO = 9, IC_PLAY = 10, IC_WEB = 11, IC_STAR = 12, IC_LIST = 13,
			IC_SETTINGS = 14, IC_GRID = 15, IC_ROWS = 16, IC_APPS = 17,
			IC_MUSIC = 18, IC_YTMUSIC = 19, IC_MAP = 20,
			IC_PREV = 21, IC_NEXT = 22, IC_PAUSE = 23, IC_PLAY2 = 24, IC_EDIT = 25, IC_UP = 26,
			IC_DOWN = 27, IC_CHECK = 28, IC_SPLIT = 29, IC_TIMER = 30, IC_REC = 31, IC_CLOSE = 32,
			IC_FUEL = 33, IC_CAR = 34, IC_REFRESH = 35, IC_LOCK = 36, IC_HEART = 37, IC_REPEAT = 38, IC_SHUFFLE = 39,
			IC_PHONE = 40, IC_MSG = 41;
	// Kart simgeleri (NAMES ile aynı sırada)
	private static final int[] CARD_ICONS =
			{IC_TV, IC_RADIO, IC_PLAY, IC_WEB, IC_STAR, IC_LIST, IC_MIC, IC_SETTINGS, IC_APPS, IC_MUSIC, IC_YTMUSIC, IC_MAP, IC_FUEL, IC_CAR, IC_PHONE, IC_MSG};

	private TextView speed;
	private GaugeView gauge;
	private TextView compass;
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

	// ---- Ana ekran (Tasarım B: Gün Batımı, cam kartlar) ----
	private static final String HOME_PREFS = "seyir_home";
	private static final int[] DEFAULT_ORDER = {0, 1, 2, 10, 11, 3, 4, 7, 5, 6, 8, 9, 12, 13, 14, 15};
	static final String[] BG_NAMES = {"Gün Batımı", "Gece", "Koyu", "Karbon"};
	private static final int[][] BG_COLORS = {
			{0xFF1B0B3A, 0xFF5B1B5E, 0xFFB0306F}, {0xFF071026, 0xFF0E2350, 0xFF2B1055},
			{0xFF0B0B0C, 0xFF121318, 0xFF1A1B21}, {0xFF111214, 0xFF111214, 0xFF111214}};

	private FrameLayout container;
	private int builtLand = -1;
	private TextView npTitle, npSub;
	/** Ana sayfada TV görüntüsünün gösterildiği alan (TV çalarken sadece ses gelmesin). */
	private FrameLayout videoSlot;
	private VideoView miniVideo;
	private boolean slotKeepsSpace;
	private View headerView;
	private ImageView npPlay;
	private LineIcon npPlayIcon;
	/** Seyir dışında çalan uygulama (YouTube, Spotify...) — kartta o gösteriliyorsa. */
	private android.media.session.MediaController npExt;
	private Bars npBars;
	private ImageView npArt;
	private int npArtPad;
	private Object npArtKey;
	private TextView[] dashViews;
	private android.webkit.WebView mapWeb;

	@Nullable
	@Override
	public View onCreateView(@NonNull LayoutInflater inf, @Nullable ViewGroup parent,
													 @Nullable Bundle state) {
		Context ctx = inf.getContext();
		applyTheme(ctx);
		container = new FrameLayout(ctx);
		// Ekran yönü değişince (yatay/dikey) düzeni yeniden kur
		container.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
			int w = r - l, h = b - t;
			if (w == 0 || h == 0) return;
			int land = (w > h) ? 1 : 0;
			if (land != builtLand) v.post(this::rebuild);
		});
		return container;
	}

	/** Ana ekranı ayarlara göre baştan çizer (düzenleme sonrası ve yön değişince). */
	void rebuild() {
		if ((container == null) || (getContext() == null)) return;
		Context ctx = container.getContext();
		int w = container.getWidth(), h = container.getHeight();
		boolean land = (w > 0 && h > 0) ? (w > h)
				: (getResources().getDisplayMetrics().widthPixels > getResources().getDisplayMetrics().heightPixels);
		builtLand = land ? 1 : 0;
		migrateDesignB(ctx);
		applyTheme(ctx);
		restoreYoutube();
		releaseMiniVideo(null);
		miniVideo = null;
		headerView = null;
		winLayer = null;
		taskBadge = null;
		taskMini = null;
		cockInfo = null;
		limitTv = null;
		liveViews.clear();
		Phone.host = null;
		MsgScreen.host = null;
		releaseMap();
		dashViews = null;
		npBars = null;
		npArt = null;
		npArtKey = null;
		container.removeAllViews();
		container.setBackground(((themeId == 0) || homePrefs(ctx).getBoolean("bg_all", false))
				? homeBackground(prefBg(ctx)) : themeBackground());
		View body;
		int lay = THEME_LAYOUT[themeId];
		if (!land) body = (lay == L_BIG) ? buildBig(ctx, false) : buildPortrait(ctx);
		else if (lay == L_COCKPIT) body = buildCockpit(ctx);
		else if (lay == L_SIDE) body = buildSide(ctx);
		else if (lay == L_BIG) body = buildBig(ctx, true);
		else if (lay == L_CAROUSEL) body = buildCarousel(ctx);
		else if (lay == L_DASH) body = buildDash(ctx);
		else if (lay == L_TASK) body = buildTaskbar(ctx);
		else body = buildLandscape(ctx);
		container.addView(body,
				new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
		updateNowPlaying();
	}

	/**
	 * Tasarım B'ye bir kez geçiş: Karbon zemin; Müzik, Listeler, Uygulamalar ve Asistan kartları
	 * gizli (Asistan artık sol üstteki mikrofon); kart sırası B'deki gibi. Sonra kalemle değiştirilebilir.
	 */
	private static void migrateDesignB(Context ctx) {
		SharedPreferences p = homePrefs(ctx);
		if (p.getBoolean("design_b", false) && !p.getBoolean("apps_card_v1", false)) {
			// Uygulamalar kartı yeniden görünsün (telefon uygulamalarını araçta açmak için)
			java.util.Set<Integer> h = prefHidden(ctx);
			h.remove(8);
			java.util.List<Integer> o = new java.util.ArrayList<>();
			for (int v : prefOrder(ctx)) o.add(v);
			saveOrder(ctx, o, h);
			p.edit().putBoolean("apps_card_v1", true).apply();
		}
		if (p.getBoolean("design_b", false)) return;
		java.util.List<Integer> order = new java.util.ArrayList<>();
		for (int i : DEFAULT_ORDER) order.add(i);
		java.util.Set<Integer> hidden = new java.util.HashSet<>(java.util.Arrays.asList(5, 6, 8, 9));
		saveOrder(ctx, order, hidden);
		p.edit().putInt("bg", 3).putBoolean("design_b", true).apply();
	}

	private Drawable homeBackground(int bg) {
		if (bg == 3) return new android.graphics.drawable.ColorDrawable(BG_COLORS[3][0]);
		int[] c = BG_COLORS[Math.max(0, Math.min(bg, BG_COLORS.length - 1))];
		GradientDrawable base = new GradientDrawable(GradientDrawable.Orientation.TL_BR, c);
		GradientDrawable glow = new GradientDrawable();
		glow.setGradientType(GradientDrawable.RADIAL_GRADIENT);
		glow.setColors(new int[]{(bg == 0) ? 0x8CFF9A5A : 0x40D9B25E, 0x00000000});
		glow.setGradientCenter(0.15f, 0.95f);
		glow.setGradientRadius(dp(520));
		return new LayerDrawable(new Drawable[]{base, glow});
	}

	private GradientDrawable glass(int radiusDp) {
		GradientDrawable g = new GradientDrawable();
		g.setCornerRadius(dp(radiusDp));
		g.setColor(CARD);
		g.setStroke(dp(1), CARD_STROKE);
		return g;
	}

	/** Temanın zemini: düz renk yerine vurgu rengine ve mora kayan canlı geçiş. */
	private Drawable themeBackground() {
		int bg = THEME_COLORS[themeId][0];
		SharedPreferences hp = homePrefs(requireContext());
		int tint = hp.getInt("bg_tint", 0);
		int acc = (tint != 0) ? tint : AMBER;
		// Canlılık: 0 Canlı, 1 Orta, 2 Sade, 3 Koyu (göz yormasın diye kullanıcı seçer)
		float f = new float[]{1f, 0.6f, 0.3f, 0f}[Math.max(0, Math.min(3, hp.getInt("bg_level", 0)))];
		int c2 = (tint != 0) ? mix(tint, 0xFF1E1B4B, 0.5f) : 0xFF3730A3;
		int c3 = (tint != 0) ? mix(tint, 0xFF000000, 0.35f) : 0xFFDB2777;
		// Zemin: vurgu renginden laciverte, oradan pembe-mora geçiş + iki renkli ışık parlaması
		GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
				new int[]{mix(bg, acc, 0.55f * f), mix(bg, c2, 0.75f * f), mix(bg, c3, 0.6f * f)});
		if (f == 0f) return g;
		int ga = (int) (0x66 * f) << 24;
		GradientDrawable glow1 = new GradientDrawable();
		glow1.setGradientType(GradientDrawable.RADIAL_GRADIENT);
		glow1.setGradientRadius(dp(420));
		glow1.setGradientCenter(0.15f, 0.2f);
		glow1.setColors(new int[]{ga | ((tint != 0) ? (mix(tint, 0xFFFFFFFF, 0.3f) & 0xFFFFFF) : 0x22D3EE), 0});
		GradientDrawable glow2 = new GradientDrawable();
		glow2.setGradientType(GradientDrawable.RADIAL_GRADIENT);
		glow2.setGradientRadius(dp(460));
		glow2.setGradientCenter(0.85f, 0.85f);
		glow2.setColors(new int[]{ga | ((tint != 0) ? (tint & 0xFFFFFF) : 0xF59E0B), 0});
		return new LayerDrawable(new Drawable[]{g, glow1, glow2});
	}

	static int mix(int a, int b, float t) {
		int r = (int) (((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
		int gg = (int) (((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
		int bb = (int) ((a & 255) * (1 - t) + (b & 255) * t);
		return 0xFF000000 | (r << 16) | (gg << 8) | bb;
	}

	/** Kart zemini: kartın kendi renginde canlı geçiş (cam zeminin üstünde). */
	private Drawable tileBg(int i, int radiusDp) {
		GradientDrawable tint = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
				new int[]{(COLORS[i][0] & 0x00FFFFFF) | 0x8C000000, (COLORS[i][1] & 0x00FFFFFF) | 0x40000000});
		tint.setCornerRadius(dp(radiusDp));
		GradientDrawable edge = new GradientDrawable();
		edge.setCornerRadius(dp(radiusDp));
		edge.setColor(0);
		edge.setStroke(dp(1), (COLORS[i][0] & 0x00FFFFFF) | 0x99000000);
		// Boncuk gibi kabarık: üstte parlak ışık, altta gölge
		GradientDrawable gloss = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
				new int[]{0x80FFFFFF, 0x26FFFFFF, 0x00000000, 0x14000000, 0x66000000});
		gloss.setCornerRadius(dp(radiusDp));
		return new LayerDrawable(new Drawable[]{glass(radiusDp), tint, gloss, edge});
	}

	/** Boncuk simge: renkli küre, üstte parlama, gölgeli. */
	private Drawable bubble(int c0, int c1) {
		GradientDrawable ball = new GradientDrawable();
		ball.setShape(GradientDrawable.OVAL);
		ball.setGradientType(GradientDrawable.RADIAL_GRADIENT);
		ball.setGradientCenter(0.35f, 0.3f);
		ball.setGradientRadius(dp(46));
		ball.setColors(new int[]{mix(c0, 0xFFFFFFFF, 0.55f), c0, mix(c1, 0xFF000000, 0.45f)});
		GradientDrawable shine = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
				new int[]{0xCCFFFFFF, 0x00FFFFFF});
		shine.setShape(GradientDrawable.OVAL);
		GradientDrawable rim = new GradientDrawable();
		rim.setShape(GradientDrawable.OVAL);
		rim.setColor(0);
		rim.setStroke(dp(1), 0x80FFFFFF);
		// alttan yansıyan ışık: küre daha yuvarlak görünsün
		GradientDrawable under = new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,
				new int[]{0x40FFFFFF, 0x00FFFFFF});
		under.setShape(GradientDrawable.OVAL);
		LayerDrawable ld = new LayerDrawable(new Drawable[]{ball, under, shine, rim});
		ld.setLayerInsetRelative(1, dp(10), dp(26), dp(10), dp(2));
		ld.setLayerInsetRelative(2, dp(8), dp(2), dp(8), dp(22));
		return ld;
	}

	private void bubbleShadow(View v) {
		v.setOutlineProvider(new android.view.ViewOutlineProvider() {
			@Override
			public void getOutline(View view, android.graphics.Outline o) {
				int sz = Math.min(view.getWidth(), view.getHeight());
				int l = (view.getWidth() - sz) / 2, t = (view.getHeight() - sz) / 2;
				o.setOval(l, t, l + sz, t + sz);
			}
		});
		v.setElevation(dp(10));
		v.setTranslationZ(dp(2));
	}

	/**
	 * Kart satırları: sığarsa eşit yükseklikte; fazlaysa aşağı yukarı kaydırılır, ekranda
	 * {@code visible} satır görünür.
	 */
	private View scrollRows(Context ctx, java.util.List<View> rows, int visible, int gapDp) {
		return scrollRows(ctx, rows, visible, gapDp, 0);
	}

	private View scrollRows(Context ctx, java.util.List<View> rows, int visible, int gapDp, int minRowDp) {
		LinearLayout c = col(ctx);
		if ((rows.size() <= visible) && (minRowDp == 0)) {
			for (int k = 0; k < rows.size(); k++) {
				var lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
				lp.setMargins(0, (k == 0) ? 0 : dp(gapDp), 0, 0);
				c.addView(rows.get(k), lp);
			}
			for (int k = rows.size(); k < visible; k++) {
				var lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
				lp.setMargins(0, dp(gapDp), 0, 0);
				c.addView(new View(ctx), lp);
			}
			return c;
		}
		android.widget.ScrollView sv = new android.widget.ScrollView(ctx);
		sv.setVerticalScrollBarEnabled(false);
		sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
		for (int k = 0; k < rows.size(); k++) {
			var lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(Math.max(64, minRowDp)));
			lp.setMargins(0, (k == 0) ? 0 : dp(gapDp), 0, 0);
			c.addView(rows.get(k), lp);
		}
		sv.addView(c, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
		sv.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
			int hh = b - t;
			if ((hh <= 0) || (hh == ob - ot)) return;
			int rowH = Math.max(dp(Math.max(40, minRowDp)), (hh - dp(gapDp) * (visible - 1)) / Math.max(1, visible));
			v.post(() -> {
				for (int k = 0; k < c.getChildCount(); k++) {
					var lp = (LinearLayout.LayoutParams) c.getChildAt(k).getLayoutParams();
					lp.height = rowH;
					c.getChildAt(k).setLayoutParams(lp);
				}
			});
		});
		return sv;
	}

	private View buildLandscape(Context ctx) {
		LinearLayout root = row(ctx);
		root.setPadding(dp(18), dp(14), dp(18), dp(14));

		LinearLayout left = col(ctx);
		left.addView(topBar(ctx), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
				ViewGroup.LayoutParams.WRAP_CONTENT));
		var hlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
		hlp.setMargins(0, dp(12), 0, 0);
		headerView = header(ctx, 84, true);
		left.addView(headerView, hlp);
		videoSlot = new FrameLayout(ctx);
		slotKeepsSpace = true;
		videoSlot.setVisibility(View.INVISIBLE);
		var vlp = h(1);
		vlp.setMargins(0, dp(12), 0, dp(12));
		left.addView(videoSlot, vlp);
		if (prefNowPlaying(ctx)) {
			left.addView(nowPlayingCard(ctx, true), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
					ViewGroup.LayoutParams.WRAP_CONTENT));
		}
		var rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
		rlp.setMargins(0, dp(10), 0, 0);
		left.addView(recentRow(ctx), rlp);
		root.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.38f));

		LinearLayout right = col(ctx);
		right.setPadding(dp(14), 0, 0, 0);
		right.addView(grid(ctx, 4), h(1));
		root.addView(right, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.62f));
		return root;
	}

	private View buildPortrait(Context ctx) {
		LinearLayout root = col(ctx);
		root.setPadding(dp(14), dp(12), dp(14), dp(12));
		root.addView(topBar(ctx));
		var hlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
		hlp.setMargins(dp(2), dp(14), 0, 0);
		root.addView(header(ctx, 70, false), hlp);
		videoSlot = new FrameLayout(ctx);
		slotKeepsSpace = false;
		videoSlot.setVisibility(View.GONE);
		var vlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(200));
		vlp.setMargins(0, dp(14), 0, 0);
		root.addView(videoSlot, vlp);
		if (prefNowPlaying(ctx)) {
			var lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
			lp.setMargins(0, dp(14), 0, dp(8));
			root.addView(nowPlayingCard(ctx, false), lp);
		}
		var rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
		rlp.setMargins(0, dp(4), 0, dp(10));
		root.addView(recentRow(ctx), rlp);
		root.addView(grid(ctx, 3, 124), h(1));
		return root;
	}

	/** Büyük saat, yanında hız ve GPS. */
	private View header(Context ctx, int clockSp, boolean infoBelow) {
		LinearLayout l = row(ctx);
		l.setGravity(Gravity.BOTTOM);
		TextClock clock = new TextClock(ctx);
		clock.setFormat24Hour("HH:mm");
		clock.setFormat12Hour("HH:mm");
		clock.setTextSize(clockSp);
		clock.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
		clock.setLetterSpacing(-0.03f);
		clock.setTextColor(0xFFF2F2F3);
		clock.setIncludeFontPadding(false);
		l.addView(clock);

		LinearLayout sp = col(ctx);
		sp.setPadding(dp(14), 0, 0, dp(8));
		LinearLayout srow = row(ctx);
		srow.setGravity(Gravity.BOTTOM);
		speed = new TextView(ctx);
		speed.setText("0");
		speed.setTextSize(24);
		speed.setTypeface(Typeface.DEFAULT_BOLD);
		speed.setTextColor(AMBER);
		speed.setIncludeFontPadding(false);
		TextView unit = new TextView(ctx);
		unit.setText(" km/s");
		unit.setTextSize(15);
		unit.setTextColor(TEXT_DIM);
		srow.addView(speed);
		srow.addView(unit);
		gps = new TextView(ctx);
		gps.setTextSize(11);
		setGps("GPS", TEXT_DIM);
		sp.addView(srow);
		sp.addView(gps);
		l.addView(sp);

		// Hava durumu, pusula / rakım, bugünkü yolculuk
		// Dikeyde saatin yanında alt alta; yatayda yer dar, saatin altında tek satır
		LinearLayout info = infoBelow ? row(ctx) : col(ctx);
		if (infoBelow) info.setGravity(Gravity.CENTER_VERTICAL);
		else info.setPadding(dp(18), 0, 0, dp(8));
		TextView[] it = new TextView[3];
		for (int i = 0; i < 3; i++) {
			TextView t = new TextView(ctx);
			t.setTextSize(i == 0 ? 15 : (infoBelow ? 13 : 12));
			t.setTextColor(i == 0 ? 0xFFE6E6E8 : TEXT_DIM);
			if (i == 0) t.setTypeface(Typeface.DEFAULT_BOLD);
			t.setSingleLine(true);
			t.setEllipsize(android.text.TextUtils.TruncateAt.END);
			if (infoBelow) {
				t.setPadding(0, 0, dp(14), 0);
				info.addView(t, (i == 2) ? new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
						: new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
			} else {
				info.addView(t);
			}
			it[i] = t;
		}
		Extra.bindInfo(it[0], it[1], it[2]);
		if (!infoBelow) {
			l.addView(info, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
			return l;
		}
		LinearLayout wrap = col(ctx);
		wrap.addView(l);
		var ilp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
		ilp.setMargins(dp(4), dp(6), 0, 0);
		wrap.addView(info, ilp);
		return wrap;
	}

	/** Son açılan 3 kanal / radyo: tek dokunuşla açılır. Hiç yoksa boş ve gizli. */
	private View recentRow(Context ctx) {
		LinearLayout l = row(ctx);
		l.setGravity(Gravity.CENTER_VERTICAL);
		var rec = Extra.recents(ctx);
		if (rec.isEmpty()) {
			l.setVisibility(View.GONE);
			return l;
		}
		for (int i = 0; i < rec.size(); i++) {
			String[] r = rec.get(i);
			LinearLayout chip = row(ctx);
			chip.setGravity(Gravity.CENTER_VERTICAL);
			chip.setPadding(dp(12), 0, dp(12), 0);
			GradientDrawable bg = new GradientDrawable();
			bg.setCornerRadius(dp(14));
			bg.setColor(0xFF17181C);
			bg.setStroke(dp(1), 0xFF2C2D33);
			chip.setBackground(bg);
			ImageView ic = new ImageView(ctx);
			ic.setImageDrawable(new LineIcon("tv".equals(r[0]) ? IC_TV : IC_RADIO, AMBER, dp(2)));
			chip.addView(ic, new LinearLayout.LayoutParams(dp(20), dp(20)));
			TextView t = new TextView(ctx);
			t.setText(r[1]);
			t.setTextSize(14);
			t.setTextColor(0xFFE6E6E8);
			t.setSingleLine(true);
			t.setEllipsize(android.text.TextUtils.TruncateAt.END);
			t.setPadding(dp(8), 0, 0, 0);
			chip.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
			chip.setClickable(true);
			chip.setContentDescription("Son açılan: " + r[1]);
			chip.setOnClickListener(v -> Extra.playRecent(MainActivityDelegate.get(v.getContext()), r));
			var lp = new LinearLayout.LayoutParams(0, dp(46), 1f);
			if (i > 0) lp.setMargins(dp(8), 0, 0, 0);
			l.addView(chip, lp);
		}
		for (int i = rec.size(); i < 3; i++) l.addView(new View(ctx), new LinearLayout.LayoutParams(0, 1, 1f));
		return l;
	}

	/** Üst sıra: sol köşede Jarvis mikrofonu, tarih, düzenle ve çıkış. */
	private View topBar(Context ctx) {
		LinearLayout l = row(ctx);
		l.setGravity(Gravity.CENTER_VERTICAL);
		ImageView mic = new ImageView(ctx);
		mic.setImageDrawable(new LineIcon(IC_MIC, 0xFF111214, dp(2)));
		int mp = dp(11);
		mic.setPadding(mp, mp, mp, mp);
		GradientDrawable mg = new GradientDrawable();
		mg.setShape(GradientDrawable.OVAL);
		mg.setColor(AMBER);
		mic.setBackground(mg);
		mic.setContentDescription("Sesli asistan");
		mic.setClickable(true);
		mic.setOnClickListener(v -> openAssistant(MainActivityDelegate.get(v.getContext())));
		l.addView(mic, new LinearLayout.LayoutParams(dp(44), dp(44)));

		TextClock date = new TextClock(ctx);
		date.setFormat24Hour("EEEE, d MMMM");
		date.setFormat12Hour("EEEE, d MMMM");
		date.setTextSize(14);
		date.setTextColor(TEXT_DIM);
		date.setPadding(dp(12), 0, dp(8), 0);
		date.setSingleLine(true);
		l.addView(date, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

		View timer = roundIconButton(ctx, IC_TIMER, dp(44));
		timer.setContentDescription("Uyku zamanlayıcı");
		timer.setOnClickListener(v -> Extra.sleepMenu(MainActivityDelegate.get(v.getContext())));
		View edit = roundIconButton(ctx, IC_EDIT, dp(44));
		edit.setContentDescription("Düzenle");
		edit.setOnClickListener(v -> HomeEditor.show(MainActivityDelegate.get(v.getContext()), this));
		View exit = roundIconButton(ctx, IC_POWER, dp(44));
		exit.setContentDescription("Çıkış");
		exit.setOnClickListener(v -> Dock.exit(MainActivityDelegate.get(v.getContext())));
		// Düzenle düğmesi ekranda yok: Ayarlar > Seyir > "Ana sayfayı düzenle" (ya da karta uzun bas)
		var lp1 = new LinearLayout.LayoutParams(dp(44), dp(44));
		lp1.setMargins(dp(10), 0, 0, 0);
		l.addView(timer, lp1);
		var lp2 = new LinearLayout.LayoutParams(dp(44), dp(44));
		lp2.setMargins(dp(10), 0, 0, 0);
		l.addView(exit, lp2);
		return l;
	}

	/** Şimdi çalıyor kartı: üstte simge + ad + durum, altta önceki / oynat-duraklat / sonraki. */
	// ---- WhatsApp videoları: WhatsApp'ın indirdiği klasörden; Seyir'de tam ekran (araç dururken görüntü) ----
	static final class WaVideo {
		private static final String TAG = "seyir_wavideo";
		private static java.util.List<java.io.File> cache;
		private static long cacheAt;
		private static final java.util.Map<String, android.graphics.Bitmap> THUMB = new java.util.HashMap<>();
		private static final java.util.concurrent.ExecutorService EX = java.util.concurrent.Executors.newSingleThreadExecutor();

		static boolean ok(Context ctx) {
			if (android.os.Build.VERSION.SDK_INT >= 30) return android.os.Environment.isExternalStorageManager();
			return ctx.checkSelfPermission(android.Manifest.permission.READ_EXTERNAL_STORAGE)
					== android.content.pm.PackageManager.PERMISSION_GRANTED;
		}

		static void grant(Context ctx, Runnable done) {
			if (!seyirShizukuReady()) {
				try {
					Intent i = new Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
							android.net.Uri.parse("package:" + ctx.getPackageName())).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
					ctx.startActivity(i);
				} catch (Throwable ex) {
					Toast.makeText(ctx, "Telefonda Ayarlar > Seyir > Tüm dosyalara erişim'i açın", Toast.LENGTH_LONG).show();
				}
				return;
			}
			String p = ctx.getPackageName();
			new Thread(() -> {
				seyirShell("appops set " + p + " MANAGE_EXTERNAL_STORAGE allow");
				seyirShell("pm grant " + p + " android.permission.READ_EXTERNAL_STORAGE");
				MAPS_H.postDelayed(done, 800);
			}, "SeyirFilesPerm").start();
		}

		static java.util.List<java.io.File> list() {
			long now = SystemClock.uptimeMillis();
			if ((cache != null) && (now - cacheAt < 10000)) return cache;
			java.util.List<java.io.File> l = new java.util.ArrayList<>();
			String root = android.os.Environment.getExternalStorageDirectory().getPath();
			String[] dirs = {root + "/Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Video",
					root + "/WhatsApp/Media/WhatsApp Video",
					root + "/Android/media/com.whatsapp.w4b/WhatsApp Business/Media/WhatsApp Business Video"};
			for (String d : dirs) {
				java.io.File[] fs = new java.io.File(d).listFiles();
				if (fs == null) continue;
				for (java.io.File f : fs) {
					String n = f.getName().toLowerCase(java.util.Locale.ROOT);
					if (f.isFile() && (f.length() > 0) && (n.endsWith(".mp4") || n.endsWith(".3gp") || n.endsWith(".mkv")
							|| n.endsWith(".webm") || n.endsWith(".mov"))) l.add(f);
				}
			}
			l.sort((x, y) -> Long.compare(y.lastModified(), x.lastModified()));
			cache = l;
			cacheAt = now;
			return l;
		}

		/** Mesajla aynı anlarda (3 dk içinde) inen video. */
		static java.io.File near(long at) {
			java.io.File best = null;
			long bd = 180000;
			for (java.io.File f : list()) {
				long dd = Math.abs(f.lastModified() - at);
				if (dd < bd) {
					bd = dd;
					best = f;
				}
			}
			return best;
		}

		static void thumb(ImageView iv, java.io.File f) {
			String k = f.getPath();
			iv.setTag(k);
			android.graphics.Bitmap b = THUMB.get(k);
			if (b != null) {
				iv.setImageBitmap(b);
				return;
			}
			EX.execute(() -> {
				android.graphics.Bitmap bm = null;
				try {
					if (android.os.Build.VERSION.SDK_INT >= 29)
						bm = android.media.ThumbnailUtils.createVideoThumbnail(f, new android.util.Size(320, 180), null);
				} catch (Throwable ignore) {
				}
				android.graphics.Bitmap fb = bm;
				if (fb != null) iv.post(() -> {
					THUMB.put(k, fb);
					if (k.equals(iv.getTag())) iv.setImageBitmap(fb);
				});
			});
		}

		static String when(long t) {
			java.util.Calendar c = java.util.Calendar.getInstance(), n = java.util.Calendar.getInstance();
			c.setTimeInMillis(t);
			String hm = new java.text.SimpleDateFormat("HH:mm", TR).format(new java.util.Date(t));
			if (c.get(java.util.Calendar.DAY_OF_YEAR) == n.get(java.util.Calendar.DAY_OF_YEAR)
					&& c.get(java.util.Calendar.YEAR) == n.get(java.util.Calendar.YEAR)) return "Bugün " + hm;
			n.add(java.util.Calendar.DAY_OF_YEAR, -1);
			if (c.get(java.util.Calendar.DAY_OF_YEAR) == n.get(java.util.Calendar.DAY_OF_YEAR)
					&& c.get(java.util.Calendar.YEAR) == n.get(java.util.Calendar.YEAR)) return "Dün " + hm;
			return new java.text.SimpleDateFormat("d MMM HH:mm", TR).format(new java.util.Date(t));
		}

		/** Mesajlar'daki "Videolar" bölümü. */
		static void into(MainActivityDelegate a, Context ctx, float d, LinearLayout lst, Runnable rebuild) {
			TextView info = new TextView(ctx);
			info.setTextSize(14);
			info.setTextColor(TEXT_DIM);
			info.setPadding((int) (4 * d), (int) (12 * d), 0, (int) (6 * d));
			if (!ok(ctx)) {
				info.setText("WhatsApp'ın indirdiği videoları görmek için Seyir'e dosya erişimi gerekiyor.");
				lst.addView(info);
				TextView b = new TextView(ctx);
				b.setText("Erişim ver");
				b.setTextSize(16);
				b.setTypeface(Typeface.DEFAULT_BOLD);
				b.setTextColor(0xFF111214);
				b.setGravity(Gravity.CENTER);
				GradientDrawable g = new GradientDrawable();
				g.setCornerRadius(24 * d);
				g.setColor(AMBER);
				b.setBackground(g);
				b.setOnClickListener(v -> grant(ctx, () -> {
					cache = null;
					rebuild.run();
				}));
				lst.addView(b, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (int) (52 * d)));
				return;
			}
			java.util.List<java.io.File> fs = list();
			if (fs.isEmpty()) {
				info.setText("Henüz video yok. WhatsApp'ta Ayarlar > Depolama ve veriler > Otomatik medya indirme > "
						+ "Videolar açık olmalı; gelen videolar burada çıkar.");
				lst.addView(info);
				return;
			}
			info.setText("Gelen videolar (en yeni üstte) · araç dururken görüntülü oynar");
			lst.addView(info);
			for (int i = 0; (i < fs.size()) && (i < 40); i++) {
				java.io.File f = fs.get(i);
				LinearLayout r = new LinearLayout(ctx);
				r.setGravity(Gravity.CENTER_VERTICAL);
				r.setPadding((int) (8 * d), (int) (8 * d), (int) (12 * d), (int) (8 * d));
				r.setBackground(MsgScreen.card(d, false));
				FrameLayout tb = new FrameLayout(ctx);
				ImageView iv = new ImageView(ctx);
				iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
				iv.setBackgroundColor(0xFF000000);
				iv.setClipToOutline(true);
				iv.setOutlineProvider(new android.view.ViewOutlineProvider() {
					@Override
					public void getOutline(View v, android.graphics.Outline o) {
						o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), 10 * d);
					}
				});
				tb.addView(iv, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
				ImageView pl = new ImageView(ctx);
				pl.setImageDrawable(new LineIcon(IC_PLAY2, 0xFFFFFFFF, (int) (2 * d)));
				tb.addView(pl, new FrameLayout.LayoutParams((int) (28 * d), (int) (28 * d), Gravity.CENTER));
				thumb(iv, f);
				r.addView(tb, new LinearLayout.LayoutParams((int) (128 * d), (int) (72 * d)));
				LinearLayout tx = new LinearLayout(ctx);
				tx.setOrientation(LinearLayout.VERTICAL);
				tx.setPadding((int) (12 * d), 0, 0, 0);
				TextView t1 = new TextView(ctx);
				t1.setText(when(f.lastModified()));
				t1.setTextSize(17);
				t1.setTypeface(Typeface.DEFAULT_BOLD);
				t1.setTextColor(TEXT);
				TextView t2 = new TextView(ctx);
				t2.setText(String.format(TR, "%.1f MB", f.length() / 1048576.0));
				t2.setTextSize(14);
				t2.setTextColor(TEXT_DIM);
				tx.addView(t1);
				tx.addView(t2);
				r.addView(tx, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
				r.setOnClickListener(v -> play(a, f));
				var lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
				lp.topMargin = (int) (8 * d);
				lst.addView(r, lp);
			}
		}

		/** Tam ekran oynatıcı. Araç hareket ederken görüntü kapanır, ses devam eder. */
		static void play(MainActivityDelegate a, java.io.File f) {
			View cv = a.findViewById(android.R.id.content);
			if (!(cv instanceof FrameLayout fl)) return;
			Context ctx = fl.getContext();
			float d = ctx.getResources().getDisplayMetrics().density;
			View old = fl.findViewWithTag(TAG);
			if (old != null) fl.removeView(old);
			// Çalan radyo / müzik dursun
			try {
				var cb = a.getMediaSessionCallback();
				if ((cb != null) && cb.isPlaying()) cb.onPause();
				seyirYtmMedia(2, false);
			} catch (Throwable ignore) {
			}
			FrameLayout root = new FrameLayout(ctx);
			root.setTag(TAG);
			root.setBackgroundColor(Color.BLACK);
			root.setClickable(true);
			root.setElevation(130 * d);
			android.widget.VideoView vv = new android.widget.VideoView(ctx);
			root.addView(vv, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER));
			TextView block = new TextView(ctx);
			block.setText("Araç hareket halinde\nGörüntü kapalı, ses devam ediyor");
			block.setTextSize(20);
			block.setTypeface(Typeface.DEFAULT_BOLD);
			block.setTextColor(Color.WHITE);
			block.setGravity(Gravity.CENTER);
			block.setBackgroundColor(Color.BLACK);
			block.setVisibility(View.GONE);
			root.addView(block, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
			// Alt çubuk: kapat · oynat/duraklat · ilerleme · süre
			LinearLayout bar = new LinearLayout(ctx);
			bar.setGravity(Gravity.CENTER_VERTICAL);
			int bp = (int) (14 * d);
			bar.setPadding(bp, bp, bp, bp);
			bar.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP, new int[]{0xE6000000, 0x00000000}));
			View close = Dock.circle(ctx, d, IC_CLOSE, 54, 0xFFFF6B6B, 0xCC1A1B1F, 0xFFE24B4A, 1, null);
			LineIcon pi = new LineIcon(IC_PAUSE, 0xFF111214, (int) (2 * d));
			ImageView pp = new ImageView(ctx);
			pp.setImageDrawable(pi);
			int ppp = (int) (14 * d);
			pp.setPadding(ppp, ppp, ppp, ppp);
			GradientDrawable pg = new GradientDrawable();
			pg.setShape(GradientDrawable.OVAL);
			pg.setColor(AMBER);
			pp.setBackground(pg);
			android.widget.SeekBar sk = new android.widget.SeekBar(ctx);
			sk.setMax(1000);
			TextView tm = new TextView(ctx);
			tm.setTextColor(Color.WHITE);
			tm.setTextSize(15);
			tm.setTypeface(Typeface.DEFAULT_BOLD);
			bar.addView(close, new LinearLayout.LayoutParams((int) (54 * d), (int) (54 * d)));
			var pl = new LinearLayout.LayoutParams((int) (60 * d), (int) (60 * d));
			pl.leftMargin = (int) (14 * d);
			bar.addView(pp, pl);
			bar.addView(sk, new LinearLayout.LayoutParams(0, (int) (44 * d), 1f));
			bar.addView(tm);
			root.addView(bar, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));
			fl.addView(root, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

			Runnable[] tick = new Runnable[1];
			Runnable shut = () -> {
				MAPS_H.removeCallbacks(tick[0]);
				try {
					vv.stopPlayback();
				} catch (Throwable ignore) {
				}
				fl.removeView(root);
			};
			close.setOnClickListener(v -> shut.run());
			pp.setOnClickListener(v -> {
				if (vv.isPlaying()) vv.pause();
				else vv.start();
				pi.setType(vv.isPlaying() ? IC_PAUSE : IC_PLAY2);
				pp.invalidate();
			});
			sk.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
				public void onProgressChanged(android.widget.SeekBar s, int p, boolean user) {
					if (user && (vv.getDuration() > 0)) vv.seekTo((int) ((long) vv.getDuration() * p / 1000));
				}

				public void onStartTrackingTouch(android.widget.SeekBar s) {
				}

				public void onStopTrackingTouch(android.widget.SeekBar s) {
				}
			});
			vv.setOnCompletionListener(mp -> {
				pi.setType(IC_PLAY2);
				pp.invalidate();
			});
			vv.setOnErrorListener((mp, w, e) -> {
				Toast.makeText(ctx, "Video oynatılamadı", Toast.LENGTH_SHORT).show();
				shut.run();
				return true;
			});
			tick[0] = () -> {
				if (!root.isAttachedToWindow()) return;
				int dur = vv.getDuration(), pos = vv.getCurrentPosition();
				if (dur > 0) {
					sk.setProgress((int) ((long) pos * 1000 / dur));
					tm.setText(String.format(java.util.Locale.ROOT, "  %d:%02d / %d:%02d", pos / 60000, (pos / 1000) % 60, dur / 60000, (dur / 1000) % 60));
				}
				boolean moving = Extra.speedKmh > 8;
				block.setVisibility(moving ? View.VISIBLE : View.GONE);
				MAPS_H.postDelayed(tick[0], 500);
			};
			vv.setVideoURI(android.net.Uri.fromFile(f));
			vv.setOnPreparedListener(mp -> {
				vv.start();
				tick[0].run();
			});
		}
	}

	// ---- Yan panel: ekranın sağında ikinci bir Seyir ekranı (harita ya da telefon uygulaması solda) ----
	static final class SidePanel {
		static boolean on;
		static final String TAG = "seyir_side";

		private static SharedPreferences prefs(Context c) {
			return c.getSharedPreferences("seyir_extra", Context.MODE_PRIVATE);
		}

		/** Panel solda mı (sürücü tarafı tercihi). */
		static boolean left(Context c) {
			return prefs(c).getBoolean("side_left", false);
		}

		static int width(FrameLayout fl) {
			float d = fl.getResources().getDisplayMetrics().density;
			float f = prefs(fl.getContext()).getFloat("side_frac", 0.34f);
			return (int) Math.max(260 * d, fl.getWidth() * f);
		}

		/** Ana ekrana / harita ekranına panelin yanındaki boşluğu ver. */
		static void margins(FrameLayout fl, FrameLayout.LayoutParams lp) {
			int w = on ? width(fl) : 0;
			boolean l = left(fl.getContext());
			lp.leftMargin = l ? w : 0;
			lp.rightMargin = l ? 0 : w;
		}

		/** Seyir açılınca son düzen (yan panel + harita / uygulama) geri gelsin. */
		static void restore(MainActivityDelegate a) {
			SharedPreferences p = prefs(a.getContext());
			if (!p.getBoolean("side_on", false) || on) return;
			show(a);
			String what = p.getString("side_what", "");
			if ("map".equals(what)) {
				SeyirMap.show(a, null);
			} else if (what.startsWith("app:")) {
				String[] pc = what.substring(4).split("/", 2);
				if (pc.length == 2) VdScreen.open(a, pc[0], pc[1], p.getString("side_label", "Uygulama"));
			}
		}

		static void remember(Context c, String what, String label) {
			if (on) prefs(c).edit().putString("side_what", what).putString("side_label", label).apply();
		}

		static void toggle(MainActivityDelegate a) {
			if (on) hide(a);
			else show(a);
		}

		static void hide(MainActivityDelegate a) {
			on = false;
			prefs(a.getContext()).edit().putBoolean("side_on", false).apply();
			View c = a.findViewById(android.R.id.content);
			if (c instanceof FrameLayout fl) {
				// Kapatınca ana ekran gelsin: panel, uygulama listesi ve harita kapanır
				for (String t : new String[]{TAG, "seyir_apps", "seyir_map"}) {
					View v = fl.findViewWithTag(t);
					if (v != null) fl.removeView(v);
				}
			}
			MsgScreen.host = null;
			try {
				Dock.home(a);
			} catch (Throwable ignore) {
			}
			fit(a, true);
			SeyirMap.speak("Yan panel kapandı");
		}

		/** Harita ve telefon uygulaması ekranı yan panele yer açsın. */
		static void fit(MainActivityDelegate a, boolean reopenVd) {
			View c = a.findViewById(android.R.id.content);
			if (!(c instanceof FrameLayout fl)) return;
			for (String t : new String[]{"seyir_map", "seyir_vd", "seyir_apps"}) {
				View v = fl.findViewWithTag(t);
				if ((v == null) || !(v.getLayoutParams() instanceof FrameLayout.LayoutParams lp)) continue;
				int ol = lp.leftMargin, or = lp.rightMargin;
				margins(fl, lp);
				if ((lp.leftMargin == ol) && (lp.rightMargin == or)) continue;
				v.setLayoutParams(lp);
				// Telefon uygulaması ekranı yeni boyutta yeniden açılır (görüntü sıkışmasın)
				if (reopenVd && "seyir_vd".equals(t)) VdScreen.reopen(a);
			}
			// Ana sayfa da panele yer açsın (kartların üstüne binmesin)
			HomeFragment hf = (taskHome == null) ? null : taskHome.get();
			View hv = (hf == null) ? null : hf.getView();
			if ((hv != null) && (hv.getLayoutParams() instanceof ViewGroup.MarginLayoutParams mp)) {
				int w = on ? width(fl) : 0;
				boolean l = left(fl.getContext());
				int nl = l ? w : 0, nr = l ? 0 : w;
				if ((mp.leftMargin != nl) || (mp.rightMargin != nr)) {
					mp.leftMargin = nl;
					mp.rightMargin = nr;
					hv.setLayoutParams(mp);
				}
			}
			View p = fl.findViewWithTag(TAG);
			if (p != null) p.bringToFront();
		}

		static void show(MainActivityDelegate a) {
			View cv = a.findViewById(android.R.id.content);
			if (!(cv instanceof FrameLayout fl)) return;
			on = true;
			prefs(a.getContext()).edit().putBoolean("side_on", true).apply();
			View old = fl.findViewWithTag(TAG);
			if (old != null) fl.removeView(old);
			Context ctx = fl.getContext();
			float d = ctx.getResources().getDisplayMetrics().density;
			boolean lft = left(ctx);
			FrameLayout box = new FrameLayout(ctx);
			box.setTag(TAG);
			box.setElevation(75 * d);
			LinearLayout p = new LinearLayout(ctx);
			p.setOrientation(LinearLayout.VERTICAL);
			p.setClickable(true);
			int pd = (int) (14 * d);
			p.setPadding(pd, pd, pd, pd);
			GradientDrawable bg = new GradientDrawable();
			bg.setColor(0xF2121419);
			bg.setStroke((int) (2 * d), 0xFF2A2D36);
			p.setBackground(bg);

			// Saat ve hız
			LinearLayout top = new LinearLayout(ctx);
			top.setGravity(Gravity.CENTER_VERTICAL);
			android.widget.TextClock clk = new android.widget.TextClock(ctx);
			clk.setFormat24Hour("HH:mm");
			clk.setTextSize(30);
			clk.setTypeface(Typeface.DEFAULT_BOLD);
			clk.setTextColor(Color.WHITE);
			top.addView(clk, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
			TextView spd = new TextView(ctx);
			spd.setTextSize(30);
			spd.setTypeface(Typeface.DEFAULT_BOLD);
			spd.setTextColor(AMBER);
			top.addView(spd);
			TextView un = new TextView(ctx);
			un.setText(" km/s");
			un.setTextSize(14);
			un.setTextColor(TEXT_DIM);
			top.addView(un);
			// Tarafları değiştir: panel sola / sağa
			TextView sw = new TextView(ctx);
			sw.setText("⇄");
			sw.setTextSize(22);
			sw.setTextColor(Color.WHITE);
			sw.setGravity(Gravity.CENTER);
			GradientDrawable swg = new GradientDrawable();
			swg.setShape(GradientDrawable.OVAL);
			swg.setColor(0xFF2A2D36);
			sw.setBackground(swg);
			sw.setContentDescription("Panelin tarafını değiştir");
			sw.setOnClickListener(v -> {
				prefs(ctx).edit().putBoolean("side_left", !left(ctx)).apply();
				show(a);
			});
			var swl = new LinearLayout.LayoutParams((int) (44 * d), (int) (44 * d));
			swl.leftMargin = (int) (10 * d);
			top.addView(sw, swl);
			p.addView(top);

			// Sekmeler: panelde ne görünsün
			String[] tabs = {"Radyo", "Mesajlar", "Hız", "YT Müzik"};
			int cur = prefs(ctx).getInt("side_tab", 0);
			android.widget.HorizontalScrollView ts = new android.widget.HorizontalScrollView(ctx);
			ts.setHorizontalScrollBarEnabled(false);
			LinearLayout tr = new LinearLayout(ctx);
			ts.addView(tr);
			for (int i = 0; i < tabs.length; i++) {
				final int ti = i;
				TextView tb = new TextView(ctx);
				tb.setText(tabs[i]);
				tb.setTextSize(15);
				tb.setTypeface(Typeface.DEFAULT_BOLD);
				tb.setGravity(Gravity.CENTER);
				tb.setPadding((int) (14 * d), 0, (int) (14 * d), 0);
				GradientDrawable tg = new GradientDrawable();
				tg.setCornerRadius(20 * d);
				tg.setColor((i == cur) ? AMBER : 0xFF2A2D36);
				tb.setBackground(tg);
				tb.setTextColor((i == cur) ? 0xFF111214 : Color.WHITE);
				tb.setOnClickListener(v -> {
					prefs(ctx).edit().putInt("side_tab", ti).apply();
					MsgScreen.host = null;
					show(a);
				});
				var tl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, (int) (40 * d));
				if (i > 0) tl.leftMargin = (int) (6 * d);
				tr.addView(tb, tl);
			}
			var tsl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
			tsl.topMargin = (int) (10 * d);
			p.addView(ts, tsl);
			FrameLayout content = new FrameLayout(ctx);
			var cl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
			cl.topMargin = (int) (8 * d);
			p.addView(content, cl);
			LinearLayout radio = new LinearLayout(ctx);
			radio.setOrientation(LinearLayout.VERTICAL);

			// Oynatıcı
			LinearLayout mini = Mini.make(a, ctx, d);
			var ml = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (int) (56 * d));
			ml.topMargin = (int) (4 * d);
			radio.addView(mini, ml);
			TextView none = new TextView(ctx);
			none.setText("Çalan bir şey yok · aşağıdan radyo seçin");
			none.setTextColor(TEXT_DIM);
			none.setTextSize(14);
			none.setPadding((int) (4 * d), (int) (12 * d), 0, 0);
			radio.addView(none);

			// Sık dinlenen radyolar
			TextView rh = new TextView(ctx);
			rh.setText("Sık dinlenen radyolar");
			rh.setTextColor(TEXT_DIM);
			rh.setTextSize(14);
			rh.setPadding((int) (4 * d), (int) (14 * d), 0, (int) (4 * d));
			radio.addView(rh);
			android.widget.ScrollView sv = new android.widget.ScrollView(ctx);
			LinearLayout list = new LinearLayout(ctx);
			list.setOrientation(LinearLayout.VERTICAL);
			sv.addView(list);
			radio.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
			java.util.List<String> top6 = RadioFav.top(ctx, 6);
			if (top6.isEmpty()) {
				TextView e = new TextView(ctx);
				e.setText("Radyo dinledikçe burada listelenir.");
				e.setTextColor(TEXT_DIM);
				e.setTextSize(14);
				list.addView(e);
			}
			for (String name : top6) {
				LinearLayout r = new LinearLayout(ctx);
				r.setGravity(Gravity.CENTER_VERTICAL);
				r.setPadding((int) (8 * d), (int) (6 * d), (int) (8 * d), (int) (6 * d));
				r.setBackground(MsgScreen.card(d, false));
				ImageView lg = new ImageView(ctx);
				java.io.File f = RadioFav.logo(ctx, name);
				android.graphics.Bitmap bm = f.exists() ? android.graphics.BitmapFactory.decodeFile(f.getPath()) : null;
				if (bm != null) {
					lg.setImageBitmap(bm);
					GradientDrawable lb = new GradientDrawable();
					lb.setCornerRadius(8 * d);
					lb.setColor(0xFFF4F4F6);
					lg.setBackground(lb);
					lg.setPadding((int) (2 * d), (int) (2 * d), (int) (2 * d), (int) (2 * d));
				} else {
					lg.setImageDrawable(new LineIcon(IC_RADIO, AMBER, (int) (2 * d)));
					lg.setPadding((int) (6 * d), (int) (6 * d), (int) (6 * d), (int) (6 * d));
				}
				r.addView(lg, new LinearLayout.LayoutParams((int) (40 * d), (int) (40 * d)));
				TextView n = new TextView(ctx);
				n.setText(name);
				n.setTextSize(16);
				n.setTypeface(Typeface.DEFAULT_BOLD);
				n.setTextColor(TEXT);
				n.setSingleLine(true);
				n.setEllipsize(android.text.TextUtils.TruncateAt.END);
				n.setPadding((int) (10 * d), 0, 0, 0);
				r.addView(n, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
				r.setOnClickListener(v -> {
					Extra.playRecent(a, new String[]{"radio", name});
					SeyirMap.speak(name);
				});
				var rl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
				rl.topMargin = (int) (6 * d);
				list.addView(r, rl);
			}

			// Seçili sekmenin içeriği
			TextView ytNext = new TextView(ctx);
			if (cur == 1) {
				// Mesajlar: pencere düzeninde (tek bölme, liste → sohbet)
				content.post(() -> MsgScreen.showIn(a, content));
			} else if (cur == 2) {
				SpeedDash sd = new SpeedDash(ctx, a);
				content.addView(sd, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
			} else if (cur == 3) {
				LinearLayout ym = new LinearLayout(ctx);
				ym.setOrientation(LinearLayout.VERTICAL);
				ym.setGravity(Gravity.CENTER_HORIZONTAL);
				ImageView art = new ImageView(ctx);
				art.setScaleType(ImageView.ScaleType.CENTER_CROP);
				art.setBackgroundColor(0xFF2A2D36);
				art.setClipToOutline(true);
				art.setOutlineProvider(new android.view.ViewOutlineProvider() {
					@Override
					public void getOutline(View v, android.graphics.Outline o) {
						o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), 16 * d);
					}
				});
				ym.addView(art, new LinearLayout.LayoutParams((int) (170 * d), (int) (170 * d)));
				TextView tt = new TextView(ctx);
				tt.setTextSize(19);
				tt.setTypeface(Typeface.DEFAULT_BOLD);
				tt.setTextColor(Color.WHITE);
				tt.setGravity(Gravity.CENTER);
				tt.setMaxLines(2);
				tt.setPadding(0, (int) (10 * d), 0, 0);
				ym.addView(tt);
				TextView ta = new TextView(ctx);
				ta.setTextSize(15);
				ta.setTextColor(TEXT_DIM);
				ta.setGravity(Gravity.CENTER);
				ym.addView(ta);
				LinearLayout ctl = new LinearLayout(ctx);
				ctl.setGravity(Gravity.CENTER);
				int[][] bs = {{IC_PREV, 4}, {IC_PLAY2, 1}, {IC_NEXT, 3}};
				for (int[] bb : bs) {
					ImageView iv = new ImageView(ctx);
					iv.setImageDrawable(new LineIcon(bb[0], (bb[1] == 1) ? 0xFF111214 : Color.WHITE, (int) (2 * d)));
					int ip = (int) (14 * d);
					iv.setPadding(ip, ip, ip, ip);
					GradientDrawable ig = new GradientDrawable();
					ig.setShape(GradientDrawable.OVAL);
					ig.setColor((bb[1] == 1) ? AMBER : 0xFF2A2D36);
					iv.setBackground(ig);
					final int k = bb[1];
					iv.setOnClickListener(v -> seyirYtmMedia(k, false));
					var il = new LinearLayout.LayoutParams((int) (58 * d), (int) (58 * d));
					il.setMargins((int) (8 * d), (int) (12 * d), (int) (8 * d), 0);
					ctl.addView(iv, il);
				}
				ym.addView(ctl);
				ytNext.setTextSize(14);
				ytNext.setTextColor(TEXT);
				ytNext.setGravity(Gravity.CENTER);
				ytNext.setPadding(0, (int) (12 * d), 0, 0);
				ym.addView(ytNext);
				TextView op = new TextView(ctx);
				op.setText("YouTube Müzik'i aç");
				op.setTextColor(AMBER);
				op.setTextSize(15);
				op.setPadding(0, (int) (12 * d), 0, 0);
				op.setOnClickListener(v -> openWebStatic(a, "https://music.youtube.com"));
				ym.addView(op);
				android.widget.ScrollView ysv = new android.widget.ScrollView(ctx);
				ysv.addView(ym);
				content.addView(ysv, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
				String[] lastArt = {""};
				Runnable yu = new Runnable() {
					@Override
					public void run() {
						if (!ym.isAttachedToWindow()) return;
						tt.setText(YtmDrive.sTitle.isEmpty() ? "YouTube Müzik'te çalan yok" : YtmDrive.sTitle);
						ta.setText(YtmDrive.sArtist);
						ytNext.setText(YtmDrive.sNext.isEmpty() ? "" : "Sıradaki: " + YtmDrive.sNext);
						String au = YtmDrive.sArt;
						if (!au.isEmpty() && !au.equals(lastArt[0])) {
							lastArt[0] = au;
							new Thread(() -> {
								android.graphics.Bitmap bm2 = YtmDrive.fetchBitmap(au);
								if (bm2 != null) art.post(() -> art.setImageBitmap(bm2));
							}, "SeyirSideArt").start();
						}
						ym.postDelayed(this, 1500);
					}
				};
				ym.post(yu);
			} else {
				content.addView(radio, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
			}

			// Alt düğmeler: sol tarafa ne gelsin
			LinearLayout br = new LinearLayout(ctx);
			br.setPadding(0, (int) (10 * d), 0, 0);
			String[] lbl = {"Harita", "Uygulama", "Kapat"};
			for (int i = 0; i < 3; i++) {
				final int k = i;
				TextView b = new TextView(ctx);
				b.setText(lbl[i]);
				b.setTextSize(15);
				b.setTypeface(Typeface.DEFAULT_BOLD);
				b.setGravity(Gravity.CENTER);
				GradientDrawable g = new GradientDrawable();
				g.setCornerRadius(24 * d);
				g.setColor((i == 2) ? 0xFF3A3D44 : AMBER);
				b.setBackground(g);
				b.setTextColor((i == 2) ? Color.WHITE : 0xFF111214);
				b.setOnClickListener(v -> {
					if (k == 0) {
						// Seyir'in kendi haritası: yan panelle birlikte çalışır (Google Haritalar web sayfası tüm ekranı kaplıyordu)
						remember(ctx, "map", "Harita");
						SeyirMap.show(a, null);
					} else if (k == 1) openPhoneApps(a);
					else hide(a);
				});
				var bl = new LinearLayout.LayoutParams(0, (int) (50 * d), (i == 2) ? 0.7f : 1f);
				if (i > 0) bl.leftMargin = (int) (8 * d);
				br.addView(b, bl);
			}
			p.addView(br);

			box.addView(p, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
			// Tutamak: panelin iç kenarı; sürükleyince panel genişler / daralır
			View grip = new View(ctx) {
				private final Paint gp = new Paint(Paint.ANTI_ALIAS_FLAG);

				@Override
				protected void onDraw(@NonNull Canvas c) {
					gp.setColor(AMBER);
					float cx = getWidth() / 2f, cy = getHeight() / 2f;
					c.drawRoundRect(cx - 3 * d, cy - 36 * d, cx + 3 * d, cy + 36 * d, 3 * d, 3 * d, gp);
				}
			};
			box.addView(grip, new FrameLayout.LayoutParams((int) (28 * d), ViewGroup.LayoutParams.MATCH_PARENT,
					lft ? Gravity.END : Gravity.START));
			var blp = new FrameLayout.LayoutParams(width(fl), ViewGroup.LayoutParams.MATCH_PARENT, lft ? Gravity.START : Gravity.END);
			grip.setOnTouchListener((v, e) -> {
				int W = fl.getWidth();
				if (W <= 0) return false;
				int[] loc = new int[2];
				fl.getLocationOnScreen(loc);
				float x = e.getRawX() - loc[0];
				int nw = (int) (lft ? x : (W - x));
				nw = Math.max((int) (260 * d), Math.min((int) (W * 0.6f), nw));
				switch (e.getActionMasked()) {
					case android.view.MotionEvent.ACTION_MOVE -> {
						blp.width = nw;
						box.setLayoutParams(blp);
					}
					case android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
						prefs(ctx).edit().putFloat("side_frac", nw / (float) W).apply();
						fit(a, true);
					}
					default -> {
					}
				}
				return true;
			});
			fl.addView(box, blp);
			fit(a, true);
			Runnable[] t = new Runnable[1];
			t[0] = () -> {
				if (!box.isAttachedToWindow()) return;
				spd.setText(String.valueOf(Math.round(Math.max(0, Extra.speedKmh))));
				try {
					Mini.update(mini, a);
				} catch (Throwable ignore) {
				}
				none.setVisibility((mini.getVisibility() == View.VISIBLE) ? View.GONE : View.VISIBLE);
				p.postDelayed(t[0], 1000);
			};
			p.post(t[0]);
			SeyirMap.speak("Yan panel açıldı. Soldaki tarafa harita ya da uygulama açabilirsiniz");
		}
	}

	// ---- Tam ekran hız göstergeleri: kaydırarak 6 farklı renkli tasarım; biri ortasında harita ----
	static final class SpeedDash extends View {
		static final String[] NAMES = {"Neon halka", "Klasik", "Gökkuşağı çubuk", "Spor", "Harita", "Dijital"};
		static final String TAG = "seyir_speeddash";
		int style;
		private float shown;
		private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
		private final android.graphics.RectF rf = new android.graphics.RectF();
		private android.graphics.Bitmap map;
		private double mapLat = Double.NaN, mapLon;
		private long mapAt;
		private boolean mapBusy;
		private final float d;
		private final MainActivityDelegate a;
		private final android.view.GestureDetector gd;
		private Runnable onStyle;

		SpeedDash(Context ctx, MainActivityDelegate a) {
			super(ctx);
			this.a = a;
			d = ctx.getResources().getDisplayMetrics().density;
			style = ctx.getSharedPreferences("seyir_extra", Context.MODE_PRIVATE).getInt("dash_style", 0) % NAMES.length;
			gd = new android.view.GestureDetector(ctx, new android.view.GestureDetector.SimpleOnGestureListener() {
				@Override
				public boolean onDown(@NonNull android.view.MotionEvent e) {
					return true;
				}

				@Override
				public boolean onFling(android.view.MotionEvent e1, @NonNull android.view.MotionEvent e2, float vx, float vy) {
					if (e1 == null) return false;
					float dx = e2.getX() - e1.getX();
					if ((Math.abs(dx) < 70 * d) || (Math.abs(dx) < Math.abs(e2.getY() - e1.getY()))) return false;
					setStyle(style + ((dx < 0) ? 1 : -1));
					return true;
				}

				@Override
				public boolean onSingleTapUp(@NonNull android.view.MotionEvent e) {
					if (style != 4) return false;
					float cx = getWidth() / 2f, cy = getHeight() / 2f, r = Math.min(getWidth(), getHeight()) * 0.27f;
					if (Math.hypot(e.getX() - cx, e.getY() - cy) <= r) {
						// Ortadaki haritaya dokununca Haritalar açılsın
						View c = a.findViewById(android.R.id.content);
						if (c instanceof FrameLayout fl) {
							View s = fl.findViewWithTag(TAG);
							if (s != null) fl.removeView(s);
						}
						if (SeyirMap.enabled(a)) SeyirMap.show(a, null);
						else if (!seyirCarMaps(a)) openWebStatic(a, "https://www.google.com/maps");
						return true;
					}
					return false;
				}
			});
			setOnTouchListener((v, e) -> gd.onTouchEvent(e));
			setKeepScreenOn(true);
		}

		void setStyle(int s) {
			style = ((s % NAMES.length) + NAMES.length) % NAMES.length;
			getContext().getSharedPreferences("seyir_extra", Context.MODE_PRIVATE).edit().putInt("dash_style", style).apply();
			if (onStyle != null) onStyle.run();
			invalidate();
		}

		private final Runnable tick = new Runnable() {
			@Override
			public void run() {
				if (!isAttachedToWindow()) return;
				float target = Math.max(0, Extra.speedKmh);
				shown += (target - shown) * 0.25f;
				if (Math.abs(target - shown) < 0.2f) shown = target;
				if (style == 4) loadMap();
				invalidate();
				postDelayed(this, 80);
			}
		};

		@Override
		protected void onAttachedToWindow() {
			super.onAttachedToWindow();
			post(tick);
		}

		private static int speedColor(float v) {
			float f = Math.min(1f, v / 160f);
			float[] h = {120 - 120 * f, 0.85f, 1f};
			return Color.HSVToColor(h);
		}

		private void loadMap() {
			double la = Extra.lat, lo = Extra.lon;
			if (Double.isNaN(la) || mapBusy) return;
			float[] r = new float[1];
			if (!Double.isNaN(mapLat)) Location.distanceBetween(mapLat, mapLon, la, lo, r);
			if ((map != null) && (r[0] < 120) && (System.currentTimeMillis() - mapAt < 60000)) return;
			mapBusy = true;
			new Thread(() -> {
				try {
					int z = 16;
					double n = Math.pow(2, z);
					double xt = (lo + 180) / 360 * n;
					double lr = Math.toRadians(la);
					double yt = (1 - Math.log(Math.tan(lr) + 1 / Math.cos(lr)) / Math.PI) / 2 * n;
					int tx = (int) xt, ty = (int) yt;
					android.graphics.Bitmap out = android.graphics.Bitmap.createBitmap(768, 768, android.graphics.Bitmap.Config.ARGB_8888);
					Canvas c = new Canvas(out);
					for (int ix = -1; ix <= 1; ix++)
						for (int iy = -1; iy <= 1; iy++) {
							java.net.HttpURLConnection con = (java.net.HttpURLConnection) new java.net.URL(
									"https://tile.openstreetmap.org/" + z + "/" + (tx + ix) + "/" + (ty + iy) + ".png").openConnection();
							con.setRequestProperty("User-Agent", "SeyirAuto/1.0 (personal car dashboard)");
							con.setConnectTimeout(6000);
							con.setReadTimeout(8000);
							android.graphics.Bitmap t = android.graphics.BitmapFactory.decodeStream(con.getInputStream());
							if (t != null) c.drawBitmap(t, (ix + 1) * 256, (iy + 1) * 256, null);
						}
					// Merkez = bulunduğumuz nokta
					float ox = (float) ((xt - tx) * 256 + 256), oy = (float) ((yt - ty) * 256 + 256);
					android.graphics.Bitmap crop = android.graphics.Bitmap.createBitmap(out,
							(int) Math.max(0, Math.min(768 - 384, ox - 192)), (int) Math.max(0, Math.min(768 - 384, oy - 192)), 384, 384);
					map = crop;
					mapLat = la;
					mapLon = lo;
					mapAt = System.currentTimeMillis();
				} catch (Throwable ignore) {
				}
				mapBusy = false;
			}, "SeyirDashMap").start();
		}

		private void text(Canvas c, String s, float x, float y, float size, int color, boolean bold) {
			p.setStyle(Paint.Style.FILL);
			p.setShader(null);
			p.setTextAlign(Paint.Align.CENTER);
			p.setTextSize(size);
			p.setColor(color);
			p.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
			c.drawText(s, x, y, p);
		}

		@Override
		protected void onDraw(@NonNull Canvas c) {
			int w = getWidth(), h = getHeight();
			float cx = w / 2f, cy = h / 2f;
			float R = Math.min(w, h) * 0.42f;
			float v = shown;
			int sp = Math.round(v);
			int lim = RoadLimit.limit;
			boolean over = (lim > 0) && (v > lim + 3);
			c.drawColor(0xFF07080C);
			switch (style) {
				case 0 -> { // Neon halka
					p.setStyle(Paint.Style.STROKE);
					p.setStrokeCap(Paint.Cap.ROUND);
					p.setStrokeWidth(R * 0.12f);
					rf.set(cx - R, cy - R, cx + R, cy + R);
					p.setShader(null);
					p.setColor(0xFF1B1E27);
					c.drawArc(rf, 135, 270, false, p);
					p.setShader(new android.graphics.SweepGradient(cx, cy,
							new int[]{0xFF00E5FF, 0xFF00FF88, 0xFFFFE600, 0xFFFF7A00, 0xFFFF1744, 0xFF00E5FF},
							new float[]{0f, 0.2f, 0.45f, 0.62f, 0.75f, 1f}));
					c.save();
					c.rotate(135, cx, cy);
					rf.set(cx - R, cy - R, cx + R, cy + R);
					c.drawArc(rf, 0, Math.min(270, v / 220f * 270), false, p);
					c.restore();
					p.setShader(null);
					text(c, String.valueOf(sp), cx, cy + R * 0.18f, R * 0.62f, over ? 0xFFFF5252 : Color.WHITE, true);
					text(c, "km/s", cx, cy + R * 0.42f, R * 0.13f, 0xFF00E5FF, false);
				}
				case 1 -> { // Klasik ibreli
					p.setShader(null);
					p.setStyle(Paint.Style.FILL);
					p.setColor(0xFF12141B);
					c.drawCircle(cx, cy, R * 1.04f, p);
					p.setStyle(Paint.Style.STROKE);
					p.setStrokeCap(Paint.Cap.BUTT);
					p.setStrokeWidth(R * 0.06f);
					rf.set(cx - R * 0.92f, cy - R * 0.92f, cx + R * 0.92f, cy + R * 0.92f);
					int[] zc = {0xFF2ECC71, 0xFFF1C40F, 0xFFE67E22, 0xFFE74C3C};
					for (int i = 0; i < 4; i++) {
						p.setColor(zc[i]);
						c.drawArc(rf, 135 + i * 67.5f, 67.5f, false, p);
					}
					for (int k = 0; k <= 220; k += 10) {
						double an = Math.toRadians(135 + k / 220.0 * 270);
						boolean big = k % 20 == 0;
						float r1 = R * (big ? 0.72f : 0.78f), r2 = R * 0.86f;
						p.setColor(Color.WHITE);
						p.setStrokeWidth(big ? 3 * d : 1.5f * d);
						c.drawLine(cx + (float) Math.cos(an) * r1, cy + (float) Math.sin(an) * r1,
								cx + (float) Math.cos(an) * r2, cy + (float) Math.sin(an) * r2, p);
						if (big)
							text(c, String.valueOf(k), cx + (float) Math.cos(an) * R * 0.6f, cy + (float) Math.sin(an) * R * 0.6f + R * 0.04f,
									R * 0.09f, 0xFFDDDDDD, false);
					}
					double an = Math.toRadians(135 + Math.min(220, v) / 220.0 * 270);
					p.setColor(0xFFFF3B30);
					p.setStrokeWidth(5 * d);
					p.setStrokeCap(Paint.Cap.ROUND);
					c.drawLine(cx, cy, cx + (float) Math.cos(an) * R * 0.82f, cy + (float) Math.sin(an) * R * 0.82f, p);
					p.setStyle(Paint.Style.FILL);
					c.drawCircle(cx, cy, R * 0.07f, p);
					text(c, String.valueOf(sp), cx, cy + R * 0.48f, R * 0.26f, over ? 0xFFFF5252 : Color.WHITE, true);
					text(c, "km/s", cx, cy + R * 0.62f, R * 0.09f, 0xFFAAAAAA, false);
				}
				case 2 -> { // Gökkuşağı çubuk
					int n = 24;
					float bw = w * 0.8f / n, x0 = w * 0.1f;
					int lit = Math.round(Math.min(1f, v / 200f) * n);
					for (int i = 0; i < n; i++) {
						float bh = h * 0.12f + h * 0.3f * i / n;
						p.setShader(null);
						p.setStyle(Paint.Style.FILL);
						int col = Color.HSVToColor(new float[]{260 - 260f * i / n, 0.85f, 1f});
						p.setColor((i < lit) ? col : 0xFF1A1C24);
						rf.set(x0 + i * bw + bw * 0.15f, h * 0.62f - bh, x0 + (i + 1) * bw - bw * 0.15f, h * 0.62f);
						c.drawRoundRect(rf, 4 * d, 4 * d, p);
					}
					text(c, String.valueOf(sp), cx, h * 0.86f, h * 0.22f, over ? 0xFFFF5252 : Color.WHITE, true);
					text(c, "km/s", cx + h * 0.24f + w * 0.05f, h * 0.86f, h * 0.05f, 0xFFBB86FC, false);
				}
				case 3 -> { // Spor: alttan açık büyük yay, kalın renk dilimleri
					float RR = Math.min(w * 0.45f, h * 0.62f);
					float yc = h * 0.68f;
					rf.set(cx - RR, yc - RR, cx + RR, yc + RR);
					p.setShader(null);
					p.setStyle(Paint.Style.STROKE);
					p.setStrokeCap(Paint.Cap.BUTT);
					p.setStrokeWidth(RR * 0.16f);
					int segs = 30;
					int lit = Math.round(Math.min(1f, v / 240f) * segs);
					for (int i = 0; i < segs; i++) {
						float f = i / (float) segs;
						int col = (f < 0.5f) ? 0xFF00E676 : (f < 0.75f) ? 0xFFFFC400 : 0xFFFF1744;
						p.setColor((i < lit) ? col : 0xFF1B1E27);
						c.drawArc(rf, 180 + i * (180f / segs) + 0.8f, 180f / segs - 1.6f, false, p);
					}
					text(c, String.valueOf(sp), cx, yc - RR * 0.12f, RR * 0.48f, over ? 0xFFFF5252 : Color.WHITE, true);
					text(c, "KM/S", cx, yc + RR * 0.06f, RR * 0.1f, 0xFFFFC400, true);
				}
				case 4 -> { // Ortasında harita
					float mr = Math.min(w, h) * 0.27f;
					p.setShader(null);
					p.setStyle(Paint.Style.FILL);
					if (map != null) {
						c.save();
						android.graphics.Path clip = new android.graphics.Path();
						clip.addCircle(cx, cy, mr, android.graphics.Path.Direction.CW);
						c.clipPath(clip);
						rf.set(cx - mr, cy - mr, cx + mr, cy + mr);
						c.drawBitmap(map, null, rf, p);
						c.restore();
					} else {
						p.setColor(0xFF1F3A33);
						c.drawCircle(cx, cy, mr, p);
						text(c, "Harita yükleniyor…", cx, cy, mr * 0.12f, Color.WHITE, false);
					}
					// Konum oku
					p.setColor(0xFF2979FF);
					c.save();
					c.rotate(Float.isNaN(Extra.bearing) ? 0 : Extra.bearing, cx, cy);
					android.graphics.Path ar = new android.graphics.Path();
					ar.moveTo(cx, cy - mr * 0.16f);
					ar.lineTo(cx + mr * 0.11f, cy + mr * 0.12f);
					ar.lineTo(cx, cy + mr * 0.05f);
					ar.lineTo(cx - mr * 0.11f, cy + mr * 0.12f);
					ar.close();
					c.drawPath(ar, p);
					c.restore();
					p.setStyle(Paint.Style.STROKE);
					p.setStrokeWidth(R * 0.1f);
					p.setStrokeCap(Paint.Cap.ROUND);
					rf.set(cx - R, cy - R, cx + R, cy + R);
					p.setColor(0xFF1B1E27);
					c.drawArc(rf, 135, 270, false, p);
					p.setShader(new android.graphics.SweepGradient(cx, cy, new int[]{0xFF7C4DFF, 0xFFFF4081, 0xFFFFAB40, 0xFF7C4DFF},
							new float[]{0f, 0.4f, 0.75f, 1f}));
					c.save();
					c.rotate(135, cx, cy);
					c.drawArc(rf, 0, Math.min(270, v / 220f * 270), false, p);
					c.restore();
					p.setShader(null);
					p.setStyle(Paint.Style.STROKE);
					p.setStrokeWidth(3 * d);
					p.setColor(Color.WHITE);
					c.drawCircle(cx, cy, mr, p);
					// Hız: halkanın altında
					text(c, String.valueOf(sp), cx, cy + R * 0.98f, R * 0.26f, over ? 0xFFFF5252 : Color.WHITE, true);
					text(c, "Haritayı açmak için ortaya dokunun", cx, h - 14 * d, 13 * d, 0xFF9AA0A6, false);
				}
				default -> { // Dijital
					p.setShader(new android.graphics.LinearGradient(0, h * 0.25f, 0, h * 0.75f, speedColor(v), 0xFF00B0FF,
							android.graphics.Shader.TileMode.CLAMP));
					p.setStyle(Paint.Style.FILL);
					p.setTextAlign(Paint.Align.CENTER);
					p.setTextSize(h * 0.5f);
					p.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
					c.drawText(String.valueOf(sp), cx, cy + h * 0.17f, p);
					p.setShader(null);
					text(c, "km/s", cx, cy + h * 0.3f, h * 0.06f, 0xFF00B0FF, false);
				}
			}
			// Köşeler: saat, yön, bugünkü yol, hız sınırı
			String hm = new java.text.SimpleDateFormat("HH:mm", TR).format(new java.util.Date());
			text(c, hm, w - 60 * d, 40 * d, 26 * d, Color.WHITE, true);
			String[] dirs = {"K", "KD", "D", "GD", "G", "GB", "B", "KB"};
			if (!Float.isNaN(Extra.bearing)) text(c, dirs[Math.round(Extra.bearing / 45f) % 8], w - 60 * d, h - 24 * d, 22 * d, 0xFFFFC400, true);
			text(c, String.format(TR, "Bugün %.0f km", Extra.tripKm), 90 * d, h - 24 * d, 16 * d, 0xFFBBBBBB, false);
			if (lim > 0) {
				float lx = 64 * d, ly = h * 0.5f, lr = 34 * d;
				p.setShader(null);
				p.setStyle(Paint.Style.FILL);
				p.setColor(Color.WHITE);
				c.drawCircle(lx, ly, lr, p);
				p.setStyle(Paint.Style.STROKE);
				p.setStrokeWidth(7 * d);
				p.setColor(0xFFE53935);
				c.drawCircle(lx, ly, lr - 3.5f * d, p);
				text(c, String.valueOf(lim), lx, ly + 9 * d, 26 * d, 0xFF111111, true);
			}
		}

		static void show(MainActivityDelegate a) {
			View cv = a.findViewById(android.R.id.content);
			if (!(cv instanceof FrameLayout fl)) return;
			View old = fl.findViewWithTag(TAG);
			if (old != null) fl.removeView(old);
			Context ctx = fl.getContext();
			float d = ctx.getResources().getDisplayMetrics().density;
			FrameLayout box = new FrameLayout(ctx);
			box.setTag(TAG);
			box.setClickable(true);
			box.setElevation(60 * d);
			SpeedDash sd = new SpeedDash(ctx, a);
			box.addView(sd, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
			View back = Dock.circle(ctx, d, IC_BACK, 52, 0xFFFF6B6B, 0xCC1A1B1F, 0xFFE24B4A, 1, v -> fl.removeView(box));
			var bl = new FrameLayout.LayoutParams((int) (52 * d), (int) (52 * d), Gravity.TOP | Gravity.START);
			bl.setMargins((int) (16 * d), (int) (16 * d), 0, 0);
			box.addView(back, bl);
			TextView name = new TextView(ctx);
			name.setTextColor(0xFFCCCCCC);
			name.setTextSize(14);
			name.setGravity(Gravity.CENTER);
			var nl = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
			nl.topMargin = (int) (18 * d);
			box.addView(name, nl);
			Runnable upd = () -> {
				StringBuilder dots = new StringBuilder();
				for (int i = 0; i < NAMES.length; i++) dots.append(i == sd.style ? "●" : "○").append(' ');
				name.setText(NAMES[sd.style] + "   " + dots.toString().trim() + "\n‹ kaydırarak değiştirin ›");
			};
			sd.onStyle = upd;
			upd.run();
			fl.addView(box, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
		}
	}

	// ---- YouTube tam ekranda: alttaki tutamağı yukarı itince / dokununca sonraki videolar ----
	public static void seyirFsShown(View cv, android.webkit.WebView wv) {
		MAPS_H.postDelayed(() -> FsNext.show(cv, wv), 900);
	}

	public static void seyirFsHidden() {
		MAPS_H.post(FsNext::hide);
	}

	static final class FsNext {
		private static final String TAG = "seyir_fsnext";
		private static java.lang.ref.WeakReference<FrameLayout> host;
		private static java.lang.ref.WeakReference<android.webkit.WebView> web;

		static void hide() {
			FrameLayout fl = (host == null) ? null : host.get();
			if (fl == null) return;
			View v = fl.findViewWithTag(TAG);
			if (v != null) fl.removeView(v);
		}

		static void show(View cv, android.webkit.WebView wv) {
			try {
				if ((wv == null) || (wv.getUrl() == null) || !wv.getUrl().contains("youtube.com/watch")
						|| wv.getUrl().contains("music.youtube.com")) return;
				MainActivityDelegate a = MainActivityDelegate.get(cv.getContext());
				View c = a.findViewById(android.R.id.content);
				if (!(c instanceof FrameLayout fl)) return;
				host = new java.lang.ref.WeakReference<>(fl);
				web = new java.lang.ref.WeakReference<>(wv);
				hide();
				Context ctx = fl.getContext();
				float d = ctx.getResources().getDisplayMetrics().density;
				FrameLayout box = new FrameLayout(ctx);
				box.setTag(TAG);
				box.setElevation(140 * d);
				// Tutamak: altta ortada küçük hap
				TextView h = new TextView(ctx);
				h.setText("︿  Sonraki videolar");
				h.setTextSize(14);
				h.setTypeface(Typeface.DEFAULT_BOLD);
				h.setTextColor(Color.WHITE);
				h.setGravity(Gravity.CENTER);
				h.setPadding((int) (18 * d), 0, (int) (18 * d), 0);
				GradientDrawable hg = new GradientDrawable();
				hg.setCornerRadius(20 * d);
				hg.setColor(0x99000000);
				h.setBackground(hg);
				var hl = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, (int) (40 * d), Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
				hl.bottomMargin = (int) (10 * d);
				box.addView(h, hl);
				fl.addView(box, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
				// Kutu dokunmaları geçirsin (yalnız tutamak ve panel tutar)
				box.setClickable(false);
				h.postDelayed(() -> h.animate().alpha(0.35f).setDuration(400).start(), 4000);
				float[] y0 = new float[1];
				h.setOnTouchListener((v, e) -> {
					switch (e.getActionMasked()) {
						case android.view.MotionEvent.ACTION_DOWN -> {
							y0[0] = e.getRawY();
							h.setAlpha(1f);
							return true;
						}
						case android.view.MotionEvent.ACTION_UP -> {
							open(box, h);
							return true;
						}
						default -> {
							if (y0[0] - e.getRawY() > 40 * d) {
								y0[0] = 1e9f;
								open(box, h);
							}
							return true;
						}
					}
				});
			} catch (Throwable ignore) {
			}
		}

		private static void open(FrameLayout box, TextView handle) {
			android.webkit.WebView wv = (web == null) ? null : web.get();
			if (wv == null) return;
			if (box.findViewWithTag("panel") != null) return;
			handle.setVisibility(View.GONE);
			Context ctx = box.getContext();
			float d = ctx.getResources().getDisplayMetrics().density;
			LinearLayout panel = new LinearLayout(ctx);
			panel.setTag("panel");
			panel.setOrientation(LinearLayout.VERTICAL);
			panel.setClickable(true);
			panel.setPadding((int) (14 * d), (int) (10 * d), (int) (14 * d), (int) (14 * d));
			panel.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP, new int[]{0xF0000000, 0xC0000000, 0x00000000}));
			LinearLayout top = new LinearLayout(ctx);
			top.setGravity(Gravity.CENTER_VERTICAL);
			TextView t = new TextView(ctx);
			t.setText("Sonraki videolar");
			t.setTextSize(17);
			t.setTypeface(Typeface.DEFAULT_BOLD);
			t.setTextColor(Color.WHITE);
			top.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
			TextView x = new TextView(ctx);
			x.setText("﹀  Kapat");
			x.setTextSize(15);
			x.setTypeface(Typeface.DEFAULT_BOLD);
			x.setTextColor(Color.WHITE);
			x.setPadding((int) (14 * d), (int) (8 * d), (int) (14 * d), (int) (8 * d));
			top.addView(x);
			panel.addView(top);
			android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(ctx);
			hs.setHorizontalScrollBarEnabled(false);
			LinearLayout row = new LinearLayout(ctx);
			hs.addView(row);
			var hsl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
			hsl.topMargin = (int) (8 * d);
			panel.addView(hs, hsl);
			TextView wait = new TextView(ctx);
			wait.setText("Yükleniyor…");
			wait.setTextColor(0xFFBBBBBB);
			row.addView(wait);
			Runnable close = () -> {
				box.removeView(panel);
				handle.setVisibility(View.VISIBLE);
				handle.setAlpha(0.35f);
			};
			x.setOnClickListener(v -> close.run());
			float[] y0 = new float[1];
			panel.setOnTouchListener((v, e) -> {
				if (e.getActionMasked() == android.view.MotionEvent.ACTION_DOWN) y0[0] = e.getRawY();
				else if ((e.getActionMasked() == android.view.MotionEvent.ACTION_MOVE) && (e.getRawY() - y0[0] > 60 * d)) {
					y0[0] = 1e9f;
					close.run();
				}
				return true;
			});
			box.addView(panel, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));
			panel.setTranslationY(200 * d);
			panel.animate().translationY(0).setDuration(200).start();
			wv.evaluateJavascript(YtHub.STATE_JS, res -> {
				try {
					String s = res;
					if ((s != null) && s.startsWith("\"")) s = new org.json.JSONArray("[" + s + "]").getString(0);
					org.json.JSONArray items = new org.json.JSONObject(s).optJSONArray("items");
					row.removeAllViews();
					if ((items == null) || (items.length() == 0)) {
						wait.setText("Önerilen video bulunamadı");
						row.addView(wait);
						return;
					}
					int cw = (int) (230 * d), ch = (int) (130 * d);
					for (int i = 0; i < items.length(); i++) {
						org.json.JSONObject it = items.getJSONObject(i);
						String id = it.optString("v");
						LinearLayout card = new LinearLayout(ctx);
						card.setOrientation(LinearLayout.VERTICAL);
						ImageView iv = new ImageView(ctx);
						iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
						iv.setBackgroundColor(0xFF222222);
						iv.setClipToOutline(true);
						iv.setOutlineProvider(new android.view.ViewOutlineProvider() {
							@Override
							public void getOutline(View v, android.graphics.Outline o) {
								o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), 12 * d);
							}
						});
						card.addView(iv, new LinearLayout.LayoutParams(cw, ch));
						TextView tt = new TextView(ctx);
						tt.setText(it.optString("t"));
						tt.setTextSize(14);
						tt.setTypeface(Typeface.DEFAULT_BOLD);
						tt.setTextColor(Color.WHITE);
						tt.setMaxLines(2);
						tt.setEllipsize(android.text.TextUtils.TruncateAt.END);
						tt.setPadding(0, (int) (6 * d), 0, 0);
						card.addView(tt, new LinearLayout.LayoutParams(cw, ViewGroup.LayoutParams.WRAP_CONTENT));
						TextView cc = new TextView(ctx);
						cc.setText(it.optString("ch"));
						cc.setTextSize(12);
						cc.setTextColor(0xFFBBBBBB);
						cc.setSingleLine(true);
						card.addView(cc, new LinearLayout.LayoutParams(cw, ViewGroup.LayoutParams.WRAP_CONTENT));
						card.setOnClickListener(v -> {
							close.run();
							// YouTube'un kendi bağlantısına tıkla: sayfa yenilenmeden video değişir, tam ekran kalır
							wv.evaluateJavascript("(function(){var a=document.querySelector('a[href*=\"/watch?v=" + id + "\"]');"
									+ "if(a){a.click();}else{location.href='/watch?v=" + id + "';}})()", null);
						});
						var cl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
						if (i > 0) cl.leftMargin = (int) (12 * d);
						row.addView(card, cl);
						String turl = "https://i.ytimg.com/vi/" + id + "/mqdefault.jpg";
						new Thread(() -> {
							android.graphics.Bitmap b = YtmDrive.fetchBitmap(turl);
							if (b != null) iv.post(() -> iv.setImageBitmap(b));
						}, "SeyirFsThumb").start();
					}
				} catch (Throwable ex) {
					row.removeAllViews();
					wait.setText("Önerilen videolar okunamadı");
					row.addView(wait);
				}
			});
		}
	}

	// ---- Bilgi kartı: üstte kısa süreli büyük kart (yolculuk özeti, hatırlatma) ----
	static void infoCard(MainActivityDelegate a, String title, String body) {
		if (a == null) return;
		MAPS_H.post(() -> {
			try {
				View cv = a.findViewById(android.R.id.content);
				if (!(cv instanceof FrameLayout fl)) return;
				Context ctx = fl.getContext();
				float d = ctx.getResources().getDisplayMetrics().density;
				View old = fl.findViewWithTag("seyir_info");
				if (old != null) fl.removeView(old);
				LinearLayout c = new LinearLayout(ctx);
				c.setTag("seyir_info");
				c.setOrientation(LinearLayout.VERTICAL);
				c.setPadding((int) (22 * d), (int) (16 * d), (int) (22 * d), (int) (16 * d));
				GradientDrawable g = new GradientDrawable();
				g.setCornerRadius(24 * d);
				g.setColor(0xF51B1D21);
				g.setStroke((int) (2 * d), AMBER);
				c.setBackground(g);
				c.setElevation(95 * d);
				TextView t = new TextView(ctx);
				t.setText(title);
				t.setTextSize(20);
				t.setTypeface(Typeface.DEFAULT_BOLD);
				t.setTextColor(AMBER);
				TextView b = new TextView(ctx);
				b.setText(body);
				b.setTextSize(18);
				b.setTextColor(Color.WHITE);
				b.setPadding(0, (int) (6 * d), 0, 0);
				c.addView(t);
				c.addView(b);
				c.setOnClickListener(v -> fl.removeView(c));
				var lp = new FrameLayout.LayoutParams((int) Math.min(Math.max(fl.getWidth() * 0.6f, 320 * d), 640 * d),
						ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
				lp.topMargin = (int) (14 * d);
				fl.addView(c, lp);
				// Uzun yazı daha uzun kalsın (okuma süresi)
				c.postDelayed(() -> fl.removeView(c), Math.max(12000, Math.min(40000, body.length() * 90L)));
			} catch (Throwable ignore) {
			}
		});
	}

	// ---- Notlar ve park süresi ----
	static final class Notes {
		private static final String P = "seyir_notes";
		private static boolean homeNotified;

		static org.json.JSONArray load(Context ctx) {
			try {
				return new org.json.JSONArray(ctx.getSharedPreferences(P, Context.MODE_PRIVATE).getString("list", "[]"));
			} catch (Throwable ex) {
				return new org.json.JSONArray();
			}
		}

		static void save(Context ctx, org.json.JSONArray a) {
			ctx.getSharedPreferences(P, Context.MODE_PRIVATE).edit().putString("list", a.toString()).apply();
		}

		static void add(Context ctx, String text) {
			try {
				org.json.JSONArray a = load(ctx);
				a.put(new org.json.JSONObject().put("at", System.currentTimeMillis()).put("t", text));
				save(ctx, a);
			} catch (Throwable ignore) {
			}
		}

		static void remove(Context ctx, long at) {
			org.json.JSONArray a = load(ctx), n = new org.json.JSONArray();
			for (int i = 0; i < a.length(); i++) if (a.optJSONObject(i).optLong("at") != at) n.put(a.optJSONObject(i));
			save(ctx, n);
		}

		static void readAll(Context ctx) {
			org.json.JSONArray a = load(ctx);
			if (a.length() == 0) {
				SeyirMap.speak("Notunuz yok");
				return;
			}
			StringBuilder sb = new StringBuilder(a.length() + " notunuz var. ");
			for (int i = 0; i < a.length(); i++) sb.append(i + 1).append(". ").append(a.optJSONObject(i).optString("t")).append(". ");
			SeyirMap.speak(sb.toString());
		}

		static void voiceAdd(MainActivityDelegate a) {
			SeyirMap.speak("Notunuzu söyleyin");
			MAPS_H.postDelayed(() -> {
				try {
					a.startSpeechRecognizer(null, false).onCompletion((q, err) -> MAPS_H.post(() -> {
						if ((q == null) || q.isEmpty() || q.get(0).trim().isEmpty()) {
							SeyirMap.speak("Not alınamadı");
							return;
						}
						add(a.getContext(), q.get(0).trim());
						SeyirMap.speak("Not alındı");
						rebuild(a);
					}));
				} catch (Throwable ex) {
					Guard.log("not-ses", ex);
				}
			}, 1400);
		}

		/** Eve varınca bekleyen notları hatırlat. */
		static void onLoc(Location l, float sp) {
			MainActivityDelegate a = Extra.act;
			if (a == null) return;
			double[] h = Places.get(a.getContext(), "ev");
			if (h == null) return;
			float[] r = new float[1];
			Location.distanceBetween(l.getLatitude(), l.getLongitude(), h[0], h[1], r);
			if (r[0] > 600) homeNotified = false;
			else if ((r[0] < 150) && (sp < 8) && !homeNotified) {
				homeNotified = true;
				org.json.JSONArray n = load(a.getContext());
				if (n.length() == 0) return;
				String first = n.optJSONObject(0).optString("t");
				SeyirMap.speak("Eve geldiniz. " + n.length() + " notunuz var. İlki: " + first);
				infoCard(a, "Eve geldiniz · " + n.length() + " not", first);
			}
		}

		// Park süresi
		static long parkEnd(Context ctx) {
			return ctx.getSharedPreferences(P, Context.MODE_PRIVATE).getLong("park_end", 0);
		}

		static void park(MainActivityDelegate a, int min) {
			Context ctx = a.getContext();
			Context app = ctx.getApplicationContext();
			android.app.AlarmManager am = (android.app.AlarmManager) app.getSystemService(Context.ALARM_SERVICE);
			for (int k = 0; k < 2; k++) {
				var pi = android.app.PendingIntent.getBroadcast(app, 7300 + k, new Intent(app, ParkAlarm.class).putExtra("k", k),
						android.app.PendingIntent.FLAG_IMMUTABLE | android.app.PendingIntent.FLAG_UPDATE_CURRENT);
				am.cancel(pi);
				if (min <= 0) continue;
				long at = System.currentTimeMillis() + min * 60000L - ((k == 0) ? 10 * 60000L : 0);
				if (at <= System.currentTimeMillis() + 30000) continue;
				try {
					am.setAndAllowWhileIdle(android.app.AlarmManager.RTC_WAKEUP, at, pi);
				} catch (Throwable ex) {
					am.set(android.app.AlarmManager.RTC_WAKEUP, at, pi);
				}
			}
			ctx.getSharedPreferences(P, Context.MODE_PRIVATE).edit().putLong("park_end", (min > 0) ? System.currentTimeMillis() + min * 60000L : 0).apply();
			if (min > 0) {
				if (seyirShizukuReady()) new Thread(() -> seyirShell("pm grant " + app.getPackageName() + " android.permission.POST_NOTIFICATIONS"), "SeyirNotifPerm").start();
				String t = (min < 60) ? (min + " dakika") : ((min % 60 == 0) ? (min / 60 + " saat") : String.format(TR, "%d saat %d dakika", min / 60, min % 60));
				SeyirMap.speak("Park süresi " + t + ". Bitmeden on dakika önce hatırlatacağım");
			} else SeyirMap.speak("Park süresi iptal edildi");
			rebuild(a);
		}

		private static final String TAG = "seyir_notes_scr";

		static void rebuild(MainActivityDelegate a) {
			View cv = a.findViewById(android.R.id.content);
			if ((cv instanceof FrameLayout fl) && (fl.findViewWithTag(TAG) != null)) show(a);
		}

		static void show(MainActivityDelegate a) {
			View cv = a.findViewById(android.R.id.content);
			if (!(cv instanceof FrameLayout fl)) return;
			View old = fl.findViewWithTag(TAG);
			if (old != null) fl.removeView(old);
			Context ctx = fl.getContext();
			float d = ctx.getResources().getDisplayMetrics().density;
			int[] tc = THEME_COLORS[themeId];
			LinearLayout root = new LinearLayout(ctx);
			root.setTag(TAG);
			root.setOrientation(LinearLayout.VERTICAL);
			root.setClickable(true);
			root.setBackgroundColor(tc[0] | 0xFF000000);
			root.setElevation(24 * d);
			int p = (int) (14 * d);
			root.setPadding(p, p, p, p);
			LinearLayout head = new LinearLayout(ctx);
			head.setGravity(Gravity.CENTER_VERTICAL);
			head.addView(Dock.circle(ctx, d, IC_BACK, 48, 0xFFFF6B6B, tc[1], 0xFFE24B4A, 1, v -> fl.removeView(root)));
			TextView t = new TextView(ctx);
			t.setText("Notlar ve park");
			t.setTextSize(24);
			t.setTypeface(Typeface.DEFAULT_BOLD);
			t.setTextColor(TEXT);
			t.setPadding((int) (14 * d), 0, 0, 0);
			head.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
			TextView add = Fuel.smallBtn(ctx, d, "🎤  Sesle not al", v -> voiceAdd(a));
			add.setTextSize(17);
			head.addView(add, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, (int) (52 * d)));
			root.addView(head);
			android.widget.ScrollView sv = new android.widget.ScrollView(ctx);
			LinearLayout col = new LinearLayout(ctx);
			col.setOrientation(LinearLayout.VERTICAL);
			sv.addView(col);
			root.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

			// Park süresi
			TextView ph = new TextView(ctx);
			long end = parkEnd(ctx);
			long left = end - System.currentTimeMillis();
			ph.setText((left > 0) ? String.format(TR, "Park süresi: %d sa %d dk kaldı", left / 3600000, (left / 60000) % 60)
					: "Park süresi (ücretli otopark) · bitmeden 10 dk önce hatırlatır");
			ph.setTextColor((left > 0) ? AMBER : TEXT_DIM);
			ph.setTextSize(15);
			ph.setPadding((int) (4 * d), (int) (14 * d), 0, (int) (6 * d));
			col.addView(ph);
			LinearLayout pr = new LinearLayout(ctx);
			int[] mins = {30, 60, 120, 180, 0};
			String[] lbl = {"30 dk", "1 saat", "2 saat", "3 saat", "İptal"};
			for (int i = 0; i < mins.length; i++) {
				final int m = mins[i];
				TextView b = new TextView(ctx);
				b.setText(lbl[i]);
				b.setTextSize(16);
				b.setTypeface(Typeface.DEFAULT_BOLD);
				b.setTextColor(TEXT);
				b.setGravity(Gravity.CENTER);
				b.setBackground(MsgScreen.card(d, false));
				b.setOnClickListener(v -> park(a, m));
				var lp = new LinearLayout.LayoutParams(0, (int) (52 * d), 1f);
				if (i > 0) lp.leftMargin = (int) (8 * d);
				pr.addView(b, lp);
			}
			col.addView(pr);

			// Notlar
			org.json.JSONArray n = load(ctx);
			TextView nh = new TextView(ctx);
			nh.setText((n.length() == 0) ? "Not yok. \"Not al: yarın lastikçiyi ara\" deyin ya da yukarıdaki düğmeye basın. Eve varınca hatırlatırım."
					: "Notlar · bitince ✓'ye basın");
			nh.setTextColor(TEXT_DIM);
			nh.setTextSize(15);
			nh.setPadding((int) (4 * d), (int) (18 * d), 0, (int) (6 * d));
			col.addView(nh);
			java.text.SimpleDateFormat df = new java.text.SimpleDateFormat("d MMM HH:mm", TR);
			for (int i = n.length() - 1; i >= 0; i--) {
				org.json.JSONObject o = n.optJSONObject(i);
				final long at = o.optLong("at");
				LinearLayout r = new LinearLayout(ctx);
				r.setGravity(Gravity.CENTER_VERTICAL);
				r.setPadding((int) (14 * d), (int) (10 * d), (int) (8 * d), (int) (10 * d));
				r.setBackground(MsgScreen.card(d, false));
				LinearLayout tx = new LinearLayout(ctx);
				tx.setOrientation(LinearLayout.VERTICAL);
				TextView a1 = new TextView(ctx);
				a1.setText(o.optString("t"));
				a1.setTextSize(18);
				a1.setTextColor(TEXT);
				TextView a2 = new TextView(ctx);
				a2.setText(df.format(new java.util.Date(at)));
				a2.setTextSize(13);
				a2.setTextColor(TEXT_DIM);
				tx.addView(a1);
				tx.addView(a2);
				r.addView(tx, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
				r.setOnClickListener(v -> SeyirMap.speak(o.optString("t")));
				TextView ok = Fuel.smallBtn(ctx, d, "✓", v -> {
					remove(ctx, at);
					show(a);
				});
				r.addView(ok, new LinearLayout.LayoutParams((int) (56 * d), (int) (46 * d)));
				var rl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
				rl.topMargin = (int) (8 * d);
				col.addView(r, rl);
			}
			fl.addView(root, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
		}
	}

	/** Park süresi hatırlatması (uygulama kapalıyken de). */
	public static class ParkAlarm extends android.content.BroadcastReceiver {
		@Override
		public void onReceive(Context ctx, Intent i) {
			try {
				String rem = i.getStringExtra("rem");
				if (rem != null) {
					var nm = (android.app.NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
					nm.createNotificationChannel(new android.app.NotificationChannel("seyir_rem", "Hatırlatmalar",
							android.app.NotificationManager.IMPORTANCE_HIGH));
					Intent open = ctx.getPackageManager().getLaunchIntentForPackage(ctx.getPackageName());
					var pi = (open == null) ? null : android.app.PendingIntent.getActivity(ctx, 0, open, android.app.PendingIntent.FLAG_IMMUTABLE);
					var b = new android.app.Notification.Builder(ctx, "seyir_rem")
							.setSmallIcon(android.R.drawable.ic_popup_reminder)
							.setContentTitle("Hatırlatma")
							.setContentText(rem)
							.setAutoCancel(true);
					if (pi != null) b.setContentIntent(pi);
					nm.notify((int) (System.currentTimeMillis() % 100000) + 7500, b.build());
					MainActivityDelegate a = Extra.act;
					if (a != null) {
						SeyirAi.Glow.show(a, SeyirAi.Glow.TALK);
						SeyirAi.speak(a, "Hatırlatma: " + rem, SeyirAi.Glow::hide);
						infoCard(a, "Hatırlatma", rem);
					} else SeyirMap.speak("Hatırlatma: " + rem);
					return;
				}
				boolean soon = i.getIntExtra("k", 1) == 0;
				var nm = (android.app.NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
				nm.createNotificationChannel(new android.app.NotificationChannel("seyir_park", "Park süresi",
						android.app.NotificationManager.IMPORTANCE_HIGH));
				Intent open = ctx.getPackageManager().getLaunchIntentForPackage(ctx.getPackageName());
				var pi = (open == null) ? null : android.app.PendingIntent.getActivity(ctx, 0, open, android.app.PendingIntent.FLAG_IMMUTABLE);
				var b = new android.app.Notification.Builder(ctx, "seyir_park")
						.setSmallIcon(android.R.drawable.ic_dialog_alert)
						.setContentTitle(soon ? "Park süreniz 10 dakika sonra doluyor" : "Park süreniz doldu")
						.setContentText("Seyir · Arabam nerede")
						.setAutoCancel(true);
				if (pi != null) b.setContentIntent(pi);
				nm.notify(7300, b.build());
				SeyirMap.speak(soon ? "Park süreniz on dakika sonra doluyor" : "Park süreniz doldu");
			} catch (Throwable ignore) {
			}
		}
	}

	// ---- Yolun hız sınırı (OpenStreetMap) ----
	static final class RoadLimit {
		static volatile int limit = -1;
		private static double qLat = Double.NaN, qLon;
		private static long qAt, overSince, warnAt;
		private static volatile boolean busy;

		static boolean warnOn(Context ctx) {
			return ctx.getSharedPreferences("seyir_extra", Context.MODE_PRIVATE).getBoolean("limit_warn", true);
		}

		static void onLoc(Location l, float sp) {
			long now = System.currentTimeMillis();
			if (sp < 5) return;
			float[] r = new float[1];
			if (!Double.isNaN(qLat)) Location.distanceBetween(qLat, qLon, l.getLatitude(), l.getLongitude(), r);
			if (!busy && (Double.isNaN(qLat) || (r[0] > 250) || (now - qAt > 90000))) {
				busy = true;
				qLat = l.getLatitude();
				qLon = l.getLongitude();
				qAt = now;
				double la = qLat, lo = qLon;
				new Thread(() -> {
					try {
						limit = query(la, lo);
					} catch (Throwable ignore) {
					}
					busy = false;
				}, "SeyirLimit").start();
			}
			MainActivityDelegate a = Extra.act;
			if ((limit > 0) && (a != null) && warnOn(a.getContext()) && (sp > limit + 8)) {
				if (overSince == 0) overSince = now;
				if ((now - overSince > 4000) && (now - warnAt > 60000)) {
					warnAt = now;
					SeyirMap.speak("Dikkat, hız sınırı " + limit);
				}
			} else overSince = 0;
		}

		private static int query(double la, double lo) throws Exception {
			String q = "[out:json][timeout:8];way(around:18," + la + "," + lo + ")[highway][maxspeed];out tags 3;";
			java.net.URL u = new java.net.URL("https://overpass-api.de/api/interpreter?data=" + java.net.URLEncoder.encode(q, "UTF-8"));
			java.net.HttpURLConnection c = (java.net.HttpURLConnection) u.openConnection();
			c.setConnectTimeout(8000);
			c.setReadTimeout(10000);
			c.setRequestProperty("User-Agent", "SeyirAuto/1.0");
			if (c.getResponseCode() != 200) return limit;
			StringBuilder sb = new StringBuilder();
			try (java.io.BufferedReader rd = new java.io.BufferedReader(new java.io.InputStreamReader(c.getInputStream()))) {
				for (String s = rd.readLine(); s != null; s = rd.readLine()) sb.append(s);
			}
			org.json.JSONArray el = new org.json.JSONObject(sb.toString()).optJSONArray("elements");
			if ((el == null) || (el.length() == 0)) return -1;
			String ms = el.getJSONObject(0).optJSONObject("tags").optString("maxspeed", "");
			String m = ms.toLowerCase(java.util.Locale.ROOT);
			if (m.contains("urban")) return 50;
			if (m.contains("rural")) return 90;
			if (m.contains("motorway")) return 120;
			if (m.contains("trunk")) return 110;
			java.util.regex.Matcher mm = java.util.regex.Pattern.compile("(\\d+)").matcher(m);
			if (!mm.find()) return -1;
			int v = Integer.parseInt(mm.group(1));
			if (m.contains("mph")) v = Math.round(v * 1.609f);
			return ((v >= 10) && (v <= 150)) ? v : -1;
		}
	}

	// ---- Sürüş özeti: araç durunca kısa özet, haftalık / aylık toplam ----
	static final class Trips {
		private static long start, lastMove;
		private static double startOdo;

		static void onLoc(float sp) {
			long now = System.currentTimeMillis();
			if (sp > 12) {
				if (start == 0) {
					start = now;
					startOdo = Extra.odoKm;
				}
				lastMove = now;
			} else if ((start > 0) && (sp < 3) && (now - lastMove > 150000)) {
				double km = Extra.odoKm - startOdo;
				long dur = lastMove - start;
				start = 0;
				if ((km < 1) || (dur < 180000)) return;
				MainActivityDelegate a = Extra.act;
				if (a == null) return;
				record(a.getContext(), start == 0 ? now - dur : start, km, dur);
				long mn = dur / 60000;
				String ts = (mn < 60) ? (mn + " dakika") : String.format(TR, "%d saat %d dakika", mn / 60, mn % 60);
				double avg = km / (dur / 3600000.0);
				SeyirMap.speak(String.format(TR, "Yolculuk bitti. %.0f kilometre, %s.", km, ts));
				infoCard(a, "Yolculuk bitti", String.format(TR, "%.1f km · %s · ortalama %.0f km/s", km, ts, avg));
			}
		}

		static void record(Context ctx, long at, double km, long dur) {
			try {
				SharedPreferences p = ctx.getSharedPreferences("seyir_trips", Context.MODE_PRIVATE);
				org.json.JSONArray a = new org.json.JSONArray(p.getString("list", "[]"));
				a.put(new org.json.JSONObject().put("at", at).put("km", km).put("ms", dur));
				while (a.length() > 400) a.remove(0);
				p.edit().putString("list", a.toString()).apply();
			} catch (Throwable ignore) {
			}
		}

		static org.json.JSONArray all(Context ctx) {
			try {
				return new org.json.JSONArray(ctx.getSharedPreferences("seyir_trips", Context.MODE_PRIVATE).getString("list", "[]"));
			} catch (Throwable ex) {
				return new org.json.JSONArray();
			}
		}

		static void section(Context ctx, float d, LinearLayout col) {
			org.json.JSONArray a = all(ctx);
			java.util.Calendar c = java.util.Calendar.getInstance();
			c.set(java.util.Calendar.HOUR_OF_DAY, 0);
			c.set(java.util.Calendar.MINUTE, 0);
			c.set(java.util.Calendar.SECOND, 0);
			long dayStart = c.getTimeInMillis();
			c.set(java.util.Calendar.DAY_OF_WEEK, c.getFirstDayOfWeek());
			long weekStart = c.getTimeInMillis();
			c.setTimeInMillis(dayStart);
			c.set(java.util.Calendar.DAY_OF_MONTH, 1);
			long monthStart = c.getTimeInMillis();
			double wk = 0, mk = 0;
			long wm = 0, mm = 0;
			int wn = 0;
			for (int i = 0; i < a.length(); i++) {
				org.json.JSONObject o = a.optJSONObject(i);
				long at = o.optLong("at");
				if (at >= weekStart) {
					wk += o.optDouble("km");
					wm += o.optLong("ms");
					wn++;
				}
				if (at >= monthStart) {
					mk += o.optDouble("km");
					mm += o.optLong("ms");
				}
			}
			TextView h = new TextView(ctx);
			h.setText("Sürüşler");
			h.setTextColor(TEXT_DIM);
			h.setTextSize(14);
			h.setPadding((int) (4 * d), (int) (16 * d), 0, (int) (6 * d));
			col.addView(h);
			LinearLayout sr = new LinearLayout(ctx);
			String[][] st = {{String.format(TR, "%.0f km", wk), String.format(TR, "Bu hafta · %d sürüş · %d sa %d dk", wn, wm / 3600000, (wm / 60000) % 60)},
					{String.format(TR, "%.0f km", mk), String.format(TR, "Bu ay · %d sa %d dk", mm / 3600000, (mm / 60000) % 60)}};
			for (int i = 0; i < st.length; i++) {
				var lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
				if (i > 0) lp.leftMargin = (int) (8 * d);
				sr.addView(Fuel.stat(ctx, d, st[i][0], st[i][1]), lp);
			}
			col.addView(sr);
			java.text.SimpleDateFormat df = new java.text.SimpleDateFormat("d MMM HH:mm", TR);
			for (int i = a.length() - 1, k = 0; (i >= 0) && (k < 5); i--, k++) {
				org.json.JSONObject o = a.optJSONObject(i);
				TextView r = new TextView(ctx);
				long ms = o.optLong("ms");
				r.setText(String.format(TR, "%s  ·  %.1f km  ·  %d dk", df.format(new java.util.Date(o.optLong("at"))), o.optDouble("km"), ms / 60000));
				r.setTextColor(TEXT);
				r.setTextSize(15);
				r.setPadding((int) (14 * d), (int) (10 * d), (int) (14 * d), (int) (10 * d));
				r.setBackground(MsgScreen.card(d, false));
				var rl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
				rl.topMargin = (int) (8 * d);
				col.addView(r, rl);
			}
		}
	}

	// ---- Otomatik gece modu: güneş batınca ekran biraz kararır ----
	static final class Night {
		static boolean on(Context ctx) {
			return ctx.getSharedPreferences("seyir_extra", Context.MODE_PRIVATE).getBoolean("night_dim", true);
		}

		static boolean isNight() {
			java.util.Calendar u = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"));
			double hr = u.get(java.util.Calendar.HOUR_OF_DAY) + u.get(java.util.Calendar.MINUTE) / 60.0;
			double la = Extra.lat, lo = Extra.lon;
			if (Double.isNaN(la)) {
				int h = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
				return (h >= 19) || (h < 7);
			}
			int n = u.get(java.util.Calendar.DAY_OF_YEAR);
			double dec = Math.toRadians(23.44) * Math.sin(Math.toRadians(360.0 / 365 * (n - 81)));
			double lr = Math.toRadians(la);
			double cosH = (Math.sin(Math.toRadians(-0.833)) - Math.sin(lr) * Math.sin(dec)) / (Math.cos(lr) * Math.cos(dec));
			if (cosH <= -1) return false;
			if (cosH >= 1) return true;
			double hh = Math.toDegrees(Math.acos(cosH)) / 15.0;
			double noon = 12 - lo / 15.0;
			double rise = noon - hh + 0.25, set = noon + hh - 0.25;
			double x = ((hr - rise) % 24 + 24) % 24;
			return x > (set - rise);
		}

		static void tick(MainActivityDelegate a) {
			View cv = a.findViewById(android.R.id.content);
			if (!(cv instanceof FrameLayout fl)) return;
			View ov = fl.findViewWithTag("seyir_night");
			boolean want = on(a.getContext()) && isNight();
			if (want && (ov == null)) {
				View v = new View(fl.getContext());
				v.setTag("seyir_night");
				v.setBackgroundColor(0x55000000);
				v.setClickable(false);
				v.setFocusable(false);
				v.setElevation(500 * fl.getResources().getDisplayMetrics().density);
				fl.addView(v, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
			} else if (!want && (ov != null)) fl.removeView(ov);
			else if (ov != null) ov.bringToFront();
		}

		static void set(MainActivityDelegate a, boolean v) {
			a.getContext().getSharedPreferences("seyir_extra", Context.MODE_PRIVATE).edit().putBoolean("night_dim", v).apply();
			tick(a);
			SeyirMap.speak(v ? "Gece modu açık. Hava kararınca ekran kararacak" : "Gece modu kapalı");
		}
	}

	// ---- Ev / iş: tek dokunuşla navigasyon; istenirse seçilen kişiye otomatik "Yoldayım" ----
	static final class Places {
		private static final String P = "seyir_places";

		static double[] get(Context ctx, String w) {
			SharedPreferences p = ctx.getSharedPreferences(P, Context.MODE_PRIVATE);
			if (!p.contains(w + "_lat")) return null;
			return new double[]{Double.longBitsToDouble(p.getLong(w + "_lat", 0)), Double.longBitsToDouble(p.getLong(w + "_lon", 0))};
		}

		static String label(String w) {
			return "ev".equals(w) ? "Ev" : "İş";
		}

		static boolean saveHere(MainActivityDelegate a, String w) {
			double[] h = Park.here(a.getContext());
			if (h == null) {
				say(a, "Konum alınamadı, GPS açık mı?");
				return false;
			}
			a.getContext().getSharedPreferences(P, Context.MODE_PRIVATE).edit()
					.putLong(w + "_lat", Double.doubleToRawLongBits(h[0])).putLong(w + "_lon", Double.doubleToRawLongBits(h[1])).apply();
			say(a, label(w) + " adresi kaydedildi: şu an bulunduğunuz yer");
			return true;
		}

		static void setNotify(MainActivityDelegate a, String w, String who) {
			String[] c = Phone.find(a.getContext(), who);
			if (c == null) {
				say(a, "Rehberde bulamadım: " + who);
				return;
			}
			a.getContext().getSharedPreferences(P, Context.MODE_PRIVATE).edit()
					.putString(w + "_nname", c[0]).putString(w + "_nnum", c[1]).apply();
			say(a, ("ev".equals(w) ? "Eve" : "İşe") + " giderken " + c[0] + " kişisine yoldayım mesajı gidecek");
		}

		static void go(MainActivityDelegate a, String w) {
			Context ctx = a.getContext();
			double[] l = get(ctx, w);
			if (l == null) {
				say(a, label(w) + " adresi kayıtlı değil. " + label(w) + "deyken düğmeye basılı tutun ya da \""
						+ ("ev".equals(w) ? "evi" : "işi") + " kaydet\" deyin");
				return;
			}
			String ll = l[0] + "," + l[1];
			try {
				Intent i = new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("google.navigation:q=" + ll + "&mode=d"))
						.setPackage("com.google.android.apps.maps");
				if (a.isCarActivity()) seyirNavMaps(ctx, i);
				else ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
			} catch (Throwable ex) {
				openWebStatic(a, "https://www.google.com/maps/dir/?api=1&travelmode=driving&destination=" + ll);
			}
			SharedPreferences p = ctx.getSharedPreferences(P, Context.MODE_PRIVATE);
			String nn = p.getString(w + "_nname", ""), num = p.getString(w + "_nnum", "");
			say(a, ("ev".equals(w) ? "Eve" : "İşe") + " yol tarifi" + (num.isEmpty() ? "" : ". Bir dakika içinde " + nn + " kişisine yoldayım mesajı gidecek"));
			if (!num.isEmpty()) {
				// Haritalar kalan süreyi bildirsin diye biraz bekle
				MAPS_H.postDelayed(() -> {
					boolean ok = MsgScreen.sendSms(num, Msgs.yoldayim());
					SeyirMap.speak(ok ? nn + " kişisine yoldayım mesajı gönderildi" : "Yoldayım mesajı gönderilemedi");
				}, 50000);
			}
		}
	}

	// ---- Sık dinlenen radyolar: logolarıyla (küçük ekran boşken) ----
	static final class RadioFav {
		static java.io.File logo(Context ctx, String name) {
			java.io.File d = new java.io.File(ctx.getFilesDir(), "radio_logos");
			d.mkdirs();
			return new java.io.File(d, Integer.toHexString(name.toLowerCase(TR).hashCode()) + ".png");
		}

		/** Dinlenen radyo: sayacı artır, logosunu bir kez kaydet. */
		static void played(MainActivityDelegate a, PlayableItem cur, String name) {
			Context ctx = a.getContext();
			SharedPreferences p = ctx.getSharedPreferences("seyir_radiofav", Context.MODE_PRIVATE);
			p.edit().putInt("n|" + name, p.getInt("n|" + name, 0) + 1).putLong("t|" + name, System.currentTimeMillis()).apply();
			java.io.File f = logo(ctx, name);
			if (f.exists()) return;
			try {
				cur.getIconUri().main().onSuccess(uri -> {
					if ((uri == null) || "android.resource".equals(uri.getScheme())) return;
					cur.getLib().getBitmap(uri.toString(), true, false).main().onSuccess(b -> {
						if (b == null) return;
						new Thread(() -> {
							try (java.io.FileOutputStream o = new java.io.FileOutputStream(f)) {
								b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, o);
							} catch (Throwable ignore) {
							}
						}, "SeyirRadioLogo").start();
					});
				});
			} catch (Throwable ignore) {
			}
		}

		/** En çok dinlenen radyolar (adları). */
		static java.util.List<String> top(Context ctx, int max) {
			SharedPreferences p = ctx.getSharedPreferences("seyir_radiofav", Context.MODE_PRIVATE);
			java.util.List<String> l = new java.util.ArrayList<>();
			for (String k : p.getAll().keySet()) if (k.startsWith("n|")) l.add(k.substring(2));
			l.sort((x, y) -> {
				int c = Integer.compare(p.getInt("n|" + y, 0), p.getInt("n|" + x, 0));
				return (c != 0) ? c : Long.compare(p.getLong("t|" + y, 0), p.getLong("t|" + x, 0));
			});
			return (l.size() > max) ? l.subList(0, max) : l;
		}
	}

	/** Küçük ekran boşken: Eve git / İşe git ve sık dinlenen radyolar. */
	private View idleStage(Context ctx) {
		MainActivityDelegate a = MainActivityDelegate.get(ctx);
		LinearLayout c = col(ctx);
		c.setPadding(dp(12), dp(10), dp(12), dp(10));
		LinearLayout pr = row(ctx);
		for (String w : new String[]{"ev", "is"}) {
			boolean has = Places.get(ctx, w) != null;
			TextView b = new TextView(ctx);
			b.setText(("ev".equals(w) ? "⌂  Eve git" : "▣  İşe git") + (has ? "" : "  +"));
			b.setTextSize(15);
			b.setTypeface(Typeface.DEFAULT_BOLD);
			b.setTextColor(has ? 0xFF111214 : TEXT);
			b.setGravity(Gravity.CENTER);
			GradientDrawable g = new GradientDrawable();
			g.setCornerRadius(dp(20));
			if (has) g.setColor(AMBER);
			else {
				g.setColor(THEME_COLORS[themeId][0]);
				g.setStroke(dp(1), CARD_STROKE);
			}
			b.setBackground(g);
			b.setOnClickListener(v -> Places.go(a, w));
			b.setOnLongClickListener(v -> {
				if (Places.saveHere(a, w)) rebuildSoon();
				return true;
			});
			var lp = new LinearLayout.LayoutParams(0, dp(42), 1f);
			if ("is".equals(w)) lp.leftMargin = dp(8);
			pr.addView(b, lp);
		}
		TextView nb = new TextView(ctx);
		int nn = Notes.load(ctx).length();
		long pe = Notes.parkEnd(ctx) - System.currentTimeMillis();
		nb.setText("✎  Notlar" + ((nn > 0) ? " (" + nn + ")" : "") + ((pe > 0) ? String.format(TR, "  ·  Park %d sa %d dk", pe / 3600000, (pe / 60000) % 60) : ""));
		nb.setTextSize(15);
		nb.setTypeface(Typeface.DEFAULT_BOLD);
		nb.setTextColor(TEXT);
		nb.setGravity(Gravity.CENTER);
		GradientDrawable ng = new GradientDrawable();
		ng.setCornerRadius(dp(20));
		ng.setColor(THEME_COLORS[themeId][0]);
		ng.setStroke(dp(1), CARD_STROKE);
		nb.setBackground(ng);
		nb.setOnClickListener(v -> Notes.show(a));
		var nbl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(40));
		nbl.topMargin = dp(8);
		c.addView(pr);
		c.addView(nb, nbl);
		java.util.List<String> top = RadioFav.top(ctx, 6);
		if (top.isEmpty()) {
			TextView is = new TextView(ctx);
			is.setText("Kanal, radyo ya da YouTube Müzik seçin. Dinlediğiniz radyolar burada çıkar.");
			is.setTextSize(13);
			is.setTextColor(TEXT_DIM);
			is.setGravity(Gravity.CENTER);
			c.addView(is, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
			return c;
		}
		android.widget.GridLayout gr = new android.widget.GridLayout(ctx);
		gr.setColumnCount(2);
		var glp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
		glp.topMargin = dp(8);
		c.addView(gr, glp);
		gr.post(() -> {
			int cols = 2, rows = (top.size() + 1) / 2;
			int gap = dp(6);
			int tw = (gr.getWidth() - gap * (cols - 1)) / cols;
			int th = Math.max(dp(44), Math.min(dp(64), (gr.getHeight() - gap * (rows - 1)) / Math.max(1, rows)));
			for (int i = 0; i < top.size(); i++) {
				String name = top.get(i);
				LinearLayout t = row(ctx);
				t.setGravity(Gravity.CENTER_VERTICAL);
				t.setPadding(dp(6), 0, dp(6), 0);
				GradientDrawable g = new GradientDrawable();
				g.setCornerRadius(dp(14));
				g.setColor(THEME_COLORS[themeId][0]);
				g.setStroke(dp(1), CARD_STROKE);
				t.setBackground(g);
				ImageView lg = new ImageView(ctx);
				java.io.File f = RadioFav.logo(ctx, name);
				android.graphics.Bitmap bm = f.exists() ? android.graphics.BitmapFactory.decodeFile(f.getPath()) : null;
				int ls = Math.min(dp(40), th - dp(10));
				if (bm != null) {
					lg.setImageBitmap(bm);
					lg.setScaleType(ImageView.ScaleType.FIT_CENTER);
					GradientDrawable lb = new GradientDrawable();
					lb.setCornerRadius(dp(10));
					lb.setColor(0xFFF4F4F6);
					lg.setBackground(lb);
					lg.setPadding(dp(3), dp(3), dp(3), dp(3));
				} else {
					lg.setImageDrawable(new LineIcon(IC_RADIO, AMBER, dp(2)));
					lg.setPadding(dp(7), dp(7), dp(7), dp(7));
				}
				t.addView(lg, new LinearLayout.LayoutParams(ls, ls));
				TextView n = new TextView(ctx);
				n.setText(name);
				n.setTextSize(13);
				n.setTypeface(Typeface.DEFAULT_BOLD);
				n.setTextColor(TEXT);
				n.setMaxLines(2);
				n.setEllipsize(android.text.TextUtils.TruncateAt.END);
				n.setPadding(dp(6), 0, 0, 0);
				t.addView(n, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
				t.setOnClickListener(v -> {
					Extra.playRecent(a, new String[]{"radio", name});
					VOICE_H.postDelayed(() -> {
						if ((a.getActiveFragment() != null) && !(a.getActiveFragment() instanceof HomeFragment)
								&& a.getMediaSessionCallback().isPlaying()) Dock.home(a);
					}, 4000);
				});
				var lp = new android.widget.GridLayout.LayoutParams();
				lp.width = tw;
				lp.height = th;
				lp.setMargins(((i % cols) == 0) ? 0 : gap, (i < cols) ? 0 : gap, 0, 0);
				gr.addView(t, lp);
			}
		});
		return c;
	}

	private void rebuildSoon() {
		View v = getView();
		if (v != null) v.postDelayed(this::rebuild, 300);
	}

	// ---- Mini oynatıcı: her ekranın alt çubuğunda kapak · ad · önceki / oynat / sonraki (kaydırınca geçer) ----
	static final class Mini {
		static final String TAG = "seyir_mini";
		private static final java.util.Map<String, android.graphics.Bitmap> ART = new java.util.HashMap<>();
		private static final java.util.Set<String> loading = new java.util.HashSet<>();

		/** 0: yok, 1: YouTube Müzik, 2: Seyir oynatıcısı (radyo, TV, müzik). */
		static int src(MainActivityDelegate a) {
			var cb = a.getMediaSessionCallback();
			boolean fp = (cb != null) && cb.isPlaying() && (cb.getCurrentItem() != null);
			if (YtmDrive.sHasSong && YtmDrive.sPlaying) return 1;
			if (fp) return 2;
			if ((cb != null) && (cb.getCurrentItem() != null) && hasPlayback(cb)) return 2;
			if (YtmDrive.sHasSong && (SystemClock.uptimeMillis() - YtmDrive.lastPlayingAt < 30 * 60000L)) return 1;
			return 0;
		}

		static void cmd(MainActivityDelegate a, int k) { // 0 oynat/duraklat, 1 sonraki, -1 önceki
			int s = src(a);
			if (s == 1) {
				seyirYtmMedia((k == 0) ? 1 : (k > 0) ? 3 : 4, false);
				return;
			}
			var cb = a.getMediaSessionCallback();
			if (cb == null) return;
			if (k > 0) cb.onSkipToNext();
			else if (k < 0) cb.onSkipToPrevious();
			else if (cb.isPlaying()) cb.onPause();
			else if (cb.getCurrentItem() != null) cb.onPlay();
		}

		/** Kaydırma: sola → sonraki, sağa → önceki (dokunma / tıklama bozulmaz). */
		@SuppressWarnings("ClickableViewAccessibility")
		static void swipe(View v, Runnable next, Runnable prev) {
			float d = v.getResources().getDisplayMetrics().density;
			android.view.GestureDetector g = new android.view.GestureDetector(v.getContext(),
					new android.view.GestureDetector.SimpleOnGestureListener() {
						@Override
						public boolean onDown(@NonNull android.view.MotionEvent e) {
							return true;
						}

						@Override
						public boolean onFling(android.view.MotionEvent e1, @NonNull android.view.MotionEvent e2, float vx, float vy) {
							if (e1 == null) return false;
							float dx = e2.getX() - e1.getX(), dy = e2.getY() - e1.getY();
							if ((Math.abs(dx) < 60 * d) || (Math.abs(dx) < Math.abs(dy) * 1.5f)) return false;
							v.animate().translationX(Math.signum(dx) * 30 * d).alpha(0.4f).setDuration(110)
									.withEndAction(() -> {
										v.setTranslationX(-Math.signum(dx) * 30 * d);
										v.animate().translationX(0).alpha(1f).setDuration(160).start();
									}).start();
							if (dx < 0) next.run();
							else prev.run();
							return true;
						}
					});
			if (!v.isClickable()) v.setClickable(true); // yoksa dokunmanın devamı gelmez
			v.setOnTouchListener((vv, e) -> g.onTouchEvent(e) && (e.getActionMasked() != android.view.MotionEvent.ACTION_DOWN));
		}

		static LinearLayout make(MainActivityDelegate a, Context ctx, float d) {
			LinearLayout m = new LinearLayout(ctx);
			m.setTag(TAG);
			m.setGravity(Gravity.CENTER_VERTICAL);
			m.setPadding((int) (5 * d), (int) (4 * d), (int) (6 * d), (int) (4 * d));
			GradientDrawable bg = new GradientDrawable();
			bg.setCornerRadius(26 * d);
			bg.setColor(0xFF22242A);
			bg.setStroke((int) d, AMBER & 0x66FFFFFF);
			m.setBackground(bg);
			m.setVisibility(View.GONE);
			ImageView art = new ImageView(ctx);
			art.setTag("art");
			art.setScaleType(ImageView.ScaleType.CENTER_CROP);
			art.setClipToOutline(true);
			art.setOutlineProvider(new android.view.ViewOutlineProvider() {
				@Override
				public void getOutline(View v, android.graphics.Outline o) {
					o.setOval(0, 0, v.getWidth(), v.getHeight());
				}
			});
			m.addView(art, new LinearLayout.LayoutParams((int) (40 * d), (int) (40 * d)));
			LinearLayout tx = new LinearLayout(ctx);
			tx.setOrientation(LinearLayout.VERTICAL);
			tx.setPadding((int) (9 * d), 0, (int) (6 * d), 0);
			TextView t = new TextView(ctx);
			t.setTag("t");
			t.setTextSize(15);
			t.setTypeface(Typeface.DEFAULT_BOLD);
			t.setTextColor(Color.WHITE);
			t.setSingleLine(true);
			t.setEllipsize(android.text.TextUtils.TruncateAt.END);
			TextView s = new TextView(ctx);
			s.setTag("s");
			s.setTextSize(12);
			s.setTextColor(TEXT_DIM);
			s.setSingleLine(true);
			s.setEllipsize(android.text.TextUtils.TruncateAt.END);
			tx.addView(t);
			tx.addView(s);
			m.addView(tx, new LinearLayout.LayoutParams((int) (170 * d), ViewGroup.LayoutParams.WRAP_CONTENT));
			ImageView play = new ImageView(ctx);
			play.setTag("p");
			play.setImageDrawable(new LineIcon(IC_PLAY2, 0xFF111214, (int) (2 * d)));
			int pp = (int) (11 * d);
			play.setPadding(pp, pp, pp, pp);
			GradientDrawable pg = new GradientDrawable();
			pg.setShape(GradientDrawable.OVAL);
			pg.setColor(AMBER);
			play.setBackground(pg);
			play.setOnClickListener(v -> {
				cmd(a, 0);
				v.postDelayed(() -> update(m, a), 500);
			});
			m.addView(play, new LinearLayout.LayoutParams((int) (42 * d), (int) (42 * d)));
			ImageView nx = new ImageView(ctx);
			nx.setImageDrawable(new LineIcon(IC_NEXT, 0xFFFFFFFF, (int) (2 * d)));
			int np = (int) (10 * d);
			nx.setPadding(np, np, np, np);
			nx.setOnClickListener(v -> {
				cmd(a, 1);
				v.postDelayed(() -> update(m, a), 700);
			});
			var nl = new LinearLayout.LayoutParams((int) (42 * d), (int) (42 * d));
			nl.leftMargin = (int) (4 * d);
			m.addView(nx, nl);
			m.setClickable(true);
			m.setOnClickListener(v -> openPlayer(a));
			swipe(m, () -> {
				cmd(a, 1);
				m.postDelayed(() -> update(m, a), 700);
			}, () -> {
				cmd(a, -1);
				m.postDelayed(() -> update(m, a), 700);
			});
			return m;
		}

		static void openPlayer(MainActivityDelegate a) {
			int s = src(a);
			if (s == 1) openWebStatic(a, "https://music.youtube.com");
			else if (s == 2) {
				try {
					a.goToCurrent();
				} catch (Throwable ignore) {
				}
			}
		}

		/** Mini oynatıcıyı günceller; göster: false ise (o ekranda zaten büyük oynatıcı var) gizler. */
		static void update(View m, MainActivityDelegate a) {
			update(m, a, true);
		}

		static void update(View m, MainActivityDelegate a, boolean show) {
			if (m == null) return;
			int s = show ? src(a) : 0;
			if ((s == 1) && (YtmDrive.lastWeb != null) && (YtmDrive.lastWeb.get() != null)
					&& YtmDrive.lastWeb.get().isShown()) s = 0; // YouTube Müzik ekranındayız
			if (s == 0) {
				if (m.getVisibility() != View.GONE) m.setVisibility(View.GONE);
				return;
			}
			if (m.getVisibility() != View.VISIBLE) m.setVisibility(View.VISIBLE);
			TextView t = m.findViewWithTag("t"), sb = m.findViewWithTag("s");
			ImageView art = m.findViewWithTag("art"), p = m.findViewWithTag("p");
			String tt, ss, key;
			boolean playing;
			PlayableItem item = null;
			if (s == 1) {
				tt = YtmDrive.sTitle.isEmpty() ? "YouTube Müzik" : YtmDrive.sTitle;
				ss = YtmDrive.sArtist.isEmpty() ? "YouTube Müzik" : YtmDrive.sArtist;
				playing = YtmDrive.sPlaying;
				key = YtmDrive.sArt;
			} else {
				var cb = a.getMediaSessionCallback();
				item = cb.getCurrentItem();
				playing = cb.isPlaying();
				tt = (item == null) ? "" : String.valueOf(item.getName());
				ss = playing ? (((item != null) && item.isStream()) ? "Canlı yayın" : "Çalıyor") : "Duraklatıldı";
				key = (item == null) ? "" : "f:" + item.getId();
			}
			if (!tt.contentEquals(t.getText())) t.setText(tt);
			if (!ss.contentEquals(sb.getText())) sb.setText(ss);
			Object pt = p.getTag(R.id.home_fragment);
			if (!Boolean.valueOf(playing).equals(pt)) {
				p.setTag(R.id.home_fragment, playing);
				((LineIcon) p.getDrawable()).setType(playing ? IC_PAUSE : IC_PLAY2);
				p.invalidate();
			}
			if (!key.equals(art.getTag(R.id.home_fragment))) {
				art.setTag(R.id.home_fragment, key);
				float d = m.getResources().getDisplayMetrics().density;
				android.graphics.Bitmap b = ART.get(key);
				if (b != null) {
					art.setPadding(0, 0, 0, 0);
					art.setImageBitmap(b);
				} else {
					int ip = (int) (9 * d);
					art.setPadding(ip, ip, ip, ip);
					art.setImageDrawable(new LineIcon(IC_RADIO, AMBER, (int) (2 * d)));
					GradientDrawable ag = new GradientDrawable();
					ag.setShape(GradientDrawable.OVAL);
					ag.setColor(0xFF34363D);
					art.setBackground(ag);
					load(art, key, item);
				}
			}
		}

		private static void load(ImageView art, String key, PlayableItem item) {
			if (key.isEmpty() || !loading.add(key)) return;
			java.util.function.Consumer<android.graphics.Bitmap> done = b -> art.post(() -> {
				loading.remove(key);
				if (b == null) return;
				ART.put(key, b);
				if (key.equals(art.getTag(R.id.home_fragment))) {
					art.setPadding(0, 0, 0, 0);
					art.setImageBitmap(b);
				}
			});
			if (item == null) {
				new Thread(() -> done.accept(YtmDrive.fetchBitmap(key)), "SeyirMiniArt").start();
				return;
			}
			try {
				item.getIconUri().main().onSuccess(uri -> {
					if ((uri == null) || "android.resource".equals(uri.getScheme())) {
						loading.remove(key);
						return;
					}
					item.getLib().getBitmap(uri.toString(), true, false).main().onSuccess(done::accept);
				});
			} catch (Throwable ex) {
				loading.remove(key);
			}
		}
	}

	/** Canlı kart bilgisi: kartın altında o anki durum (boşsa normal alt yazı). */
	static String live(Context ctx, int i) {
		try {
			switch (i) {
				case 10 -> {
					if (YtmDrive.sHasSong && !YtmDrive.sTitle.isEmpty()) return (YtmDrive.sPlaying ? "♪ " : "❚❚ ") + YtmDrive.sTitle;
				}
				case 12 -> {
					String bw = Fuel.bakimWarn(ctx);
					if (!bw.isEmpty()) return "⚠ " + bw;
					java.util.List<Fuel.E> es = Fuel.load(ctx);
					if (es.isEmpty()) return "";
					double[] per = new double[es.size()];
					double[] cs = Fuel.cons(es, per);
					if (!Double.isNaN(cs[0])) return String.format(TR, "%.1f L/100 km", cs[0]);
					return "Son dolum " + String.format(TR, "%.0f L", es.get(es.size() - 1).l);
				}
				case 13 -> {
					double[] p = Park.saved(ctx);
					if ((p == null) || Double.isNaN(Extra.lat)) return "";
					float[] r = new float[1];
					Location.distanceBetween(Extra.lat, Extra.lon, p[0], p[1], r);
					if (r[0] < 40) return "Arabanın yanındasınız";
					return (r[0] < 1000) ? String.format(TR, "%.0f m uzakta", r[0]) : String.format(TR, "%.1f km uzakta", r[0] / 1000);
				}
				case 15 -> {
					int n = unreadMsgs();
					if (n > 0) return n + " okunmamış";
				}
				default -> {
				}
			}
		} catch (Throwable ignore) {
		}
		return "";
	}

	static int unreadMsgs() {
		int n = 0;
		java.util.Set<String> seen = new java.util.HashSet<>();
		synchronized (Msgs.list) {
			for (Msgs.M x : Msgs.list)
				if (!x.mine && !x.seen && seen.add(MsgScreen.key(x))) n++;
		}
		return n;
	}

	private final java.util.List<Object[]> liveViews = new java.util.ArrayList<>();
	private LinearLayout taskMini;
	private TextView cockInfo, limitTv;

	/** Kokpit bilgi satırı: varışa kalan süre · hava · bugünkü yol. */
	private static String cockText() {
		java.util.List<String> p = new java.util.ArrayList<>();
		if ((Msgs.navMin >= 0) && (System.currentTimeMillis() - Msgs.navAt < 120000)) {
			int m = Math.max(1, Msgs.navMin);
			p.add("Varışa " + ((m < 60) ? (m + " dk") : String.format(TR, "%d sa %d dk", m / 60, m % 60)));
		}
		if ((Extra.weather != null) && !Extra.weather.isEmpty()) p.add(Extra.weather);
		if (Extra.tripKm >= 0.5f) p.add(String.format(TR, "Bugün %.0f km", Extra.tripKm));
		return String.join("  ·  ", p);
	}
	private long liveAt;

	private void refreshLive() {
		long now = SystemClock.uptimeMillis();
		if (now - liveAt < 4000) return;
		liveAt = now;
		Context ctx = getContext();
		if (ctx == null) return;
		if (cockInfo != null) {
			String ct = cockText();
			cockInfo.setVisibility(ct.isEmpty() ? View.GONE : View.VISIBLE);
			if (!ct.contentEquals(cockInfo.getText())) cockInfo.setText(ct);
		}
		for (Object[] o : liveViews) {
			TextView tv = (TextView) o[0];
			int i = (Integer) o[1];
			String l = live(ctx, i);
			String def = (String) o[2];
			String show = l.isEmpty() ? def : l;
			if ((show == null) || show.isEmpty()) {
				if (tv.getVisibility() != View.GONE) tv.setVisibility(View.GONE);
				continue;
			}
			if (tv.getVisibility() != View.VISIBLE) tv.setVisibility(View.VISIBLE);
			if (!show.contentEquals(tv.getText())) tv.setText(show);
			tv.setTextColor(l.isEmpty() ? TEXT_DIM : AMBER);
		}
	}

	private View nowPlayingCard(Context ctx, boolean land) {
		return nowPlayingCard(ctx, land, false);
	}

	/** compact: tek satır (simge, ad, önceki / oynat / sonraki yan yana) — ince oynatıcı. */
	private View nowPlayingCard(Context ctx, boolean land, boolean compact) {
		LinearLayout card = compact ? row(ctx) : col(ctx);
		if (compact) {
			card.setGravity(Gravity.CENTER_VERTICAL);
			card.setPadding(dp(10), dp(6), dp(10), dp(6));
		} else {
			card.setPadding(dp(16), dp(14), dp(16), dp(10));
		}
		GradientDrawable cardBg = glass(compact ? 18 : 22);
		if (homePrefs(ctx).getInt("player_color", 0) != 0) cardBg.setStroke(dp(2), PLAYER);
		card.setBackground(cardBg);

		LinearLayout top = row(ctx);
		top.setGravity(Gravity.CENTER_VERTICAL);
		ImageView art = new ImageView(ctx);
		art.setImageDrawable(new LineIcon(IC_RADIO, PLAYER, dp(2)));
		npArt = art;
		npArtPad = compact ? dp(9) : dp(13);
		art.setScaleType(ImageView.ScaleType.FIT_CENTER);
		art.setClipToOutline(true);
		art.setOutlineProvider(new android.view.ViewOutlineProvider() {
			@Override
			public void getOutline(View v, android.graphics.Outline o) {
				o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), dp(14));
			}
		});
		int ap = dp(13);
		art.setPadding(ap, ap, ap, ap);
		GradientDrawable ag = new GradientDrawable();
		ag.setCornerRadius(dp(14));
		ag.setColor(0xFF26272C);
		art.setBackground(ag);
		if (compact) {
			art.setPadding(dp(9), dp(9), dp(9), dp(9));
			top.addView(art, new LinearLayout.LayoutParams(dp(40), dp(40)));
		} else {
			top.addView(art, new LinearLayout.LayoutParams(dp(52), dp(52)));
		}

		LinearLayout texts = col(ctx);
		texts.setPadding(dp(12), 0, 0, 0);
		npTitle = new TextView(ctx);
		npTitle.setTextSize(land ? 18 : 16);
		npTitle.setTypeface(Typeface.DEFAULT_BOLD);
		npTitle.setTextColor(0xFFF2F2F3);
		npTitle.setSingleLine(true);
		npTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
		npSub = new TextView(ctx);
		npSub.setTextSize(13);
		npSub.setTextColor(TEXT_DIM);
		npSub.setSingleLine(true);
		texts.addView(npTitle);
		texts.addView(npSub);
		top.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
		if (compact) card.addView(top, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
		else card.addView(top);
		// Ses dalgası animasyonu: çalarken oynar, durunca söner
		npBars = new Bars(ctx, PLAYER);
		if (compact) {
			var blp = new LinearLayout.LayoutParams(0, dp(30), 0.55f);
			blp.setMargins(dp(10), 0, dp(6), 0);
			card.addView(npBars, blp);
		} else {
			var blp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(24));
			blp.setMargins(0, dp(10), 0, 0);
			card.addView(npBars, blp);
		}

		LinearLayout ctrls = row(ctx);
		ctrls.setGravity(Gravity.CENTER);
		ImageView prev = plainIcon(ctx, IC_PREV, 0xFFC9CACE, 44);
		npPlayIcon = new LineIcon(IC_PLAY2, 0xFF111214, dp(2));
		npPlay = new ImageView(ctx);
		npPlay.setImageDrawable(npPlayIcon);
		npPlay.setPadding(dp(18), dp(11), dp(18), dp(11));
		GradientDrawable pg = new GradientDrawable();
		pg.setCornerRadius(dp(22));
		pg.setColor(PLAYER);
		npPlay.setBackground(pg);
		ImageView next = plainIcon(ctx, IC_NEXT, 0xFFC9CACE, 44);
		ctrls.addView(prev, new LinearLayout.LayoutParams(dp(44), dp(44)));
		var pl = new LinearLayout.LayoutParams(dp(60), dp(44));
		int pm = compact ? 12 : 26;
		pl.setMargins(dp(pm), 0, dp(pm), 0);
		ctrls.addView(npPlay, pl);
		ctrls.addView(next, new LinearLayout.LayoutParams(dp(44), dp(44)));
		if (compact) {
			card.addView(ctrls, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
					ViewGroup.LayoutParams.WRAP_CONTENT));
		} else {
			var clp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
			clp.setMargins(0, dp(10), 0, 0);
			card.addView(ctrls, clp);
		}

		prev.setOnClickListener(v -> {
			if (npExt != null) {
				Ext.cmd(npExt, -1);
				v.postDelayed(this::updateNowPlaying, 400);
				return;
			}
			var cb = MainActivityDelegate.get(v.getContext()).getMediaSessionCallback();
			if (cb != null) cb.onSkipToPrevious();
			v.postDelayed(this::updateNowPlaying, 400);
		});
		next.setOnClickListener(v -> {
			if (npExt != null) {
				Ext.cmd(npExt, 1);
				v.postDelayed(this::updateNowPlaying, 400);
				return;
			}
			var cb = MainActivityDelegate.get(v.getContext()).getMediaSessionCallback();
			if (cb != null) cb.onSkipToNext();
			v.postDelayed(this::updateNowPlaying, 400);
		});
		npPlay.setOnClickListener(v -> {
			if (npExt != null) {
				Ext.cmd(npExt, 0);
				v.postDelayed(this::updateNowPlaying, 400);
				return;
			}
			var a0 = MainActivityDelegate.get(v.getContext());
			var cb = a0.getMediaSessionCallback();
			if (cb == null) return;
			// YouTube: oynatma isteğini doğrudan sayfadaki videoya da ilet; yalnız Fermata'ya
			// söyleyince küçük ekrandaki video kıpırdamıyordu
			if (isYoutubePlaying(a0)) {
				boolean play = !cb.isPlaying();
				ytPlayPause(a0, play);
				// Fermata'nın durumu sayfadaki videonun "playing / pause" olaylarıyla kendiliğinden güncellenir
				if (play) cb.onPlay();
				else cb.onPause();
				v.postDelayed(this::updateNowPlaying, 400);
				v.postDelayed(this::updateNowPlaying, 1200);
				return;
			}
			if (cb.isPlaying()) cb.onPause();
			else if (cb.getCurrentItem() != null) cb.onPlay();
			else Toast.makeText(v.getContext(), "Önce bir kanal, radyo ya da şarkı seçin",
						Toast.LENGTH_SHORT).show();
			v.postDelayed(this::updateNowPlaying, 400);
		});
		Mini.swipe(card, next::performClick, prev::performClick);
		card.setOnClickListener(v -> {
			var a = MainActivityDelegate.get(v.getContext());
			var cb = a.getMediaSessionCallback();
			if (npExt != null) {
				Ext.openApp(v.getContext(), npExt);
				return;
			}
			if ((cb == null) || (cb.getCurrentItem() == null)) {
				if ((THEME_LAYOUT[themeId] == L_DASH) && !Ext.granted(v.getContext())) Ext.askAccess(v.getContext());
				return;
			}
			// YouTube çalıyorsa medya kitaplığına ("ExtRoot", TV gibi oynatıcı) değil YouTube'a dön
			if (isYoutubePlaying(a)) {
				restoreYoutube();
				a.showFragment(R.id.youtube_fragment);
			} else {
				a.goToCurrent();
			}
		});
		return card;
	}

	private ImageView plainIcon(Context ctx, int icon, int color, int sizeDp) {
		ImageView b = new ImageView(ctx);
		b.setImageDrawable(new LineIcon(icon, color, dp(2)));
		int p = dp(sizeDp) / 5;
		b.setPadding(p, p, p, p);
		b.setClickable(true);
		b.setFocusable(true);
		return b;
	}

	/** Şimdi çalıyor kartını günceller; ana ekran açıkken saniyede bir çalışır. */
	private final Runnable npTicker = new Runnable() {
		@Override
		public void run() {
			updateNowPlaying();
			try {
				if (getContext() != null) SeyirAi.Wake.ensure(MainActivityDelegate.get(getContext()));
			} catch (Exception ignore) {
			}
			if ((container != null) && container.isAttachedToWindow()) container.postDelayed(this, 1000);
		}
	};

	private void updateNowPlaying() {
		updateTaskBadge();
		refreshLive();
		if (limitTv != null) {
			int lm = RoadLimit.limit;
			boolean show = (lm > 0) && (Extra.speedKmh > 5);
			limitTv.setVisibility(show ? View.VISIBLE : View.GONE);
			if (show) limitTv.setText(String.valueOf(lm));
		}
		if ((taskMini != null) && (getContext() != null)) {
			try {
				Mini.update(taskMini, MainActivityDelegate.get(getContext()), !openWins.isEmpty());
			} catch (Throwable ignore) {
			}
		}
		if ((npTitle == null) || (getContext() == null)) return;
		MainActivityDelegate a;
		try {
			a = MainActivityDelegate.get(getContext());
		} catch (Exception ex) {
			return;
		}
		var cb = a.getMediaSessionCallback();
		PlayableItem p = (cb == null) ? null : cb.getCurrentItem();
		boolean playing = (cb != null) && cb.isPlaying();
		String t = (p == null) ? "Çalan bir şey yok" : String.valueOf(p.getName());
		if (ytClosed && playing) ytClosed = false; // yeniden oynatıldı
		boolean yt = isYoutubePlaying(a) && !ytClosed;
		if (yt && t.startsWith("http")) {
			// YouTube öğesinin adı adres oluyor: sayfanın başlığını göster
			View w = findYoutubeWeb(a);
			String wt = (w instanceof android.webkit.WebView wv) ? wv.getTitle() : null;
			if (wt != null) wt = wt.replaceFirst("\\s*-\\s*YouTube\\s*$", "").trim();
			t = ((wt == null) || wt.isEmpty() || wt.startsWith("http")) ? "YouTube" : wt;
		}
		String sub = (p == null) ? "Kanal ya da radyo seçin"
				: (playing ? (p.isStream() ? "Canlı yayın" : "Çalıyor") : "Duraklatıldı");
		if ((p == null) && !yt && ytmPlaying) {
			// YouTube Müzik kendi sayfasında çalıyor: şarkının adı ve sanatçısı
			t = ytmTitle.isEmpty() ? "YouTube Müzik" : ytmTitle;
			sub = ytmArtist.isEmpty() ? "YouTube Müzik" : ytmArtist;
			playing = true;
		}
		// Seyir'de bir şey çalmıyorsa başka uygulamanın (YouTube, Spotify, YT Music...) çalanı
		npExt = null;
		boolean own = yt || ytmPlaying || ((p != null) && hasPlayback(cb));
		if (!own) {
			android.media.session.MediaController ec = Ext.pick(getContext());
			if (ec != null) {
				npExt = ec;
				String[] in = Ext.info(getContext(), ec);
				t = in[0];
				sub = in[1];
				playing = Ext.isPlaying(ec);
			} else if ((THEME_LAYOUT[themeId] == L_DASH) && !Ext.granted(getContext())) {
				sub = "Diğer uygulamaların müziği için dokunun";
			}
		}
		if (npBars != null) npBars.setPlaying(playing);
		updateDash();
		if (!t.contentEquals(npTitle.getText())) npTitle.setText(t);
		if (!sub.contentEquals(npSub.getText())) npSub.setText(sub);
		if (npPlayIcon != null) npPlayIcon.setType(playing ? IC_PAUSE : IC_PLAY2);
		boolean visible = !isHidden() && isVisible() && (getView() != null) && getView().isShown();
		boolean tvItem = (p != null) && p.getClass().getName().contains(".addon.tv.");
		if (!yt && !hasPlayback(cb)) p = null; // durdurulduysa küçük ekran kapansın
		updateNpArt((npExt != null) ? null : (p != null) ? p : (ytmPlaying && !yt) ? ("ytm:" + ytmArtUrl) : null, p);
		boolean vid = visible && !yt && (p != null) && (tvItem || (p.isVideo() && !isRadioItem(p)));
		// Radyo (görüntüsü olmayan yayın): küçük ekrana oynatıcı yüzeyi (VideoView) KONMAZ, yalnızca
		// animasyon. Önceden radyo için de yüzey açılıyordu; ana sayfadan çıkınca oynatıcı o yüzeye
		// bağlı kalıyor, sonra TV kanalı seçilince açılmıyor ve radyo çalmaya devam ediyordu.
		boolean radioOnly = visible && !yt && !vid && (p != null) && p.isStream();
		if (visible) pollYtMusic(a);
		// YT Müzik Fermata'nın oynatıcısında değil, kendi sayfasında çalıyor: Fermata'da çalan yoksa
		// küçük ekranda onun kartı (dokununca YT Müzik'e döner, X ile durur)
		boolean ytm = visible && !yt && (p == null) && ytmPlaying;
		updateMiniYtm(a, ytm);
		updateMiniRadioOnly(a, radioOnly, p);
		updateMiniYoutube(a, yt && visible);
		updateMiniVideo(a, vid);
		updateMiniRadio(a, p);
	}

	/**
	 * Ses öğesi mi (radyo, müzik)? Radyo listelerindeki (M3U) yayınlar Fermata'da çoğu zaman "video"
	 * işaretli geliyor; TV eklentisinden ya da YouTube'dan gelmeyen yayınlar radyo sayılır.
	 */
	public static boolean isRadioItem(PlayableItem p) {
		if (p == null) return false;
		String n = p.getClass().getName();
		if (n.contains(".addon.tv.") || n.contains(".addon.web.") || n.contains("Youtube")) return false;
		return p.isStream() || !p.isVideo();
	}

	/** Radyodan TV'ye geçerken: kanal başlayana kadar video yüzeyi gizlenmesin. */
	static volatile long videoPendingUntil;

	/** Fermata bir öğeyi oynatmaya başlarken çağırır (BodyLayout.playItem). */
	public static void seyirVideoPending(PlayableItem i, VideoView vv) {
		if ((i == null) || isRadioItem(i) || !i.isVideo()) return;
		videoPendingUntil = SystemClock.uptimeMillis() + 8000;
		try {
			View sv = (vv == null) ? null : vv.getVideoSurface();
			if ((sv != null) && (sv.getVisibility() != View.VISIBLE)) sv.setVisibility(View.VISIBLE);
		} catch (Throwable ignore) {
		}
	}

	/** Çalıyor ya da duraklatılmış bir şey var mı (durdurulmuş / hiç başlamamış değil)? */
	private static boolean hasPlayback(me.aap.fermata.media.service.MediaSessionCallback cb) {
		if (cb == null) return false;
		try {
			var st = cb.getPlaybackState();
			if (st == null) return false;
			int s = st.getState();
			return (s != android.support.v4.media.session.PlaybackStateCompat.STATE_STOPPED)
					&& (s != android.support.v4.media.session.PlaybackStateCompat.STATE_NONE)
					&& (s != android.support.v4.media.session.PlaybackStateCompat.STATE_ERROR);
		} catch (Exception ex) {
			return true;
		}
	}

	/** YouTube küçük ekranda X ile kapatıldı: yeniden oynatılana kadar küçük ekranda gösterme. */
	private static boolean ytClosed;

	/** Küçük ekrandaki TV / radyo / YouTube'u kapat (durdur). */
	private void stopMini(MainActivityDelegate a) {
		YtmDrive.closeAll();
		if (ytWeb != null) {
			ytWantPlay = false;
			ytKeep(ytWeb, 0);
			if (ytWeb instanceof android.webkit.WebView w) w.evaluateJavascript(PAUSE_ALL_JS, null);
			ytClosed = true;
			restoreYoutube();
		}
		try {
			a.getMediaSessionCallback().onStop();
		} catch (Exception ignore) {
		}
		updateMiniRadioOnly(a, false, null);
		updateMiniVideo(a, false);
		if (videoSlot != null) videoSlot.postDelayed(this::updateNowPlaying, 300);
	}

	private static final java.util.Map<MainActivityDelegate, java.lang.ref.WeakReference<HomeFragment>> HOMES = new java.util.WeakHashMap<>();

	/** Sesle: ana sayfadaki küçük ekranda ne varsa (YouTube, YT Müzik, radyo, TV) kapatır. */
	static void closeMini(MainActivityDelegate a) {
		SeyirAi.resumeMusic = false;
		YtmDrive.closeAll(); // kapatıldı: bekçi yeniden başlatmasın
		HomeFragment h;
		synchronized (HOMES) {
			var r = HOMES.get(a);
			h = (r == null) ? null : r.get();
		}
		if ((h != null) && (h.getView() != null)) {
			MAPS_H.post(() -> {
				try {
					h.stopMini(a);
				} catch (Throwable ex) {
					try {
						a.getMediaSessionCallback().onStop();
					} catch (Throwable ignore) {
					}
				}
			});
		} else {
			try {
				ytKeep(findYoutubeWeb(a), 0);
				a.getMediaSessionCallback().onStop();
			} catch (Throwable ignore) {
			}
		}
		say(a, "Kapatıldı");
	}

	private static final java.util.regex.Pattern CLOSE_CMD = java.util.regex.Pattern.compile(
			"^((kucuk|ana|ekran[a-z]*|ekrandaki|bunu|hepsini|onu|calan[a-z]*|ne|varsa|neyse|her|sey[a-z]*|video[a-z]*|"
					+ "muzi[a-z]*|sarki[a-z]*|radyo[a-z]*|youtube[a-z]*|yt|tv[a-z]*|televizyon[a-z]*|oynatici[a-z]*|lutfen|hadi|bi|bir) )*"
					+ "(kapat|kapa|kapatir misin|kapatsana|kapatin|kapatabilir misin|kapatalim)( lutfen)?$");

	/** Küçük ekranın sol üst köşesine "kapat" (X) düğmesi. */
	private void addMiniClose(FrameLayout touch, MainActivityDelegate a) {
		Context ctx = touch.getContext();
		ImageView x = new ImageView(ctx);
		x.setImageDrawable(new LineIcon(IC_CLOSE, 0xFFE6E6E8, dp(2)));
		int fp = dp(9);
		x.setPadding(fp, fp, fp, fp);
		GradientDrawable bg = new GradientDrawable();
		bg.setShape(GradientDrawable.OVAL);
		bg.setColor(0xB3111214);
		x.setBackground(bg);
		x.setClickable(true);
		x.setContentDescription("Kapat");
		x.setOnClickListener(v -> stopMini(a));
		var lp = new FrameLayout.LayoutParams(dp(38), dp(38), Gravity.TOP | Gravity.START);
		lp.setMargins(dp(8), dp(8), 0, 0);
		touch.addView(x, lp);
	}

	/**
	 * Erişilebilirlik olayı (Fermata'nın erişilebilirlik hizmeti çağırır): Seyir WhatsApp'ı mesaj
	 * yazılı açtıysa Gönder'e basar, sonra WhatsApp'tan çıkar.
	 */
	public static void seyirA11y(android.accessibilityservice.AccessibilityService svc,
															 android.view.accessibility.AccessibilityEvent e) {
		try {
			if (SystemClock.uptimeMillis() > MsgScreen.waSendUntil) return;
			CharSequence p = e.getPackageName();
			if ((p == null) || !p.toString().startsWith("com.whatsapp")) return;
			var root = svc.getRootInActiveWindow();
			if (root == null) return;
			var l = root.findAccessibilityNodeInfosByViewId(p + ":id/send");
			if (l.isEmpty()) l = root.findAccessibilityNodeInfosByText("Gönder");
			for (var n : l) {
				if (n.isEnabled() && (n.isClickable() || (n.getParent() != null))) {
					boolean ok = n.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK)
							|| ((n.getParent() != null) && n.getParent().performAction(
							android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK));
					if (ok) {
						MsgScreen.waSendUntil = 0;
						SeyirMap.speak("WhatsApp mesajı gönderildi");
						MAPS_H.postDelayed(() -> svc.performGlobalAction(
								android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK), 900);
						MAPS_H.postDelayed(() -> svc.performGlobalAction(
								android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK), 1500);
						return;
					}
				}
			}
		} catch (Throwable ignore) {
		}
	}

	/**
	 * Tek ses: radyo/TV (Fermata) ile YouTube Müzik / YouTube üst üste çalmasın. En son başlayan çalar, öncekini durdurur.
	 */
	static final class Solo {
		private static boolean on, wasRadio, wasWeb, wasExt;

		static void start() {
			if (on) return;
			on = true;
			MAPS_H.postDelayed(Solo::tick, 1500);
		}

		private static boolean radioPlaying(MainActivityDelegate a) {
			try {
				var cb = a.getMediaSessionCallback();
				if ((cb == null) || !cb.isPlaying()) return false;
				Object eng = cb.getEngine();
				return (eng != null) && !eng.getClass().getName().contains(".addon.web.");
			} catch (Throwable ex) {
				return false;
			}
		}

		private static boolean webPlaying(MainActivityDelegate a) {
			if (YtmDrive.sPlaying) return true;
			try {
				var cb = a.getMediaSessionCallback();
				if ((cb == null) || !cb.isPlaying()) return false;
				Object eng = cb.getEngine();
				return (eng != null) && eng.getClass().getName().contains(".addon.web.");
			} catch (Throwable ex) {
				return false;
			}
		}

		private static void tick() {
			MAPS_H.postDelayed(Solo::tick, 1000);
			MainActivityDelegate a = Extra.act;
			if (a == null) return;
			try {
				boolean r = radioPlaying(a), w = webPlaying(a);
				android.media.session.MediaController ec = Ext.pick(a.getContext());
				boolean e = (ec != null) && Ext.isPlaying(ec);
				if (e) Ext.lastPlayAt = SystemClock.uptimeMillis();
				if (e && !wasExt && (r || w)) {
					// Başka müzik uygulaması (ör. Spotify, Mola) yeni başladı: Seyir'deki radyo / YT Müzik dursun
					if (r) try {
						a.getMediaSessionCallback().onPause();
					} catch (Throwable ignore) {
					}
					if (w) {
						YtmDrive.extPauseAt = SystemClock.uptimeMillis();
						YtmDrive.sPlaying = false;
						android.webkit.WebView m0 = (YtmDrive.lastWeb == null) ? null : YtmDrive.lastWeb.get();
						if (m0 != null) m0.evaluateJavascript(PAUSE_ALL_JS, null);
					}
					wasRadio = false;
					wasWeb = false;
					wasExt = true;
					return;
				}
				if (e && ((r && !wasRadio) || (w && !wasWeb))) { // Seyir'de yeni bir şey başladı: diğer uygulama dursun
					Ext.cmd(ec, 0);
					e = false;
				}
				wasExt = e;
				if (r && !wasRadio) {
					// Radyo / TV yeni başladı: YouTube Müzik ve YouTube dursun (bekçiler de geri başlatmasın)
					seyirFermataPlayAt = SystemClock.uptimeMillis();
					YtmDrive.extPauseAt = SystemClock.uptimeMillis();
				}
				if (r && !wasRadio && w) {
					YtmDrive.sPlaying = false;
					android.webkit.WebView m = (YtmDrive.lastWeb == null) ? null : YtmDrive.lastWeb.get();
					if (m != null) m.evaluateJavascript(PAUSE_ALL_JS, null);
					View yw = findYoutubeWeb(a);
					ytKeep(yw, 0);
					if (yw instanceof android.webkit.WebView y) y.evaluateJavascript(PAUSE_ALL_JS, null);
					w = false;
				} else if (w && !wasWeb && r) {
					// YouTube Müzik / YouTube yeni başladı: radyo / TV dursun
					try {
						a.getMediaSessionCallback().onPause();
					} catch (Throwable ignore) {
					}
					r = false;
				}
				wasRadio = r;
				wasWeb = w;
			} catch (Throwable ex) {
				Guard.log("tek-ses", ex);
			}
		}
	}

	/** Fermata'da son yayın başlatma zamanı (direksiyon düğmeleri kimi kontrol etsin). */
	/** Fermata ekranı kurulur kurulmaz: eski alt menü ve oynatıcı paneli gizli başlasın (açılışta görünmesin). */
	public static void seyirEarly(MainActivityDelegate a) {
		Runnable hide = () -> {
			try {
				View nb = a.getNavBar();
				if (nb != null) nb.setVisibility(View.GONE);
				if (!(a.getActiveFragment() instanceof HomeFragment) && a.isVideoMode()) return; // tam ekran TV paneli
				View cp = a.getControlPanel();
				if ((cp != null) && !a.isVideoMode()) cp.setVisibility(View.GONE);
			} catch (Throwable ignore) {
			}
		};
		hide.run();
		for (long ms : new long[]{200, 600, 1500, 3000}) MAPS_H.postDelayed(hide, ms);
	}

	static volatile long seyirFermataPlayAt;

	/**
	 * Direksiyon / araç ekranı / sesli komut medya düğmeleri: Fermata'da bir şey çalmıyorsa ve
	 * YouTube Müzik'te şarkı varsa düğmeler YouTube Müzik'i kontrol eder. Fermata çağırır.
	 * k: 1 oynat, 2 duraklat, 3 sonraki, 4 önceki. true: işlendi.
	 */
	public static boolean seyirYtmMedia(int k, boolean fermataBusy) {
		try {
			if (fermataBusy) return false;
			android.webkit.WebView w = (YtmDrive.lastWeb == null) ? null : YtmDrive.lastWeb.get();
			if ((w == null) || !YtmDrive.sHasSong) return false;
			long now = SystemClock.uptimeMillis();
			boolean recent = YtmDrive.sPlaying || ((now - YtmDrive.lastPlayingAt < 30 * 60000L)
					&& (YtmDrive.lastPlayingAt > seyirFermataPlayAt));
			if (!recent) return false;
			String js;
			switch (k) {
				case 1 -> {
					if (YtmDrive.sPlaying) {
						YtmDrive.extPauseAt = now;
						js = "(function(){var b=document.querySelector('ytmusic-player-bar #play-pause-button');if(b)b.click();})()";
					} else {
						js = "(function(){try{var v=document.querySelector('video');if(v&&v.paused){var p=v.play();if(p&&p.catch)p.catch(function(){});}}catch(e){}})()";
					}
				}
				case 2 -> {
					if (!YtmDrive.sPlaying) return true;
					YtmDrive.extPauseAt = now;
					js = "(function(){var b=document.querySelector('ytmusic-player-bar #play-pause-button');if(b)b.click();})()";
				}
				case 3 -> js = "(function(){var b=document.querySelector('ytmusic-player-bar .next-button');if(b)b.click();})()";
				case 4 -> {
					YtmDrive.userSeekAt = now;
					js = "(function(){var b=document.querySelector('ytmusic-player-bar .previous-button');if(b)b.click();})()";
				}
				default -> {
					return false;
				}
			}
			final String fj = js;
			MAPS_H.post(() -> w.evaluateJavascript(fj, null));
			return true;
		} catch (Throwable ex) {
			return false;
		}
	}

	/** Kullanıcı YouTube'u çalıyor istiyor mu (duraklat / durdur demediyse)? Fermata çağırır. */
	static volatile boolean ytWantPlay;
	private static long ytKick;

	/** YouTube sayfası kendi kendine durunca Fermata da "duraklat" çağırıyor: bu kullanıcı isteği değil. */
	public static volatile boolean seyirEnginePause;
	private static java.lang.ref.WeakReference<android.webkit.WebView> ytWebRef;

	public static void seyirPauseRequested() {
		if (seyirEnginePause) return;
		ytWantPlay = false;
		Drive.userStopped();
		// Gerçek duraklatma isteği (düğme, direksiyon, sesli komut, telefon): küçük ekranda izin ver
		android.webkit.WebView w = (ytWebRef == null) ? null : ytWebRef.get();
		if (w != null) w.evaluateJavascript(ALLOW_PAUSE_JS, null);
	}

	/** Bir sonraki 2 saniye içindeki duraklatmalara izin ver. */
	static final String ALLOW_PAUSE_JS =
			"window.__seyirAllowPause=Date.now()+2000;";

	public static void seyirPlayRequested() {
		ytWantPlay = true;
	}

	static final String PAUSE_ALL_JS = ALLOW_PAUSE_JS +
			"document.querySelectorAll('video,audio').forEach(function(m){try{m.pause();}catch(e){}});";
	static volatile boolean ytmPlaying;
	private static String ytmTitle = "", ytmArtist = "", ytmArtUrl = "";
	private static String miniArtUrl = "";
	private static android.graphics.Bitmap miniArtBm;
	private static final String YTM_TAG = "seyir_ytm";
	private boolean ytmShown;

	/** Web sayfasının (YT Müzik) WebView'i; Fermata oluşturmadıysa null. */
	private static android.webkit.WebView webBrowserView(MainActivityDelegate a) {
		for (FermataAddon ad : AddonManager.get().getAddons()) {
			if (ad instanceof FermataFragmentAddon f && ad.getClass().getSimpleName().equals("WebBrowserAddon"))
				return webViewOf(a, f.getFragmentId());
		}
		return null;
	}

	/** YT Müzik çalıyor mu? (bir sonraki saniyede kullanılır) */
	private static void pollYtMusic(MainActivityDelegate a) {
		android.webkit.WebView wv = webBrowserView(a);
		String u = (wv == null) ? null : wv.getUrl();
		if ((u == null) || !u.contains("music.youtube.com")) {
			ytmPlaying = false;
			return;
		}
		String t = wv.getTitle();
		ytmTitle = (t == null) ? "" : t.replaceFirst("\\s*-\\s*YouTube Music\\s*$", "").trim();
		wv.evaluateJavascript("(function(){var p='0',l=document.querySelectorAll('video,audio');" +
				"for(var i=0;i<l.length;i++){if(!l[i].paused&&!l[i].ended)p='1';}" +
				"var m=navigator.mediaSession&&navigator.mediaSession.metadata,a='',t='',ar='';" +
				"if(m){t=m.title||'';ar=m.artist||'';if(m.artwork&&m.artwork.length)a=m.artwork[m.artwork.length-1].src;}" +
				"if(!a){var im=document.querySelector('ytmusic-player-bar img.image');if(im)a=im.src||'';}" +
				"if(!t){var te=document.querySelector('ytmusic-player-bar .title');if(te)t=te.textContent.trim();}" +
				"if(!ar){var be=document.querySelector('ytmusic-player-bar .byline');if(be)ar=be.textContent.trim().split(' • ')[0];}" +
				"return p+'\\n'+a+'\\n'+t+'\\n'+ar;})()",
				r -> {
					String s = YtmDrive.unqS(r);
					String[] f = s.split("\n", -1);
					ytmPlaying = (f.length > 0) && "1".equals(f[0]);
					// Direksiyon düğmeleri için: YT Müzik ekranı açık değilken de durum güncel kalsın
					YtmDrive.sPlaying = ytmPlaying;
					YtmDrive.lastWeb = new java.lang.ref.WeakReference<>(wv);
					if (ytmPlaying) YtmDrive.lastPlayingAt = SystemClock.uptimeMillis();
					if (f.length >= 4) {
						String au = f[1];
						if (au.startsWith("data:") || au.startsWith("blob:")) au = "";
						ytmArtUrl = au.replaceAll("=w\\d+-h\\d+", "=w400-h400");
						if (!f[2].isEmpty()) ytmTitle = f[2];
						ytmArtist = f[3];
					}
				});
	}

	private void updateMiniYtm(MainActivityDelegate a, boolean show) {
		if (videoSlot == null) return;
		if (show) {
			View ov = videoSlot.findViewWithTag(YTM_TAG);
			if (ov == null) {
				Context ctx = videoSlot.getContext();
				videoSlot.removeAllViews();
				RadioVisual rv = new RadioVisual(ctx);
				rv.setTag(YTM_TAG);
				videoSlot.addView(rv, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
						ViewGroup.LayoutParams.MATCH_PARENT));
				FrameLayout touch = new FrameLayout(ctx);
				touch.setClickable(true);
				touch.setContentDescription("YouTube Müzik'e dön");
				touch.setOnClickListener(x -> openWebStatic(a, "https://music.youtube.com"));
				ImageView xb = new ImageView(ctx);
				xb.setImageDrawable(new LineIcon(IC_CLOSE, 0xFFE6E6E8, dp(2)));
				int fp = dp(9);
				xb.setPadding(fp, fp, fp, fp);
				GradientDrawable bg = new GradientDrawable();
				bg.setShape(GradientDrawable.OVAL);
				bg.setColor(0xB3111214);
				xb.setBackground(bg);
				xb.setClickable(true);
				xb.setContentDescription("Kapat");
				xb.setOnClickListener(v -> {
					android.webkit.WebView w = webBrowserView(a);
					if (w != null) w.evaluateJavascript(PAUSE_ALL_JS, null);
					ytmPlaying = false;
					updateMiniYtm(a, false);
				});
				var lp = new FrameLayout.LayoutParams(dp(38), dp(38), Gravity.TOP | Gravity.START);
				lp.setMargins(dp(8), dp(8), 0, 0);
				touch.addView(xb, lp);
				videoSlot.addView(touch, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
						ViewGroup.LayoutParams.MATCH_PARENT));
				ov = rv;
			}
			if (ov instanceof RadioVisual rv) {
				rv.setStation(ytmTitle.isEmpty() ? "YouTube Müzik" : ytmTitle);
				rv.setLabel(ytmArtist.isEmpty() ? "YOUTUBE MÜZİK" : ytmArtist.toUpperCase(new java.util.Locale("tr")));
				miniYtmArt(rv);
			}
			ytmShown = true;
			videoSlot.setVisibility(View.VISIBLE);
			if (slotKeepsSpace && (headerView != null)) headerView.setVisibility(View.GONE);
		} else if (ytmShown) {
			ytmShown = false;
			if (videoSlot.findViewWithTag(YTM_TAG) != null) {
				videoSlot.removeAllViews();
				videoSlot.setVisibility(slotKeepsSpace ? View.INVISIBLE : View.GONE);
				if (headerView != null) headerView.setVisibility(View.VISIBLE);
			}
		}
	}

	/** Alttaki oynatıcının resmi: radyo / kanal logosu ya da YT Müzik kapağı; yoksa simge. */
	private void updateNpArt(Object key, PlayableItem p) {
		if ((npArt == null) || java.util.Objects.equals(key, npArtKey)) return;
		npArtKey = key;
		setNpArt(null, false);
		if (key == null) return;
		if (p != null) {
			try {
				p.getIconUri().main().onSuccess(uri -> {
					if ((uri == null) || "android.resource".equals(uri.getScheme()) || (npArtKey != key)) return;
					p.getLib().getBitmap(uri.toString(), true, false).main().onSuccess(b -> {
						if ((b != null) && (npArtKey == key)) setNpArt(b, true);
					});
				});
			} catch (Throwable ignore) {
			}
			return;
		}
		String u = ytmArtUrl;
		if (u.isEmpty()) return;
		if (u.equals(miniArtUrl) && (miniArtBm != null)) {
			setNpArt(miniArtBm, false);
			return;
		}
		ImageView iv = npArt;
		new Thread(() -> {
			android.graphics.Bitmap b = YtmDrive.fetchBitmap(u);
			iv.post(() -> {
				if ((b != null) && key.equals(npArtKey)) setNpArt(b, false);
			});
		}, "SeyirNpArt").start();
	}

	private void setNpArt(android.graphics.Bitmap b, boolean plate) {
		ImageView iv = npArt;
		if (iv == null) return;
		GradientDrawable ag = new GradientDrawable();
		ag.setCornerRadius(dp(14));
		if (b == null) {
			iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
			iv.setImageDrawable(new LineIcon(IC_RADIO, PLAYER, dp(2)));
			iv.setPadding(npArtPad, npArtPad, npArtPad, npArtPad);
			ag.setColor(0xFF26272C);
		} else {
			iv.setImageBitmap(b);
			iv.setScaleType(plate ? ImageView.ScaleType.FIT_CENTER : ImageView.ScaleType.CENTER_CROP);
			int pd = plate ? dp(4) : 0;
			iv.setPadding(pd, pd, pd, pd);
			ag.setColor(plate ? 0xFFF4F4F6 : 0xFF26272C);
		}
		iv.setBackground(ag);
	}

	/** Küçük ekranda YT Müzik şarkısının kapağı (adres değişince bir kere indirilir). */
	private void miniYtmArt(RadioVisual rv) {
		String u = ytmArtUrl;
		if (u.isEmpty()) {
			rv.setArt(null, false);
			return;
		}
		if (u.equals(miniArtUrl)) {
			if (miniArtBm != null) rv.setArt(miniArtBm, false);
			return;
		}
		miniArtUrl = u;
		new Thread(() -> {
			android.graphics.Bitmap b = YtmDrive.fetchBitmap(u);
			rv.post(() -> {
				if (!u.equals(miniArtUrl)) return;
				miniArtBm = b;
				rv.setArt(b, false);
			});
		}, "SeyirMiniArt").start();
	}

	/** Küçük ekranda radyonun logosu (Fermata'daki kanal simgesi). */
	private void miniLogo(RadioVisual rv, PlayableItem p) {
		if (p == null) {
			rv.setArt(null, false);
			return;
		}
		if (rv.artKey == p) return;
		rv.artKey = p;
		rv.setArt(null, false);
		try {
			p.getIconUri().main().onSuccess(uri -> {
				if ((uri == null) || "android.resource".equals(uri.getScheme()) || (rv.artKey != p)) return;
				p.getLib().getBitmap(uri.toString(), true, false).main().onSuccess(b -> {
					if ((b != null) && (rv.artKey == p)) {
						rv.setArt(b, true);
					}
				});
			});
		} catch (Throwable ignore) {
		}
	}

	private static final String RADIO_ONLY_TAG = "seyir_radio_only";
	private boolean radioOnlyShown;

	private void updateMiniRadioOnly(MainActivityDelegate a, boolean show, PlayableItem p) {
		if (videoSlot == null) return;
		if (show) {
			if ((miniVideo != null) || (ytWeb != null)) return;
			View ov = videoSlot.findViewWithTag(RADIO_ONLY_TAG);
			if (ov == null) {
				Context ctx = videoSlot.getContext();
				videoSlot.removeAllViews();
				RadioVisual rv = new RadioVisual(ctx);
				rv.setTag(RADIO_ONLY_TAG);
				videoSlot.addView(rv, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
						ViewGroup.LayoutParams.MATCH_PARENT));
				FrameLayout touch = new FrameLayout(ctx);
				touch.setClickable(true);
				touch.setContentDescription("Radyoya git");
				touch.setOnClickListener(x -> a.goToCurrent());
				addMiniClose(touch, a);
				videoSlot.addView(touch, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
						ViewGroup.LayoutParams.MATCH_PARENT));
				ov = rv;
			}
			if (ov instanceof RadioVisual rv) {
				rv.setStation((p == null) ? "" : String.valueOf(p.getName()));
				miniLogo(rv, p);
			}
			radioOnlyShown = true;
			videoSlot.setVisibility(View.VISIBLE);
			if (slotKeepsSpace && (headerView != null)) headerView.setVisibility(View.GONE);
		} else if (radioOnlyShown) {
			radioOnlyShown = false;
			if (videoSlot.findViewWithTag(RADIO_ONLY_TAG) != null) {
				videoSlot.removeAllViews();
				videoSlot.setVisibility(slotKeepsSpace ? View.INVISIBLE : View.GONE);
				if (headerView != null) headerView.setVisibility(View.VISIBLE);
			}
		}
	}

	private PlayableItem miniItem;
	private long miniStart;

	/** Küçük ekranda radyo çalıyorsa (görüntü yok) animasyon göster. */
	private void updateMiniRadio(MainActivityDelegate a, PlayableItem p) {
		if (videoSlot == null) return;
		View ov = videoSlot.findViewWithTag(RadioVisual.TAG);
		boolean radio = false;
		if ((miniVideo != null) && (p != null)) {
			long now = SystemClock.uptimeMillis();
			if (p != miniItem) {
				miniItem = p;
				miniStart = now;
			}
			MediaEngine eng = null;
			try {
				eng = a.getMediaSessionCallback().getEngine();
			} catch (Exception ignore) {
			}
			boolean noPic = (eng == null) || (eng.getVideoWidth() <= 0) || (eng.getVideoHeight() <= 0);
			boolean tv = p.getClass().getName().contains(".addon.tv.");
			radio = !tv && (isRadioItem(p) || (noPic && (now - miniStart > 2500)));
		}
		if (radio && (ov == null)) {
			ov = new RadioVisual(videoSlot.getContext());
			int idx = videoSlot.indexOfChild(miniVideo) + 1;
			videoSlot.addView(ov, idx, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
					ViewGroup.LayoutParams.MATCH_PARENT));
		}
		if (ov instanceof RadioVisual rv) {
			rv.setStation((p == null) ? "" : String.valueOf(p.getName()));
			if (radio) miniLogo(rv, p);
			int vis = radio ? View.VISIBLE : View.GONE;
			if (rv.getVisibility() != vis) rv.setVisibility(vis);
		}
	}

	/** YouTube sayfasındaki videoyu doğrudan oynat / duraklat. */
	private static void ytPlayPause(MainActivityDelegate a, boolean play) {
		View w = findYoutubeWeb(a);
		if (!(w instanceof android.webkit.WebView wv)) return;
		try {
			wv.onResume();
			wv.resumeTimers();
		} catch (Exception ignore) {
		}
		// Oynat: birkaç saniye "kendiliğinden duraklama"ya karşı korunsun. Duraklat: koruma hemen kalksın.
		wv.evaluateJavascript(YT_KEEP_JS + (play ? "window.__seyirKeep(6000);" : ALLOW_PAUSE_JS + "window.__seyirKeep(0);" +
				"(function(){var v=window.__seyirVid&&window.__seyirVid();if(v)v.pause();})();"), null);
	}

	/**
	 * Küçük ekrana geçerken (WebView yer değiştirirken) Android'in WebView'i bir an "gizli" sayıp
	 * videoyu durdurması ve YouTube'un kendi oynatıcısının da duraklamada kalması sorunu: belirli bir
	 * süre boyunca kendiliğinden gelen duraklamalarda video yeniden oynatılır. Kullanıcı duraklatınca
	 * (Seyir düğmesi, sesli komut, direksiyon tuşu) koruma kapanır.
	 */
	static final String YT_KEEP_JS = "(function(){if(window.__seyirKeep)return;var until=0,tries=0;" +
			"function vid(){return document.querySelector('#player-container-id video')||" +
			"document.querySelector('.html5-video-player video')||document.querySelector('video');}" +
			"window.__seyirVid=vid;" +
			"function play(){var v=vid();if(!v||v.ended)return;if(!v.paused)return;v.muted=false;" +
			"var p=document.getElementById('movie_player');" +
			"try{if(p&&p.playVideo){p.playVideo();}}catch(e){}" +
			"setTimeout(function(){var w=vid();if(w&&w.paused&&!w.ended){var r=w.play();if(r&&r.catch)r.catch(function(){});}},120);}" +
			"window.__seyirKeep=function(ms){until=ms>0?Date.now()+ms:0;tries=0;if(ms>0)play();};" +
			"window.__seyirKeepPlay=play;" +
			"document.addEventListener('pause',function(e){if(!until||Date.now()>until||tries>6)return;" +
			"var v=e.target;if(!v||v.tagName!=='VIDEO'||v.ended||v!==vid())return;tries++;" +
			"setTimeout(play,250);},true);})();";

	/** Kullanıcı başka bir yerden (ör. Fermata'nın kendi düğmesi) duraklatırsa koruma kalksın. */
	private static void ytKeep(View w, int ms) {
		if (!(w instanceof android.webkit.WebView wv)) return;
		wv.evaluateJavascript(YT_KEEP_JS + "window.__seyirKeep(" + ms + ");", null);
	}

	// ---- YouTube'u da küçük ekranda göster: YouTube sayfası (WebView) geçici olarak buraya taşınır
	private View ytWeb;
	private static boolean ytMissWarned;
	private ViewGroup ytParent;
	private int ytIndex;
	private ViewGroup.LayoutParams ytLp;

	/**
	 * YouTube tam ekrandayken görüntü WebView'de değil ayrı bir tam ekran katmanında oluyor ve
	 * Fermata "video kipine" geçiyor. Ana sayfaya giderken önce bundan çıkılmalı; yoksa eski
	 * oynatıcı bir an görünüyor ve küçük ekran boş (siyah) kalıyor.
	 */
	static boolean exitWebFullScreen(MainActivityDelegate a) {
		try {
			View wv = findYoutubeWeb(a);
			if (wv == null) return false;
			Object chrome = wv.getClass().getMethod("getWebChromeClient").invoke(wv);
			if (chrome == null) return false;
			Object fs = chrome.getClass().getMethod("isFullScreen").invoke(chrome);
			if (!Boolean.TRUE.equals(fs)) return false;
			chrome.getClass().getMethod("exitFullScreen").invoke(chrome);
			return true;
		} catch (Throwable ex) {
			return false;
		}
	}

	// =====================================================================================
	// Seyir sesli asistanı: Türkçe komutlar. Fermata'nın kendi komut tanıyıcısından önce çalışır.
	// =====================================================================================

	private static final java.util.Locale TR = new java.util.Locale("tr", "TR");
	private static final android.os.Handler VOICE_H = new android.os.Handler(android.os.Looper.getMainLooper());

	/** Sesten gelen metni yorumlar; anlaşılırsa yapar ve true döner. */
	public static boolean seyirVoice(MainActivityDelegate a, java.util.List<String> results) {
		if ((results == null) || results.isEmpty()) return false;
		try {
			for (String r : results) {
				if (seyirVoice(a, r)) return true;
			}
		} catch (Throwable ex) {
			me.aap.utils.log.Log.e(ex, "Seyir voice");
		}
		return false;
	}

	/** Hiçbir komut tutmadıysa: duyduğunu göster. */
	public static void seyirVoiceUnknown(MainActivityDelegate a, java.util.List<String> results) {
		String t = ((results == null) || results.isEmpty()) ? "" : results.get(0);
		if (!SeyirAi.ask(a, t)) say(a, "Anlamadım: " + t);
	}

	private static void say(MainActivityDelegate a, String msg) {
		try {
			Toast.makeText(a.getContext().getApplicationContext(), msg, Toast.LENGTH_SHORT).show();
		} catch (Exception ignore) {
		}
	}

	/** Küçük harf, Türkçe harfler sadeleşmiş, noktalama yok, sayı kelimeleri rakam. */
	private static String norm(String s) {
		s = s.toLowerCase(TR).replace('ı', 'i').replace('ş', 's').replace('ğ', 'g').replace('ü', 'u')
				.replace('ö', 'o').replace('ç', 'c').replace('â', 'a').replace('î', 'i');
		s = s.replaceAll("[^a-z0-9 ]", " ").replaceAll("\\s+", " ").trim();
		String[] w = s.split(" ");
		String[][] nums = {{"bir", "1"}, {"iki", "2"}, {"uc", "3"}, {"dort", "4"}, {"bes", "5"},
				{"alti", "6"}, {"yedi", "7"}, {"sekiz", "8"}, {"dokuz", "9"}, {"on", "10"}};
		StringBuilder b = new StringBuilder();
		for (int i = 0; i < w.length; i++) {
			String x = w[i];
			// "trt bir", "kanal 2" gibi: önceki kelime varsa sayıya çevir
			if (i > 0) for (String[] n : nums) if (x.equals(n[0])) x = n[1];
			if (b.length() > 0) b.append(' ');
			b.append(x);
		}
		return b.toString();
	}

	private static final java.util.regex.Pattern HOME_CMD = java.util.regex.Pattern.compile(
			"(^| )(ana ?(sayfa|ekran|menu)[a-z]*|baslangic[a-z]*|eve (don|git|gel|gec)[a-z]*"
					+ "|menu(ye|ya)? (don|git|gel|gec)[a-z]*)( |$)");

	/** "ana sayfaya dön", "ana menüye git", "ana ekran", "eve dön"... */
	static boolean isHomeCommand(String s) {
		return HOME_CMD.matcher(s).find();
	}

	private static boolean has(String s, String... words) {
		String t = " " + s + " ";
		for (String w : words) if (t.contains(" " + w + " ")) return true;
		return false;
	}

	private static boolean starts(String s, String... words) {
		for (String w : words) if (s.equals(w) || s.startsWith(w + " ")) return true;
		return false;
	}

	/** Cümleden komut kelimelerini atıp aranacak adı bırakır. */
	private static String strip(String s, String... words) {
		String t = " " + s + " ";
		for (String w : words) t = t.replace(" " + w + " ", " ");
		return t.replaceAll("\\s+", " ").trim();
	}

	private static final String[] VERBS = {"ac", "acar misin", "acsana", "cal", "calar misin", "calsana",
			"oynat", "baslat", "izle", "izlet", "dinle", "dinlet", "goster", "getir", "koy", "lutfen",
			"bana", "bi", "bir", "biraz", "hadi", "ara", "bul", "kanalini", "kanali", "kanal", "da", "de",
			"ta", "te", "yi", "yu", "i", "u"};

	private static final String[] POLITE = {"acar misin", "acarmisin", "acabilir misin", "acabilirmisin",
			"acmani istiyorum", "acin", "acalim", "misin", "mısın", "musun", "gosterir misin", "gosterirmisin",
			"gecer misin", "gec", "git", "gidelim", "ekranini", "ekrani", "ekrana", "sayfasini", "uygulamasini"};

	/** Cümlede yalnız bu bölümün adı ve "aç / açar mısın / göster" gibi sözler varsa doğru. */
	private static boolean only(String s, String... words) {
		if (!has(s, words)) return false;
		String t = strip(s, POLITE);
		t = strip(t, words);
		t = strip(t, VERBS);
		return t.isEmpty();
	}

	/** Çalan şarkı / videoda saniye ya da dakika kadar ileri-geri gider. */
	private static boolean seekVoice(MainActivityDelegate a, String s) {
		var cb = a.getMediaSessionCallback();
		if (cb == null) return false;
		String t = " " + s + " ";
		String[][] big = {{"yirmi bes", "25"}, {"kirk bes", "45"}, {"yirmi", "20"}, {"otuz", "30"}, {"kirk", "40"},
				{"elli", "50"}, {"altmis", "60"}, {"doksan", "90"}, {"yarim dakika", "30 saniye"}, {"on bes", "15"}, {"bir", "1"}, {"on", "10"}};
		for (String[] b : big) t = t.replace(" " + b[0] + " ", " " + b[1] + " ");
		long ms = 10000;
		java.util.regex.Matcher m = java.util.regex.Pattern.compile("([0-9]+) ?(saniye|sn|dakika|dk)").matcher(t);
		if (m.find()) {
			long n = Long.parseLong(m.group(1));
			ms = n * (m.group(2).startsWith("d") ? 60000 : 1000);
		} else if (has(s, "dakika", "dk")) ms = 60000;
		boolean back = has(s, "geri");
		long pos = 0;
		try {
			var st = cb.getPlaybackState();
			if (st != null) {
				pos = st.getPosition();
				if (cb.isPlaying() && (st.getLastPositionUpdateTime() > 0))
					pos += (long) ((SystemClock.elapsedRealtime() - st.getLastPositionUpdateTime()) * st.getPlaybackSpeed());
			}
		} catch (Throwable ignore) {
		}
		long np = Math.max(0, back ? pos - ms : pos + ms);
		YtmDrive.userSeekAt = SystemClock.uptimeMillis();
		// YouTube sayfası açıksa doğrudan videoyu sar (en güvenilir yol)
		View ywv = findYoutubeWeb(a);
		if ((ywv instanceof android.webkit.WebView yw) && isYoutube(a.getActiveFragment())) {
			yw.evaluateJavascript("(function(){var v=document.querySelector('video');if(v)v.currentTime=Math.max(0,Math.min(v.duration||1e9,v.currentTime"
					+ (back ? "-" : "+") + (ms / 1000) + "));})()", null);
		} else {
			// YT Müzik sayfası arka planda da çalıyor olabilir (ana sayfadayken): çalan videoyu bulup sar
			java.util.List<android.webkit.WebView> ws = new java.util.ArrayList<>();
			try {
				android.webkit.WebView mw = (YtmDrive.lastWeb == null) ? null : YtmDrive.lastWeb.get();
				if (mw != null) ws.add(mw);
			} catch (Throwable ignore) {
			}
			if ((ywv instanceof android.webkit.WebView yw2) && !ws.contains(yw2)) ws.add(yw2);
			try {
				for (androidx.fragment.app.Fragment fr : a.getSupportFragmentManager().getFragments()) {
					View fv = findWebViewIn(fr.getView());
					if ((fv instanceof android.webkit.WebView w3) && !ws.contains(w3)) ws.add(w3);
				}
			} catch (Throwable ignore) {
			}
			String js = "(function(){var vs=document.querySelectorAll('video');for(var i=0;i<vs.length;i++){var v=vs[i];"
					+ "if(v.paused||!isFinite(v.duration)||v.duration<=0)continue;"
					+ "v.currentTime=Math.max(0,Math.min(v.duration-1,v.currentTime" + (back ? "-" : "+") + (ms / 1000) + "));return 1;}return 0;})()";
			seekNext(ws, 0, js, () -> cb.onSeekTo(np));
		}
		long sec = ms / 1000;
		say(a, (sec % 60 == 0 ? (sec / 60) + " dakika " : sec + " saniye ") + (back ? "geri" : "ileri"));
		return true;
	}

	/** Sırayla sayfaları dener; hiçbiri çalan video bulamazsa son çare oynatıcıya konum gönderir. */
	private static void seekNext(java.util.List<android.webkit.WebView> ws, int k, String js, Runnable fallback) {
		if (k >= ws.size()) {
			fallback.run();
			return;
		}
		try {
			ws.get(k).evaluateJavascript(js, r -> {
				if (!"1".equals(r)) seekNext(ws, k + 1, js, fallback);
			});
		} catch (Throwable ex) {
			seekNext(ws, k + 1, js, fallback);
		}
	}

	private static boolean seyirVoice(MainActivityDelegate a, String raw) {
		String s = norm(raw);
		if (s.isEmpty()) return false;
		// "Jarvis, hava nasıl" → adı at, komutu işle; yalnız ad söylendiyse cevap ver
		{
			String an = norm(SeyirAi.name(a));
			for (String v : an.equals("jarvis") ? new String[]{"hey jarvis", "jarvis", "cervis", "carvis", "javis"} : new String[]{"hey " + an, an}) {
				if (s.equals(v)) {
					SeyirAi.speak(a, a.getPrefs().getStringPref(SeyirAi.WAKE_REPLY));
					return true;
				}
				if (s.startsWith(v + " ")) {
					// Ad kadar kelimeyi at ("Jarvis, hava nasıl" → "hava nasıl")
					String[] ws = raw.trim().split("\\s+");
					int nw = v.split(" ").length;
					if (ws.length > nw) return seyirVoice(a, String.join(" ", java.util.Arrays.copyOfRange(ws, nw, ws.length)));
					break;
				}
			}
		}
		if (has(s, "uyandirmayi ogret", "uyanmayi ogret", "adini ogret", "ismini ogret", "seni ogreteyim", "uyandirma ogren", "sesimi ogren")) {
			SeyirAi.VWake.startLearn(a);
			return true;
		}
		if (has(s, "uyandirmayi sifirla", "ogrendiklerini sil", "uyandirma sifirla")) {
			SeyirAi.xp(a.getContext()).edit().remove("wake_words").apply();
			SeyirAi.speak(a, "Öğrendiğim uyandırma kelimelerini sildim.");
			return true;
		}
		if (YtmDrive.voiceCmd(a, s)) return true;
		if (SeyirAi.reminderVoice(a, raw) || SeyirAi.memoryVoice(a, raw) || SeyirAi.voiceChange(a, s) || SeyirAi.macroVoice(a, s)) return true;
		if (has(s, "en sevdigim radyo", "en sevdigim radyoyu ac", "favori radyo", "favori radyomu", "sevdigim radyoyu")) {
			java.util.List<String> top = RadioFav.top(a.getContext(), 1);
			if (top.isEmpty()) a.showFragment(R.id.folders_fragment);
			else Extra.playRecent(a, new String[]{"radio", top.get(0)});
			return true;
		}
		// "kapat", "küçük ekranı kapat", "ana ekrandaki küçük ekranı kapat", "videoyu kapat", "YouTube müziği kapat"
		if (CLOSE_CMD.matcher(s).matches() && !has(s, "ses", "sesi", "gece", "panel", "paneli", "uyari", "uyarisi")) {
			closeMini(a);
			return true;
		}
		// --- Ana sayfa: ekler de tutsun ("ana sayfaya dön", "ana menüye git", "anasayfaya geç") ---
		if (isHomeCommand(s) || has(s, "geri don", "geri git")) {
			Dock.home(a);
			say(a, "Ana sayfa");
			return true;
		}
		if (Extra.voice(a, s)) return true;
		if (has(s, "bol", "ekrani bol", "bolunmus", "yan yana", "ikiye bol", "ekrani ayir")) {
			if (isYoutube(a.getActiveFragment())) Dock.toggleYoutubeSplit(a);
			else Dock.toggleSplit(a);
			say(a, "Ekran bölündü");
			return true;
		}
		if (has(s, "tam ekran", "buyut", "ekrani kapla")) {
			BodyLayout b = a.getBody();
			if ((b != null) && b.isBothMode()) b.setMode(BodyLayout.Mode.VIDEO);
			say(a, "Tam ekran");
			return true;
		}

		// --- Oynatma ---
		var cb = a.getMediaSessionCallback();
		if (starts(s, "durdur", "duraklat", "dur", "beklet", "sustur") || s.equals("pause")) {
			SeyirAi.resumeMusic = false;
			YtmDrive.extPauseAt = SystemClock.uptimeMillis();
			var ecP = Ext.forVoice(a);
			if ((ecP != null) && Ext.isPlaying(ecP)) Ext.cmd(ecP, 0);
			ytKeep(findYoutubeWeb(a), 0);
			if (cb != null) cb.onPause();
			return true;
		}
		if (s.equals("devam") || s.equals("devam et") || s.equals("oynat") || s.equals("baslat")
				|| s.equals("cal") || s.equals("play")) {
			var ecR = Ext.forVoice(a);
			if ((ecR != null) && !Ext.isPlaying(ecR)) Ext.cmd(ecR, 0); // en son başka uygulama çalıyordu: onu sürdür
			else if (cb != null) cb.onPlay();
			return true;
		}
		// "10 saniye ileri sar", "30 saniye geri al", "bir dakika ileri", "ileri sar"
		if (has(s, "sar", "sarar misin", "sarsana", "saniye", "sn", "dakika", "dk") && !has(s, "sarki", "sarkiyi")
				&& (has(s, "ileri", "geri", "sar", "atla") || s.matches("^([0-9]+|on|bir|yirmi|otuz|kirk|elli|yarim) (saniye|sn|dakika|dk).*"))) {
			if (seekVoice(a, s)) return true;
		}
		// "YouTube müziği kapat", "müziği durdur", "şarkıyı kapat", "radyoyu kapat"
		if (has(s, "kapat", "kapa", "durdur", "sustur", "kes", "bitir", "kapatir misin", "kapatsana")
				&& has(s, "muzik", "muzigi", "muzikte", "muzikten", "youtube", "youtubeu", "yt", "sarki", "sarkiyi", "radyo",
				"radyoyu", "video", "videoyu", "calani", "oynatici", "oynaticiyi", "muziki")
				&& !has(s, "ses", "sesi", "sesini")) {
			SeyirAi.resumeMusic = false;
			YtmDrive.extPauseAt = SystemClock.uptimeMillis();
			ytKeep(findYoutubeWeb(a), 0);
			if (cb != null) cb.onPause();
			var ecK = Ext.forVoice(a);
			if ((ecK != null) && Ext.isPlaying(ecK)) Ext.cmd(ecK, 0);
			say(a, "Durduruldu");
			return true;
		}
		if (has(s, "sonraki", "siradaki", "ileri", "sonraki kanal", "kanali degistir", "atla", "gec")) {
			var ecN = Ext.forVoice(a);
			if (ecN != null) Ext.cmd(ecN, 1);
			else if (cb != null) cb.onSkipToNext();
			return true;
		}
		if (has(s, "onceki", "onceki kanal", "geri al", "bir onceki")) {
			var ecB = Ext.forVoice(a);
			if (ecB != null) Ext.cmd(ecB, -1);
			else if (cb != null) cb.onSkipToPrevious();
			return true;
		}

		// --- Ses ---
		if (has(s, "ses", "sesi", "sesini")) {
			android.media.AudioManager am = (android.media.AudioManager)
					a.getContext().getSystemService(Context.AUDIO_SERVICE);
			if (am != null) {
				int dir = 0;
				if (has(s, "ac", "artir", "yukselt", "yukari", "fazla", "arttir")) dir = android.media.AudioManager.ADJUST_RAISE;
				else if (has(s, "kis", "azalt", "dusur", "asagi", "az", "kapat")) dir = android.media.AudioManager.ADJUST_LOWER;
				if (has(s, "kapat", "sessiz") && !has(s, "ac")) {
					am.adjustStreamVolume(android.media.AudioManager.STREAM_MUSIC,
							android.media.AudioManager.ADJUST_MUTE, android.media.AudioManager.FLAG_SHOW_UI);
					return true;
				}
				if (dir != 0) {
					am.adjustStreamVolume(android.media.AudioManager.STREAM_MUSIC,
							android.media.AudioManager.ADJUST_UNMUTE, 0);
					for (int i = 0; i < 3; i++)
						am.adjustStreamVolume(android.media.AudioManager.STREAM_MUSIC, dir,
								(i == 2) ? android.media.AudioManager.FLAG_SHOW_UI : 0);
					return true;
				}
			}
		}

		if (has(s, "yan paneli ac", "yan panel ac", "ekrani ikiye bol", "ikiye bol")) {
			if (!SidePanel.on) SidePanel.show(a);
			return true;
		}
		if (has(s, "yan paneli kapat", "yan panel kapat", "tek ekran")) {
			if (SidePanel.on) SidePanel.hide(a);
			return true;
		}
		if (has(s, "hiz gostergesi", "gosterge paneli", "hiz ekrani", "kadran")) {
			SpeedDash.show(a);
			return true;
		}
		if (has(s, "siradaki sarki ne", "siradaki ne", "sonraki sarki ne", "sirada ne var")) {
			SeyirMap.speak(YtmDrive.sNext.isEmpty() ? "Sıradaki şarkıyı bilmiyorum" : "Sıradaki şarkı: " + YtmDrive.sNext);
			return true;
		}
		// --- Notlar / park / gece modu / hız uyarısı ---
		{
			java.util.regex.Matcher nm = java.util.regex.Pattern.compile("(?iu)^(?:not al|not et|not yaz|hatırlat|unutma)[:,]?\\s+(.+)$").matcher(raw.trim());
			if (nm.find()) {
				Notes.add(a.getContext(), nm.group(1).trim());
				SeyirMap.speak("Not alındı");
				return true;
			}
		}
		if (only(s, "not al", "not et", "not yaz", "sesli not")) {
			Notes.voiceAdd(a);
			return true;
		}
		if (has(s, "notlari oku", "notlarimi oku", "notlarim ne")) {
			Notes.readAll(a.getContext());
			return true;
		}
		if (has(s, "notlar", "notlari goster", "notlarim")) {
			Notes.show(a);
			return true;
		}
		{
			java.util.regex.Matcher pm = java.util.regex.Pattern.compile("(?iu)park(?: süresi)?\\s+(\\d+)\\s*(saat|sa|dakika|dk)").matcher(raw);
			if (pm.find()) {
				int v = Integer.parseInt(pm.group(1));
				Notes.park(a, pm.group(2).startsWith("s") ? v * 60 : v);
				return true;
			}
		}
		if (has(s, "park suresini iptal", "park suresi iptal")) {
			Notes.park(a, 0);
			return true;
		}
		if (has(s, "gece modu kapat", "gece modunu kapat")) {
			Night.set(a, false);
			return true;
		}
		if (has(s, "gece modu ac", "gece modunu ac")) {
			Night.set(a, true);
			return true;
		}
		if (has(s, "hiz uyarisini kapat", "hiz siniri uyarisini kapat")) {
			a.getContext().getSharedPreferences("seyir_extra", Context.MODE_PRIVATE).edit().putBoolean("limit_warn", false).apply();
			SeyirMap.speak("Hız sınırı uyarısı kapatıldı");
			return true;
		}
		if (has(s, "hiz uyarisini ac", "hiz siniri uyarisini ac")) {
			a.getContext().getSharedPreferences("seyir_extra", Context.MODE_PRIVATE).edit().putBoolean("limit_warn", true).apply();
			SeyirMap.speak("Hız sınırı uyarısı açıldı");
			return true;
		}
		if (has(s, "hiz siniri kac", "hiz siniri ne")) {
			SeyirMap.speak((RoadLimit.limit > 0) ? ("Bu yolun hız sınırı " + RoadLimit.limit) : "Bu yolun hız sınırını bilmiyorum");
			return true;
		}
		// --- Ev / iş ---
		{
			java.util.regex.Matcher mn = java.util.regex.Pattern.compile(
					"(?iu)^(eve|i[şs]e)\\s+gider(?:ken|ken de)?\\s+(.+)\\s+haber\\s+ver.*$").matcher(raw.trim());
			if (mn.find()) {
				String w = norm(mn.group(1)).startsWith("ev") ? "ev" : "is";
				String who = mn.group(2).replaceAll("['’`´]\\p{L}*$", "").trim();
				Places.setNotify(a, w, who);
				return true;
			}
		}
		if (has(s, "evi kaydet", "ev adresini kaydet", "burasi ev", "burasi evim", "evimi kaydet")) {
			Places.saveHere(a, "ev");
			return true;
		}
		if (has(s, "isi kaydet", "is adresini kaydet", "burasi is", "burasi isyeri", "isyerini kaydet", "burasi isyerim")) {
			Places.saveHere(a, "is");
			return true;
		}
		if (has(s, "eve git", "eve gidelim", "eve gotur", "eve don", "eve donelim", "evin yolu", "eve yol tarifi")) {
			Places.go(a, "ev");
			return true;
		}
		if (has(s, "ise git", "ise gidelim", "ise gotur", "isyerine git", "isyerine gidelim", "ise yol tarifi")) {
			Places.go(a, "is");
			return true;
		}
		if (has(s, "bakim", "muayene", "sigorta", "kasko", "yag degisimi")) {
			String w = Fuel.bakimWarn(a.getContext());
			say(a, w.isEmpty() ? "Yaklaşan bir bakım yok" : w);
			Fuel.show(a);
			return true;
		}
		// --- Yakıt defteri ---
		if (has(s, "yakit defteri", "yakit ekle", "yakit kaydet", "benzin aldim", "depo doldurdum", "depoyu doldurdum",
				"yakit aldim", "mazot aldim", "dizel aldim", "lpg aldim", "yakit tuketimi", "kac litre yakiyor")) {
			Fuel.show(a);
			return true;
		}
		// --- "Ahmet'e yoldayım de" ---
		{
			java.util.regex.Matcher my = java.util.regex.Pattern.compile(
					"(?iu)^(.+?)\\s+yolday[ıi]m\\b.*$").matcher(raw.trim());
			if (my.find()) {
				String who = my.group(1).replaceAll("['’`´]\\p{L}*$", "").trim();
				if (!who.isEmpty() && !norm(who).equals("ben")) {
					MsgScreen.smsTo(a, who, Msgs.yoldayim());
					return true;
				}
			}
		}
		// "en yakın eczane", "yakında benzinlik var mı", "en yakın ATM nerede"
		if (SeyirAi.placeVoice(a, s)) return true;
		// --- Benzinlik / park yeri ---
		if (has(s, "benzinlik", "benzin istasyonu", "akaryakit", "benzin al", "yakit al", "petrol ofisi")) {
			openFuelStatic(a);
			return true;
		}
		if (has(s, "arabam nerede", "arabami bul", "park yeri", "park ettigim", "nereye park")) {
			if (has(s, "kaydet", "hatirla", "kayit")) Park.save(a.getContext(), true);
			else Park.go(a);
			return true;
		}

		// --- Mesajlar ---
		if (has(s, "cevap ver", "cevapla", "yanitla", "yanit ver", "geri yaz")) return Msgs.replyLast(a);
		// "Ahmet'e mesaj at, 10 dakikaya oradayım" / "annemize WhatsApp'tan yaz" / "babama sms gönder": Jarvis sorar, onaylatıp gönderir
		if (SeyirAi.sendVoice(a, raw)) return true;
		if (has(s, "mesaj", "mesajlar", "mesajlari", "mesajlarimi")) {
			if (has(s, "hepsi", "tum", "liste", "goster", "mesajlar", "mesajlari", "mesajlarimi", "ac")) {
				MsgScreen.show(a);
				return true;
			}
			return Msgs.readLast(a);
		}

		// --- Telefon: "Ahmet'i ara", "annemi arar mısın", "telefonu aç" ---
		if (only(s, "telefon", "telefonu", "rehber", "rehberi", "kisiler", "kisileri")) {
			Phone.show(a);
			return true;
		}
		if ((s.endsWith(" ara") || s.endsWith(" arar misin") || s.endsWith(" arayalim") || s.endsWith(" ara lutfen")
				|| s.endsWith(" telefon et") || s.endsWith(" telefonla ara"))
				&& !has(s, "google", "googleda", "internette", "webde", "youtube", "youtubeda", "harita", "haritada",
				"benzinlik", "radyo", "kanal", "sarki", "muzik")) {
			String q = strip(s, "ara", "arar misin", "arayalim", "lutfen", "telefon et", "telefonla", "beni", "hemen", "bir");
			if (!q.isEmpty()) {
				Context ctx = a.getContext();
				if (!Phone.granted(ctx)) {
					Phone.ensurePerms(a, () -> {
					});
					return true;
				}
				String[] c = Phone.find(ctx, destFrom(raw, q));
				if (c != null) {
					Phone.call(ctx, c[0], c[1]);
				} else {
					say(a, "Rehberde bulunamadı: " + q);
					SeyirAi.speak(a, "Rehberde " + q + " adında birini bulamadım.");
				}
				return true;
			}
		}

		// --- Yol tarifi ---
		if (has(s, "yol tarifi", "navigasyon", "gotur", "nasil giderim", "rota") || s.endsWith(" git")
				|| s.endsWith(" gidelim")) {
			String q = strip(s, "yol tarifi", "yol", "tarifi", "navigasyon", "gotur", "beni", "nasil",
					"giderim", "rota", "olustur", "git", "gidelim", "ver", "ac", "e", "a", "ye", "ya", "na", "ne");
			String dest = destFrom(raw, q);
			if (SeyirMap.enabled(a)) {
				SeyirMap.show(a, dest); // Seyir Harita: hedefi arar, rotayı çizer, navigasyonu başlatır
			} else if (seyirMaps(a, dest)) {
				// Haritalar uygulaması açıldı (web sayfası yok)
			} else if (dest.isEmpty()) {
				openWebStatic(a, "https://www.google.com/maps");
			} else {
				openWebStatic(a, "https://www.google.com/maps/dir/?api=1&travelmode=driving&destination="
						+ android.net.Uri.encode(dest));
			}
			say(a, dest.isEmpty() ? "Haritalar" : "Yol tarifi: " + dest);
			return true;
		}

		// --- "Haritaları aç Arnavutköy", "haritada Esenler'i göster": yer adı varsa oraya rota ---
		String[] MAPW = {"harita", "haritalar", "haritalari", "haritayi", "haritada", "haritadan", "haritalarda",
				"haritalardan", "haritalari ac", "haritay"};
		if (has(s, MAPW) && !only(s, MAPW)) {
			String q = strip(s, POLITE);
			q = strip(q, MAPW);
			q = strip(q, VERBS);
			q = strip(q, "rota", "rotayi", "yonlendir", "yonlendirme", "ile", "icin", "e", "a", "ye", "ya", "ne", "na");
			String dest = destFrom(raw, q);
			if (!dest.isEmpty()) {
				if (SeyirMap.enabled(a)) SeyirMap.show(a, dest);
				else if (!seyirMaps(a, dest)) openWebStatic(a,
						"https://www.google.com/maps/dir/?api=1&travelmode=driving&destination=" + android.net.Uri.encode(dest));
				say(a, "Yol tarifi: " + dest);
				return true;
			}
		}

		// --- YouTube Müzik / YouTube araması ---
		if (has(s, "youtube muzik", "youtube muzikte", "youtube muzikten", "yt muzik")) {
			String q = strip(s, "youtube", "muzik", "muzikte", "muzikten", "yt");
			q = strip(q, VERBS);
			if (MusicApp.enabled(a) && !a.isCarActivity()) {
				if (q.isEmpty()) {
					MusicApp.show(a);
					MusicApp.play();
				} else MusicApp.search(a, q);
			} else if (q.isEmpty()) openWebStatic(a, "https://music.youtube.com");
			else YtmDrive.voicePlay(a, destFrom(raw, q)); // Seyir'in YT Müzik ekranında arayıp ilk şarkıyı çalar
			say(a, q.isEmpty() ? "YouTube Müzik" : "YouTube Müzik: " + q);
			return true;
		}
		if (has(s, "youtube", "youtubeda", "youtubedan", "yutup", "yutubda")) {
			String q = strip(s, "youtube", "youtubeda", "youtubedan", "yutup", "yutubda", "video", "videosu",
					"videosunu", "sarkisi", "sarkisini");
			q = strip(q, VERBS);
			if (q.isEmpty()) {
				a.showFragment(R.id.youtube_fragment);
			} else {
				youtubePlay(a, q);
			}
			say(a, q.isEmpty() ? "YouTube" : "YouTube: " + q);
			return true;
		}

		// --- Bölümler ---
		if (only(s, "tv", "televizyon", "televizyonu", "tvyi")) {
			openAddonStatic(a, "tv");
			return true;
		}
		if (only(s, "radyo", "radyolar", "radyolari", "radyoyu")) {
			a.showFragment(R.id.folders_fragment);
			return true;
		}
		if (only(s, "harita", "haritalar", "haritalari", "haritayi", "haritay", "navigasyon", "navigasyonu")) {
			if (SeyirMap.enabled(a)) SeyirMap.show(a, null);
			else if (!seyirCarMaps(a)) openWebStatic(a, "https://www.google.com/maps");
			return true;
		}
		if (only(s, "internet", "interneti", "web", "tarayici", "tarayiciyi", "google", "googlei")) {
			openWebStatic(a, "https://www.google.com");
			return true;
		}
		if (only(s, "favoriler", "favorilerim", "favorilerimi", "favorileri", "favori")) {
			a.showFragment(R.id.favorites_fragment);
			return true;
		}
		if (only(s, "ayarlar", "ayarlari", "ayar")) {
			a.showFragment(R.id.settings_fragment);
			return true;
		}

		// --- Google'da ara ---
		if (has(s, "google da ara", "googleda ara", "internette ara", "webde ara", "arastir")) {
			String q = strip(s, "google", "googleda", "da", "internette", "webde", "ara", "arastir");
			openWebStatic(a, "https://www.google.com/search?q=" + android.net.Uri.encode(q));
			return true;
		}

		// --- Radyo istasyonu: "... radyo(su)nu aç", "radyo ... aç" ---
		if (has(s, "radyo", "radyosu", "radyosunu", "radyoyu", "fm")) {
			String q = strip(s, "radyo", "radyosu", "radyosunu", "radyoyu");
			q = strip(q, VERBS);
			if (has(s, "fm") && !q.contains("fm")) q = (q + " fm").trim();
			if (!q.isEmpty()) {
				playIn(a, R.id.folders_fragment, q);
				say(a, "Radyo: " + q);
				return true;
			}
		}

		// --- Şarkı / sanatçı: "Bergen çal", "Ferdi Tayfur dinle", "Yıllar Affetmez şarkısını aç" ---
		if ((s.endsWith(" cal") || s.endsWith(" calsana") || s.endsWith(" calar misin") || s.endsWith(" dinle")
				|| s.endsWith(" dinlet") || has(s, "sarki", "sarkisi", "sarkisini", "sarkilari", "sarkilarini",
				"sarkilarindan", "muzik", "muzigi", "muzigini", "muzikleri"))
				&& !has(s, "tv", "televizyon", "kanal", "kanali", "kanalini", "radyo", "fm")) {
			String q = strip(s, "sarki", "sarkisi", "sarkisini", "sarkilari", "sarkilarini", "sarkilarindan",
					"muzik", "muzigi", "muzigini", "muzikleri", "calar misin");
			q = strip(q, VERBS);
			if (!q.isEmpty() && (q.length() <= 60)) {
				if (MusicApp.enabled(a) && !a.isCarActivity()) MusicApp.search(a, q);
				else YtmDrive.voicePlay(a, destFrom(raw, q));
				say(a, "YouTube Müzik: " + q);
				return true;
			}
		}

		// --- TV kanalı: "trt 1 aç", "atv'yi aç", "show tv izle" ---
		if (has(s, "ac", "izle", "izlet", "acar misin", "kanalini", "kanali", "cal", "goster")) {
			String q = strip(s, VERBS);
			q = strip(q, "tv", "televizyon", "televizyonda");
			if (has(s, "tv") && !q.contains("tv") && (q.length() <= 4)) q = (q + " tv").trim();
			if (!q.isEmpty() && (q.length() <= 30)) {
				playIn(a, tvFragmentId(), q);
				say(a, "Açılıyor: " + q);
				return true;
			}
		}
		return false;
	}

	/** "Ankara'ya götür" gibi: aranan yer, mümkünse kullanıcının söylediği yazımla. */
	private static String destFrom(String raw, String normQ) {
		if (normQ.isEmpty()) return "";
		// Söylenen cümlenin ilk kelimelerinden aynı sayıda kelime al (Türkçe harfler korunsun)
		String[] rw = raw.trim().replaceAll("['’`´]\\p{L}*", "").replaceAll("[\\p{Punct}]", " ").split("\\s+");
		String[] nw = normQ.split(" ");
		for (int i = 0; i + nw.length <= rw.length; i++) {
			StringBuilder b = new StringBuilder();
			boolean ok = true;
			for (int j = 0; j < nw.length; j++) {
				String r = norm(rw[i + j]);
				if (!r.startsWith(nw[j]) && !nw[j].startsWith(r)) {
					ok = false;
					break;
				}
				if (b.length() > 0) b.append(' ');
				b.append(rw[i + j]);
			}
			if (ok) return b.toString();
		}
		return normQ;
	}

	private static int tvFragmentId() {
		for (FermataAddon ad : AddonManager.get().getAddons()) {
			if (ad instanceof FermataFragmentAddon f &&
					ad.getClass().getSimpleName().toLowerCase(TR).contains("tv")) return f.getFragmentId();
		}
		return R.id.folders_fragment;
	}

	private static void openAddonStatic(MainActivityDelegate a, String key) {
		for (FermataAddon ad : AddonManager.get().getAddons()) {
			if (ad instanceof FermataFragmentAddon f &&
					ad.getClass().getSimpleName().toLowerCase(TR).contains(key)) {
				a.showFragment(f.getFragmentId());
				return;
			}
		}
	}

	static void openWebStatic(MainActivityDelegate a, String url) {
		for (FermataAddon ad : AddonManager.get().getAddons()) {
			if (ad instanceof FermataFragmentAddon f &&
					ad.getClass().getSimpleName().equals("WebBrowserAddon")) {
				android.webkit.WebView wv = webViewOf(a, f.getFragmentId());
				if (wv != null) {
					fastWeb(wv);
					// Aynı site zaten açıksa (ör. YT Müzik) yeniden yükleme: YouTube gibi anında açılsın
					String cur = wv.getUrl();
					if ((cur != null) && !siteKey(url).isEmpty() && siteKey(url).equals(siteKey(cur))) {
						wv.animate().cancel();
						wv.setAlpha(1f);
						a.showFragment(f.getFragmentId());
						return;
					}
					hideUntilLoaded(wv, url);
				}
				a.showFragment(f.getFragmentId(), url);
				return;
			}
		}
	}

	/** Bölümü açar, içinde arar ve ilk bulduğunu çalar (TV kanalı, radyo, şarkı). */
	private static void playIn(MainActivityDelegate a, int fid, String q) {
		a.showFragment(fid);
		playIn(a, fid, q, 0);
	}

	private static void playIn(MainActivityDelegate a, int fid, String q, int attempt) {
		if (attempt > 60) return;
		var f = a.getActiveMainActivityFragment();
		if ((f == null) || (f.getFragmentId() != fid)) {
			VOICE_H.postDelayed(() -> playIn(a, fid, q, attempt + 1), 50);
			return;
		}
		f.voiceCommand(new me.aap.fermata.ui.activity.VoiceCommand(q,
				me.aap.fermata.ui.activity.VoiceCommand.ACTION_PLAY));
	}

	/** YouTube'da arar ve ilk videoyu açar. */
	private static void youtubePlay(MainActivityDelegate a, String q) {
		a.showFragment(R.id.youtube_fragment);
		VOICE_H.postDelayed(() -> {
			View v = findYoutubeWeb(a);
			if (v instanceof android.webkit.WebView wv) {
				wv.loadUrl("https://m.youtube.com/results?search_query=" + android.net.Uri.encode(q));
				clickFirstVideo(a, 0);
			}
		}, 300);
	}

	private static void clickFirstVideo(MainActivityDelegate a, int attempt) {
		if (attempt > 12) return;
		VOICE_H.postDelayed(() -> {
			View v = findYoutubeWeb(a);
			if (!(v instanceof android.webkit.WebView wv)) return;
			wv.evaluateJavascript("(function(){if(location.pathname.indexOf('/results')<0)return 'x';" +
					"var l=document.querySelectorAll('a[href*=\"/watch?v=\"]');" +
					"for(var i=0;i<l.length;i++){var r=l[i].getBoundingClientRect();" +
					"if(r.width>40&&r.height>20){l[i].click();return 'ok';}}return '';})()", r -> {
				if ((r == null) || !(r.contains("ok") || r.contains("x"))) clickFirstVideo(a, attempt + 1);
			});
		}, 900);
	}

	/** YouTube sayfasını (WebView) bulur: önce kimliğiyle, bulamazsa tüm ekranı tarayarak. */
	private static boolean ytOwnHidden;
	private static long ytOwnAt;
	private static final String YT_HIDE_JS = "(function(){try{var d=document;if(!d.getElementById('seyir-fsh-css')){"
			+ "var s=d.createElement('style');s.id='seyir-fsh-css';var p='html.seyir-fsh ';"
			+ "s.textContent=['#player-control-overlay','.player-controls-background','.player-controls-content',"
			+ "'.player-controls-top','.player-controls-middle','.player-controls-bottom','ytm-custom-control',"
			+ "'.ytm-autonav-bar','ytm-progress-bar','.ytm-progress-bar','.progress-bar-line',"
			+ "'[class*=\"fullscreen-action\"]','[class*=\"fullscreen-more\"]','[class*=\"fullscreen-watch-next\"]',"
			+ "'[class*=\"fullscreen-engagement\"]','.ytp-chrome-bottom','.ytp-chrome-top','.ytp-gradient-bottom',"
			+ "'.ytp-gradient-top','.ytp-ce-element','.ytp-paid-content-overlay']"
			+ ".map(function(x){return p+x}).join(',')+'{opacity:0!important;visibility:hidden!important}';"
			+ "(d.head||d.documentElement).appendChild(s);}d.documentElement.classList.toggle('seyir-fsh',%s);}catch(e){}})()";

	/** YouTube tam ekranda YouTube'un kendi düğmelerini, süresini, beğen / paylaş satırını gizler. */
	static void ytHideOwn(MainActivityDelegate a, boolean on) {
		long now = SystemClock.uptimeMillis();
		// Değişince hemen; tam ekrandayken 3 sn'de bir yenile (sayfa yenilenirse sınıf kaybolur)
		if ((on == ytOwnHidden) && !(on && (now - ytOwnAt > 3000))) return;
		View w = findYoutubeWeb(a);
		if (!(w instanceof android.webkit.WebView wv)) {
			ytOwnHidden = false;
			return;
		}
		ytOwnHidden = on;
		ytOwnAt = now;
		wv.evaluateJavascript(String.format(YT_HIDE_JS, on ? "true" : "false"), null);
	}

	static View findYoutubeWeb(MainActivityDelegate a) {
		try {
			Context ctx = a.getContext();
			int id = ctx.getResources().getIdentifier("ytWebView", "id", ctx.getPackageName());
			View wv = (id == 0) ? null : a.findViewById(id);
			if (wv != null) return wv;
			View root = a.getBody();
			while ((root != null) && (root.getParent() instanceof View p)) root = p;
			return findByClass(root, "YoutubeWebView");
		} catch (Throwable ex) {
			return null;
		}
	}

	private static View findByClass(View v, String name) {
		if (v == null) return null;
		if (v.getClass().getSimpleName().equals(name)) return v;
		if (v instanceof ViewGroup g) {
			for (int i = 0, n = g.getChildCount(); i < n; i++) {
				View r = findByClass(g.getChildAt(i), name);
				if (r != null) return r;
			}
		}
		return null;
	}

	private static boolean isYoutubePlaying(MainActivityDelegate a) {
		try {
			var cb = a.getMediaSessionCallback();
			var eng = cb.getEngine();
			// Çalarken de duraklatılmışken de: küçük ekranda kalsın, oradan devam ettirilebilsin
			return (eng != null) && eng.getClass().getSimpleName().contains("Youtube")
					&& (cb.getCurrentItem() != null);
		} catch (Exception ex) {
			return false;
		}
	}

	private void updateMiniYoutube(MainActivityDelegate a, boolean show) {
		if (videoSlot == null) return;
		if (show && (ytWeb == null)) {
			Context ctx = videoSlot.getContext();
			View wv = findYoutubeWeb(a);
			if ((wv == null) || !(wv.getParent() instanceof ViewGroup parent)) {
				if (!ytMissWarned) {
					ytMissWarned = true;
					Toast.makeText(ctx.getApplicationContext(), "Küçük ekran: YouTube sayfası bulunamadı",
							Toast.LENGTH_SHORT).show();
				}
				return;
			}
			boolean wasPlaying = false;
			try {
				wasPlaying = a.getMediaSessionCallback().isPlaying();
			} catch (Exception ignore) {
			}
			// Taşımadan ÖNCE korumayı kur: taşıma sırasındaki duraklama hemen geri alınsın
			if (wasPlaying) {
				ytKeep(wv, 6000);
				ytWantPlay = true;
			}
			exitWebFullScreen(a);
			wv.setVisibility(View.VISIBLE);
			if (miniVideo != null) updateMiniVideo(a, false);
			ytParent = parent;
			ytIndex = parent.indexOfChild(wv);
			ytLp = wv.getLayoutParams();
			parent.removeView(wv);
			videoSlot.removeAllViews();
			videoSlot.addView(wv, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
					ViewGroup.LayoutParams.MATCH_PARENT));
			FrameLayout touch = new FrameLayout(ctx);
			touch.setClickable(true);
			touch.setContentDescription("YouTube'a dön");
			touch.setOnClickListener(x -> {
				int fid = R.id.youtube_fragment;
				restoreYoutube();
				a.showFragment(fid);
			});
			addMiniClose(touch, a);
			ImageView full = new ImageView(ctx);
			full.setImageDrawable(new LineIcon(IC_UP, 0xFFE6E6E8, dp(2)));
			int fp = dp(9);
			full.setPadding(fp, fp, fp, fp);
			GradientDrawable fbg = new GradientDrawable();
			fbg.setShape(GradientDrawable.OVAL);
			fbg.setColor(0xB3111214);
			full.setBackground(fbg);
			var flp = new FrameLayout.LayoutParams(dp(38), dp(38), Gravity.TOP | Gravity.END);
			flp.setMargins(0, dp(8), dp(8), 0);
			touch.addView(full, flp);
			videoSlot.addView(touch, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
					ViewGroup.LayoutParams.MATCH_PARENT));
			ytWeb = wv;
			if (wv instanceof android.webkit.WebView rw) ytWebRef = new java.lang.ref.WeakReference<>(rw);
			setYoutubeMini(wv, true);
			if (wasPlaying && (wv instanceof android.webkit.WebView w2)) {
				try {
					w2.onResume();
					w2.resumeTimers();
				} catch (Exception ignore) {
				}
				// Yeni yerine yerleştikten sonra da: çalıyorduysa çalmaya devam etsin
				for (int d : new int[]{150, 700, 1500}) {
					w2.postDelayed(() -> w2.evaluateJavascript(YT_KEEP_JS + "window.__seyirKeepPlay();", null), d);
				}
			}
			videoSlot.setVisibility(View.VISIBLE);
			if (slotKeepsSpace && (headerView != null)) headerView.setVisibility(View.GONE);
		} else if (show) {
			// Kullanıcı duraklatmadığı halde küçük ekranda video durduysa yeniden oynat
			try {
				var cb = a.getMediaSessionCallback();
				long now = SystemClock.uptimeMillis();
				if (ytWantPlay && !cb.isPlaying() && (now - ytKick > 2500)
						&& (ytWeb instanceof android.webkit.WebView kw)) {
					ytKick = now;
					kw.evaluateJavascript(YT_KEEP_JS + "window.__seyirKeepPlay();", null);
				}
			} catch (Exception ignore) {
			}
			// Küçük ekrandayken sayfa yine de tam ekrana geçtiyse hemen geri al: görüntü burada kalsın
			if (exitWebFullScreen(a)) {
				ytWeb.setVisibility(View.VISIBLE);
				setYoutubeMini(ytWeb, true);
			} else if (ytWeb.getVisibility() != View.VISIBLE) {
				ytWeb.setVisibility(View.VISIBLE);
			}
		} else if (ytWeb != null) {
			restoreYoutube();
		}
	}

	/** Bölünmüş ekran ve küçük ekran düzeni: sayfaya kendi stilini ekler (bir kez). */
	static final String YT_LAYOUT_JS = "(function(){var s=document.getElementById('seyir-layout');" +
			"if(!s){s=document.createElement('style');s.id='seyir-layout';" +
			"(document.head||document.documentElement).appendChild(s);}" +
			"s.textContent='" +
			"html.seyir-split #player-container-id,html.seyir-split .player-container{position:fixed!important;left:0!impor" +
			"tant;top:0!important;width:62vw!important;height:100vh!important;max-height:100vh!important;z-index:9!importan" +
			"t;background:#000!important;padding:0!important;margin:0!important}html.seyir-split .html5-video-player,html.s" +
			"eyir-split .html5-video-container,html.seyir-split #player,html.seyir-split .player-size{width:100%!important;" +
			"height:100%!important;max-height:100vh!important;padding:0!important}html.seyir-split video{width:100%!importa" +
			"nt;height:100%!important;left:0!important;top:0!important;object-fit:contain!important}html.seyir-split body,h" +
			"tml.seyir-split ytm-app{margin-left:62vw!important;width:38vw!important;max-width:38vw!important}html.seyir-sp" +
			"lit ytm-mobile-topbar-renderer,html.seyir-split #header-bar,html.seyir-split ytm-pivot-bar-renderer{left:62vw!" +
			"important;width:38vw!important}html.seyir-split .player-placeholder,html.seyir-split #player-placeholder{displ" +
			"ay:none!important}html.seyir-mini #player-container-id,html.seyir-mini .player-container{position:fixed!import" +
			"ant;left:0!important;top:0!important;width:100vw!important;height:100vh!important;max-height:100vh!important;z" +
			"-index:2147483646!important;background:#000!important;padding:0!important;margin:0!important}html.seyir-mini ." +
			"html5-video-player,html.seyir-mini .html5-video-container,html.seyir-mini #player,html.seyir-mini .player-size" +
			"{width:100%!important;height:100%!important;max-height:100vh!important;padding:0!important}html.seyir-mini vid" +
			"eo{width:100%!important;height:100%!important;left:0!important;top:0!important;object-fit:contain!important}ht" +
			"ml.seyir-mini ytm-mobile-topbar-renderer,html.seyir-mini #header-bar,html.seyir-mini ytm-pivot-bar-renderer,ht" +
			"ml.seyir-mini .player-controls-content,html.seyir-mini ytm-playlist-panel-entry-point,html.seyir-mini .playlis" +
			"t-entry-point{display:none!important}html.seyir-mini,html.seyir-mini body{overflow:hidden!important}" +
			// Dikey (telefon): yan yana bölme yerine video sayfanın tamamını kaplasın; liste Seyir'de altta
			"@media (orientation:portrait){html.seyir-split #player-container-id,html.seyir-split .player-container{" +
			"width:100vw!important;height:100vh!important}html.seyir-split body,html.seyir-split ytm-app{" +
			"margin-left:0!important;width:100vw!important;max-width:100vw!important}html.seyir-split ytm-mobile-topbar-renderer," +
			"html.seyir-split #header-bar,html.seyir-split ytm-pivot-bar-renderer{display:none!important}" +
			"html.seyir-split,html.seyir-split body{overflow:hidden!important}}" +
			"';})();";

	/** Küçük ekranda YouTube sayfasının yalnızca videosu görünsün (üst çubuk, liste gizli). */
	/**
	 * Küçük ekran yatay (geniş) olduğu için YouTube'un mobil sayfası telefonu "yan çevrilmiş" sanıp
	 * videoyu kendiliğinden tam ekrana almaya çalışıyordu. Tam ekran katmanı ana sayfada görünmediği
	 * için video duruyor, sonra yeniden başlıyordu (takılma). Küçük ekrandayken bu istekler yok sayılır.
	 */
	static final String YT_NO_FS_JS = "(function(){if(window.__seyirNoFs)return;window.__seyirNoFs=1;" +
			// Küçük ekrandayken sayfanın kendi kendine videoyu durdurmasına izin verme
			"var op=HTMLMediaElement.prototype.pause;HTMLMediaElement.prototype.pause=function(){" +
			"if(document.documentElement.classList.contains('seyir-mini')&&" +
			"!((window.__seyirAllowPause||0)>Date.now()))return;return op.apply(this,arguments);};" +
			"function mini(){return document.documentElement.classList.contains('seyir-mini');}" +
			"function wrap(o,n){if(!o||typeof o[n]!=='function')return;var f=o[n];" +
			"o[n]=function(){if(mini())return Promise.resolve();return f.apply(this,arguments);};}" +
			"wrap(Element.prototype,'requestFullscreen');wrap(Element.prototype,'webkitRequestFullscreen');" +
			"wrap(Element.prototype,'webkitRequestFullScreen');" +
			"if(window.HTMLVideoElement)wrap(HTMLVideoElement.prototype,'webkitEnterFullscreen');" +
			"if(window.screen&&screen.orientation&&typeof screen.orientation.lock==='function')" +
			"wrap(screen.orientation,'lock');})();";

	private static void setYoutubeMini(View v, boolean on) {
		if (!(v instanceof android.webkit.WebView wv)) return;
		wv.evaluateJavascript(YT_NO_FS_JS + YT_LAYOUT_JS + "document.documentElement.classList.toggle('seyir-mini', " + on + ");" +
				(on ? "document.documentElement.classList.remove('seyir-split');" : "") +
				"window.scrollTo(0,0);window.dispatchEvent(new Event('resize'));", null);
	}

	/** YouTube sayfasını kendi ekranına geri koyar (YouTube açılmadan önce mutlaka). */
	private void restoreYoutube() {
		View wv = ytWeb;
		if (wv == null) return;
		ytWeb = null;
		if (videoSlot != null) {
			videoSlot.removeAllViews();
			videoSlot.setVisibility(slotKeepsSpace ? View.INVISIBLE : View.GONE);
		}
		if (headerView != null) headerView.setVisibility(View.VISIBLE);
		setYoutubeMini(wv, false);
		if (wv.getParent() instanceof ViewGroup g) g.removeView(wv);
		if (ytParent != null) {
			ytParent.addView(wv, Math.min(Math.max(0, ytIndex), ytParent.getChildCount()), ytLp);
		}
		ytParent = null;
	}

	@Override
	public void onHiddenChanged(boolean hidden) {
		super.onHiddenChanged(hidden);
		if (hidden) {
			restoreYoutube();
			try {
				updateMiniRadioOnly(MainActivityDelegate.get(requireContext()), false, null);
				updateMiniYtm(MainActivityDelegate.get(requireContext()), false);
			} catch (Exception ignore) {
			}
			if (miniVideo != null) {
				MainActivityDelegate a = MainActivityDelegate.get(requireContext());
				updateMiniVideo(a, false);
			}
		}
	}

	@Override
	public void onDestroyView() {
		releaseMap();
		restoreYoutube();
		releaseMiniVideo(null);
		super.onDestroyView();
	}

	/**
	 * Küçük ekranı kaldırmadan ÖNCE görüntüyü oynatıcının asıl ekranına geçir. Önce kaldırılınca
	 * oynatıcı yok olmuş yüzeyi bırakmayı bekliyor, uygulama 1-2 sn donuyordu: ekranda bir önceki
	 * sayfa kalıyor, TV / radyo sayfası geç geliyordu.
	 */
	private void releaseMiniVideo(MainActivityDelegate a) {
		VideoView v = miniVideo;
		if (v == null) return;
		try {
			if (a == null) a = MainActivityDelegate.get(v.getContext());
			var cb = a.getMediaSessionCallback();
			cb.removeVideoView(v);
			// Kuyrukta başka yüzey yoksa oynatıcı hâlâ bu küçük yüzeyi tutuyor olabilir: bıraksın
			var eng = cb.getEngine();
			if ((eng != null) && (cb.getVideoView() == null || cb.getVideoView() == v)) eng.setVideoView(null);
		} catch (Exception ignore) {
		}
	}

	/** TV çalıyorsa görüntüyü ana sayfadaki alanda gösterir; dokununca oynatıcıya geçer. */
	private void updateMiniVideo(MainActivityDelegate a, boolean show) {
		if (videoSlot == null) return;
		if (show && (miniVideo == null)) {
			Context ctx = videoSlot.getContext();
			VideoView v = new VideoView(ctx);
			try {
				v.getVideoInfoView().setVisibility(View.GONE);
			} catch (Exception ignore) {
			}
			v.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
				@Override
				public void onViewAttachedToWindow(@NonNull View view) {
				}

				@Override
				public void onViewDetachedFromWindow(@NonNull View view) {
					// VideoView kendini dinleyici olarak ekliyor; ana sayfa her kurulduğunda birikmesin
					try {
						a.removeBroadcastListener(v);
						a.getLib().getPrefs().removeBroadcastListener(v);
					} catch (Exception ignore) {
					}
				}
			});
			videoSlot.removeAllViews();
			videoSlot.addView(v, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
					ViewGroup.LayoutParams.MATCH_PARENT));
			// Üstte saydam dokunma katmanı + köşede "tam ekran" işareti
			FrameLayout touch = new FrameLayout(ctx);
			touch.setClickable(true);
			touch.setContentDescription("Tam ekran izle");
			touch.setOnClickListener(x -> a.goToCurrent());
			addMiniClose(touch, a);
			ImageView full = new ImageView(ctx);
			full.setImageDrawable(new LineIcon(IC_UP, 0xFFE6E6E8, dp(2)));
			int fp = dp(9);
			full.setPadding(fp, fp, fp, fp);
			GradientDrawable fbg = new GradientDrawable();
			fbg.setShape(GradientDrawable.OVAL);
			fbg.setColor(0xB3111214);
			full.setBackground(fbg);
			var flp = new FrameLayout.LayoutParams(dp(38), dp(38), Gravity.TOP | Gravity.END);
			flp.setMargins(0, dp(8), dp(8), 0);
			touch.addView(full, flp);
			videoSlot.addView(touch, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
					ViewGroup.LayoutParams.MATCH_PARENT));
			miniVideo = v;
			videoSlot.setVisibility(View.VISIBLE);
			if (slotKeepsSpace && (headerView != null)) headerView.setVisibility(View.GONE);
			// Görüntü bu küçük ekrana gelsin: oynatıcının kendi ekranından önce seçilsin
			v.onSurfaceCreated(() -> {
				try {
					var cb = a.getMediaSessionCallback();
					cb.removeVideoView(v);
					cb.addVideoView(v, -1);
				} catch (Exception ignore) {
				}
			});
		} else if (!show && (miniVideo != null)) {
			releaseMiniVideo(a);
			videoSlot.removeAllViews();
			miniVideo = null;
			videoSlot.setVisibility(slotKeepsSpace ? View.INVISIBLE : View.GONE);
			if (headerView != null) headerView.setVisibility(View.VISIBLE);
		}
	}

	/** Seçili kartlardan cam kutulu ızgara. */
	private View grid(Context ctx, int cols) {
		return grid(ctx, cols, 0);
	}

	/** minRowDp > 0: satırlar en az bu yükseklikte, sığmayanlar aşağı yukarı kaydırılır (dikey ekran). */
	private View grid(Context ctx, int cols, int minRowDp) {
		int[] order = prefOrder(ctx);
		java.util.Set<Integer> hidden = prefHidden(ctx);
		java.util.List<Integer> items = new java.util.ArrayList<>();
		for (int i : order) if (!hidden.contains(i)) items.add(i);
		LinearLayout g = col(ctx);
		if (items.isEmpty()) {
			TextView e = new TextView(ctx);
			e.setText("Bütün kartlar gizli. Kalem düğmesiyle kart ekleyin.");
			e.setTextColor(0xB3FFFFFF);
			e.setGravity(Gravity.CENTER);
			g.addView(e, h(1));
			return g;
		}
		int rows = (items.size() + cols - 1) / cols;
		java.util.List<View> rl = new java.util.ArrayList<>();
		for (int r = 0; r < rows; r++) {
			LinearLayout rw = row(ctx);
			for (int c = 0; c < cols; c++) {
				int k = r * cols + c;
				if (k < items.size()) rw.addView(glassTile(ctx, items.get(k)), w(1));
				else rw.addView(new View(ctx), w(1));
			}
			rl.add(rw);
		}
		return scrollRows(ctx, rl, Math.min(rows, 3), 0, minRowDp);
	}

	private View glassTile(Context ctx, int i) {
		LinearLayout t = col(ctx);
		t.setGravity(Gravity.CENTER);
		t.setPadding(dp(6), dp(8), dp(6), dp(8));
		t.setBackground(tileBg(i, 22));

		t.addView(tileIcon(ctx, i, 13), new LinearLayout.LayoutParams(dp(54), dp(54)));

		TextView name = new TextView(ctx);
		name.setText(i == 10 ? "YT Müzik" : NAMES[i]);
		name.setTextColor(TEXT);
		name.setTypeface(Typeface.DEFAULT_BOLD);
		name.setGravity(Gravity.CENTER);
		name.setMaxLines(1);
		name.setTextSize(14);
		if (android.os.Build.VERSION.SDK_INT >= 26)
			name.setAutoSizeTextTypeUniformWithConfiguration(9, 15, 1, TypedValue.COMPLEX_UNIT_SP);
		var nlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(22));
		nlp.setMargins(0, dp(8), 0, 0);
		t.addView(name, nlp);

		t.setClickable(true);
		t.setFocusable(true);
		t.setOnClickListener(v -> open(i, MainActivityDelegate.get(v.getContext())));
		t.setOnLongClickListener(v -> {
			HomeEditor.show(MainActivityDelegate.get(v.getContext()), this);
			return true;
		});
		t.setOnTouchListener((v, e) -> { // dokununca küçülsün
			int ac = e.getActionMasked();
			if (ac == MotionEvent.ACTION_DOWN) v.animate().scaleX(0.9f).scaleY(0.9f).setDuration(80).start();
			else if (ac == MotionEvent.ACTION_UP || ac == MotionEvent.ACTION_CANCEL)
				v.animate().scaleX(1f).scaleY(1f).setDuration(140).start();
			return false;
		});
		t.setOnTouchListener((v, e) -> {
			int a = e.getActionMasked();
			if (a == MotionEvent.ACTION_DOWN)
				v.animate().scaleX(0.94f).scaleY(0.94f).setDuration(80).start();
			else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL)
				v.animate().scaleX(1f).scaleY(1f).setDuration(140).start();
			return false;
		});
		return gap(t);
	}

	// ---- Ayarlar (telefonda saklanır) ----
	static SharedPreferences homePrefs(Context ctx) {
		return ctx.getApplicationContext().getSharedPreferences(HOME_PREFS, Context.MODE_PRIVATE);
	}

	static int[] prefOrder(Context ctx) {
		String s = homePrefs(ctx).getString("order", null);
		java.util.List<Integer> l = new java.util.ArrayList<>();
		if (s != null) {
			for (String p : s.split(",")) {
				try {
					int v = Integer.parseInt(p.trim());
					if (v >= 0 && v < NAMES.length && !l.contains(v)) l.add(v);
				} catch (NumberFormatException ignore) {
				}
			}
		}
		for (int d : DEFAULT_ORDER) if (!l.contains(d)) l.add(d); // yeni eklenen kartlar sona
		int[] r = new int[l.size()];
		for (int i = 0; i < r.length; i++) r[i] = l.get(i);
		return r;
	}

	static java.util.Set<Integer> prefHidden(Context ctx) {
		java.util.Set<Integer> h = new java.util.HashSet<>();
		String s = homePrefs(ctx).getString("hidden", "");
		for (String p : s.split(",")) {
			try {
				if (!p.trim().isEmpty()) h.add(Integer.parseInt(p.trim()));
			} catch (NumberFormatException ignore) {
			}
		}
		return h;
	}

	static int prefBg(Context ctx) {
		return homePrefs(ctx).getInt("bg", 0);
	}

	static boolean prefNowPlaying(Context ctx) {
		return homePrefs(ctx).getBoolean("np", true);
	}

	static void saveOrder(Context ctx, java.util.List<Integer> order, java.util.Set<Integer> hidden) {
		StringBuilder o = new StringBuilder(), h = new StringBuilder();
		for (int i : order) o.append(i).append(',');
		for (int i : hidden) h.append(i).append(',');
		homePrefs(ctx).edit().putString("order", o.toString()).putString("hidden", h.toString()).apply();
	}

	// ================== Tema düzenleri ==================

	/** Kart simgesi: temaya göre renkli daire (Karbon), neon halka, tek renk (Kokpit). */
	private ImageView tileIcon(Context ctx, int i, int padDp) {
		int fg, bg = 0, stroke = 0;
		switch (themeId) {
			case 1 -> {
				fg = ((i % 2) == 0) ? 0xFF22D3EE : 0xFFF472B6;
				stroke = fg;
			}
			case 2 -> {
				fg = 0xFFF5F5F5;
				bg = 0xFF242424;
			}
			case 6, 7, 8 -> {
				fg = (themeId == 6) ? 0xFF60A5FA : (themeId == 7) ? 0xFFE8D5A8 : 0xFFFB923C;
				bg = (themeId == 6) ? 0xFF12203A : (themeId == 7) ? 0xFF26221B : 0xFF232323;
			}
			case 3 -> {
				fg = AMBER;
				bg = 0xFF0E4A52;
			}
			default -> {
				fg = TILE_FG[i];
				bg = TILE_BG[i];
			}
		}
		ImageView icon = new ImageView(ctx);
		icon.setImageDrawable(new LineIcon(CARD_ICONS[i], fg, dp(2)));
		int ip = dp(padDp);
		icon.setPadding(ip, ip, ip, ip);
		GradientDrawable circ = new GradientDrawable();
		if ((themeId == 2) || (themeId == 8)) circ.setCornerRadius(dp(8));
		else circ.setShape(GradientDrawable.OVAL);
		// Canlı: simge beyaz, zemini kartın kendi renk geçişi
		icon.setImageDrawable(new LineIcon(CARD_ICONS[i], 0xFFFFFFFF, dp(2)));
		icon.setBackground(bubble(COLORS[i][0], COLORS[i][1]));
		icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
		bubbleShadow(icon);
		return icon;
	}

	/** Görünen kartlar, kullanıcının sırasıyla. */
	private java.util.List<Integer> visibleItems(Context ctx) {
		java.util.Set<Integer> hidden = prefHidden(ctx);
		java.util.List<Integer> items = new java.util.ArrayList<>();
		for (int i : prefOrder(ctx)) if (!hidden.contains(i)) items.add(i);
		return items;
	}

	private String cardName(int i) {
		return (i == 10) ? "YT Müzik" : NAMES[i];
	}

	private void bindTile(View t, int i) {
		t.setClickable(true);
		t.setFocusable(true);
		t.setContentDescription(cardName(i));
		t.setOnClickListener(v -> open(i, MainActivityDelegate.get(v.getContext())));
		t.setOnLongClickListener(v -> {
			HomeEditor.show(MainActivityDelegate.get(v.getContext()), this);
			return true;
		});
		t.setOnTouchListener((v, e) -> {
			int a = e.getActionMasked();
			if (a == MotionEvent.ACTION_DOWN) v.animate().scaleX(0.9f).scaleY(0.9f).setDuration(80).start();
			else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL)
				v.animate().scaleX(1f).scaleY(1f).setDuration(140).start();
			return false;
		});
	}

	/** Yatay küçük kart: simge + ad (+ alt yazı). Kokpit ve yan menü için. */
	private View rowTile(Context ctx, int i, boolean sub, int radius) {
		LinearLayout t = row(ctx);
		t.setGravity(Gravity.CENTER_VERTICAL);
		t.setPadding(dp(12), dp(6), dp(10), dp(6));
		if (cockpit()) {
			t.setBackground(new LayerDrawable(new Drawable[]{tileBg(i, radius),
					new CardPattern(i, dp(radius), 0, getResources().getDisplayMetrics().density)}));
		} else {
			t.setBackground(tileBg(i, radius));
		}
		t.addView(tileIcon(ctx, i, 9), new LinearLayout.LayoutParams(dp(42), dp(42)));
		LinearLayout tx = col(ctx);
		tx.setPadding(dp(12), 0, 0, 0);
		TextView n = new TextView(ctx);
		n.setText(cardName(i));
		n.setTextColor(TEXT);
		n.setTypeface(Typeface.DEFAULT_BOLD);
		n.setTextSize(16);
		n.setSingleLine(true);
		n.setEllipsize(android.text.TextUtils.TruncateAt.END);
		tx.addView(n);
		if (sub) {
			TextView st = new TextView(ctx);
			st.setText(SUBS[i]);
			st.setTextColor(TEXT_DIM);
			st.setTextSize(12);
			st.setSingleLine(true);
			st.setEllipsize(android.text.TextUtils.TruncateAt.END);
			tx.addView(st);
			liveViews.add(new Object[]{st, i, SUBS[i]});
			liveAt = 0;
		}
		t.addView(tx, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
		bindTile(t, i);
		return t;
	}

	/** Dikey kart sütunu (kokpit iki yanı). */
	private View tileColumn(Context ctx, java.util.List<Integer> items, int from, int to) {
		java.util.List<View> rows = new java.util.ArrayList<>();
		for (int k = from; k < to; k++) rows.add(rowTile(ctx, items.get(k), true, 10));
		return scrollRows(ctx, rows, 5, 8);
	}

	// =====================================================================
	// Görev çubuğu teması: üstte hız baloncuğu · küçük ekran · kartlar; altta bilgisayardaki gibi
	// uzun görev çubuğu (Telefon, Mesajlar, Arabam nerede, Benzinlik, Uygulamalar). Basınca pencere
	// açılır; "Yan yana" ile ikinci pencere yanına açılır.
	// =====================================================================
	static final int[] TASK_ITEMS = {14, 15, 13, 12, 8};
	private static java.lang.ref.WeakReference<HomeFragment> taskHome;
	private FrameLayout winLayer;
	private final java.util.List<Integer> openWins = new java.util.ArrayList<>();
	private final java.util.Map<Integer, View> taskBtns = new java.util.HashMap<>();
	private boolean winSplit;
	private TextView taskBadge;

	private static boolean isTaskItem(int i) {
		for (int t : TASK_ITEMS) if (t == i) return true;
		return false;
	}

	/** Yazı kutusuna mikrofon: simgeye dokununca (araç ekranında kutuya dokununca da) söylenen yazılır. */
	static void micify(android.widget.EditText e) {
		float d = e.getResources().getDisplayMetrics().density;
		LineIcon ic = new LineIcon(IC_MIC, AMBER, (int) (2 * d));
		ic.setBounds(0, 0, (int) (26 * d), (int) (26 * d));
		e.setCompoundDrawablesRelative(null, null, ic, null);
		e.setCompoundDrawablePadding((int) (8 * d));
		e.setOnTouchListener((v, ev) -> {
			if (ev.getActionMasked() != android.view.MotionEvent.ACTION_UP) return false;
			MainActivityDelegate a;
			try {
				a = MainActivityDelegate.get(v.getContext());
			} catch (Throwable ex) {
				return false;
			}
			boolean rtl = v.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
			float edge = 44 * d + v.getPaddingEnd();
			boolean onIcon = rtl ? (ev.getX() <= edge) : (ev.getX() >= v.getWidth() - edge);
			// Araç ekranında klavye açılmıyor: kutuya dokunmak da sesle yazdırır
			if (onIcon || a.isCarActivity()) {
				dictate(a, e);
				return true;
			}
			return false;
		});
	}

	static void dictate(MainActivityDelegate a, android.widget.EditText e) {
		CharSequence h = e.getHint();
		e.setHint("Dinliyorum… söyleyin");
		try {
			a.startSpeechRecognizer(null, false).onCompletion((q, err) -> MAPS_H.post(() -> {
				e.setHint(h);
				if ((q == null) || q.isEmpty() || q.get(0).trim().isEmpty()) {
					Toast.makeText(e.getContext(), "Anlaşılamadı, tekrar deneyin", Toast.LENGTH_SHORT).show();
					return;
				}
				String t = q.get(0).trim();
				if ((e.getInputType() & android.text.InputType.TYPE_MASK_CLASS) == android.text.InputType.TYPE_CLASS_NUMBER)
					t = t.replaceAll("[^0-9.,]", "");
				e.setText(t);
				try {
					e.setSelection(e.length());
				} catch (Throwable ignore) {
				}
				e.onEditorAction(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
			}));
		} catch (Throwable ex) {
			e.setHint(h);
			Guard.log("sesle-yaz", ex);
		}
	}

	/** Gemini varsayılan modeli (Google'ın güncel örneklerindeki). */
	static final String GEMINI_DEF = "gemini-3.8-flash";

	private View buildTaskbar(Context ctx) {
		taskHome = new java.lang.ref.WeakReference<>(this);
		if (SidePanel.on) MAPS_H.post(() -> {
			try {
				SidePanel.fit(MainActivityDelegate.get(ctx), false);
			} catch (Throwable ignore) {
			}
		});
		openWins.clear();
		taskBtns.clear();
		winSplit = false;
		FrameLayout frame = new FrameLayout(ctx);
		LinearLayout root = col(ctx);
		root.setPadding(dp(12), dp(10), dp(12), dp(10));

		// ---- Üst: hız baloncuğu · küçük ekran · kartlar ----
		LinearLayout top = row(ctx);
		// Sol: tarih / düğmeler + hız baloncuğu
		LinearLayout left = col(ctx);
		left.addView(topBar(ctx));
		LinearLayout ring = col(ctx);
		ring.setGravity(Gravity.CENTER);
		speed = new TextView(ctx);
		speed.setText("0");
		speed.setTextSize(52);
		speed.setTypeface(Typeface.DEFAULT_BOLD);
		speed.setTextColor(TEXT);
		speed.setIncludeFontPadding(false);
		speed.setGravity(Gravity.CENTER);
		limitTv = new TextView(ctx);
		limitTv.setTextSize(15);
		limitTv.setTypeface(Typeface.DEFAULT_BOLD);
		limitTv.setTextColor(0xFF111214);
		limitTv.setGravity(Gravity.CENTER);
		GradientDrawable lg2 = new GradientDrawable();
		lg2.setShape(GradientDrawable.OVAL);
		lg2.setColor(Color.WHITE);
		lg2.setStroke(dp(4), 0xFFE24B4A);
		limitTv.setBackground(lg2);
		limitTv.setVisibility(View.GONE);
		var ltl = new LinearLayout.LayoutParams(dp(40), dp(40));
		ltl.bottomMargin = dp(4);
		ring.addView(limitTv, ltl);
		ring.addView(speed);
		TextView unit = new TextView(ctx);
		unit.setText("KM/S");
		unit.setLetterSpacing(0.3f);
		unit.setTextSize(13);
		unit.setTextColor(AMBER);
		unit.setGravity(Gravity.CENTER);
		ring.addView(unit);
		gps = new TextView(ctx);
		gps.setTextSize(11);
		setGps("GPS", TEXT_DIM);
		gps.setGravity(Gravity.CENTER);
		ring.addView(gps);
		compass = null;
		gauge = new GaugeView(ctx, 0, THEME_COLORS[themeId][0], AMBER, TEXT, TEXT_DIM);
		FrameLayout dial = new FrameLayout(ctx);
		dial.addView(gauge, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
		dial.addView(ring, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
		FrameLayout dialWrap = new FrameLayout(ctx) {
			@Override
			protected void onMeasure(int wm, int hm) {
				int w = MeasureSpec.getSize(wm), h = MeasureSpec.getSize(hm);
				setMeasuredDimension(w, h);
				// Kadran kare ölçülsün (yoksa içi uzun ölçülüp aşağı kayıyor, alttan kesiliyordu)
				int sz = Math.max(0, Math.min(w - getPaddingLeft() - getPaddingRight(), h - getPaddingTop() - getPaddingBottom()));
				int spec = MeasureSpec.makeMeasureSpec(sz, MeasureSpec.EXACTLY);
				dial.measure(spec, spec);
			}

			@Override
			protected void onLayout(boolean ch, int l, int t, int r, int b) {
				// Kadran her zaman kare ve ortada (alan ne olursa olsun baloncuk gibi yuvarlak)
				int sz = dial.getMeasuredWidth();
				int x = ((r - l) - sz) / 2, y = ((b - t) - sz) / 2;
				dial.layout(x, y, x + sz, y + sz);
			}
		};
		dialWrap.addView(dial);
		GradientDrawable lb = new GradientDrawable();
		lb.setCornerRadius(dp(22));
		lb.setColor(THEME_COLORS[themeId][1]);
		lb.setStroke(dp(1), CARD_STROKE);
		dialWrap.setBackground(lb);
		dialWrap.setPadding(dp(10), dp(10), dp(10), dp(10));
		dialWrap.setOnClickListener(v -> SpeedDash.show(MainActivityDelegate.get(v.getContext())));
		// Kokpit: solda büyük hız kadranı, sağında bilgi satırı ve küçük ekran
		LinearLayout cock = row(ctx);
		cock.addView(dialWrap, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.44f));
		LinearLayout mid = col(ctx);
		mid.setPadding(dp(10), 0, 0, 0);
		cockInfo = new TextView(ctx);
		cockInfo.setTextSize(15);
		cockInfo.setTypeface(Typeface.DEFAULT_BOLD);
		cockInfo.setTextColor(TEXT);
		cockInfo.setMaxLines(2);
		cockInfo.setEllipsize(android.text.TextUtils.TruncateAt.END);
		cockInfo.setPadding(dp(12), dp(8), dp(12), dp(8));
		GradientDrawable cib = new GradientDrawable();
		cib.setCornerRadius(dp(16));
		cib.setColor(THEME_COLORS[themeId][1]);
		cib.setStroke(dp(1), CARD_STROKE);
		cockInfo.setBackground(cib);
		cockInfo.setVisibility(View.GONE);
		var cil = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
		cil.bottomMargin = dp(8);
		mid.addView(cockInfo, cil);
		liveAt = 0;
		FrameLayout stage = new FrameLayout(ctx);
		GradientDrawable sb = new GradientDrawable();
		sb.setCornerRadius(dp(22));
		sb.setColor(THEME_COLORS[themeId][1]);
		sb.setStroke(dp(1), CARD_STROKE);
		stage.setBackground(sb);
		View idle = idleStage(ctx);
		stage.addView(idle, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
		headerView = idle;
		videoSlot = new FrameLayout(ctx);
		slotKeepsSpace = true;
		videoSlot.setVisibility(View.INVISIBLE);
		videoSlot.setClipToOutline(true);
		videoSlot.setOutlineProvider(new android.view.ViewOutlineProvider() {
			@Override
			public void getOutline(View v, android.graphics.Outline o) {
				o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), dp(22));
			}
		});
		stage.addView(videoSlot, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
		mid.addView(stage, h(1));
		cock.addView(mid, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.56f));
		var dwl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
		dwl.topMargin = dp(10);
		left.addView(cock, dwl);
		top.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.6f));

		// Sağ: kartlar (görev çubuğundakiler hariç), iki sütun
		java.util.List<Integer> items = new java.util.ArrayList<>();
		for (int i : visibleItems(ctx)) if (!isTaskItem(i)) items.add(i);
		// İkili sıralar: simge üstte, adı altında tam okunur (alt yazı yok)
		java.util.List<View> rows2 = new java.util.ArrayList<>();
		for (int k = 0; k < items.size(); k += 2) {
			LinearLayout r2 = row(ctx);
			r2.addView(taskTile(ctx, items.get(k)), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
			var tl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
			tl.leftMargin = dp(8);
			if (k + 1 < items.size()) r2.addView(taskTile(ctx, items.get(k + 1)), tl);
			else r2.addView(new View(ctx), tl);
			rows2.add(r2);
		}
		var crl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.4f);
		crl.leftMargin = dp(12);
		top.addView(scrollRows(ctx, rows2, 3, 8, 84), crl);
		root.addView(top, h(1));
		// Oynatıcı: araç ekranında tam genişlikte; telefonda kısa (yalnız kokpitin altında)
		if (prefNowPlaying(ctx)) {
			var nl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
			nl.topMargin = dp(10);
			boolean car = false;
			try {
				car = MainActivityDelegate.get(ctx).isCarActivity();
			} catch (Throwable ignore) {
			}
			if (car) root.addView(nowPlayingCard(ctx, true, true), nl);
			else left.addView(nowPlayingCard(ctx, true, true), nl);
		}

		// ---- Alt: görev çubuğu ----
		LinearLayout bar = row(ctx);
		bar.setGravity(Gravity.CENTER_VERTICAL);
		bar.setPadding(dp(12), 0, dp(12), 0);
		GradientDrawable bb = new GradientDrawable();
		bb.setCornerRadius(dp(30));
		bb.setColor(THEME_COLORS[themeId][1]);
		bb.setStroke(dp(1), CARD_STROKE);
		bar.setBackground(bb);
		View home = taskBubble(ctx, IC_HOME, (AMBER & 0x00FFFFFF) | 0x33000000, AMBER, v -> closeAllWins());
		home.setContentDescription("Ana ekran: pencereleri kapat");
		bar.addView(home, taskLp(0));
		View sep = new View(ctx);
		sep.setBackgroundColor(CARD_STROKE);
		var sl = new LinearLayout.LayoutParams(dp(1), dp(30));
		sl.setMargins(dp(12), 0, dp(4), 0);
		bar.addView(sep, sl);
		for (int i : TASK_ITEMS) {
			FrameLayout holder = new FrameLayout(ctx);
			View b = taskBubble(ctx, CARD_ICONS[i], 0, 0xFFFFFFFF, v -> toggleWin(i));
			b.setBackground(bubble(COLORS[i][0], COLORS[i][1]));
			b.setContentDescription(cardName(i));
			holder.addView(b, new FrameLayout.LayoutParams(dp(46), dp(46), Gravity.CENTER));
			if (i == 15) {
				taskBadge = new TextView(ctx);
				taskBadge.setTextSize(11);
				taskBadge.setTypeface(Typeface.DEFAULT_BOLD);
				taskBadge.setTextColor(0xFFFFFFFF);
				taskBadge.setGravity(Gravity.CENTER);
				taskBadge.setPadding(dp(5), 0, dp(5), 0);
				GradientDrawable bg = new GradientDrawable();
				bg.setCornerRadius(dp(9));
				bg.setColor(0xFFE24B4A);
				taskBadge.setBackground(bg);
				taskBadge.setVisibility(View.GONE);
				holder.addView(taskBadge, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(18),
						Gravity.TOP | Gravity.END));
			}
			taskBtns.put(i, b);
			var hl = new LinearLayout.LayoutParams(dp(54), dp(54));
			hl.leftMargin = dp(8);
			bar.addView(holder, hl);
		}
		{
			View spb = taskBubble(ctx, IC_SPLIT, 0, 0xFFFFFFFF, v -> SidePanel.toggle(MainActivityDelegate.get(v.getContext())));
			spb.setBackground(bubble(0xFF9575CD, 0xFF5E35B1));
			spb.setContentDescription("Yan panel");
			var sbl = new LinearLayout.LayoutParams(dp(46), dp(46));
			sbl.leftMargin = dp(16);
			bar.addView(spb, sbl);
		}
		bar.addView(new View(ctx), new LinearLayout.LayoutParams(0, 1, 1f));
		taskMini = Mini.make(MainActivityDelegate.get(ctx), ctx, getResources().getDisplayMetrics().density);
		var tml = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(52));
		tml.rightMargin = dp(10);
		bar.addView(taskMini, tml);
		TextClock clk = new TextClock(ctx);
		clk.setFormat24Hour("HH:mm");
		clk.setFormat12Hour("HH:mm");
		clk.setTextSize(20);
		clk.setTypeface(Typeface.DEFAULT_BOLD);
		clk.setTextColor(TEXT);
		clk.setPadding(0, 0, dp(14), 0);
		bar.addView(clk);
		View mic = taskBubble(ctx, IC_MIC, AMBER, 0xFF111214,
				v -> openAssistant(MainActivityDelegate.get(v.getContext())));
		mic.setContentDescription("Sesli asistan");
		bar.addView(mic, taskLp(0));
		var bl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(66));
		bl.topMargin = dp(10);
		root.addView(bar, bl);
		frame.addView(root, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

		// Pencere katmanı: görev çubuğunun üstünde
		winLayer = new FrameLayout(ctx);
		var wl = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
		wl.setMargins(dp(12), dp(10), dp(12), dp(10 + 66 + 10));
		frame.addView(winLayer, wl);
		updateTaskBadge();
		return frame;
	}

	/** Görev çubuğu teması kartı: renkli baloncuk simge üstte, adı altta tam (kart deseni korunur). */
	private View taskTile(Context ctx, int i) {
		LinearLayout t = col(ctx);
		t.setGravity(Gravity.CENTER);
		t.setPadding(dp(4), dp(4), dp(4), dp(4));
		t.setBackground(new LayerDrawable(new Drawable[]{tileBg(i, 16),
				new CardPattern(i, dp(16), 0, getResources().getDisplayMetrics().density)}));
		t.addView(tileIcon(ctx, i, 8), new LinearLayout.LayoutParams(dp(32), dp(32)));
		TextView n = new TextView(ctx);
		n.setText(cardName(i));
		n.setTextColor(TEXT);
		n.setTypeface(Typeface.DEFAULT_BOLD);
		n.setTextSize(15);
		n.setSingleLine(true);
		n.setEllipsize(android.text.TextUtils.TruncateAt.END);
		n.setGravity(Gravity.CENTER);
		n.setIncludeFontPadding(false);
		n.setPadding(0, dp(4), 0, 0);
		t.addView(n, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
		TextView lv = new TextView(ctx);
		lv.setTextSize(12);
		lv.setTypeface(Typeface.DEFAULT_BOLD);
		lv.setSingleLine(true);
		lv.setEllipsize(android.text.TextUtils.TruncateAt.END);
		lv.setGravity(Gravity.CENTER);
		lv.setVisibility(View.GONE);
		t.addView(lv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
		liveViews.add(new Object[]{lv, i, ""});
		liveAt = 0;
		bindTile(t, i);
		return t;
	}

	private LinearLayout.LayoutParams taskLp(int left) {
		var l = new LinearLayout.LayoutParams(dp(46), dp(46));
		l.leftMargin = left;
		return l;
	}

	private View taskBubble(Context ctx, int icon, int bg, int fg, View.OnClickListener cl) {
		ImageView b = new ImageView(ctx);
		b.setImageDrawable(new LineIcon(icon, fg, dp(2)));
		int p = dp(11);
		b.setPadding(p, p, p, p);
		if (bg != 0) {
			GradientDrawable g = new GradientDrawable();
			g.setShape(GradientDrawable.OVAL);
			g.setColor(bg);
			b.setBackground(g);
		}
		b.setClickable(true);
		b.setOnClickListener(cl);
		b.setOnTouchListener((v, e) -> {
			int act = e.getActionMasked();
			if (act == MotionEvent.ACTION_DOWN) v.animate().scaleX(0.88f).scaleY(0.88f).setDuration(70).start();
			else if ((act == MotionEvent.ACTION_UP) || (act == MotionEvent.ACTION_CANCEL))
				v.animate().scaleX(1f).scaleY(1f).setDuration(120).start();
			return false;
		});
		return b;
	}

	/** Mesajlar baloncuğundaki okunmamış sayısı (şimdi çalıyor ile her saniye). */
	private void updateTaskBadge() {
		if (taskBadge == null) return;
		int n = 0;
		java.util.Set<String> seen = new java.util.HashSet<>();
		synchronized (Msgs.list) {
			for (Msgs.M x : Msgs.list)
				if (!x.mine && !x.seen && seen.add(MsgScreen.key(x))) n++;
		}
		taskBadge.setText(String.valueOf(n));
		taskBadge.setVisibility((n > 0) ? View.VISIBLE : View.GONE);
	}

	/** Görev çubuğu açıkken Mesajlar / Telefon pencere olarak açılsın (sesli komut, kart). */
	static boolean taskWinOpen(MainActivityDelegate a, int idx) {
		HomeFragment h = (taskHome == null) ? null : taskHome.get();
		if ((h == null) || (h.winLayer == null) || !h.winLayer.isAttachedToWindow()) return false;
		if (!(a.getActiveFragment() instanceof HomeFragment)) return false;
		if (!h.openWins.contains(idx)) h.openWin(idx);
		return true;
	}

	static void taskWinClose(int idx) {
		HomeFragment h = (taskHome == null) ? null : taskHome.get();
		if (h != null) h.closeWin(idx);
	}

	private void toggleWin(int idx) {
		MainActivityDelegate a = MainActivityDelegate.get(requireContext());
		if ((idx != 14) && (idx != 15) && (idx != 12)) {
			// Arabam nerede, Benzinlik, Uygulamalar: kendi ekranlarında
			open(idx, a);
			return;
		}
		if (openWins.contains(idx)) closeWin(idx);
		else openWin(idx);
	}

	private void openWin(int idx) {
		if (winLayer == null) return;
		// Yan yana kapalıyken tek pencere: yenisi eskisinin yerine açılır
		if (!winSplit) for (Integer o : new java.util.ArrayList<>(openWins)) closeWin(o);
		else if (openWins.size() >= 2) closeWin(openWins.get(0));
		Context ctx = winLayer.getContext();
		MainActivityDelegate a = MainActivityDelegate.get(ctx);
		FrameLayout win = new FrameLayout(ctx);
		win.setTag("seyir_win_" + idx);
		GradientDrawable wg = new GradientDrawable();
		wg.setCornerRadius(dp(22));
		wg.setColor(THEME_COLORS[themeId][0] | 0xFF000000);
		wg.setStroke(dp(2), (idx == 14) ? 0xFF5DCAA5 : AMBER);
		win.setBackground(wg);
		win.setElevation(dp(14));
		win.setClickable(true);
		LinearLayout wc = col(ctx);
		wc.setPadding(dp(12), dp(8), dp(12), dp(10));
		// Başlık: simge · ad · yan yana · kapat
		LinearLayout head = row(ctx);
		head.setGravity(Gravity.CENTER_VERTICAL);
		ImageView hi = new ImageView(ctx);
		hi.setImageDrawable(new LineIcon(CARD_ICONS[idx], 0xFFFFFFFF, dp(2)));
		int hp = dp(7);
		hi.setPadding(hp, hp, hp, hp);
		hi.setBackground(bubble(COLORS[idx][0], COLORS[idx][1]));
		head.addView(hi, new LinearLayout.LayoutParams(dp(32), dp(32)));
		TextView ht = new TextView(ctx);
		ht.setText(cardName(idx));
		ht.setTextSize(16);
		ht.setTypeface(Typeface.DEFAULT_BOLD);
		ht.setTextColor(TEXT);
		ht.setPadding(dp(10), 0, 0, 0);
		head.addView(ht, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
		TextView split = new TextView(ctx);
		split.setText(winSplit ? "Tek pencere" : "Yan yana");
		split.setTextSize(13);
		split.setTypeface(Typeface.DEFAULT_BOLD);
		split.setTextColor(TEXT);
		split.setGravity(Gravity.CENTER);
		split.setPadding(dp(12), 0, dp(12), 0);
		GradientDrawable spg = new GradientDrawable();
		spg.setCornerRadius(dp(18));
		spg.setColor(THEME_COLORS[themeId][1]);
		spg.setStroke(dp(1), CARD_STROKE);
		split.setBackground(spg);
		split.setContentDescription("Yan yana pencere: ikinci pencereyi görev çubuğundan açın");
		split.setOnClickListener(v -> {
			winSplit = !winSplit;
			if (!winSplit) while (openWins.size() > 1) closeWin(openWins.get(0));
			else Toast.makeText(v.getContext(), "Görev çubuğundan ikinci pencereyi açın", Toast.LENGTH_SHORT).show();
			refreshWinHeads();
			layoutWins();
		});
		split.setTag("split");
		head.addView(split, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(36)));
		ImageView x = new ImageView(ctx);
		x.setImageDrawable(new LineIcon(IC_CLOSE, 0xFFFF6B6B, dp(2)));
		int xp = dp(9);
		x.setPadding(xp, xp, xp, xp);
		GradientDrawable xg = new GradientDrawable();
		xg.setShape(GradientDrawable.OVAL);
		xg.setColor(THEME_COLORS[themeId][1]);
		xg.setStroke(dp(1), 0xFFE24B4A);
		x.setBackground(xg);
		x.setContentDescription("Pencereyi kapat");
		x.setOnClickListener(v -> closeWin(idx));
		var xl = new LinearLayout.LayoutParams(dp(36), dp(36));
		xl.leftMargin = dp(8);
		head.addView(x, xl);
		wc.addView(head);
		FrameLayout body = new FrameLayout(ctx);
		var bl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
		bl.topMargin = dp(6);
		wc.addView(body, bl);
		win.addView(wc, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
		winLayer.addView(win);
		openWins.add(idx);
		layoutWins();
		markTask();
		win.setAlpha(0f);
		win.setScaleX(0.96f);
		win.setScaleY(0.96f);
		win.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(160).start();
		// İçerik pencere yerleşince (genişliğine göre düzen seçilir)
		body.post(() -> {
			if (idx == 14) Phone.showIn(a, body);
			else if (idx == 12) Fuel.showIn(a, body);
			else MsgScreen.showIn(a, body);
		});
	}

	private void refreshWinHeads() {
		if (winLayer == null) return;
		for (int i = 0; i < winLayer.getChildCount(); i++) {
			View s = winLayer.getChildAt(i).findViewWithTag("split");
			if (s instanceof TextView t) t.setText(winSplit ? "Tek pencere" : "Yan yana");
		}
	}

	/** Tek pencere: ortada geniş; iki pencere: yan yana, ekranı ikiye böler. */
	private void layoutWins() {
		if (winLayer == null) return;
		int n = openWins.size();
		for (int k = 0; k < n; k++) {
			View w = winLayer.findViewWithTag("seyir_win_" + openWins.get(k));
			if (w == null) continue;
			FrameLayout.LayoutParams lp;
			if (n == 1) {
				lp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
				int side = (int) (winLayer.getWidth() * 0.16f);
				lp.setMargins(side, 0, side, 0);
			} else {
				int half = (winLayer.getWidth() - dp(10)) / 2;
				lp = new FrameLayout.LayoutParams(half, ViewGroup.LayoutParams.MATCH_PARENT,
						(k == 0) ? Gravity.START : Gravity.END);
			}
			w.setLayoutParams(lp);
		}
		// Pencere boyu değişince içerik yeniden düzenlensin
		winLayer.postDelayed(() -> {
			if (openWins.contains(14)) Phone.rebuildIn();
			if (openWins.contains(15)) MsgScreen.refresh();
			if (openWins.contains(12)) Fuel.rebuildIn();
		}, 120);
	}

	private void closeWin(int idx) {
		if (winLayer == null) return;
		View w = winLayer.findViewWithTag("seyir_win_" + idx);
		if (w != null) winLayer.removeView(w);
		openWins.remove(Integer.valueOf(idx));
		if (idx == 14) Phone.host = null;
		if (idx == 15) MsgScreen.host = null;
		if (idx == 12) Fuel.host = null;
		if (openWins.isEmpty()) winSplit = false;
		layoutWins();
		markTask();
	}

	private void closeAllWins() {
		for (Integer o : new java.util.ArrayList<>(openWins)) closeWin(o);
	}

	/** Açık pencerelerin baloncuğu altın halkalı. */
	private void markTask() {
		for (var e : taskBtns.entrySet()) {
			View b = e.getValue();
			int i = e.getKey();
			Drawable base = bubble(COLORS[i][0], COLORS[i][1]);
			if (openWins.contains(i)) {
				GradientDrawable ring = new GradientDrawable();
				ring.setShape(GradientDrawable.OVAL);
				ring.setColor(0);
				ring.setStroke(dp(3), AMBER);
				b.setBackground(new android.graphics.drawable.LayerDrawable(new Drawable[]{base, ring}));
			} else {
				b.setBackground(base);
			}
		}
	}

	// =====================================================================
	// Gösterge Paneli teması: solda kart simgeleri, hız yayı, ortada canlı harita,
	// sağda hava durumu ve yolculuk, altta ince oynatıcı (diğer uygulamaları da gösterir).
	// =====================================================================
	private View buildDash(Context ctx) {
		java.util.List<Integer> items = visibleItems(ctx);
		LinearLayout root = row(ctx);
		root.setPadding(dp(10), dp(10), dp(14), dp(10));

		// Sol: yuvarlak kart simgeleri (kaydırılır)
		LinearLayout rail = col(ctx);
		rail.setGravity(Gravity.CENTER_HORIZONTAL);
		for (int i : items) {
			FrameLayout b = new FrameLayout(ctx);
			ImageView ic = tileIcon(ctx, i, 10);
			b.addView(ic, new FrameLayout.LayoutParams(dp(50), dp(50), Gravity.CENTER));
			bindTile(b, i);
			var lp = new LinearLayout.LayoutParams(dp(58), dp(58));
			lp.setMargins(0, dp(3), 0, dp(3));
			rail.addView(b, lp);
		}
		android.widget.ScrollView rs = new android.widget.ScrollView(ctx);
		rs.setVerticalScrollBarEnabled(false);
		rs.addView(rail);
		GradientDrawable rbg = new GradientDrawable();
		rbg.setCornerRadius(dp(22));
		rbg.setColor(0x66000000);
		rs.setBackground(rbg);
		rs.setPadding(dp(4), dp(6), dp(4), dp(6));
		root.addView(rs, new LinearLayout.LayoutParams(dp(68), ViewGroup.LayoutParams.MATCH_PARENT));

		LinearLayout main = col(ctx);
		main.setPadding(dp(12), 0, 0, 0);
		GradientDrawable mbg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
				new int[]{0x55151C4A, 0x332E3A7A});
		mbg.setCornerRadius(dp(26));
		mbg.setStroke(dp(1), 0x553E4A9A);
		main.setBackground(mbg);
		main.setPadding(dp(16), dp(10), dp(16), dp(12));

		// Üst sıra: saat · yön ............ SEYİR ............ mikrofon · çıkış
		LinearLayout top = row(ctx);
		top.setGravity(Gravity.CENTER_VERTICAL);
		TextClock clk = new TextClock(ctx);
		clk.setFormat24Hour("HH:mm");
		clk.setFormat12Hour("HH:mm");
		clk.setTextSize(24);
		clk.setTypeface(Typeface.DEFAULT_BOLD);
		clk.setTextColor(TEXT);
		top.addView(clk);
		TextView dir = new TextView(ctx);
		dir.setTextSize(13);
		dir.setTypeface(Typeface.DEFAULT_BOLD);
		dir.setLetterSpacing(0.08f);
		dir.setTextColor(TEXT_DIM);
		dir.setPadding(dp(16), 0, 0, 0);
		top.addView(dir, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
		TextView brand = new TextView(ctx);
		brand.setText("SEYİR");
		brand.setTextSize(20);
		brand.setLetterSpacing(0.25f);
		brand.setTypeface(Typeface.DEFAULT_BOLD);
		brand.setTextColor(TEXT);
		brand.setShadowLayer(dp(10), 0, 0, AMBER);
		top.addView(brand);
		View spacer = new View(ctx);
		top.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));
		ImageView mic = new ImageView(ctx);
		mic.setImageDrawable(new LineIcon(IC_MIC, 0xFF111214, dp(2)));
		mic.setPadding(dp(10), dp(10), dp(10), dp(10));
		GradientDrawable mg = new GradientDrawable();
		mg.setShape(GradientDrawable.OVAL);
		mg.setColor(AMBER);
		mic.setBackground(mg);
		mic.setContentDescription("Sesli asistan");
		mic.setOnClickListener(v -> openAssistant(MainActivityDelegate.get(v.getContext())));
		top.addView(mic, new LinearLayout.LayoutParams(dp(42), dp(42)));
		View exit = roundIconButton(ctx, IC_POWER, dp(42));
		exit.setContentDescription("Çıkış");
		exit.setOnClickListener(v -> Dock.exit(MainActivityDelegate.get(v.getContext())));
		var elp = new LinearLayout.LayoutParams(dp(42), dp(42));
		elp.setMargins(dp(10), 0, 0, 0);
		top.addView(exit, elp);
		main.addView(top);

		// Orta: hız · harita · bilgi
		LinearLayout mid = row(ctx);
		mid.setPadding(0, dp(8), 0, dp(10));

		FrameLayout dial = new FrameLayout(ctx);
		gauge = new GaugeView(ctx, 4, THEME_COLORS[themeId][0], AMBER, TEXT, TEXT_DIM);
		dial.addView(gauge, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
		LinearLayout ring = col(ctx);
		ring.setGravity(Gravity.CENTER);
		speed = new TextView(ctx);
		speed.setText("0");
		speed.setTextSize(64);
		speed.setTypeface(Typeface.DEFAULT_BOLD);
		speed.setTextColor(TEXT);
		speed.setIncludeFontPadding(false);
		ring.addView(speed);
		TextView unit = new TextView(ctx);
		unit.setText("km/s");
		unit.setTextSize(16);
		unit.setTypeface(Typeface.DEFAULT_BOLD);
		unit.setTextColor(TEXT_DIM);
		ring.addView(unit);
		gps = new TextView(ctx);
		gps.setTextSize(10);
		setGps("GPS", TEXT_DIM);
		ring.addView(gps);
		dial.addView(ring, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
		FrameLayout dialWrap = new FrameLayout(ctx);
		dialWrap.addView(dial, new FrameLayout.LayoutParams(dp(200), dp(200), Gravity.CENTER));
		dialWrap.setOnClickListener(v -> SpeedDash.show(MainActivityDelegate.get(v.getContext())));
		compass = null;
		mid.addView(dialWrap, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.27f));

		// Harita kartı: canlı Google Haritalar (dokununca kaydır / yakınlaştır), köşede tam ekran
		FrameLayout map = new FrameLayout(ctx);
		GradientDrawable mapBg = new GradientDrawable();
		mapBg.setCornerRadius(dp(20));
		mapBg.setColor(0xFF10163A);
		mapBg.setStroke(dp(1), 0x664B57B0);
		map.setBackground(mapBg);
		map.setClipToOutline(true);
		map.setOutlineProvider(new android.view.ViewOutlineProvider() {
			@Override
			public void getOutline(View v, android.graphics.Outline o) {
				o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), dp(20));
			}
		});
		FrameLayout mapContent = new FrameLayout(ctx);
		map.addView(mapContent, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
		boolean live = homePrefs(ctx).getBoolean("dash_map", true);
		boolean mirror = homePrefs(ctx).getBoolean("dash_mirror", false);
		if (mirror) {
			mapContent.addView(mirrorView(ctx), new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
					ViewGroup.LayoutParams.MATCH_PARENT));
		} else if (live) {
			mapContent.addView(mapWebView(ctx), new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
					ViewGroup.LayoutParams.MATCH_PARENT));
		} else {
			LinearLayout ph = col(ctx);
			ph.setGravity(Gravity.CENTER);
			ImageView pi = new ImageView(ctx);
			pi.setImageDrawable(new LineIcon(IC_MAP, AMBER, dp(2)));
			ph.addView(pi, new LinearLayout.LayoutParams(dp(46), dp(46)));
			TextView pt = new TextView(ctx);
			pt.setText("Haritayı aç");
			pt.setTextSize(17);
			pt.setTypeface(Typeface.DEFAULT_BOLD);
			pt.setTextColor(TEXT);
			pt.setPadding(0, dp(8), 0, 0);
			ph.addView(pt);
			ph.setOnClickListener(v -> open(11, MainActivityDelegate.get(v.getContext())));
			mapContent.addView(ph, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
					ViewGroup.LayoutParams.MATCH_PARENT));
		}
		View full = roundIconButton(ctx, IC_MAP, dp(40));
		full.setContentDescription("Haritayı tam ekran aç");
		full.setOnClickListener(v -> open(11, MainActivityDelegate.get(v.getContext())));
		var flp = new FrameLayout.LayoutParams(dp(40), dp(40), Gravity.TOP | Gravity.END);
		flp.setMargins(0, dp(8), dp(8), 0);
		map.addView(full, flp);
		// Harita / telefon ekranı geçişi: telefon ekranında Google Haritalar navigasyonu kartta görünür
		TextView sw = new TextView(ctx);
		sw.setText(mirror ? "HARİTA" : "TELEFON");
		sw.setTextSize(11);
		sw.setTypeface(Typeface.DEFAULT_BOLD);
		sw.setLetterSpacing(0.08f);
		sw.setTextColor(0xFF111214);
		sw.setGravity(Gravity.CENTER);
		sw.setPadding(dp(12), 0, dp(12), 0);
		GradientDrawable swg = new GradientDrawable();
		swg.setCornerRadius(dp(16));
		swg.setColor(AMBER);
		sw.setBackground(swg);
		sw.setContentDescription(mirror ? "Haritaya dön" : "Telefon ekranını kartta göster");
		sw.setOnClickListener(v -> {
			boolean on = !homePrefs(v.getContext()).getBoolean("dash_mirror", false);
			homePrefs(v.getContext()).edit().putBoolean("dash_mirror", on).apply();
			if (on) openMapsApp(v.getContext());
			else mirrorStop();
			rebuild();
		});
		var swlp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(32), Gravity.TOP | Gravity.START);
		swlp.setMargins(dp(8), dp(10), 0, 0);
		map.addView(sw, swlp);
		headerView = mapContent;
		videoSlot = new FrameLayout(ctx);
		slotKeepsSpace = true;
		videoSlot.setVisibility(View.INVISIBLE);
		map.addView(videoSlot, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
				ViewGroup.LayoutParams.MATCH_PARENT));
		var mlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.48f);
		mlp.setMargins(dp(4), 0, dp(12), 0);
		mid.addView(map, mlp);

		// Sağ: hava durumu ve yolculuk
		LinearLayout info = col(ctx);
		LinearLayout wc = dashCard(ctx);
		wc.setOrientation(LinearLayout.HORIZONTAL);
		wc.setGravity(Gravity.CENTER_VERTICAL);
		TextView wTemp = new TextView(ctx);
		wTemp.setTextSize(26);
		wTemp.setTypeface(Typeface.DEFAULT_BOLD);
		wTemp.setTextColor(TEXT);
		TextView wCond = new TextView(ctx);
		wCond.setTextSize(12);
		wCond.setTextColor(TEXT_DIM);
		wCond.setPadding(dp(10), 0, 0, 0);
		wCond.setSingleLine(true);
		wc.addView(wTemp);
		wc.addView(wCond, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
		info.addView(wc, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
		LinearLayout tc = dashCard(ctx);
		TextView th = new TextView(ctx);
		th.setText("Yolculuk");
		th.setTextSize(15);
		th.setTypeface(Typeface.DEFAULT_BOLD);
		th.setTextColor(TEXT);
		tc.addView(th);
		TextView tTime = dashLine(ctx, tc, "Yolda");
		TextView tKm = dashLine(ctx, tc, "Gidilen yol");
		TextView tAvg = dashLine(ctx, tc, "Ortalama hız");
		var tlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
		tlp.setMargins(0, dp(10), 0, 0);
		info.addView(tc, tlp);
		mid.addView(info, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.25f));
		main.addView(mid, h(1));

		dashViews = new TextView[]{dir, wTemp, wCond, tTime, tKm, tAvg};
		Extra.refreshWeather(null); // hava durumu yoksa / eskiyse yenile

		// Alt: ince oynatıcı + ses dalgası
		if (prefNowPlaying(ctx)) {
			View np = nowPlayingCard(ctx, true, true);
			main.addView(np, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
					ViewGroup.LayoutParams.WRAP_CONTENT));
		}
		root.addView(main, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
		updateDash();
		return root;
	}

	private LinearLayout dashCard(Context ctx) {
		LinearLayout c = col(ctx);
		c.setPadding(dp(14), dp(10), dp(14), dp(10));
		GradientDrawable g = new GradientDrawable();
		g.setCornerRadius(dp(18));
		g.setColor(0x88151C4A);
		g.setStroke(dp(1), 0x664B57B0);
		c.setBackground(g);
		return c;
	}

	private TextView dashLine(Context ctx, LinearLayout parent, String label) {
		View sep = new View(ctx);
		sep.setBackgroundColor(0x33FFFFFF);
		var slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1) / 2));
		slp.setMargins(0, dp(7), 0, dp(5));
		parent.addView(sep, slp);
		TextView v = new TextView(ctx);
		v.setTextSize(16);
		v.setTypeface(Typeface.DEFAULT_BOLD);
		v.setTextColor(TEXT);
		v.setSingleLine(true);
		parent.addView(v);
		TextView l = new TextView(ctx);
		l.setText(label);
		l.setTextSize(11);
		l.setTextColor(TEXT_DIM);
		parent.addView(l);
		return v;
	}

	/** Gösterge Paneli: yön, hava ve yolculuk yazıları (şimdi çalıyor ile her saniye). */
	private void updateDash() {
		TextView[] v = dashViews;
		if (v == null) return;
		String dn = Extra.direction();
		dashSet(v[0], dn.isEmpty() ? "GPS BEKLENİYOR" : "YÖN " + dn.toUpperCase(TR));
		String w = Extra.weather;
		int sp = w.indexOf(' ');
		dashSet(v[1], w.isEmpty() ? "--°" : ((sp > 0) ? w.substring(0, sp) : w));
		dashSet(v[2], w.isEmpty() ? "Hava durumu" : ((sp > 0) ? w.substring(sp + 1) : ""));
		long min = Extra.tripMovingMs / 60000;
		dashSet(v[3], (min < 60) ? (min + " dk") : String.format(TR, "%d:%02d sa", min / 60, min % 60));
		dashSet(v[4], String.format(TR, "%.1f km", Extra.tripKm));
		int avg = Extra.avgSpeed();
		dashSet(v[5], (avg > 0) ? (avg + " km/s") : "- km/s");
	}

	private static void dashSet(TextView t, String s) {
		if ((t != null) && !s.contentEquals(t.getText())) t.setText(s);
	}

	@android.annotation.SuppressLint("SetJavaScriptEnabled")
	private View mapWebView(Context ctx) {
		releaseMap();
		android.webkit.WebView w = new android.webkit.WebView(ctx);
		var st = w.getSettings();
		st.setJavaScriptEnabled(true);
		st.setDomStorageEnabled(true);
		st.setGeolocationEnabled(true);
		w.setBackgroundColor(0xFF10163A);
		w.setWebViewClient(new android.webkit.WebViewClient() {
			@Override
			public boolean shouldOverrideUrlLoading(android.webkit.WebView v, android.webkit.WebResourceRequest r) {
				if (seyirNav(v, r.getUrl())) return true;
				String sc = r.getUrl().getScheme();
				// "Uygulamada aç" gibi intent:// bağlantıları açılmasın: kart içinde kalsın
				return !("http".equals(sc) || "https".equals(sc));
			}
		});
		w.setWebChromeClient(new android.webkit.WebChromeClient() {
			@Override
			public void onGeolocationPermissionsShowPrompt(String origin, android.webkit.GeolocationPermissions.Callback cb) {
				cb.invoke(origin, true, false);
			}
		});
		String url = Double.isNaN(Extra.lat) ? "https://www.google.com/maps"
				: String.format(java.util.Locale.US, "https://www.google.com/maps/@%.5f,%.5f,16z", Extra.lat, Extra.lon);
		w.loadUrl(url);
		mapWeb = w;
		return w;
	}

	/** Navigasyon bağlantısıysa Google Haritalar navigasyonunu başlatır. */
	public static boolean seyirNav(android.webkit.WebView view, android.net.Uri u) {
		try {
			if (u == null) return false;
			String url = u.toString();
			String host = (u.getHost() == null) ? "" : u.getHost();
			boolean nav = url.startsWith("google.navigation:")
					|| (host.equals("maps.app.goo.gl") && url.contains("navnp"))
					|| url.contains("dir_action=navigate")
					|| (url.startsWith("intent:") && url.contains("google.navigation"));
			if (!nav) return false;
			String dest = null;
			if (url.startsWith("google.navigation:")) {
				dest = android.net.Uri.parse(url.replace("google.navigation:", "google.navigation://x?")).getQueryParameter("q");
			} else if (url.startsWith("intent:")) {
				int k = url.indexOf("google.navigation:q=");
				if (k >= 0) {
					String q = url.substring(k + 20);
					int e = q.indexOf('#');
					if (e < 0) e = q.indexOf(';');
					dest = android.net.Uri.decode((e > 0) ? q.substring(0, e) : q);
				}
			}
			if (dest == null) {
				String link = null;
				try {
					link = u.getQueryParameter("link");
				} catch (Exception ignore) {
				}
				if (link != null) dest = destOf(android.net.Uri.parse(link));
			}
			if (dest == null) dest = destOf(u);
			if ((dest == null) && (view != null) && (view.getUrl() != null)) dest = destOf(android.net.Uri.parse(view.getUrl()));
			if (dest == null) return false;
			Intent i = new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("google.navigation:q=" + android.net.Uri.encode(dest)));
			i.setPackage("com.google.android.apps.maps");
			i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
			// Araç ekranının bağlamı başka uygulama açamıyor ("Permission Denial"): uygulama bağlamı
			Context nc = view.getContext().getApplicationContext();
			Toast.makeText(nc.getApplicationContext(), "Navigasyon: " + dest, Toast.LENGTH_SHORT).show();
			// Google Haritalar telefonda kapalıysa (devre dışı / yüklü değil): Waze ya da başka
			// navigasyon uygulaması; hiçbiri yoksa Haritalar'ı açmayı anlat
			if (!appEnabled(nc, "com.google.android.apps.maps")) {
				Intent alt = null;
				if (appEnabled(nc, "com.waze")) {
					alt = new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://waze.com/ul?navigate=yes&q="
							+ android.net.Uri.encode(dest))).setPackage("com.waze");
				} else {
					Intent g = new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("geo:0,0?q=" + android.net.Uri.encode(dest)));
					if (g.resolveActivity(nc.getPackageManager()) != null) alt = g;
				}
				if (alt != null) {
					try {
						nc.startActivity(alt.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
						return true;
					} catch (Exception ignore) {
					}
				}
				Toast.makeText(nc.getApplicationContext(), "Google Haritalar telefonda kapalı. Telefon Ayarları > "
						+ "Uygulamalar > Haritalar > Etkinleştir. Android Auto'da navigasyon için gerekli.",
						Toast.LENGTH_LONG).show();
				try {
					nc.startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
							android.net.Uri.parse("package:com.google.android.apps.maps")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
				} catch (Exception ignore) {
				}
				return true;
			}
			try {
				seyirNavMaps(nc, i);
			} catch (Exception ex) {
				Guard.log("navigasyon", ex);
				Toast.makeText(nc.getApplicationContext(), "Google Haritalar açılamadı: " + ex.getMessage(),
						Toast.LENGTH_LONG).show();
				return true;
			}
			// Android, arka plandaki uygulamanın başka uygulama açmasını engelliyor; "Diğer
			// uygulamaların üzerinde göster" izni varsa engel kalkar
			if ((android.os.Build.VERSION.SDK_INT >= 23) && !android.provider.Settings.canDrawOverlays(nc)) {
				Toast.makeText(nc.getApplicationContext(), "Açılmadıysa: telefonda Seyir Auto'ya "
						+ "\"Diğer uygulamaların üzerinde göster\" iznini verin", Toast.LENGTH_LONG).show();
				try {
					nc.startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
							android.net.Uri.parse("package:" + nc.getPackageName())).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
				} catch (Exception ignore) {
				}
			}
			return true;
		} catch (Exception ex) {
			
			return false;
		}
	}

	static boolean appEnabled(Context ctx, String pkg) {
		try {
			return ctx.getPackageManager().getApplicationInfo(pkg, 0).enabled;
		} catch (Exception ex) {
			return false;
		}
	}

	/** Haritalar adresinden hedef: koordinat (!3d..!4d..), destination=, daddr=, /dir/../HEDEF, /place/AD */
	private static String destOf(android.net.Uri u) {
		if (u == null) return null;
		String s = u.toString();
		java.util.regex.Matcher m = java.util.regex.Pattern.compile("!3d(-?[0-9.]+)!4d(-?[0-9.]+)").matcher(s);
		String coord = null;
		while (m.find()) coord = m.group(1) + "," + m.group(2);
		try {
			String q = u.getQueryParameter("destination");
			if (q == null) q = u.getQueryParameter("daddr");
			if ((q != null) && !q.isEmpty()) return q;
		} catch (Exception ignore) {
		}
		if (coord != null) return coord;
		java.util.List<String> seg = u.getPathSegments();
		for (int k = 0; k < seg.size(); k++) {
			if (seg.get(k).equals("dir")) {
				String last = null;
				for (int j = k + 1; j < seg.size(); j++) {
					String x = seg.get(j);
					if (x.startsWith("@") || x.startsWith("data=") || x.startsWith("am=")) break;
					if (!x.isEmpty()) last = x;
				}
				if (last != null) return last.replace('+', ' ');
			}
			if (seg.get(k).equals("place") && (k + 1 < seg.size())) return seg.get(k + 1).replace('+', ' ');
		}
		return null;
	}

	/** Telefon ekranının yansıması (Fermata Mirror altyapısı): dokunuşlar telefona iletilir. */
	private View mirrorView(Context ctx) {
		FrameLayout f = new FrameLayout(ctx);
		android.view.TextureView tv = new android.view.TextureView(ctx);
		f.addView(tv, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
		TextView msg = new TextView(ctx);
		msg.setTextColor(TEXT);
		msg.setTextSize(14);
		msg.setGravity(Gravity.CENTER);
		msg.setPadding(dp(20), dp(20), dp(20), dp(20));
		f.addView(msg, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
		Runnable state = () -> f.post(() -> {
			boolean run = me.aap.fermata.auto.SeyirMirror.isRunning();
			msg.setVisibility(run ? View.GONE : View.VISIBLE);
			msg.setText(me.aap.fermata.auto.SeyirMirror.isStarting()
					? "Telefonda izinleri verin ve ekran paylaşımında \"Başlat\"a dokunun (tüm ekran)"
					: "Telefon ekranı kapalı. Göstermek için dokunun.");
		});
		me.aap.fermata.auto.SeyirMirror.setListener(state);
		state.run();
		msg.setOnClickListener(v -> {
			if (tv.isAvailable() && (mirrorSurface != null))
				me.aap.fermata.auto.SeyirMirror.attach(mirrorSurface, tv.getWidth(), tv.getHeight(),
						getResources().getDisplayMetrics().densityDpi);
		});
		tv.setSurfaceTextureListener(new android.view.TextureView.SurfaceTextureListener() {
			@Override
			public void onSurfaceTextureAvailable(@NonNull android.graphics.SurfaceTexture st, int w, int h) {
				mirrorSurface = new android.view.Surface(st);
				me.aap.fermata.auto.SeyirMirror.attach(mirrorSurface, w, h, getResources().getDisplayMetrics().densityDpi);
			}

			@Override
			public void onSurfaceTextureSizeChanged(@NonNull android.graphics.SurfaceTexture st, int w, int h) {
				if (mirrorSurface != null)
					me.aap.fermata.auto.SeyirMirror.attach(mirrorSurface, w, h, getResources().getDisplayMetrics().densityDpi);
			}

			@Override
			public boolean onSurfaceTextureDestroyed(@NonNull android.graphics.SurfaceTexture st) {
				android.view.Surface s = mirrorSurface;
				mirrorSurface = null;
				if (s != null) {
					me.aap.fermata.auto.SeyirMirror.detach(s);
					s.release();
				}
				return true;
			}

			@Override
			public void onSurfaceTextureUpdated(@NonNull android.graphics.SurfaceTexture st) {
			}
		});
		tv.setOnTouchListener((v, e) -> {
			boolean ok = me.aap.fermata.auto.SeyirMirror.touch(e);
			if (!ok && (e.getActionMasked() == MotionEvent.ACTION_UP) && me.aap.fermata.auto.SeyirMirror.isRunning()
					&& !accessibilityOn(v.getContext())) {
				Toast.makeText(v.getContext(), "Karta dokunabilmek için telefonda Erişilebilirlik > Seyir Auto'yu açın",
						Toast.LENGTH_LONG).show();
			}
			return true;
		});
		return f;
	}

	private android.view.Surface mirrorSurface;

	private static void mirrorStop() {
		try {
			me.aap.fermata.auto.SeyirMirror.setListener(null);
			me.aap.fermata.auto.SeyirMirror.stop();
		} catch (Throwable ignore) {
		}
	}

	private static boolean accessibilityOn(Context ctx) {
		String s = android.provider.Settings.Secure.getString(ctx.getContentResolver(),
				android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
		return (s != null) && s.contains(ctx.getPackageName());
	}

	/** Google Haritalar'ı telefonda öne getirir (kartta onun ekranı görünsün). */
	static void openMapsApp(Context ctx) {
		try {
			Intent i = ctx.getPackageManager().getLaunchIntentForPackage(MAPS_PKG);
			if (i != null) seyirStartMaps(ctx, i);
		} catch (Throwable ignore) {
		}
	}

	// ---------------- Google Haritalar: telefonda açılmamışken de hızlı açılsın ----------------
	// Haritalar telefonda zaten açıksa araç ekranına hemen geliyor; kapalıyken Android, arka plandaki
	// (ekranı kapalı) Seyir'in onu başlatmasını engelliyor. Üç önlem:
	//  1) Shizuku hazırsa "am start" ile başlat (engel yok, ekran kilitliyken de çalışır)
	//  2) Yoksa: görünmez 1 piksellik pencere aç (Android 15+ "üzerinde göster" iznini ancak
	//     görünür bir pencere varken sayıyor), Haritalar'ı öyle başlat, pencereyi kapat
	//  3) Araca bağlanınca Haritalar'ı bir kez arka planda ısıt (telefon kullanılmıyorken),
	//     sonra telefonu ana ekrana döndür; böylece Haritalar hep "açık" durumda bekler

	static final String MAPS_PKG = "com.google.android.apps.maps";
	private static final android.os.Handler MAPS_H = new android.os.Handler(android.os.Looper.getMainLooper());
	private static long mapsWarmAt;
	private static boolean mapsWaitScreenOff;

	/**
	 * Navigasyonu başlatır. Haritalar bir süredir açılmadıysa (araç yeniden bağlandı, telefon
	 * Haritalar'ı kapattı) önce Haritalar'ı açar, hazır olunca navigasyonu gönderir; telefonda
	 * Haritalar'ı elle açmışsın gibi olur.
	 */
	static void seyirNavMaps(Context ctx, Intent nav) {
		Context app = ctx.getApplicationContext();
		boolean fresh = SystemClock.elapsedRealtime() - mapsWarmAt < 5 * 60000L;
		Intent main = app.getPackageManager().getLaunchIntentForPackage(MAPS_PKG);
		if (fresh || (main == null)) {
			seyirStartMaps(app, nav);
			return;
		}
		seyirStartMaps(app, main.addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION));
		MAPS_H.postDelayed(() -> seyirStartMaps(app, nav), 1500);
	}

	/** Haritalar'a giden intent'i arka plan engeline takılmadan başlatır. */
	static void seyirStartMaps(Context ctx, Intent i) {
		Context app = ctx.getApplicationContext();
		i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
		mapsWarmAt = SystemClock.elapsedRealtime();
		if (seyirShizukuReady()) {
			String cmd = amStart(i);
			new Thread(() -> {
				if (!seyirShell(cmd)) MAPS_H.post(() -> startViaOverlay(app, i));
			}, "SeyirMaps").start();
			return;
		}
		startViaOverlay(app, i);
	}

	private static String q(String v) {
		return "'" + v.replace("'", "'\\''") + "'";
	}

	/** Intent'i kabuk "am start" komutuna çevirir. */
	private static String amStart(Intent i) {
		StringBuilder b = new StringBuilder("am start --user current");
		if (i.getComponent() != null) b.append(" -n ").append(q(i.getComponent().flattenToShortString()));
		if (i.getAction() != null) b.append(" -a ").append(q(i.getAction()));
		if (i.getDataString() != null) b.append(" -d ").append(q(i.getDataString()));
		if (i.getCategories() != null) for (String c : i.getCategories()) b.append(" -c ").append(q(c));
		if ((i.getComponent() == null) && (i.getPackage() != null)) b.append(" -p ").append(q(i.getPackage()));
		b.append(" -f 0x").append(Integer.toHexString(i.getFlags()));
		return b.toString();
	}

	/**
	 * Araç ekranında Haritalar: web sayfası açıp onun uygulamaya yönlendirmesini beklemeden
	 * doğrudan Google Haritalar'ı açar (Android Auto kendi Haritalar ekranına geçer). Telefonda
	 * Haritalar'ı önceden açmak gerekmez.
	 */
	static boolean seyirCarMaps(MainActivityDelegate a) {
		return seyirMaps(a, null);
	}

	/**
	 * Haritalar (web sayfası açmadan): telefonda Google Haritalar uygulaması açılır; araçta
	 * Android Auto'nun kendi Haritalar ekranına geçilir. dest doluysa navigasyon başlar.
	 * Haritalar telefonda yoksa / kapalıysa false döner (eski web sayfası açılır).
	 */
	static boolean seyirMaps(MainActivityDelegate a, String dest) {
		try {
			Context app = a.getContext().getApplicationContext();
			if (!appEnabled(app, MAPS_PKG)) return false;
			Intent main = app.getPackageManager().getLaunchIntentForPackage(MAPS_PKG);
			if (main == null) return false;
			Intent target = ((dest == null) || dest.isEmpty()) ? main
					: new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("google.navigation:q="
					+ android.net.Uri.encode(dest))).setPackage(MAPS_PKG);
			target.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
			if (!a.isCarActivity()) { // telefonda: Seyir öndeyken engel yok, doğrudan aç
				a.getContext().startActivity(target);
				return true;
			}
			// Araçta Android Auto, Haritalar'ın kendi ekranına yalnız navigasyon başlayınca geçiyor;
			// hedef yoksa Seyir'in harita sayfası açılsın (adres arayıp "Başlat" deyince geçer)
			if (target == main) return false;
			seyirNavMaps(app, target);
			return true;
		} catch (Throwable ex) {
			Guard.log("haritalar-ac", ex);
			return false;
		}
	}

	/** Web sayfasından gelen "uygulamada aç" bağlantısı Haritalar'a gidiyorsa arka plan engeline takılmadan açar. */
	public static boolean seyirOpenMapsLink(Context ctx, Intent i) {
		try {
			String pkg = i.getPackage();
			String data = (i.getDataString() == null) ? "" : i.getDataString();
			boolean maps = MAPS_PKG.equals(pkg) || data.startsWith("geo:") || data.startsWith("google.navigation:")
					|| data.contains("maps.google.") || data.contains("google.com/maps");
			if (!maps || !appEnabled(ctx, MAPS_PKG)) return false;
			if (pkg == null) i.setPackage(MAPS_PKG);
			seyirNavMaps(ctx, i);
			return true;
		} catch (Throwable ex) {
			return false;
		}
	}

	/** Herhangi bir ekranı (ör. ekran paylaşımı izni) arka plan engeline takılmadan açar. */
	public static void seyirStartActivity(Context ctx, Intent i) {
		startViaOverlay(ctx.getApplicationContext(), i);
	}

	/**
	 * Android 15+ "üzerinde göster" iznini ancak pencere gerçekten görünürken sayıyor; telefon
	 * ekranı kapalıyken görünmüyor, Haritalar açılamıyordu. Ekran kapalıysa birkaç saniyeliğine
	 * uyandır, sonra aç (araçtayken telefon ekranının kısa süre yanması normal).
	 */
	@SuppressWarnings("deprecation")
	private static void startViaOverlay(Context app, Intent i) {
		try {
			var pm = (android.os.PowerManager) app.getSystemService(Context.POWER_SERVICE);
			if (!pm.isInteractive()) {
				var wl = pm.newWakeLock(android.os.PowerManager.SCREEN_DIM_WAKE_LOCK
						| android.os.PowerManager.ACQUIRE_CAUSES_WAKEUP, "Seyir:Maps");
				wl.acquire(6000);
				MAPS_H.postDelayed(() -> startViaOverlayNow(app, i), 700);
				return;
			}
		} catch (Throwable ignore) {
		}
		startViaOverlayNow(app, i);
	}

	private static void startViaOverlayNow(Context app, Intent i) {
		View dot = null;
		android.view.WindowManager wm = null;
		try {
			if ((android.os.Build.VERSION.SDK_INT >= 23) && android.provider.Settings.canDrawOverlays(app)) {
				wm = (android.view.WindowManager) app.getSystemService(Context.WINDOW_SERVICE);
				dot = new View(app);
				var lp = new android.view.WindowManager.LayoutParams(1, 1,
						(android.os.Build.VERSION.SDK_INT >= 26)
								? android.view.WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
								: android.view.WindowManager.LayoutParams.TYPE_PHONE,
						android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
								| android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
								| android.view.WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
						android.graphics.PixelFormat.TRANSLUCENT);
				lp.gravity = android.view.Gravity.TOP | android.view.Gravity.START;
				wm.addView(dot, lp);
			}
		} catch (Throwable ex) {
			dot = null;
		}
		final View d = dot;
		final android.view.WindowManager w = wm;
		Runnable go = () -> {
			try {
				app.startActivity(i);
			} catch (Throwable ex) {
				Guard.log("haritalar", ex);
			}
			if (d != null) MAPS_H.postDelayed(() -> {
				try {
					w.removeView(d);
				} catch (Throwable ignore) {
				}
			}, 3000);
		};
		// Pencere sisteme "görünür" olarak işlensin diye kısa bekle
		if (d != null) MAPS_H.postDelayed(go, 150);
		else go.run();
	}

	/** Araca bağlanınca Haritalar'ı arka planda hazırlar (telefon kullanılıyorsa ekran kapanınca). */
	static void seyirWarmMaps(MainActivityDelegate a) {
		try {
			Context app = a.getContext().getApplicationContext();
			if (!a.getPrefs().getBooleanPref(Drive.MAPS_WARM) || !appEnabled(app, MAPS_PKG)) return;
			if (SystemClock.elapsedRealtime() - mapsWarmAt < 20000L) return; // az önce açıldı
			var pm = (android.os.PowerManager) app.getSystemService(Context.POWER_SERVICE);
			var km = (android.app.KeyguardManager) app.getSystemService(Context.KEYGUARD_SERVICE);
			if (pm.isInteractive() && !km.isKeyguardLocked()) {
				// Telefonu şu an kullanıyorsun: araya girme, ekran kapanınca yap
				if (mapsWaitScreenOff) return;
				mapsWaitScreenOff = true;
				app.registerReceiver(new android.content.BroadcastReceiver() {
					@Override
					public void onReceive(Context c, Intent in) {
						mapsWaitScreenOff = false;
						try {
							app.unregisterReceiver(this);
						} catch (Throwable ignore) {
						}
						warmNow(app);
					}
				}, new android.content.IntentFilter(Intent.ACTION_SCREEN_OFF));
				return;
			}
			warmNow(app);
		} catch (Throwable ex) {
			Guard.log("haritalar-hazirla", ex);
		}
	}

	private static void warmNow(Context app) {
		if (SystemClock.elapsedRealtime() - mapsWarmAt < 20000L) return;
		Intent i = app.getPackageManager().getLaunchIntentForPackage(MAPS_PKG);
		if (i == null) return;
		i.addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION);
		seyirStartMaps(app, i);
		// Haritalar açıldıktan sonra telefonu ana ekrana döndür; Haritalar arkada hazır bekler.
		// O arada telefonu açtıysan dokunma.
		MAPS_H.postDelayed(() -> {
			try {
				var pm = (android.os.PowerManager) app.getSystemService(Context.POWER_SERVICE);
				var km = (android.app.KeyguardManager) app.getSystemService(Context.KEYGUARD_SERVICE);
				if (pm.isInteractive() && !km.isKeyguardLocked()) return;
				Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
						.addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION);
				long t = mapsWarmAt;
				seyirStartMaps(app, home);
				mapsWarmAt = t;
			} catch (Throwable ignore) {
			}
		}, 2500);
	}

	private void releaseMap() {
		android.webkit.WebView w = mapWeb;
		mapWeb = null;
		if (w == null) return;
		try {
			if (w.getParent() instanceof ViewGroup g) g.removeView(w);
			w.stopLoading();
			w.destroy();
		} catch (Throwable ignore) {
		}
	}

	/** Oynatıcıdaki ses dalgası: çalarken hareket eder, durunca düz çizgi. */
	static final class Bars extends View {
		private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
		private boolean playing;
		private final long t0 = SystemClock.uptimeMillis();

		Bars(Context ctx, int color) {
			super(ctx);
			p.setColor(color);
			p.setStrokeCap(Paint.Cap.ROUND);
		}

		void setPlaying(boolean on) {
			if (playing == on) return;
			playing = on;
			invalidate();
		}

		@Override
		protected void onDraw(@NonNull Canvas c) {
			float w = getWidth(), h = getHeight(), d = getResources().getDisplayMetrics().density;
			if ((w <= 0) || (h <= 0)) return;
			float step = 5 * d;
			int n = (int) (w / step);
			p.setStrokeWidth(2.4f * d);
			float t = (SystemClock.uptimeMillis() - t0) / 1000f;
			for (int k = 0; k < n; k++) {
				float a = playing ? (float) (0.15 + 0.85 * Math.abs(Math.sin(k * 0.55 + t * 4.2)
						* Math.sin(k * 0.17 - t * 2.3))) : 0.08f;
				float bh = Math.max(2 * d, a * h);
				float x = k * step + step / 2;
				p.setAlpha(playing ? 230 : 120);
				c.drawLine(x, (h - bh) / 2, x, (h + bh) / 2, p);
			}
			if (playing && isAttachedToWindow()) postInvalidateDelayed(60);
		}
	}

	/** Seyir dışındaki uygulamaların medyası (bildirim erişimi verildiyse). */
	static final class Ext {
		private static String lastPkg;

		static boolean granted(Context ctx) {
			try {
				String s = android.provider.Settings.Secure.getString(ctx.getContentResolver(),
						"enabled_notification_listeners");
				return (s != null) && s.contains(ctx.getPackageName());
			} catch (Throwable ex) {
				return false;
			}
		}

		static void askAccess(Context ctx) {
			Toast.makeText(ctx, "Diğer uygulamaların müziğini göstermek için Seyir Auto'ya bildirim erişimi verin",
					Toast.LENGTH_LONG).show();
			try {
				ctx.getApplicationContext().startActivity(new Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
						.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
			} catch (Throwable ignore) {
			}
		}

		static android.media.session.MediaController pick(Context ctx) {
			if ((ctx == null) || !granted(ctx)) return null;
			try {
				var m = (android.media.session.MediaSessionManager) ctx.getSystemService(Context.MEDIA_SESSION_SERVICE);
				if (m == null) return null;
				var list = m.getActiveSessions(new android.content.ComponentName(ctx,
						me.aap.fermata.media.service.MediaSessionListener.class));
				android.media.session.MediaController best = null, last = null;
				for (var c : list) {
					if (ctx.getPackageName().equals(c.getPackageName()) || (c.getMetadata() == null)) continue;
					if (isPlaying(c)) {
						best = c;
						break;
					}
					if (c.getPackageName().equals(lastPkg)) last = c;
				}
				if (best == null) best = last;
				if (best != null) lastPkg = best.getPackageName();
				return best;
			} catch (Throwable ex) {
				return null;
			}
		}

		static volatile long lastPlayAt; // başka uygulama en son ne zaman çalıyordu (Solo günceller)

		/** Sesli komutlar için: Seyir'de bir şey çalmıyorsa ve başka uygulama son çalan ise onun denetleyicisi. */
		static android.media.session.MediaController forVoice(MainActivityDelegate a) {
			try {
				var cb = a.getMediaSessionCallback();
				boolean own = ((cb != null) && cb.isPlaying()) || YtmDrive.sPlaying || isYoutubePlaying(a);
				if (own) return null;
				var c = pick(a.getContext());
				if (c == null) return null;
				if (isPlaying(c)) return c;
				// duraklatılmışsa: en son o çalıyorduysa
				return ((lastPlayAt > seyirFermataPlayAt) && (lastPlayAt > YtmDrive.lastPlayingAt)) ? c : null;
			} catch (Throwable ex) {
				return null;
			}
		}

		static boolean isPlaying(android.media.session.MediaController c) {
			var st = c.getPlaybackState();
			return (st != null) && (st.getState() == android.media.session.PlaybackState.STATE_PLAYING);
		}

		/** [başlık, "sanatçı · uygulama"] */
		static String[] info(Context ctx, android.media.session.MediaController c) {
			var md = c.getMetadata();
			String title = null, artist = null;
			if (md != null) {
				title = md.getString(android.media.MediaMetadata.METADATA_KEY_TITLE);
				if ((title == null) || title.isEmpty())
					title = md.getString(android.media.MediaMetadata.METADATA_KEY_DISPLAY_TITLE);
				artist = md.getString(android.media.MediaMetadata.METADATA_KEY_ARTIST);
				if ((artist == null) || artist.isEmpty())
					artist = md.getString(android.media.MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE);
			}
			String app = c.getPackageName();
			try {
				var pm = ctx.getPackageManager();
				app = String.valueOf(pm.getApplicationLabel(pm.getApplicationInfo(app, 0)));
			} catch (Throwable ignore) {
			}
			if ((title == null) || title.isEmpty()) title = app;
			String sub = ((artist == null) || artist.isEmpty()) ? app : (artist + " · " + app);
			if (!isPlaying(c)) sub = "Duraklatıldı · " + app;
			return new String[]{title, sub};
		}

		/** -1 önceki, 0 oynat / duraklat, 1 sonraki */
		static void cmd(android.media.session.MediaController c, int what) {
			try {
				var t = c.getTransportControls();
				if (what < 0) t.skipToPrevious();
				else if (what > 0) t.skipToNext();
				else if (isPlaying(c)) t.pause();
				else t.play();
			} catch (Throwable ignore) {
			}
		}

		static void openApp(Context ctx, android.media.session.MediaController c) {
			try {
				var pi = c.getSessionActivity();
				if (pi != null) {
					pi.send();
					return;
				}
				Intent i = ctx.getPackageManager().getLaunchIntentForPackage(c.getPackageName());
				if (i != null) ctx.getApplicationContext().startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
			} catch (Throwable ignore) {
			}
		}
	}

	/** Kokpit: iki yanda kartlar, ortada büyük hız göstergesi (TV çalınca yerine görüntü). */
	private View buildCockpit(Context ctx) {
		java.util.List<Integer> items = visibleItems(ctx);
		int half = (items.size() + 1) / 2; // fazlası aşağı yukarı kaydırılır
		int right = items.size();
		LinearLayout root = row(ctx);
		root.setPadding(dp(16), dp(12), dp(16), dp(12));
		root.addView(tileColumn(ctx, items, 0, half), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.27f));

		LinearLayout mid = col(ctx);
		mid.setPadding(dp(14), 0, dp(14), 0);
		mid.addView(topBar(ctx));
		FrameLayout stage = new FrameLayout(ctx);
		// Hız halkası
		LinearLayout ring = col(ctx);
		ring.setGravity(Gravity.CENTER);
		speed = new TextView(ctx);
		speed.setText("0");
		speed.setTextSize(72);
		speed.setTypeface(Typeface.DEFAULT_BOLD);
		speed.setTextColor(TEXT);
		speed.setIncludeFontPadding(false);
		speed.setGravity(Gravity.CENTER);
		ring.addView(speed);
		TextView unit = new TextView(ctx);
		unit.setText("KM/S");
		unit.setLetterSpacing(0.3f);
		unit.setTextSize(15);
		unit.setTextColor(AMBER);
		unit.setGravity(Gravity.CENTER);
		ring.addView(unit);
		gps = new TextView(ctx);
		gps.setTextSize(11);
		setGps("GPS", TEXT_DIM);
		gps.setGravity(Gravity.CENTER);
		ring.addView(gps);
		TextClock clk = new TextClock(ctx);
		clk.setFormat24Hour("HH:mm");
		clk.setFormat12Hour("HH:mm");
		clk.setTextSize(20);
		clk.setTextColor(TEXT_DIM);
		clk.setPadding(0, dp(6), 0, 0);
		clk.setGravity(Gravity.CENTER);
		ring.addView(clk);
		int gs = THEME_GAUGE[themeId];
		gauge = new GaugeView(ctx, gs, THEME_COLORS[themeId][0], AMBER, TEXT, TEXT_DIM);
		if (gs == 2) {
			// İbreli kadranda rakamlar kadranın alt yarısında
			ring.setPadding(0, dp(84), 0, 0);
			speed.setTextSize(40);
		}
		FrameLayout dial = new FrameLayout(ctx);
		dial.addView(gauge, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
		dial.addView(ring, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
		FrameLayout dialWrap = new FrameLayout(ctx);
		dialWrap.addView(dial, new FrameLayout.LayoutParams(dp(230), dp(230), Gravity.CENTER));
		dialWrap.setOnClickListener(v -> SpeedDash.show(MainActivityDelegate.get(v.getContext())));
		compass = null;
		if (gs == 3) {
			// Spor: sağ altta küçük pusula
			LinearLayout cp = col(ctx);
			cp.setGravity(Gravity.CENTER);
			GradientDrawable cg = new GradientDrawable();
			cg.setShape(GradientDrawable.OVAL);
			cg.setColor(THEME_COLORS[themeId][0]);
			cg.setStroke(dp(3), AMBER);
			cp.setBackground(cg);
			compass = new TextView(ctx);
			compass.setText("—");
			compass.setTextSize(20);
			compass.setTypeface(Typeface.DEFAULT_BOLD);
			compass.setTextColor(TEXT);
			compass.setGravity(Gravity.CENTER);
			cp.addView(compass);
			TextView cl = new TextView(ctx);
			cl.setText("PUSULA");
			cl.setTextSize(9);
			cl.setLetterSpacing(0.2f);
			cl.setTextColor(TEXT_DIM);
			cl.setGravity(Gravity.CENTER);
			cp.addView(cl);
			var cpl = new FrameLayout.LayoutParams(dp(84), dp(84), Gravity.CENTER);
			cpl.leftMargin = dp(150);
			cpl.topMargin = dp(90);
			dialWrap.addView(cp, cpl);
		}
		stage.addView(dialWrap, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
				ViewGroup.LayoutParams.MATCH_PARENT));
		headerView = dialWrap;
		videoSlot = new FrameLayout(ctx);
		slotKeepsSpace = true;
		videoSlot.setVisibility(View.INVISIBLE);
		var slp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
		slp.setMargins(0, dp(8), 0, dp(8));
		stage.addView(videoSlot, slp);
		mid.addView(stage, h(1));
		if (prefNowPlaying(ctx)) mid.addView(nowPlayingCard(ctx, true, true), new LinearLayout.LayoutParams(
				ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
		root.addView(mid, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.46f));
		root.addView(tileColumn(ctx, items, half, right), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.27f));
		return root;
	}

	static String dirName(float bearing) {
		String[] n = {"K", "KD", "D", "GD", "G", "GB", "B", "KB"};
		return n[Math.round(((bearing % 360) + 360) % 360 / 45f) % 8];
	}

	/** Kokpit göstergeleri: düz halka, parçalı halka (hıza göre dolar), ibreli kadran. */
	static final class GaugeView extends View {
		private final int style, bg, accent, fg, dim;
		private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
		private float speed;

		GaugeView(Context ctx, int style, int bg, int accent, int fg, int dim) {
			super(ctx);
			this.style = style;
			this.bg = bg;
			this.accent = accent;
			this.fg = fg;
			this.dim = dim;
		}

		void setSpeed(float kmh) {
			if (Math.abs(kmh - speed) < 0.5f) return;
			speed = kmh;
			invalidate();
		}

		@Override
		protected void onDraw(@NonNull Canvas c) {
			float w = getWidth(), h = getHeight(), cx = w / 2f, cy = h / 2f, r = Math.min(w, h) / 2f;
			float d = getResources().getDisplayMetrics().density;
			p.setStyle(Paint.Style.FILL);
			p.setColor((style == 1) ? 0xFF070C18 : (style == 2) ? 0xFF14120F : 0xFF121212);
			if (style != 4) c.drawCircle(cx, cy, r - d, p);
			p.setStrokeCap(Paint.Cap.ROUND);
			switch (style) {
				case 1 -> { // parçalı halka: 36 parça, 270°, 0-200 km/s
					int lit = Math.round(Math.min(1f, speed / 200f) * 36);
					p.setStyle(Paint.Style.STROKE);
					p.setStrokeWidth(5 * d);
					for (int k = 0; k < 36; k++) {
						double a = Math.toRadians(135 + k * 7.5);
						float r1 = r - 6 * d, r2 = r - 18 * d;
						p.setColor(k < lit ? accent : 0xFF1E2A44);
						c.drawLine(cx + r1 * (float) Math.cos(a), cy + r1 * (float) Math.sin(a),
								cx + r2 * (float) Math.cos(a), cy + r2 * (float) Math.sin(a), p);
					}
				}
				case 2 -> { // ibreli kadran 0-240
					p.setStyle(Paint.Style.STROKE);
					p.setStrokeWidth(2 * d);
					p.setColor(0xFF3A3428);
					c.drawCircle(cx, cy, r - 2 * d, p);
					p.setTextAlign(Paint.Align.CENTER);
					for (int k = 0; k <= 12; k++) {
						double a = Math.toRadians(135 + k * 22.5);
						boolean major = (k % 2) == 0;
						float r1 = r - 6 * d, r2 = r1 - (major ? 14 : 8) * d;
						p.setStyle(Paint.Style.STROKE);
						p.setStrokeWidth((major ? 3 : 2) * d);
						p.setColor(fg);
						c.drawLine(cx + r1 * (float) Math.cos(a), cy + r1 * (float) Math.sin(a),
								cx + r2 * (float) Math.cos(a), cy + r2 * (float) Math.sin(a), p);
						if (major) {
							float tr = r - 34 * d;
							p.setStyle(Paint.Style.FILL);
							p.setColor(dim);
							p.setTextSize(11 * d);
							c.drawText(String.valueOf(k * 20), cx + tr * (float) Math.cos(a),
									cy + tr * (float) Math.sin(a) + 4 * d, p);
						}
					}
					double na = Math.toRadians(135 + Math.min(240f, speed) / 240f * 270f);
					p.setStyle(Paint.Style.STROKE);
					p.setStrokeWidth(4 * d);
					p.setColor(accent);
					float nr = r - 26 * d;
					c.drawLine(cx, cy, cx + nr * (float) Math.cos(na), cy + nr * (float) Math.sin(na), p);
					p.setStyle(Paint.Style.FILL);
					c.drawCircle(cx, cy, 7 * d, p);
				}
				case 4 -> { // açık yay (Gösterge Paneli): 0-200 km/s, alttan açık 270°
					p.setStyle(Paint.Style.STROKE);
					p.setStrokeWidth(12 * d);
					float rr = r - 10 * d;
					android.graphics.RectF o = new android.graphics.RectF(cx - rr, cy - rr, cx + rr, cy + rr);
					p.setColor(0x33FFFFFF);
					c.drawArc(o, 135, 270, false, p);
					float sw = Math.max(4f, Math.min(1f, speed / 200f) * 270f);
					p.setShader(new android.graphics.SweepGradient(cx, cy,
							new int[]{0xFF6D5BF5, accent, 0xFFC4B5FD, 0xFF6D5BF5}, null));
					c.drawArc(o, 135, sw, false, p);
					p.setShader(null);
				}
				default -> { // düz halka (Kokpit, Spor)
					p.setStyle(Paint.Style.STROKE);
					p.setStrokeWidth(10 * d);
					p.setColor(0xFF1E1E1E);
					c.drawCircle(cx, cy, r - 6 * d, p);
					p.setStrokeWidth(2 * d);
					p.setColor(accent);
					c.drawCircle(cx, cy, r - 1.5f * d, p);
				}
			}
		}
	}

	private Drawable ringEdge() {
		GradientDrawable e = new GradientDrawable();
		e.setShape(GradientDrawable.OVAL);
		e.setColor(0x00000000);
		e.setStroke(dp(2), AMBER);
		return e;
	}

	/** Okyanus: solda dikey menü (saat + kartlar), sağda büyük oynatıcı alanı. */
	private View buildSide(Context ctx) {
		LinearLayout root = row(ctx);
		LinearLayout rail = col(ctx);
		rail.setPadding(dp(12), dp(12), dp(10), dp(12));
		rail.setBackgroundColor(0xFF041D21);
		rail.addView(header(ctx, 40, true));
		android.widget.ScrollView sv = new android.widget.ScrollView(ctx);
		sv.setVerticalScrollBarEnabled(false);
		LinearLayout list = col(ctx);
		for (int i : visibleItems(ctx)) {
			var lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(54));
			lp.setMargins(0, dp(6), 0, 0);
			list.addView(rowTile(ctx, i, false, 14), lp);
		}
		sv.addView(list);
		var svl = h(1);
		svl.setMargins(0, dp(8), 0, 0);
		rail.addView(sv, svl);
		root.addView(rail, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.3f));

		LinearLayout main = col(ctx);
		main.setPadding(dp(16), dp(12), dp(16), dp(12));
		main.addView(topBar(ctx));
		FrameLayout stage = new FrameLayout(ctx);
		TextView idle = new TextView(ctx);
		idle.setText("Soldaki menüden bir bölüm seçin");
		idle.setTextColor(TEXT_DIM);
		idle.setTextSize(16);
		idle.setGravity(Gravity.CENTER);
		stage.addView(idle, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
		headerView = idle;
		videoSlot = new FrameLayout(ctx);
		slotKeepsSpace = true;
		videoSlot.setVisibility(View.INVISIBLE);
		stage.addView(videoSlot, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
		var stl = h(1);
		stl.setMargins(0, dp(12), 0, dp(12));
		main.addView(stage, stl);
		if (prefNowPlaying(ctx)) main.addView(nowPlayingCard(ctx, true, true), new LinearLayout.LayoutParams(
				ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
		var rl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
		rl.setMargins(0, dp(10), 0, 0);
		main.addView(recentRow(ctx), rl);
		root.addView(main, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.7f));
		return root;
	}

	/** Büyük düğmeler: üstte saat / hız ve çalan, altta 6 dev kart. */
	private View buildBig(Context ctx, boolean land) {
		LinearLayout root = col(ctx);
		root.setPadding(dp(16), dp(12), dp(16), dp(12));
		root.addView(topBar(ctx));
		LinearLayout top = land ? row(ctx) : col(ctx);
		FrameLayout stage = new FrameLayout(ctx);
		headerView = header(ctx, land ? 76 : 64, true);
		stage.addView(headerView, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
				ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER_VERTICAL));
		videoSlot = new FrameLayout(ctx);
		slotKeepsSpace = true;
		videoSlot.setVisibility(View.INVISIBLE);
		stage.addView(videoSlot, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
		top.addView(stage, land ? new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
				: new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(170)));
		if (prefNowPlaying(ctx)) {
			var np = land ? new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.9f)
					: new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
			if (land) np.setMargins(dp(14), 0, 0, 0);
			else np.setMargins(0, dp(10), 0, 0);
			np.gravity = Gravity.CENTER_VERTICAL;
			top.addView(nowPlayingCard(ctx, land), np);
		}
		var tl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, land ? dp(190) : ViewGroup.LayoutParams.WRAP_CONTENT);
		tl.setMargins(0, dp(8), 0, dp(10));
		root.addView(top, tl);

		java.util.List<Integer> items = visibleItems(ctx);
		int n = items.size(); // 6'dan fazlası aşağı yukarı kaydırılır
		int cols = land ? 3 : 2;
		java.util.List<View> bigRows = new java.util.ArrayList<>();
		for (int r = 0; r < (n + cols - 1) / cols; r++) {
			LinearLayout rw = row(ctx);
			for (int c = 0; c < cols; c++) {
				int k = r * cols + c;
				if (k >= n) {
					rw.addView(new View(ctx), w(1));
					continue;
				}
				int i = items.get(k);
				LinearLayout t = col(ctx);
				t.setGravity(Gravity.CENTER);
				t.setBackground(tileBg(i, 24));
				ImageView ic = new ImageView(ctx);
				ic.setImageDrawable(new LineIcon(CARD_ICONS[i], 0xFFFFFFFF, dp(3)));
				ic.setPadding(dp(14), dp(14), dp(14), dp(14));
				ic.setBackground(bubble(COLORS[i][0], COLORS[i][1]));
				bubbleShadow(ic);
				t.addView(ic, new LinearLayout.LayoutParams(dp(76), dp(76)));
				TextView nm = new TextView(ctx);
				nm.setText(cardName(i));
				nm.setTextColor(TEXT);
				nm.setTypeface(Typeface.DEFAULT_BOLD);
				nm.setTextSize(24);
				nm.setGravity(Gravity.CENTER);
				nm.setSingleLine(true);
				nm.setPadding(0, dp(8), 0, 0);
				t.addView(nm);
				bindTile(t, i);
				rw.addView(gap(t), w(1));
			}
			bigRows.add(rw);
		}
		root.addView(scrollRows(ctx, bigRows, Math.min(bigRows.size(), land ? 2 : 3), 0), h(1));
		return root;
	}

	/** Kaydırmalı: büyük kartlar yan yana, parmakla sağa sola kaydırılır. */
	private View buildCarousel(Context ctx) {
		LinearLayout root = col(ctx);
		root.setPadding(dp(16), dp(12), 0, dp(12));
		LinearLayout topWrap = col(ctx);
		topWrap.setPadding(0, 0, dp(16), 0);
		topWrap.addView(topBar(ctx));
		var hl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
		hl.setMargins(dp(2), dp(6), 0, 0);
		topWrap.addView(header(ctx, 44, false), hl);
		root.addView(topWrap);

		LinearLayout mid = row(ctx);
		android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(ctx);
		hs.setHorizontalScrollBarEnabled(false);
		hs.setFillViewport(false);
		LinearLayout strip = row(ctx);
		strip.setGravity(Gravity.CENTER_VERTICAL);
		java.util.List<Integer> items = visibleItems(ctx);
		for (int k = 0; k < items.size(); k++) {
			int i = items.get(k);
			LinearLayout t = col(ctx);
			t.setPadding(dp(20), dp(20), dp(20), dp(20));
			t.setBackground(tileBg(i, 26));
			ImageView ic = new ImageView(ctx);
			ic.setImageDrawable(new LineIcon(CARD_ICONS[i], 0xFFFFFFFF, dp(3)));
			int ip = dp(16);
			ic.setPadding(ip, ip, ip, ip);
			ic.setBackground(bubble(COLORS[i][0], COLORS[i][1]));
			bubbleShadow(ic);
			t.addView(ic, new LinearLayout.LayoutParams(dp(80), dp(80)));
			t.addView(new View(ctx), h(1));
			TextView nm = new TextView(ctx);
			nm.setText(cardName(i));
			nm.setTextColor(TEXT);
			nm.setTypeface(Typeface.DEFAULT_BOLD);
			nm.setTextSize(26);
			nm.setSingleLine(true);
			t.addView(nm);
			TextView sb = new TextView(ctx);
			sb.setText(SUBS[i]);
			sb.setTextColor(TEXT_DIM);
			sb.setTextSize(14);
			sb.setSingleLine(true);
			t.addView(sb);
			bindTile(t, i);
			var lp = new LinearLayout.LayoutParams(dp(220), ViewGroup.LayoutParams.MATCH_PARENT);
			lp.setMargins(0, 0, dp(14), 0);
			strip.addView(t, lp);
		}
		hs.addView(strip, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));
		mid.addView(hs, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
		var ml = h(1);
		ml.setMargins(0, dp(12), 0, dp(12));
		root.addView(mid, ml);

		LinearLayout bottom = row(ctx);
		bottom.setPadding(0, 0, dp(16), 0);
		bottom.setGravity(Gravity.CENTER_VERTICAL);
		headerView = null;
		videoSlot = new FrameLayout(ctx);
		slotKeepsSpace = false;
		videoSlot.setVisibility(View.GONE);
		var vl = new LinearLayout.LayoutParams(dp(220), dp(124));
		vl.setMargins(0, 0, dp(12), 0);
		bottom.addView(videoSlot, vl);
		if (prefNowPlaying(ctx)) bottom.addView(nowPlayingCard(ctx, true, true), new LinearLayout.LayoutParams(0,
				ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
		root.addView(bottom, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
		return root;
	}

	private LinearLayout row(Context ctx) {
		LinearLayout l = new LinearLayout(ctx);
		l.setOrientation(LinearLayout.HORIZONTAL);
		return l;
	}

	private LinearLayout col(Context ctx) {
		LinearLayout l = new LinearLayout(ctx);
		l.setOrientation(LinearLayout.VERTICAL);
		return l;
	}

	private LinearLayout.LayoutParams w(float weight) {
		return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, weight);
	}

	private LinearLayout.LayoutParams h(float weight) {
		return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, weight);
	}

	/** Kutuyu kenar boşluğuyla sarar (kutular arası 10dp). */
	private View gap(View v) {
		FrameLayout f = new FrameLayout(v.getContext());
		int m = dp(5);
		f.setPadding(m, m, m, m);
		f.addView(v, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
				ViewGroup.LayoutParams.MATCH_PARENT));
		return f;
	}

	@Override
	public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
		super.onViewCreated(view, state);
		view.post(() -> {
			if (getContext() == null) return;
			MainActivityDelegate a = MainActivityDelegate.get(getContext());
			synchronized (HOMES) {
				HOMES.put(a, new java.lang.ref.WeakReference<>(this));
			}
			Dock.install(a);
			if (a.isCarActivity()) seyirWarmMaps(a);
		});
	}

	private void setGps(String text, int dotColor) {
		if (gps == null) return;
		var s = new android.text.SpannableString("●  " + text);
		s.setSpan(new android.text.style.ForegroundColorSpan(dotColor), 0, 1, 0);
		gps.setTextColor(TEXT_DIM);
		gps.setText(s);
	}

	private View roundIconButton(Context ctx, int icon, int size) {
		ImageView b = new ImageView(ctx);
		b.setImageDrawable(new LineIcon(icon, TEXT_DIM, dp(2)));
		int p = size * 27 / 100;
		b.setPadding(p, p, p, p);
		GradientDrawable bg = new GradientDrawable();
		bg.setShape(GradientDrawable.OVAL);
		bg.setColor(CARD);
		bg.setStroke(dp(1), CARD_STROKE);
		b.setBackground(bg);
		b.setClickable(true);
		b.setFocusable(true);
		return b;
	}

	/**
	 * Telefon uygulamasını aç. Yansıtmada (araç ekranında telefon görüntüsü) Fermata'nın kendi
	 * başlatıcısı gibi açar; Android 14+ arka plandan açma engeline takılmasın diye izinli yoldan dener.
	 */
	static void launchPhoneApp(Context ctx, String pkg, String cls, String label) {
		Context app = ctx.getApplicationContext();
		Intent li = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
				.setClassName(pkg, cls)
				.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
		int mode = 0;
		try {
			mode = me.aap.fermata.FermataApplication.get().getMirroringMode();
		} catch (Throwable ignore) {
		}
		if (mode != 0) li.putExtra("fermata.mirror.mode", mode);
		Toast.makeText(app, "Açılıyor: " + label, Toast.LENGTH_SHORT).show();
		boolean ok = false;
		if (android.os.Build.VERSION.SDK_INT >= 34) {
			try {
				var pi = android.app.PendingIntent.getActivity(app, pkg.hashCode(), li,
						android.app.PendingIntent.FLAG_IMMUTABLE | android.app.PendingIntent.FLAG_UPDATE_CURRENT);
				var opts = android.app.ActivityOptions.makeBasic();
				opts.setPendingIntentBackgroundActivityStartMode(
						android.app.ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED);
				pi.send(app, 0, null, null, null, null, opts.toBundle());
				ok = true;
			} catch (Throwable ignore) {
			}
		}
		if (!ok) {
			try {
				// Etkin ekrandan (Activity) açmak arka plan engeline takılmaz
				ctx.startActivity(li);
				ok = true;
			} catch (Throwable ex) {
				try {
					app.startActivity(li);
					ok = true;
				} catch (Throwable ignore) {
				}
			}
		}
		if (!ok) Toast.makeText(app, label + " açılamadı", Toast.LENGTH_LONG).show();
		if (mode != 0) {
			try {
				Class.forName("me.aap.fermata.auto.MirrorDisplay").getMethod("disableAccelRotation").invoke(null);
			} catch (Throwable ignore) {
			}
		}
	}

	/**
	 * Uygulamalar kartı. Telefonda ya da yansıtma (Seyir Uygulamalar) içindeyken: seçili uygulamalar.
	 * Android Auto'daki normal Seyir ekranındayken: yansıtma ekranına ("Seyir Uygulamalar (Tam ekran)")
	 * geçmeyi dener; Android Auto izin vermezse nasıl açılacağını gösterir.
	 */
	static void openPhoneApps(MainActivityDelegate a) {
		boolean mirror = false;
		try {
			mirror = me.aap.fermata.FermataApplication.get().isMirroringMode();
		} catch (Throwable ignore) {
		}
		if (!a.isCarActivity() || mirror || VdScreen.available()) {
			// Shizuku varsa yansıtmaya geçme: uygulamalar Seyir'in araç ekranında, arka ekranda açılır
			AppsPanel.show(a);
			return;
		}
		Object ca = a.getAppActivity();
		String pkg = a.getContext().getPackageName();
		for (String cls : new String[]{"me.aap.fermata.auto.MirrorService", "me.aap.fermata.auto.MirrorActivity"}) {
			try {
				Intent i = new Intent().setComponent(new android.content.ComponentName(pkg, cls));
				ca.getClass().getMethod("startCarActivity", Intent.class).invoke(ca, i);
				return;
			} catch (Throwable ignore) {
			}
		}
		try {
			new android.app.AlertDialog.Builder(a.getContext())
					.setTitle("Telefon uygulamaları")
					.setMessage("Android Auto ekranının alt çubuğundaki uygulama menüsünden "
							+ "\"Seyir Uygulamalar (Tam ekran)\" simgesine dokunun.\n\n"
							+ "Orada hem Seyir hem de telefonundaki uygulamalar araç ekranında açılır; "
							+ "bu kart da oradan seçtiğin uygulamaları doğrudan açar.")
					.setPositiveButton("Tamam", null)
					.show();
		} catch (Throwable ex) {
			Toast.makeText(a.getContext(), "Android Auto menüsünden \"Seyir Uygulamalar (Tam ekran)\" "
					+ "simgesini açın", Toast.LENGTH_LONG).show();
		}
	}

	private void open(int i, MainActivityDelegate a) {
		switch (i) {
			case 0 -> openAddon("tv", a);
			case 1 -> a.showFragment(R.id.folders_fragment);
			case 2 -> openYoutubeHome(a);
			case 3 -> openWeb("https://www.google.com", a);
			case 4 -> a.showFragment(R.id.favorites_fragment);
			case 5 -> a.showFragment(R.id.playlists_fragment);
			case 6 -> openAssistant(a);
			case 8 -> openPhoneApps(a);
			case 9 -> a.showFragment(R.id.folders_fragment);
			case 10 -> {
				// Telefonda: YouTube Müzik uygulamasının kendisi açılır (şarkı seçmek için);
				// araçta: Seyir'in büyük müzik ekranı (uygulama arkada çalar)
				// Araçta: YouTube Müzik'in kendi sayfası Seyir'in içinde (şarkı seçince sürüş ekranı)
				if (MusicApp.enabled(a) && !a.isCarActivity()) MusicApp.openApp(a);
				else openWeb("https://music.youtube.com", a);
			}
			case 11 -> {
				if (SeyirMap.enabled(a)) SeyirMap.show(a, null);
				else if (!seyirCarMaps(a)) openWeb("https://www.google.com/maps", a);
			}
			case 12 -> Fuel.show(a);
			case 13 -> Park.show(a);
			case 14 -> Phone.show(a);
			case 15 -> MsgScreen.show(a);
			default -> a.showFragment(R.id.settings_fragment);
		}
	}

	/**
	 * Asistan kartı: telefonda adı ya da paketi "jarvis" içeren bir uygulama varsa onu açar.
	 * Yoksa (veya araç ekranında, ayna modu kapalıyken) Seyir'in kendi sesli asistanı açılır.
	 */
	private void openAssistant(MainActivityDelegate a) {
		// Jarvis yerine Seyir'in kendi sesli asistanı (telefonda da araç ekranında da)
		SeyirAi.voice(a);
	}

	@SuppressWarnings("unused")
	private void openJarvisOld(MainActivityDelegate a) {
		Context ctx = requireContext();
		PackageManager pm = ctx.getPackageManager();
		if (a.isCarActivity() && !me.aap.fermata.FermataApplication.get().isMirroringMode()) {
			// Araç ekranı: Jarvis arka planda hazırsa onu dinlet (ses araçtan gelir), yoksa Seyir asistanı
			try {
				Intent li = new Intent("tr.seyir.jarvis.action.LISTEN").setPackage("tr.seyir.jarvis");
				if (pm.resolveService(li, 0) != null) {
					// Jarvis arka planda kapanmış olsa da uyansın (startService arka plandaki servisi başlatamıyordu)
					if (android.os.Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(li);
					else ctx.startService(li);
					Toast.makeText(ctx, "Jarvis dinliyor…", Toast.LENGTH_SHORT).show();
					return;
				}
			} catch (Exception ignore) {
				Toast.makeText(ctx, "Jarvis'i telefonda bir kez açın", Toast.LENGTH_SHORT).show();
			}
			a.startVoiceAssistant();
			return;
		}
		Intent q = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
		try {
			for (ResolveInfo ri : pm.queryIntentActivities(q, 0)) {
				String pkg = ri.activityInfo.packageName;
				if (pkg.equals(ctx.getPackageName())) continue;
				String label = String.valueOf(ri.loadLabel(pm)).toLowerCase(java.util.Locale.ROOT);
				if (!label.contains("jarvis") && !pkg.toLowerCase(java.util.Locale.ROOT).contains("jarvis"))
					continue;
				Intent li = new Intent("tr.seyir.jarvis.action.LISTEN")
						.setClassName(pkg, ri.activityInfo.name)
						.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
				ctx.startActivity(li);
				return;
			}
		} catch (Exception ignore) {
		}
		Toast.makeText(ctx, "Jarvis yüklü değil, Seyir asistanı açılıyor", Toast.LENGTH_SHORT).show();
		a.startVoiceAssistant();
	}

	private static final String YT_HOME = "https://m.youtube.com";

	/**
	 * YouTube kartı: her açılışta YouTube'un ana sayfası gelsin, en son izlenen videoda kalmasın.
	 * Fragment yeni oluşursa Fermata son videoyu kendisi açmaya çalışır; kısa bir süre sonra
	 * sayfa hâlâ ana sayfa değilse yeniden ana sayfaya alınır.
	 */
	private void openYoutubeHome(MainActivityDelegate a) {
		int id = R.id.youtube_fragment;
		if (!AddonManager.get().hasAddon(id)) {
			Toast.makeText(requireContext(), "youtube eklentisi bulunamadı", Toast.LENGTH_SHORT).show();
			return;
		}
		// Zaten YouTube ana sayfasındaysa yeniden yükleme, anında aç
		android.webkit.WebView ywv = webViewOf(a, id);
		if (ywv != null) fastWeb(ywv);
		if ((ywv != null) && isYoutubeHome(ywv.getUrl())) {
			ywv.animate().cancel();
			ywv.setAlpha(1f);
			a.showFragment(id);
			return;
		}
		if (ywv != null) hideUntilLoaded(ywv, YT_HOME);
		a.showFragment(id, YT_HOME);
		android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper());
		for (long delay : new long[]{700}) {
			h.postDelayed(() -> {
				ActivityFragment f = a.getActiveFragment();
				if ((f == null) || (f.getFragmentId() != id)) return;
				String url = null;
				try {
					Object u = f.getClass().getMethod("getUrl").invoke(f);
					if (u != null) url = u.toString();
				} catch (Exception ignore) {
				}
				if ((url != null) && isYoutubeHome(url)) return;
				f.setInput(YT_HOME);
			}, delay);
		}
	}

	/** Fermata'nın zaten oluşturduğu bir sayfadaki WebView (yoksa null). */
	static android.webkit.WebView webViewOf(MainActivityDelegate a, int fid) {
		try {
			for (androidx.fragment.app.Fragment fr : a.getSupportFragmentManager().getFragments()) {
				if ((fr instanceof ActivityFragment af) && (af.getFragmentId() == fid)) {
					View v = findWebViewIn(af.getView());
					if (v instanceof android.webkit.WebView wv) return wv;
				}
			}
		} catch (Exception ignore) {
		}
		return null;
	}

	private static View findWebViewIn(View v) {
		if (v == null) return null;
		if (v instanceof android.webkit.WebView) return v;
		if (v instanceof ViewGroup g) {
			for (int i = 0, n = g.getChildCount(); i < n; i++) {
				View r = findWebViewIn(g.getChildAt(i));
				if (r != null) return r;
			}
		}
		return null;
	}

	/** Site anahtarı: www./m. olmadan alan adı; Google Haritalar ayrı sayılır. */
	static String siteKey(String url) {
		if (url == null) return "";
		try {
			android.net.Uri u = android.net.Uri.parse(url);
			String h = u.getHost();
			if (h == null) return "";
			h = h.toLowerCase(java.util.Locale.ROOT).replaceFirst("^(www|m)\\.", "");
			String path = u.getPath();
			if ((path != null) && path.startsWith("/maps")) h += "/maps";
			return h;
		} catch (Exception ex) {
			return "";
		}
	}

	/**
	 * WebView'i saydam yapar (çizmeye devam eder), yeni sayfa yeterince yüklenince kısa bir
	 * geçişle gösterir. En geç 3 sn sonra her durumda görünür.
	 */
	/** Gizliyken de sayfayı hazır çizsin, önbelleği kullansın: ekrana gelişi hızlansın. */
	static void fastWeb(android.webkit.WebView wv) {
		try {
			var st = wv.getSettings();
			st.setOffscreenPreRaster(true);
			st.setCacheMode(android.webkit.WebSettings.LOAD_DEFAULT);
		} catch (Throwable ignore) {
		}
	}

	static void hideUntilLoaded(android.webkit.WebView wv, String target) {
		String key = siteKey(target);
		long t0 = SystemClock.uptimeMillis();
		wv.animate().cancel();
		wv.setAlpha(0f);
		Runnable[] r = new Runnable[1];
		boolean[] loading = {false};
		r[0] = () -> {
			long el = SystemClock.uptimeMillis() - t0;
			int pr = wv.getProgress();
			if (pr < 100) loading[0] = true;
			// Eski sayfanın %100'ü yeni sayfa sanılmasın: önce yüklemenin başladığını gör
			boolean ready = (el >= 150) && key.equals(siteKey(wv.getUrl()))
					&& ((loading[0] && (pr >= 45)) || ((el >= 800) && (pr >= 100)));
			if (ready || (el >= 1500)) wv.animate().alpha(1f).setDuration(90).start();
			else wv.postDelayed(r[0], 50);
		};
		wv.postDelayed(r[0], 50);
	}

	private static boolean isYoutubeHome(String url) {
		try {
			android.net.Uri u = android.net.Uri.parse(url);
			String host = u.getHost();
			String path = u.getPath();
			return (host != null) && host.endsWith("youtube.com") &&
					((path == null) || path.isEmpty() || path.equals("/"));
		} catch (Exception ex) {
			return false;
		}
	}

	/** Adresi Seyir'in kendi tarayıcısında açar (araç ekranında da görünür). */
	private void openWeb(String url, MainActivityDelegate a) {
		for (FermataAddon ad : AddonManager.get().getAddons()) {
			if (ad instanceof FermataFragmentAddon f &&
					ad.getClass().getSimpleName().equals("WebBrowserAddon")) {
				int fid = f.getFragmentId();
				android.webkit.WebView wv = webViewOf(a, fid);
				// Aynı site zaten açıksa (ör. çalan YT Müzik) yeniden yükleme: anında aç
				if ((wv != null) && siteKey(url).equals(siteKey(wv.getUrl()))) {
					wv.animate().cancel();
					wv.setAlpha(1f);
					a.showFragment(fid);
					return;
				}
				// Başka siteye geçerken eski sayfa 1-1,5 sn görünmesin: yeni sayfa gelene dek gizli
				if (wv != null) hideUntilLoaded(wv, url);
				a.showFragment(fid, url);
				return;
			}
		}
		Toast.makeText(requireContext(), "Web eklentisi bulunamadı", Toast.LENGTH_SHORT).show();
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
	/** YouTube ve YouTube Müzik / Haritalar gibi web ekranları. */
	static boolean isYoutube(ActivityFragment f) {
		if (f == null) return false;
		String n = f.getClass().getSimpleName();
		return n.contains("Youtube") || n.contains("YouTube");
	}

	static boolean isWeb(ActivityFragment f) {
		if (f == null) return false;
		String n = f.getClass().getSimpleName();
		return isYoutube(f) || n.contains("WebBrowser") || n.contains("Web");
	}

	/** Fermata'nın asistanı dinlemeye başlıyor: "Hey Seyir" dinlemesi bir süre beklesin. */
	public static void seyirVoiceStarting() {
		try {
			SeyirAi.Wake.pauseFor(10000);
		} catch (Throwable ignore) {
		}
	}

	/** Fermata ses odağı: "Hey Seyir" arkada dinlerken kısa odak kaybında sesi kesme. */
	public static boolean seyirIgnoreFocusLoss() {
		try {
			return SeyirAi.ignoreFocusLoss();
		} catch (Throwable ex) {
			return false;
		}
	}

	public static boolean seyirBack(MainActivityDelegate a) {
		if (a.getActiveMenu() != null) return false;
		if (HomeEditor.hide(a)) return true;
		if (Perms.hide(a)) return true;
		if (SeyirMap.back(a)) return true;
		if (MusicApp.hide(a)) return true;
		if (VdScreen.hide(a)) return true;
		if (AppsPanel.back(a)) return true;
		if (MsgScreen.hide(a)) return true;
		if (Phone.hide(a)) return true;
		ActivityFragment f = a.getActiveFragment();
		if (f == null) return false;
		if (f instanceof HomeFragment) {
			Dock.exit(a);
			return true;
		}
		if (isYoutube(f) || Dock.isYtMusic(a, f)) {
			// YouTube / YT Müzik'te Geri: çalanı kapatıp ana sayfaya dön (Ana sayfa düğmesi kapatmaz)
			Dock.closeWebAndHome(a, f);
			return true;
		}
		if (a.isVideoMode()) {
			// Video/radyo açıkken: önce listede bir üst seviyeye çık,
			// en üstteysen TV / radyoyu kapatıp ana sayfaya dön (Ana sayfa düğmesi kapatmaz).
			ToolBarView tb = a.getToolBar();
			if ((tb != null) && tb.onBackPressed()) return true;
			if (f.onBackPressed()) return true;
			Dock.stopAndHome(a);
			return true;
		}
		Dock.back(a);
		return true;
	}

	// ---- GPS hız ----
	@Override
	public void onStart() {
		super.onStart();
		try {
			MainActivityDelegate ma = MainActivityDelegate.get(requireContext());
			if (ma.isCarActivity()) seyirWarmMaps(ma); // her araç bağlantısında Haritalar'ı hazırla
			try {
				SeyirAi.greetOnce(ma);
			} catch (Throwable ex) {
				Guard.log("selam", ex);
			}
			try {
				SeyirAi.Wake.ensure(ma);
			} catch (Throwable ex) { // hata olursa görünsün (sessizce dinlememek yerine)
				Guard.log("uyandirma", ex);
				Toast.makeText(ma.getContext().getApplicationContext(), "Jarvis uyandırma hatası: " + ex, Toast.LENGTH_LONG).show();
			}
		} catch (Exception ignore) {
		}
		startGps();
		if (container != null) {
			container.removeCallbacks(npTicker);
			container.post(npTicker);
		}
	}

	@Override
	public void onStop() {
		super.onStop();
		SeyirAi.Wake.stop();
		if (container != null) container.removeCallbacks(npTicker);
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
		if (code == 77 && res.length > 0 && res[0] == PackageManager.PERMISSION_GRANTED) {
			startGps();
			Extra.startGps(requireContext());
		}
	}

	@Override
	public void onLocationChanged(@NonNull Location l) {
		float kmh = l.hasSpeed() ? l.getSpeed() * 3.6f : 0f;
		if (speed != null) {
			speed.setText(String.valueOf(Math.round(kmh)));
			speed.setTextColor(Extra.overLimit(kmh) ? 0xFFFF5252 : (cockpit() ? TEXT : AMBER));
		}
		if (gauge != null) gauge.setSpeed(kmh);
		if ((compass != null) && l.hasBearing() && (kmh > 3)) compass.setText(dirName(l.getBearing()));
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
	// ---- Donma / çökme koruması ve raporu ----
	static final class Guard {
		private static boolean installed;
		private static java.io.File dir;
		private static volatile long pong;
		private static final android.os.Handler MAIN = new android.os.Handler(android.os.Looper.getMainLooper());

		static void install(MainActivityDelegate a) {
			Context ctx = a.getContext();
			if (!installed) {
				installed = true;
				dir = ctx.getApplicationContext().getFilesDir();
				Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
				Thread.setDefaultUncaughtExceptionHandler((th, ex) -> {
					boolean main = th == android.os.Looper.getMainLooper().getThread();
					save(main ? "ÇÖKME" : "Arka plan hatası (uygulama kapanmadı)", th.getName(), ex.getStackTrace(), ex, main);
					// Arka plandaki bir iş (radyo kontrolü, kayıt, hava durumu...) hata verirse
					// tüm uygulama kapanmasın; yalnız ana iş parçacığı hatası uygulamayı kapatır.
					if (main && (prev != null)) prev.uncaughtException(th, ex);
				});
				watchdog();
			}
			showPending(a);
		}

		/** Ana iş parçacığı 6 sn yanıt vermezse (donma) o anki yerini kaydeder. */
		private static void watchdog() {
			Thread w = new Thread(() -> {
				boolean reported = false;
				while (true) {
					long ping = SystemClock.uptimeMillis();
					MAIN.post(() -> pong = SystemClock.uptimeMillis());
					try {
						Thread.sleep(6000);
					} catch (InterruptedException ie) {
						return;
					}
					if (pong < ping) {
						if (!reported) {
							reported = true;
							Thread mt = android.os.Looper.getMainLooper().getThread();
							save("DONMA (6 sn+ yanıt yok)", mt.getName(), mt.getStackTrace(), null, true);
						}
					} else {
						reported = false;
					}
				}
			}, "SeyirWatchdog");
			w.setDaemon(true);
			w.start();
		}

		static void log(String where, Throwable ex) {
			save("Yakalanan hata: " + where + " (uygulama kapanmadı)", Thread.currentThread().getName(),
					ex.getStackTrace(), ex, false);
		}

		private static synchronized void save(String kind, String thread, StackTraceElement[] st,
				Throwable ex, boolean show) {
			try {
				if (dir == null) return;
				StringBuilder b = new StringBuilder();
				b.append("=== ").append(kind).append(" ===\n");
				b.append(new java.text.SimpleDateFormat("dd.MM.yyyy HH:mm:ss", java.util.Locale.US)
						.format(new java.util.Date())).append("  sürüm ")
						.append(me.aap.fermata.BuildConfig.VERSION_NAME)
						.append("  Android ").append(android.os.Build.VERSION.RELEASE)
						.append("  ").append(android.os.Build.MODEL).append('\n');
				b.append("İş parçacığı: ").append(thread).append('\n');
				if (ex != null) {
					java.io.StringWriter sw = new java.io.StringWriter();
					ex.printStackTrace(new java.io.PrintWriter(sw));
					String t = sw.toString();
					b.append(t.length() > 6000 ? t.substring(0, 6000) : t);
				} else if (st != null) {
					for (int i = 0; (i < st.length) && (i < 40); i++) b.append("  at ").append(st[i]).append('\n');
				}
				b.append('\n');
				java.io.File f = new java.io.File(dir, "seyir_rapor.txt");
				String old = "";
				if (f.exists()) {
					byte[] all = java.nio.file.Files.readAllBytes(f.toPath());
					old = new String(all, java.nio.charset.StandardCharsets.UTF_8);
					if (old.length() > 30000) old = old.substring(old.length() - 30000);
				}
				java.nio.file.Files.write(f.toPath(), (old + b).getBytes(java.nio.charset.StandardCharsets.UTF_8));
				if (show) new java.io.File(dir, "seyir_rapor_goster").createNewFile();
			} catch (Throwable ignore) {
			}
		}

		/** Son açılışta çökme / donma olduysa raporu gösterir, kopyalanabilsin. */
		private static void showPending(MainActivityDelegate a) {
			try {
				java.io.File flag = new java.io.File(dir, "seyir_rapor_goster");
				java.io.File f = new java.io.File(dir, "seyir_rapor.txt");
				if (!flag.exists() || !f.exists()) return;
				flag.delete();
				String txt = new String(java.nio.file.Files.readAllBytes(f.toPath()),
						java.nio.charset.StandardCharsets.UTF_8);
				if (txt.length() > 12000) txt = txt.substring(txt.length() - 12000);
				String rep = txt;
				Context ctx = a.getContext();
				TextView tv = new TextView(ctx);
				tv.setText(rep);
				tv.setTextIsSelectable(true);
				tv.setTextSize(11);
				tv.setTextColor(0xFFE6E6E8);
				int p = (int) (16 * ctx.getResources().getDisplayMetrics().density);
				tv.setPadding(p, p, p, p);
				android.widget.ScrollView sv = new android.widget.ScrollView(ctx);
				sv.addView(tv);
				new android.app.AlertDialog.Builder(ctx, android.R.style.Theme_DeviceDefault_Dialog_Alert)
						.setTitle("Seyir son açılışta dondu / kapandı")
						.setView(sv)
						.setPositiveButton("Kopyala", (dlg, w) -> {
							var cm = (android.content.ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
							if (cm != null) cm.setPrimaryClip(android.content.ClipData.newPlainText("Seyir rapor", rep));
							Toast.makeText(ctx, "Rapor kopyalandı", Toast.LENGTH_SHORT).show();
						})
						.setNeutralButton("Temizle", (dlg, w) -> f.delete())
						.setNegativeButton("Kapat", null)
						.show();
			} catch (Throwable ignore) {
			}
		}
	}

	// =====================================================================================
	// Seyir Harita: Seyir'in kendi haritası (OpenStreetMap). Telefonda Google Haritalar'ı açmaya
	// gerek kalmadan arama, rota ve sesli yönlendirme. Sayfa: assets/seyir/harita.html
	// =====================================================================================
	static final class SeyirMap {
		private static final String TAG = "seyir_map";
		private static android.webkit.WebView web;
		private static FrameLayout root;
		private static MainActivityDelegate act;
		private static boolean navOn;
		private static android.location.LocationListener locL;
		private static android.speech.tts.TextToSpeech tts;
		private static boolean ttsOk;
		private static String pendingSpeak;

		static boolean enabled(MainActivityDelegate a) {
			try {
				return a.getPrefs().getBooleanPref(Drive.SEYIR_MAP);
			} catch (Throwable ex) {
				return false;
			}
		}

		static boolean visible(MainActivityDelegate a) {
			ViewGroup c = a.findViewById(android.R.id.content);
			return (c != null) && (c.findViewWithTag(TAG) != null);
		}

		@android.annotation.SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
		static void show(MainActivityDelegate a, String dest) {
			try {
				ViewGroup c = a.findViewById(android.R.id.content);
				if (!(c instanceof FrameLayout fl)) return;
				Context ctx = a.getContext();
				float d = ctx.getResources().getDisplayMetrics().density;
				act = a;
				// Araç ve telefon ayrı ekranlar: başka ekrana geçildiyse haritayı yeniden kur
				if ((web != null) && (web.getContext() != ctx)) destroy();
				if (web == null) {
					web = new android.webkit.WebView(ctx);
					var st = web.getSettings();
					st.setJavaScriptEnabled(true);
					st.setDomStorageEnabled(true);
					st.setAllowFileAccess(true);
					st.setMediaPlaybackRequiresUserGesture(false);
					web.setBackgroundColor(0xFF111216);
					web.addJavascriptInterface(new Bridge(), "Seyir");
					OffMap.init(ctx);
					web.setWebViewClient(new android.webkit.WebViewClient() {
						@Override
						public void onPageFinished(android.webkit.WebView v, String url) {
							pushLast(v.getContext());
						}

						// İnternetsiz harita: karolar, yazı tipleri, harita kütüphanesi diskte saklanır
						@Override
						public android.webkit.WebResourceResponse shouldInterceptRequest(android.webkit.WebView v,
								android.webkit.WebResourceRequest r) {
							return OffMap.intercept(r);
						}
					});
					// https kökenli yükle: harita karo sunucuları geçerli bir kaynak (Referer) istiyor
					String html;
					try (java.io.InputStream in = ctx.getAssets().open("seyir/harita.html")) {
						var bo = new java.io.ByteArrayOutputStream();
						byte[] buf = new byte[8192];
						for (int n; (n = in.read(buf)) > 0; ) bo.write(buf, 0, n);
						html = bo.toString("UTF-8");
					}
					web.loadDataWithBaseURL("https://seyir.app/harita/", html, "text/html", "utf-8", null);
					root = new FrameLayout(ctx);
					root.setTag(TAG);
					root.setClickable(true);
					root.setKeepScreenOn(true);
					root.setBackgroundColor(0xFF111216);
					root.addView(web, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
							ViewGroup.LayoutParams.MATCH_PARENT));
				}
				root.setElevation(60 * d);
				if (root.getParent() instanceof ViewGroup g && g != fl) g.removeView(root);
				if (root.getParent() == null) fl.addView(root, new FrameLayout.LayoutParams(
						ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
				root.bringToFront();
				SidePanel.fit(a, false);
				web.onResume();
				startLoc(ctx.getApplicationContext());
				if ((dest != null) && !dest.trim().isEmpty()) {
					String js = "seyirGo(" + org.json.JSONObject.quote(dest.trim()) + ")";
					// Sayfa daha yüklenmediyse biraz bekle
					web.postDelayed(() -> {
						if (web != null) web.evaluateJavascript("(typeof seyirGo==='function')", r -> {
							if ("true".equals(r)) web.evaluateJavascript(js, null);
							else if (web != null) web.postDelayed(() -> {
								if (web != null) web.evaluateJavascript(js, null);
							}, 2500);
						});
					}, 400);
				}
			} catch (Throwable ex) {
				Guard.log("seyir-harita", ex);
			}
		}

		// ---- Bölünmüş ekran: harita sağ yarıda, Seyir sol yarıda (sürücü tarafı) ----
		private static boolean split;
		private static View.OnLayoutChangeListener splitL;

		private static View seyirMain(ViewGroup fl) {
			for (int i = 0; i < fl.getChildCount(); i++) {
				View v = fl.getChildAt(i);
				if (v != root) return v; // etkinliğin kendi ekranı ilk eklenen
			}
			return null;
		}

		static void setSplit(boolean on) {
			if ((root == null) || !(root.getParent() instanceof FrameLayout fl)) on = false;
			split = on;
			if (root == null) return;
			ViewGroup p = (ViewGroup) root.getParent();
			if (p == null) return;
			View main = seyirMain(p);
			if (splitL != null) {
				p.removeOnLayoutChangeListener(splitL);
				splitL = null;
			}
			if (on) {
				Runnable apply = () -> {
					int w = p.getWidth() / 2;
					if (w <= 0) return;
					var rl = (FrameLayout.LayoutParams) root.getLayoutParams();
					if ((rl.width != w) || (rl.gravity != Gravity.END)) {
						rl.width = w;
						rl.gravity = Gravity.END;
						root.setLayoutParams(rl);
					}
					if ((main != null) && (main.getLayoutParams() instanceof ViewGroup.MarginLayoutParams ml)
							&& (ml.rightMargin != w)) {
						ml.rightMargin = w;
						main.setLayoutParams(ml);
					}
				};
				apply.run();
				splitL = (v, l, t, r, b, ol, ot, or, ob) -> {
					if ((r - l) != (or - ol)) v.post(apply);
				};
				p.addOnLayoutChangeListener(splitL);
			} else {
				var rl = (FrameLayout.LayoutParams) root.getLayoutParams();
				rl.width = ViewGroup.LayoutParams.MATCH_PARENT;
				rl.gravity = Gravity.NO_GRAVITY;
				root.setLayoutParams(rl);
				if ((main != null) && (main.getLayoutParams() instanceof ViewGroup.MarginLayoutParams ml)) {
					ml.rightMargin = 0;
					main.setLayoutParams(ml);
				}
			}
			if (web != null) web.evaluateJavascript("window.seyirSplit&&seyirSplit(" + split + ")", null);
		}

		/** Sayfa hazır olunca bir komut çalıştırır (ör. yakındaki benzinlikleri listele). */
		static void whenReady(String js) {
			if (web == null) return;
			web.postDelayed(() -> {
				if (web != null) web.evaluateJavascript("(typeof seyirNearby==='function')", r -> {
					if ("true".equals(r)) web.evaluateJavascript(js, null);
					else if (web != null) web.postDelayed(() -> {
						if (web != null) web.evaluateJavascript(js, null);
					}, 2500);
				});
			}, 400);
		}

		static void hideForHome(MainActivityDelegate a) {
			if (!split) hide(a);
		}

		/** Haritayı gizler; navigasyon sürüyorsa arkada sesli yönlendirmeye devam eder. */
		static boolean hide(MainActivityDelegate a) {
			if ((root == null) || !(root.getParent() instanceof ViewGroup g)) return false;
			if (split) setSplit(false);
			g.removeView(root);
			if (!navOn) {
				stopLoc(a.getContext().getApplicationContext());
				if (web != null) web.onPause();
			}
			return true;
		}

		/** Donanım Geri tuşu: önce haritanın kendi içinde (arama / rota önizleme), sonra kapat. */
		static boolean back(MainActivityDelegate a) {
			if ((root == null) || (root.getParent() == null) || (web == null)) return false;
			if (split) return false; // bölünmüş ekranda Geri, Seyir tarafında çalışsın
			web.evaluateJavascript("seyirBackKey()", r -> {
				if (!"true".equals(r)) hide(a);
			});
			return true;
		}

		private static void destroy() {
			try {
				if ((root != null) && (root.getParent() instanceof ViewGroup g)) g.removeView(root);
				if (web != null) {
					web.stopLoading();
					web.destroy();
				}
			} catch (Throwable ignore) {
			}
			web = null;
			root = null;
		}

		// ---- Konum: GPS her saniye, ağ konumu yedek ----
		private static long lastGpsAt;

		@SuppressWarnings("MissingPermission")
		private static void startLoc(Context app) {
			if (locL != null) return;
			var lm = (android.location.LocationManager) app.getSystemService(Context.LOCATION_SERVICE);
			if (lm == null) return;
			locL = new android.location.LocationListener() {
				@Override
				public void onLocationChanged(@NonNull android.location.Location l) {
					push(l);
				}

				@Override
				public void onStatusChanged(String p, int s, Bundle b) {
				}

				@Override
				public void onProviderEnabled(@NonNull String p) {
				}

				@Override
				public void onProviderDisabled(@NonNull String p) {
				}
			};
			try {
				lm.requestLocationUpdates(android.location.LocationManager.GPS_PROVIDER, 1000, 0, locL,
						android.os.Looper.getMainLooper());
			} catch (Throwable ignore) {
			}
			try {
				lm.requestLocationUpdates(android.location.LocationManager.NETWORK_PROVIDER, 4000, 0, locL,
						android.os.Looper.getMainLooper());
			} catch (Throwable ignore) {
			}
			if (android.os.Build.VERSION.SDK_INT >= 31) try {
				lm.requestLocationUpdates(android.location.LocationManager.FUSED_PROVIDER, 2000, 0, locL,
						android.os.Looper.getMainLooper());
			} catch (Throwable ignore) {
			}
			pushLast(app);
			MAPS_H.removeCallbacks(EXTRA_TICK);
			MAPS_H.postDelayed(EXTRA_TICK, 2000);
		}

		private static long lastPushAt;
		/** Konum gelmiyorsa Seyir'in ana sayfadaki GPS'inden (hız göstergesi) al. */
		private static final Runnable EXTRA_TICK = new Runnable() {
			@Override
			public void run() {
				if (locL == null) return;
				if ((SystemClock.elapsedRealtime() - lastPushAt > 3000) && !Double.isNaN(Extra.lat) && (web != null)) {
					web.evaluateJavascript(String.format(java.util.Locale.US,
							"window.seyirLoc&&seyirLoc(%.7f,%.7f,20,%.2f,%.1f,%b,true)", Extra.lat, Extra.lon,
							Extra.speedKmh / 3.6f, Float.isNaN(Extra.bearing) ? 0f : Extra.bearing,
							!Float.isNaN(Extra.bearing)), null);
				}
				MAPS_H.postDelayed(this, 2000);
			}
		};

		@SuppressWarnings("MissingPermission")
		private static void pushLast(Context ctx) {
			try {
				var lm = (android.location.LocationManager) ctx.getSystemService(Context.LOCATION_SERVICE);
				android.location.Location best = null;
				for (String pr : lm.getAllProviders()) {
					android.location.Location l = lm.getLastKnownLocation(pr);
					if ((l != null) && ((best == null) || (l.getTime() > best.getTime()))) best = l;
				}
				if (best != null) push(best);
			} catch (Throwable ignore) {
			}
		}

		private static void stopLoc(Context app) {
			if (locL == null) return;
			try {
				var lm = (android.location.LocationManager) app.getSystemService(Context.LOCATION_SERVICE);
				lm.removeUpdates(locL);
			} catch (Throwable ignore) {
			}
			locL = null;
			MAPS_H.removeCallbacks(EXTRA_TICK);
		}

		private static void push(android.location.Location l) {
			if (web == null) return;
			boolean gps = android.location.LocationManager.GPS_PROVIDER.equals(l.getProvider());
			if (gps) lastGpsAt = SystemClock.elapsedRealtime();
			lastPushAt = SystemClock.elapsedRealtime();
			String js = String.format(java.util.Locale.US, "seyirLoc&&seyirLoc(%.7f,%.7f,%.1f,%.2f,%.1f,%b,%b)",
					l.getLatitude(), l.getLongitude(), l.getAccuracy(), l.hasSpeed() ? l.getSpeed() : 0f,
					l.hasBearing() ? l.getBearing() : 0f, l.hasBearing(), gps);
			web.evaluateJavascript("window." + js, null);
		}

		// ---- Sesli yönlendirme (navigasyon sesi: araçta müzik kısılır) ----
		private static void speak(String text) {
			Context app = me.aap.fermata.FermataApplication.get();
			if (tts == null) {
				pendingSpeak = text;
				tts = new android.speech.tts.TextToSpeech(app, st -> {
					if (st != android.speech.tts.TextToSpeech.SUCCESS) return;
					ttsOk = true;
					try {
						tts.setLanguage(new java.util.Locale("tr", "TR"));
						tts.setAudioAttributes(new android.media.AudioAttributes.Builder()
								.setUsage(android.media.AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
								.setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH).build());
					} catch (Throwable ignore) {
					}
					if (pendingSpeak != null) tts.speak(pendingSpeak, android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, "seyir_nav");
					pendingSpeak = null;
				});
				return;
			}
			if (!ttsOk) {
				pendingSpeak = text;
				return;
			}
			tts.speak(text, android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, "seyir_nav");
		}

		private static void typed(String text, boolean done) {
			if (web == null) return;
			web.evaluateJavascript("window.seyirTyped&&seyirTyped(" + org.json.JSONObject.quote(text) + "," + done + ")", null);
		}

		private static final class Input implements android.text.TextWatcher, android.widget.TextView.OnEditorActionListener {
			@Override
			public void beforeTextChanged(CharSequence s, int st, int c, int a) {
			}

			@Override
			public void onTextChanged(CharSequence s, int st, int b, int c) {
			}

			@Override
			public void afterTextChanged(android.text.Editable e) {
				typed(e.toString(), false);
			}

			@Override
			public boolean onEditorAction(android.widget.TextView v, int id, android.view.KeyEvent ev) {
				typed(v.getText().toString(), true);
				MainActivityDelegate a = act;
				if ((a != null) && (a.getAppActivity() != null)) a.getAppActivity().stopInput();
				return true;
			}
		}

		private static void startInput(String cur) {
			MainActivityDelegate a = act;
			if ((a == null) || (a.getAppActivity() == null)) return;
			try {
				Input w = new Input();
				android.widget.EditText et = a.getAppActivity().startInput(w);
				if (et != null) {
					et.setOnEditorActionListener(w);
					if ((cur != null) && !cur.isEmpty() && !cur.contentEquals(et.getText())) et.setText(cur);
				}
			} catch (Throwable ex) {
				Guard.log("harita-yazi", ex);
			}
		}

		/**
		 * İnternetsiz harita deposu. Görülen her karo kaydedilir; "Çevremi indir" ile bölge önceden indirilir.
		 * İnternet yokken harita buradan açılır (rota hesabı ve arama yine internet ister).
		 */
		static final class OffMap {
			private static java.io.File dir;
			static volatile boolean cancel;
			static volatile boolean running;

			static void init(Context ctx) {
				if (dir == null) {
					dir = new java.io.File(ctx.getApplicationContext().getFilesDir(), "harita_depo");
					//noinspection ResultOfMethodCallIgnored
					dir.mkdirs();
				}
			}

			private static boolean ours(String host) {
				return (host != null) && (host.endsWith("openfreemap.org") || host.equals("cdn.jsdelivr.net"));
			}

			private static java.io.File file(String url) {
				try {
					var md = java.security.MessageDigest.getInstance("SHA-1");
					byte[] h = md.digest(url.getBytes(java.nio.charset.StandardCharsets.UTF_8));
					StringBuilder b = new StringBuilder();
					for (byte x : h) b.append(String.format("%02x", x));
					return new java.io.File(dir, b.toString());
				} catch (Exception ex) {
					return new java.io.File(dir, Integer.toHexString(url.hashCode()));
				}
			}

			private static String mime(String path) {
				if (path.endsWith(".pbf") || path.endsWith(".mvt")) return "application/x-protobuf";
				if (path.endsWith(".png")) return "image/png";
				if (path.endsWith(".js")) return "application/javascript";
				if (path.endsWith(".css")) return "text/css";
				return "application/json";
			}

			/** Değişebilen dosyalar (stil, karo listesi): önce internet, olmazsa depo. Karolar: önce depo. */
			private static boolean netFirst(String path) {
				return !(path.endsWith(".pbf") || path.endsWith(".mvt") || path.endsWith(".png") || path.endsWith(".js")
						|| path.endsWith(".css"));
			}

			static android.webkit.WebResourceResponse intercept(android.webkit.WebResourceRequest r) {
				try {
					if ((dir == null) || !"GET".equalsIgnoreCase(r.getMethod())) return null;
					var u = r.getUrl();
					if (!ours(u.getHost())) return null;
					String url = u.toString(), path = u.getPath() == null ? "" : u.getPath();
					java.io.File f = file(url);
					byte[] data = null;
					if (netFirst(path) || !f.exists()) {
						data = download(url, netFirst(path) ? 5000 : 12000);
						if (data != null) save(f, data);
					}
					if ((data == null) && f.exists()) data = read(f);
					if (data == null) return null;
					var hd = new java.util.HashMap<String, String>();
					hd.put("Access-Control-Allow-Origin", "*");
					hd.put("Cache-Control", "max-age=86400");
					return new android.webkit.WebResourceResponse(mime(path), null, 200, "OK", hd,
							new java.io.ByteArrayInputStream(data));
				} catch (Throwable ex) {
					return null;
				}
			}

			static byte[] download(String url, int timeout) {
				java.net.HttpURLConnection c = null;
				try {
					c = (java.net.HttpURLConnection) new java.net.URL(url).openConnection();
					c.setConnectTimeout(timeout);
					c.setReadTimeout(timeout * 2);
					c.setRequestProperty("Referer", "https://seyir.app/harita/");
					c.setRequestProperty("User-Agent", "SeyirAuto/1.0 (Android)");
					if (c.getResponseCode() != 200) return null;
					try (var in = c.getInputStream()) {
						var out = new java.io.ByteArrayOutputStream();
						byte[] buf = new byte[16384];
						for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
						return out.toByteArray();
					}
				} catch (Throwable ex) {
					return null;
				} finally {
					if (c != null) c.disconnect();
				}
			}

			private static void save(java.io.File f, byte[] data) {
				try {
					java.io.File t = new java.io.File(f.getPath() + ".t" + Thread.currentThread().getId());
					try (var o = new java.io.FileOutputStream(t)) {
						o.write(data);
					}
					//noinspection ResultOfMethodCallIgnored
					t.renameTo(f);
				} catch (Throwable ignore) {
				}
			}

			private static byte[] read(java.io.File f) {
				try (var in = new java.io.FileInputStream(f)) {
					var out = new java.io.ByteArrayOutputStream();
					byte[] buf = new byte[16384];
					for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
					return out.toByteArray();
				} catch (Throwable ex) {
					return null;
				}
			}

			static long size() {
				long t = 0;
				java.io.File[] fs = dir == null ? null : dir.listFiles();
				if (fs != null) for (var f : fs) t += f.length();
				return t;
			}

			static void clear() {
				java.io.File[] fs = dir == null ? null : dir.listFiles();
				if (fs != null) for (var f : fs) //noinspection ResultOfMethodCallIgnored
					f.delete();
			}

			private static int lonX(double lon, int z) {
				return (int) Math.floor((lon + 180) / 360 * (1 << z));
			}

			private static int latY(double lat, int z) {
				double r = Math.toRadians(lat);
				return (int) Math.floor((1 - Math.log(Math.tan(r) + 1 / Math.cos(r)) / Math.PI) / 2 * (1 << z));
			}

			/** JS'den: {tile:"…/{z}/{x}/{y}.pbf", lat, lon, km, zmin, zmax, extra:[…]} */
			static void downloadRegion(String json) {
				if (running) return;
				running = true;
				cancel = false;
				new Thread(() -> {
					int done = 0, total = 0, fail = 0;
					try {
						var o = new org.json.JSONObject(json);
						String tpl = o.getString("tile");
						double lat = o.getDouble("lat"), lon = o.getDouble("lon"), km = o.getDouble("km");
						int zmin = o.optInt("zmin", 6), zmax = o.optInt("zmax", 14);
						double dLat = km / 111.0, dLon = km / (111.0 * Math.cos(Math.toRadians(lat)));
						var urls = new java.util.ArrayList<String>();
						var ex = o.optJSONArray("extra");
						if (ex != null) for (int i = 0; i < ex.length(); i++) urls.add(ex.getString(i));
						for (int z = zmin; z <= zmax; z++) {
							int x0 = lonX(lon - dLon, z), x1 = lonX(lon + dLon, z);
							int y0 = latY(lat + dLat, z), y1 = latY(lat - dLat, z);
							for (int x = x0; x <= x1; x++)
								for (int y = y0; y <= y1; y++)
									urls.add(tpl.replace("{z}", String.valueOf(z)).replace("{x}", String.valueOf(x))
											.replace("{y}", String.valueOf(y)));
						}
						total = urls.size();
						var pool = java.util.concurrent.Executors.newFixedThreadPool(6);
						var cnt = new java.util.concurrent.atomic.AtomicInteger();
						var bad = new java.util.concurrent.atomic.AtomicInteger();
						final int tot = total;
						for (String url : urls) {
							pool.execute(() -> {
								if (cancel) return;
								java.io.File f = file(url);
								if (!f.exists()) {
									byte[] d = download(url, 12000);
									if (d != null) save(f, d);
									else bad.incrementAndGet();
								}
								int n = cnt.incrementAndGet();
								if ((n % 25 == 0) || (n == tot)) prog(n, tot, bad.get(), false);
							});
						}
						pool.shutdown();
						//noinspection ResultOfMethodCallIgnored
						pool.awaitTermination(2, java.util.concurrent.TimeUnit.HOURS);
						done = cnt.get();
						fail = bad.get();
					} catch (Throwable ignore) {
					}
					running = false;
					prog(done, total, fail, true);
				}, "SeyirHaritaIndir").start();
			}

			private static void prog(int n, int tot, int bad, boolean end) {
				MAPS_H.post(() -> {
					if (web != null) web.evaluateJavascript(String.format(java.util.Locale.US,
							"window.seyirOffProg&&seyirOffProg(%d,%d,%d,%b,%d)", n, tot, bad, end || cancel,
							size() / (1024 * 1024)), null);
				});
			}
		}

		/** Sayfanın çağırdığı Java tarafı (JS köprüsü arka iş parçacığında çalışır). */
		static final class Bridge {
			@android.webkit.JavascriptInterface
			public void offDownload(String json) {
				OffMap.downloadRegion(json);
			}

			@android.webkit.JavascriptInterface
			public void offCancel() {
				OffMap.cancel = true;
			}

			@android.webkit.JavascriptInterface
			public long offSizeMb() {
				return OffMap.size() / (1024 * 1024);
			}

			@android.webkit.JavascriptInterface
			public void offClear() {
				OffMap.clear();
			}

			@android.webkit.JavascriptInterface
			public boolean offRunning() {
				return OffMap.running;
			}

			@android.webkit.JavascriptInterface
			public boolean isCar() {
				MainActivityDelegate a = act;
				return (a == null) || !phoneRail(a);
			}

			@android.webkit.JavascriptInterface
			public void speak(String t) {
				MAPS_H.post(() -> SeyirMap.speak(t));
			}

			/** Ayarlardaki Ev / İş adresleri (haritada hızlı düğme). */
			@android.webkit.JavascriptInterface
			public String places() {
				try {
					MainActivityDelegate a = act;
					if (a == null) return "{}";
					var o = new org.json.JSONObject();
					o.put("ev", a.getPrefs().getStringPref(Extra.HOME_ADDR));
					o.put("is", a.getPrefs().getStringPref(Extra.WORK_ADDR));
					return o.toString();
				} catch (Throwable ex) {
					return "{}";
				}
			}

			/** Araç ekranında arama kutusu: Seyir'in araç klavyesi (sesli komut açıksa önce sesle yazma). */
			@android.webkit.JavascriptInterface
			public void input(String cur) {
				MAPS_H.post(() -> startInput(cur));
			}

			@android.webkit.JavascriptInterface
			public void stopInput() {
				MAPS_H.post(() -> {
					MainActivityDelegate a = act;
					if ((a != null) && (a.getAppActivity() != null)) a.getAppActivity().stopInput();
				});
			}

			@android.webkit.JavascriptInterface
			public void navState(boolean on) {
				navOn = on;
				MAPS_H.post(() -> {
					MainActivityDelegate a = act;
					if (!on && (a != null) && !visible(a)) stopLoc(a.getContext().getApplicationContext());
				});
			}

			@android.webkit.JavascriptInterface
			public void back() {
				MAPS_H.post(() -> {
					if (act != null) hide(act);
				});
			}

			@android.webkit.JavascriptInterface
			public void home() {
				MAPS_H.post(() -> {
					MainActivityDelegate a = act;
					if (a == null) return;
					if (!split) hide(a); // bölünmüş ekranda harita yerinde kalır
					Dock.home(a);
				});
			}

			/** Araç ekranı: yarısı harita, yarısı Seyir. */
			@android.webkit.JavascriptInterface
			public void split() {
				MAPS_H.post(() -> setSplit(!split));
			}

			/** Google Haritalar'a geç (trafik vb. için); hedef varsa navigasyonu orada başlatır. */
			@android.webkit.JavascriptInterface
			public void google(String name, double lat, double lon) {
				MAPS_H.post(() -> {
					MainActivityDelegate a = act;
					if (a == null) return;
					hide(a);
					String dest = ((lat != 0) || (lon != 0)) ? (lat + "," + lon) : "";
					if (!seyirMaps(a, dest)) openWebStatic(a, "https://www.google.com/maps");
				});
			}
		}
	}

	/** Fermata'nın bildirim dinleyicisinden (MediaSessionListener) gelen her bildirim. */
	public static void seyirNotif(android.service.notification.StatusBarNotification sbn) {
		try {
			Msgs.anyAt = System.currentTimeMillis();
			if (sbn.getPackageName().startsWith("com.whatsapp")) Msgs.waAt = Msgs.anyAt;
			Msgs.navEta(sbn);
			Msgs.onPosted(sbn, false);
		} catch (Throwable ex) {
			Guard.log("mesaj", ex);
		}
	}

	/**
	 * Seyir'in mesajlar için kendi bildirim dinleyicisi. Fermata'nınki eskiden "hiçbir tür" ile
	 * izinlendiği için Samsung'da WhatsApp (Konuşmalar) bildirimlerini alamıyordu ve bu ayar Samsung'da
	 * gösterilmiyor. Yeni dinleyici bütün türlerle başlar.
	 */
	public static final class SeyirNotifService extends android.service.notification.NotificationListenerService {
		@Override
		public void onListenerConnected() {
			super.onListenerConnected();
			try {
				seyirNotifConnected(this);
			} catch (Throwable ignore) {
			}
		}

		@Override
		public void onNotificationPosted(android.service.notification.StatusBarNotification sbn) {
			seyirNotif(sbn);
		}
	}

	static android.content.ComponentName msgListener(Context ctx) {
		return new android.content.ComponentName(ctx.getPackageName(), SeyirNotifService.class.getName());
	}

	static boolean msgListenerOn(Context ctx) {
		try {
			var nm = (android.app.NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
			return nm.isNotificationListenerAccessGranted(msgListener(ctx));
		} catch (Throwable ex) {
			return false;
		}
	}

	/** Mesaj dinleyicisine izin: Shizuku ile sormadan. true: verildi / zaten vardı. */
	static void msgListenerGrant(Context ctx, Runnable done) {
		if (msgListenerOn(ctx)) {
			if (done != null) done.run();
			return;
		}
		if (!seyirShizukuReady()) return;
		String comp = msgListener(ctx).flattenToString();
		new Thread(() -> {
			seyirShell("cmd notification allow_listener '" + comp + "'");
			MAPS_H.postDelayed(() -> {
				if (done != null) done.run();
			}, 1200);
		}, "SeyirMsgListener").start();
	}

	/** Bildirim dinleyicisi bağlandı (Fermata çağırır): o an bekleyen mesajları da al. */
	static java.lang.ref.WeakReference<android.service.notification.NotificationListenerService> notifL;

	public static void seyirNotifConnected(android.service.notification.NotificationListenerService l) {
		android.service.notification.NotificationListenerService cur = (notifL == null) ? null : notifL.get();
		// Seyir'in kendi dinleyicisi varken Fermata'nınki onun yerini almasın (o bütün türleri görüyor)
		if ((cur instanceof SeyirNotifService) && !(l instanceof SeyirNotifService)) return;
		notifL = (l == null) ? null : new java.lang.ref.WeakReference<>(l);
		if (l != null) {
			MAPS_H.postDelayed(Msgs::catchUp, 500);
			Msgs.startPoll();
		}
	}

	// =====================================================================================
	// Mesajlar: WhatsApp / SMS / Telegram... bildirimleri araç ekranında büyük kartla, sesli okuma
	// ve sesle cevap. Telefon ekranını yansıtmadan, bildirim erişimiyle.
	// =====================================================================================
	static final class Msgs {
		private static final String TAG = "seyir_msg";
		private static final java.util.Map<String, String> APPS = new java.util.HashMap<>();

		static {
			APPS.put("com.whatsapp", "WhatsApp");
			APPS.put("com.whatsapp.w4b", "WhatsApp Business");
			APPS.put("org.telegram.messenger", "Telegram");
			APPS.put("org.telegram.messenger.web", "Telegram");
			APPS.put("com.google.android.apps.messaging", "Mesajlar");
			APPS.put("com.samsung.android.messaging", "Mesajlar");
			APPS.put("com.android.mms", "Mesajlar");
			APPS.put("com.facebook.orca", "Messenger");
			APPS.put("com.instagram.android", "Instagram");
			APPS.put("org.thoughtcrime.securesms", "Signal");
			APPS.put("com.viber.voip", "Viber");
			APPS.put("com.discord", "Discord");
		}

		static final class M {
			String pkg, app, who, text;
			long at;
			android.app.Notification.Action reply, read;
			boolean seen, mine;
			String smsTo; // Seyir'den yeni SMS: bildirim yerine doğrudan numaraya
			long tid; // SMS sohbet numarası (telefonun SMS kayıtlarından)
			String waNum; // WhatsApp'a numarayla yazmak için
		}

		// ---- Kalıcı kayıt: WhatsApp vb. mesajlar Seyir kapanınca silinmesin ----
		private static boolean loaded;
		private static final Runnable SAVE = Msgs::saveNow;

		static void ensureLoaded(Context ctx) {
			if (loaded) return;
			loaded = true;
			try {
				java.io.File f = new java.io.File(ctx.getApplicationContext().getFilesDir(), "seyir_msgs.json");
				if (!f.exists()) return;
				String js = new String(java.nio.file.Files.readAllBytes(f.toPath()), java.nio.charset.StandardCharsets.UTF_8);
				org.json.JSONArray arr = new org.json.JSONArray(js);
				java.util.List<M> l = new java.util.ArrayList<>();
				for (int i = 0; i < arr.length(); i++) {
					org.json.JSONObject o = arr.getJSONObject(i);
					M m = new M();
					m.pkg = o.optString("p");
					m.app = o.optString("a");
					m.who = o.optString("w");
					m.text = o.optString("t");
					m.at = o.optLong("at");
					m.mine = o.optBoolean("m");
					m.seen = o.optBoolean("s", true);
					if (o.has("n")) m.smsTo = o.optString("n");
					if (junk(m.pkg, m.who, m.text)) continue; // eski sürümde kaydedilmiş durum bildirimleri
					l.add(m);
				}
				synchronized (list) {
					// Kayıttakiler, açılıştan beri gelenlerin arkasına (yeniler üstte kalsın)
					for (M m : l) {
						boolean dup = false;
						for (M x : list)
							if (x.pkg.equals(m.pkg) && x.who.equals(m.who) && x.text.equals(m.text) && (Math.abs(x.at - m.at) < 60000)) {
								dup = true;
								break;
							}
						if (!dup) list.add(m);
					}
					list.sort((p, q) -> Long.compare(q.at, p.at));
				}
			} catch (Throwable ex) {
				Guard.log("mesaj-yukle", ex);
			}
		}

		static void persist() {
			MAPS_H.removeCallbacks(SAVE);
			MAPS_H.postDelayed(SAVE, 400);
		}

		private static void saveNow() {
			org.json.JSONArray arr = new org.json.JSONArray();
			synchronized (list) {
				for (M m : list) {
					if ("seyir.sms".equals(m.pkg)) continue; // SMS'ler telefonun kendi kaydından okunuyor
					try {
						org.json.JSONObject o = new org.json.JSONObject();
						o.put("p", m.pkg).put("a", m.app).put("w", m.who).put("t", m.text).put("at", m.at)
								.put("m", m.mine).put("s", m.seen);
						if (m.smsTo != null) o.put("n", m.smsTo);
						arr.put(o);
					} catch (Throwable ignore) {
					}
					if (arr.length() >= 800) break;
				}
			}
			String js = arr.toString();
			new Thread(() -> {
				try {
					java.io.File f = new java.io.File(me.aap.fermata.FermataApplication.get().getFilesDir(), "seyir_msgs.json");
					java.nio.file.Files.write(f.toPath(), js.getBytes(java.nio.charset.StandardCharsets.UTF_8));
				} catch (Throwable ex) {
					Guard.log("mesaj-kaydet", ex);
				}
			}, "SeyirMsgSave").start();
		}

		/** Gönderdiğimiz cevabı sohbette göster. */
		static void addMine(M to, String text) {
			M x = new M();
			x.pkg = to.pkg;
			x.app = to.app;
			x.who = to.who;
			x.text = text;
			x.at = System.currentTimeMillis();
			x.reply = to.reply;
			x.read = to.read;
			x.smsTo = to.smsTo;
			x.seen = true;
			x.mine = true;
			synchronized (list) {
				list.add(0, x);
				while (list.size() > 800) list.remove(list.size() - 1);
			}
			persist();
		}

		static void confirmPublic(MainActivityDelegate a, M m, String text) {
			confirm(a, m, text);
		}

		static final java.util.ArrayList<M> list = new java.util.ArrayList<>();
		private static java.lang.ref.WeakReference<MainActivityDelegate> carRef;
		private static FrameLayout card;
		private static M shown;

		static void attach(MainActivityDelegate a) {
			if (a.isCarActivity()) carRef = new java.lang.ref.WeakReference<>(a);
		}

		private static MainActivityDelegate car() {
			MainActivityDelegate a = (carRef == null) ? null : carRef.get();
			if (a == null) return null;
			try {
				if (!a.isCarActivity() || a.getAppActivity() == null) return null;
			} catch (Throwable ex) {
				return null;
			}
			return a;
		}

		private static String cs(CharSequence c) {
			return (c == null) ? "" : c.toString().trim();
		}

		static volatile long anyAt, waAt, pollAt;
		static volatile int waActive = -1;
		private static boolean polling;

		/**
		 * Yedek yol: bildirim gelince Android'in haber vermesi bazen kaçıyor (Samsung). Bildirim
		 * çubuğundaki mesajlara 4 saniyede bir bakar; yeni olanları normal mesaj gibi ekler.
		 */
		static void startPoll() {
			if (polling) return;
			polling = true;
			MAPS_H.postDelayed(POLL, 4000);
		}

		private static final Runnable POLL = new Runnable() {
			@Override
			public void run() {
				android.service.notification.NotificationListenerService l = (notifL == null) ? null : notifL.get();
				if (l == null) {
					polling = false;
					return;
				}
				long since = pollAt;
				long now = System.currentTimeMillis();
				// Sistemden bildirim listesini almak ana iş parçacığında ekranı dondurabiliyordu (Seyir yanıt vermiyor):
				// listeyi arka planda al, işlemeyi ana iş parçacığında yap
				BG.post(() -> {
					android.service.notification.StatusBarNotification[] arr = activeSafe(l);
					MAPS_H.post(() -> {
						int wa = 0;
						if (arr != null) for (var sbn : arr) {
							if (sbn.getPackageName().startsWith("com.whatsapp")) wa++;
							try {
								// İlk turda eskiler sessiz; sonra yeni gelenler kartla / sesli okunarak
								onPosted(sbn, (since == 0) || (sbn.getPostTime() <= since));
							} catch (Throwable ignore) {
							}
						}
						waActive = wa;
						pollAt = now;
						if (polling) MAPS_H.postDelayed(POLL, 4000);
					});
				});
			}
		};

		static final android.os.Handler BG;

		static {
			android.os.HandlerThread ht = new android.os.HandlerThread("SeyirNotifPoll");
			ht.start();
			BG = new android.os.Handler(ht.getLooper());
		}

		/** Bildirim listesi; dinleyici sistemden düşmüşse (SecurityException) sessizce bırakır. */
		private static android.service.notification.StatusBarNotification[] activeSafe(
				android.service.notification.NotificationListenerService l) {
			try {
				return l.getActiveNotifications();
			} catch (SecurityException ex) {
				// Dinleyici bağlantısı koptu: yeniden bağlanınca (onListenerConnected) yoklama yeniden başlar
				if ((notifL != null) && (notifL.get() == l)) notifL = null;
				polling = false;
				return null;
			} catch (Throwable ex) {
				return null;
			}
		}

		/** Bildirim çubuğunda bekleyen mesajları (Seyir kapalıyken gelenler dahil) sessizce ekle. */
		static void catchUp() {
			android.service.notification.NotificationListenerService l = (notifL == null) ? null : notifL.get();
			if (l == null) return;
			BG.post(() -> {
				android.service.notification.StatusBarNotification[] a = activeSafe(l);
				if (a == null) return;
				MAPS_H.post(() -> {
					for (var sbn : a) {
						try {
							onPosted(sbn, true);
						} catch (Throwable ignore) {
						}
					}
					MsgScreen.refresh();
				});
			});
		}

		static boolean listening() {
			return (notifL != null) && (notifL.get() != null);
		}

		/** Uygulamanın kendi durum bildirimi (mesaj değil): "Downloading video", "WhatsApp", "Yedekleniyor"... */
		static boolean junk(String pkg, String who, String text) {
			String w = (who == null) ? "" : who.toLowerCase(TR), t = (text == null) ? "" : text.toLowerCase(TR);
			if (w.isEmpty() && t.isEmpty()) return true;
			String[] bad = {"downloading", "uploading", "indiriliyor", "yükleniyor", "gönderiliyor", "sending", "backup",
					"yedekle", "checking for new messages", "yeni mesajlar kontrol", "whatsapp web"};
			for (String b : bad) if (!b.isEmpty() && (w.startsWith(b) || t.startsWith(b))) return true;
			if (w.equals("whatsapp") || w.equals("whatsapp business") || w.equals("telegram")) return true;
			return false;
		}

		static void onPosted(android.service.notification.StatusBarNotification sbn, boolean silent) {
			android.app.Notification n = sbn.getNotification();
			if (n == null) return;
			if ((n.flags & (android.app.Notification.FLAG_GROUP_SUMMARY | android.app.Notification.FLAG_ONGOING_EVENT)) != 0) return;
			String pkg = sbn.getPackageName();
			if (!APPS.containsKey(pkg) && !android.app.Notification.CATEGORY_MESSAGE.equals(n.category)) return;
			Bundle e = n.extras;
			if (e == null) return;
			String conv = cs(e.getCharSequence(android.app.Notification.EXTRA_CONVERSATION_TITLE));
			String who = cs(e.getCharSequence(android.app.Notification.EXTRA_TITLE));
			String text = cs(e.getCharSequence(android.app.Notification.EXTRA_TEXT));
			// İndirme / yükleme / yedekleme gibi uygulama bildirimleri mesaj değil
			if (android.app.Notification.CATEGORY_PROGRESS.equals(n.category) || android.app.Notification.CATEGORY_SERVICE.equals(n.category)
					|| (e.getInt(android.app.Notification.EXTRA_PROGRESS_MAX, 0) > 0)
					|| e.getBoolean(android.app.Notification.EXTRA_PROGRESS_INDETERMINATE, false)
					|| junk(pkg, who, text)) return;
			// Kendi adımız (WhatsApp'ta "Siz"): bizim yazdıklarımız ayrı bir kişi gibi görünmesin
			String self = cs(e.getCharSequence("android.selfDisplayName"));
			try {
				if (self.isEmpty() && (e.getParcelable("android.messagingUser") instanceof android.app.Person sp))
					self = cs(sp.getName());
			} catch (Throwable ignore) {
			}
			final String selfName = self;
			String title = conv.isEmpty() ? who : conv;
			boolean mineLast = false;
			// Sohbet biçimi: son mesaj ve gönderen
			try {
				android.os.Parcelable[] ms = e.getParcelableArray(android.app.Notification.EXTRA_MESSAGES);
				if ((ms != null) && (ms.length > 0) && (ms[ms.length - 1] instanceof Bundle b)) {
					String t = cs(b.getCharSequence("text"));
					String snd = cs(b.getCharSequence("sender"));
					if (snd.isEmpty() && (b.getParcelable("sender_person") instanceof android.app.Person pp))
						snd = cs(pp.getName());
					if (!t.isEmpty()) text = t;
					if (snd.isEmpty() || isSelf(snd, selfName)) {
						mineLast = true;
						who = title;
					} else {
						who = conv.isEmpty() ? snd : (conv + " · " + snd);
					}
				}
			} catch (Throwable ignore) {
			}
			if (who.isEmpty() || text.isEmpty()) return;
			if (text.matches("(?i)\\d+ (yeni )?(mesaj|message).*")) return; // özet bildirimi
			ensureLoaded(me.aap.fermata.FermataApplication.get());
			// Bildirimdeki önceki mesajlar da (art arda gelenler kaçmasın): sessizce, kendi saatleriyle
			try {
				android.os.Parcelable[] ms = e.getParcelableArray(android.app.Notification.EXTRA_MESSAGES);
				if ((ms != null) && (ms.length > 1)) {
					boolean added = false;
					for (int i = 0; i < ms.length - 1; i++) {
						if (!(ms[i] instanceof Bundle b)) continue;
						String t = cs(b.getCharSequence("text"));
						if (t.isEmpty()) continue;
						String snd = cs(b.getCharSequence("sender"));
						if (snd.isEmpty() && (b.getParcelable("sender_person") instanceof android.app.Person pp))
							snd = cs(pp.getName());
						boolean meI = snd.isEmpty() || isSelf(snd, selfName);
						String w = meI ? title : (conv.isEmpty() ? snd : (conv + " · " + snd));
						boolean dup = false;
						synchronized (list) {
							for (M o : list)
								if (o.pkg.equals(pkg) && o.text.equals(t) && (o.who.equals(w) || o.mine)) {
									dup = true;
									break;
								}
						}
						if (dup) continue;
						M pm = new M();
						pm.pkg = pkg;
						pm.app = APPS.containsKey(pkg) ? APPS.get(pkg) : appName(pkg);
						pm.who = w;
						pm.text = t;
						long tm = b.getLong("time", 0);
						pm.at = (tm > 0) ? tm : System.currentTimeMillis() - (ms.length - i) * 1000L;
						pm.mine = meI;
						pm.seen = pm.mine;
						synchronized (list) {
							list.add(pm);
							list.sort((p, q) -> Long.compare(q.at, p.at));
						}
						added = true;
					}
					if (added) persist();
				}
			} catch (Throwable ignore) {
			}
			long now = System.currentTimeMillis();
			synchronized (list) {
				for (M o : list) {
					if (o.pkg.equals(pkg) && o.who.equals(who) && o.text.equals(text)
							&& (silent || (now - o.at < 10 * 60000))) return;
				}
			}
			M m = new M();
			m.pkg = pkg;
			m.app = APPS.containsKey(pkg) ? APPS.get(pkg) : appName(pkg);
			m.who = who;
			m.text = text;
			m.at = now;
			m.mine = mineLast;
			m.seen = mineLast;
			if (n.actions != null) for (android.app.Notification.Action ac : n.actions) {
				if ((ac.getRemoteInputs() != null) && (ac.getRemoteInputs().length > 0)
						&& ((m.reply == null) || (ac.getSemanticAction() == android.app.Notification.Action.SEMANTIC_ACTION_REPLY)))
					m.reply = ac;
				else if ((ac.getSemanticAction() == android.app.Notification.Action.SEMANTIC_ACTION_MARK_AS_READ)
						|| ((ac.title != null) && ac.title.toString().toLowerCase(TR).matches(".*(okundu|mark as read|okunmuş).*")))
					m.read = ac;
			}
			synchronized (list) {
				list.add(0, m);
				while (list.size() > 800) list.remove(list.size() - 1);
			}
			if (silent) {
				m.at = Math.min(now, sbn.getPostTime() > 0 ? sbn.getPostTime() : now);
				persist();
				MAPS_H.post(MsgScreen::refresh);
				return;
			}
			persist();
			if (!m.mine) MAPS_H.post(() -> arrived(m)); // kendi yazdığımız: kart / sesli okuma yok
			MAPS_H.post(MsgScreen::refresh);
		}

		static boolean isSelf(String snd, String self) {
			if (snd == null) return true;
			String x = snd.trim().toLowerCase(java.util.Locale.ROOT);
			return x.equals("siz") || x.equals("sen") || x.equals("you") || x.equals("ben")
					|| ((self != null) && !self.isEmpty() && snd.trim().equalsIgnoreCase(self.trim()));
		}

		private static String appName(String pkg) {
			try {
				var pm = me.aap.fermata.FermataApplication.get().getPackageManager();
				return cs(pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)));
			} catch (Throwable ex) {
				return pkg;
			}
		}

		private static boolean autoRead(MainActivityDelegate a) {
			try {
				return a.getPrefs().getBooleanPref(Drive.MSG_READ);
			} catch (Throwable ex) {
				return true;
			}
		}

		/** Araçtayken yeni mesaj: kart + (ayar açıksa) sesli okuma. */
		private static void arrived(M m) {
			MainActivityDelegate a = car();
			if (a == null) return;
			// Mesajlar ekranı açıksa kart açılmaz (yazma kutusunun ve sohbetin üstüne binmesin); mesaj listede görünür
			if (MsgScreen.visible()) {
				MsgScreen.refresh();
				if (autoRead(a) && !SeyirAi.msgFlow(a, m)) read(m);
				return;
			}
			show(a, m);
			if (autoRead(a) && !SeyirAi.msgFlow(a, m)) read(m);
		}

		static void read(M m) {
			SeyirMap.speak(m.app + " mesajı, " + m.who + ": " + m.text);
		}

		/** Navigasyondaki kalan süre (dakika; Google Haritalar / Waze bildiriminden), 2 dk'dan eskiyse yok. */
		private static int navMin = -1;
		private static long navAt;

		static void navEta(android.service.notification.StatusBarNotification sbn) {
			String p = sbn.getPackageName();
			if (!"com.google.android.apps.maps".equals(p) && !"com.waze".equals(p)) return;
			android.app.Notification n = sbn.getNotification();
			if ((n == null) || (n.extras == null)) return;
			Bundle e = n.extras;
			String all = cs(e.getCharSequence(android.app.Notification.EXTRA_TITLE)) + " · "
					+ cs(e.getCharSequence(android.app.Notification.EXTRA_TEXT)) + " · "
					+ cs(e.getCharSequence(android.app.Notification.EXTRA_SUB_TEXT)) + " · "
					+ cs(e.getCharSequence(android.app.Notification.EXTRA_BIG_TEXT));
			int m = etaMin(all);
			if (m >= 0) {
				navMin = m;
				navAt = System.currentTimeMillis();
			}
		}

		static int etaMin(String s) {
			java.util.regex.Matcher h = java.util.regex.Pattern.compile("(?iu)(\\d+)\\s*(?:sa|saat|h|hr)\\b\\.?\\s*(\\d+)\\s*(?:dk|dakika|min)")
					.matcher(s);
			if (h.find()) return Integer.parseInt(h.group(1)) * 60 + Integer.parseInt(h.group(2));
			java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?iu)(\\d+)\\s*(?:dk|dakika|min)\\b").matcher(s);
			if (m.find()) return Integer.parseInt(m.group(1));
			java.util.regex.Matcher o = java.util.regex.Pattern.compile("(?iu)(\\d+)\\s*(?:sa|saat|h|hr)\\b").matcher(s);
			if (o.find()) return Integer.parseInt(o.group(1)) * 60;
			return -1;
		}

		/** "Yoldayım" mesajı: navigasyon açıksa kalan süreyle. */
		static String yoldayim() {
			if ((navMin >= 0) && (System.currentTimeMillis() - navAt < 120000)) {
				int m = Math.max(1, navMin);
				String t = (m < 60) ? (m + " dakikaya") : String.format(TR, "%d saat %d dakikaya", m / 60, m % 60);
				return "Yoldayım, yaklaşık " + t + " oradayım.";
			}
			return "Yoldayım, birazdan oradayım.";
		}

		/** Sesli komut: son mesajı oku. */
		static boolean readLast(MainActivityDelegate a) {
			M m;
			synchronized (list) {
				m = list.isEmpty() ? null : list.get(0);
			}
			if (m == null) {
				SeyirMap.speak("Yeni mesaj yok");
				return true;
			}
			if (a.isCarActivity()) show(a, m);
			read(m);
			return true;
		}

		/** Sesli komut: son mesaja cevap ver. */
		static boolean replyLast(MainActivityDelegate a) {
			M m;
			synchronized (list) {
				m = list.isEmpty() ? null : list.get(0);
			}
			if (m == null) {
				SeyirMap.speak("Cevap verilecek mesaj yok");
				return true;
			}
			if (a.isCarActivity()) show(a, m);
			voiceReply(a, m);
			return true;
		}

		// ---- Araç ekranında mesaj kartı ----
		private static TextView tApp, tWho, tText;
		private static LinearLayout btns;
		private static final Runnable AUTO_HIDE = Msgs::hide;

		static void hide() {
			MAPS_H.removeCallbacks(AUTO_HIDE);
			MAPS_H.removeCallbacks(SEND_TICK);
			if ((card != null) && (card.getParent() instanceof ViewGroup g)) g.removeView(card);
			shown = null;
		}

		private static TextView btn(Context ctx, float d, String t, boolean pri, View.OnClickListener l) {
			TextView b = new TextView(ctx);
			b.setText(t);
			b.setTextSize(16);
			b.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
			b.setTextColor(pri ? 0xFF0B1A12 : Color.WHITE);
			b.setGravity(Gravity.CENTER);
			b.setPadding((int) (20 * d), 0, (int) (20 * d), 0);
			var bg = new android.graphics.drawable.GradientDrawable();
			bg.setCornerRadius(26 * d);
			bg.setColor(pri ? 0xFF3DDC84 : 0x33FFFFFF);
			b.setBackground(bg);
			b.setOnClickListener(l);
			var lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, (int) (52 * d));
			lp.rightMargin = (int) (10 * d);
			b.setLayoutParams(lp);
			return b;
		}

		static void show(MainActivityDelegate a, M m) {
			ViewGroup c = a.findViewById(android.R.id.content);
			if (!(c instanceof FrameLayout fl)) return;
			Context ctx = a.getContext();
			float d = ctx.getResources().getDisplayMetrics().density;
			if ((card == null) || (card.getContext() != ctx)) {
				card = new FrameLayout(ctx);
				card.setTag(TAG);
				card.setClickable(true);
				var bg = new android.graphics.drawable.GradientDrawable();
				bg.setCornerRadius(22 * d);
				bg.setColor(0xF2202124);
				bg.setStroke((int) d, 0x33FFFFFF);
				card.setBackground(bg);
				card.setElevation(80 * d);
				LinearLayout col = new LinearLayout(ctx);
				col.setOrientation(LinearLayout.VERTICAL);
				col.setPadding((int) (20 * d), (int) (14 * d), (int) (16 * d), (int) (14 * d));
				tApp = new TextView(ctx);
				tApp.setTextSize(13);
				tApp.setTextColor(0xFF3DDC84);
				tApp.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
				tWho = new TextView(ctx);
				tWho.setTextSize(20);
				tWho.setTextColor(Color.WHITE);
				tWho.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
				tWho.setSingleLine(true);
				tWho.setEllipsize(android.text.TextUtils.TruncateAt.END);
				tText = new TextView(ctx);
				tText.setTextSize(18);
				tText.setTextColor(0xFFE8EAED);
				tText.setMaxLines(3);
				tText.setEllipsize(android.text.TextUtils.TruncateAt.END);
				tText.setPadding(0, (int) (4 * d), 0, (int) (12 * d));
				btns = new LinearLayout(ctx);
				btns.setOrientation(LinearLayout.HORIZONTAL);
				col.addView(tApp);
				col.addView(tWho);
				col.addView(tText);
				col.addView(btns);
				card.addView(col);
			}
			shown = m;
			View oldList = ((ViewGroup) btns.getParent()).findViewWithTag("seyir_msg_list");
			if (oldList != null) ((ViewGroup) btns.getParent()).removeView(oldList);
			tApp.setText(m.app.toUpperCase(new java.util.Locale("tr")));
			tWho.setText(m.who);
			tText.setText(m.text);
			normalButtons(a, m, ctx, d);
			if (card.getParent() instanceof ViewGroup g && g != fl) g.removeView(card);
			if (card.getParent() == null) {
				var lp = new FrameLayout.LayoutParams((int) Math.min(fl.getWidth() * 0.62f, 640 * d),
						ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
				lp.topMargin = (int) (12 * d);
				fl.addView(card, lp);
			}
			card.bringToFront();
			MAPS_H.removeCallbacks(AUTO_HIDE);
			MAPS_H.postDelayed(AUTO_HIDE, 20000);
		}

		private static void normalButtons(MainActivityDelegate a, M m, Context ctx, float d) {
			btns.removeAllViews();
			btns.addView(btn(ctx, d, "Oku", false, v -> {
				read(m);
				MAPS_H.removeCallbacks(AUTO_HIDE);
				MAPS_H.postDelayed(AUTO_HIDE, 20000);
			}));
			if (m.reply != null) btns.addView(btn(ctx, d, "Sesle cevap", true, v -> voiceReply(a, m)));
			btns.addView(btn(ctx, d, "Tümü", false, v -> showAll(a)));
			btns.addView(btn(ctx, d, "✕", false, v -> hide()));
		}

		// ---- Sesle cevap: dinle, göster, 5 sn sonra gönder (İptal edilebilir) ----
		private static String pendingText;
		private static int sendLeft;
		private static M sendTo;
		private static java.lang.ref.WeakReference<MainActivityDelegate> sendAct;
		private static final Runnable SEND_TICK = new Runnable() {
			@Override
			public void run() {
				if (sendTo == null) return;
				if (--sendLeft <= 0) {
					M m = sendTo;
					sendTo = null;
					boolean ok = send(m, pendingText);
					if (ok) {
						addMine(m, pendingText);
						MsgScreen.refresh();
					}
					SeyirMap.speak(ok ? "Mesaj gönderildi" : "Mesaj gönderilemedi");
					if (tText != null) tText.setText(ok ? "✓ Gönderildi: " + pendingText : "Gönderilemedi");
					if (btns != null) btns.removeAllViews();
					MAPS_H.postDelayed(AUTO_HIDE, 2500);
					return;
				}
				if (btns != null && btns.getChildCount() > 0 && btns.getChildAt(0) instanceof TextView tv)
					tv.setText("Gönder (" + sendLeft + ")");
				MAPS_H.postDelayed(this, 1000);
			}
		};

		static void voiceReply(MainActivityDelegate a, M m) {
			if ((m.reply == null) && (m.smsTo == null) && (MsgScreen.group(m) != 1)) {
				SeyirMap.speak(m.app + " bu mesaja buradan cevap vermeye izin vermiyor");
				return;
			}
			MAPS_H.removeCallbacks(AUTO_HIDE);
			SeyirMap.speak("Cevabınızı söyleyin");
			MAPS_H.postDelayed(() -> {
				try {
					a.startSpeechRecognizer(null, false).onCompletion((q, err) -> MAPS_H.post(() -> {
						if ((q == null) || q.isEmpty() || q.get(0).trim().isEmpty()) {
							SeyirMap.speak("Cevap alınamadı");
							MAPS_H.postDelayed(AUTO_HIDE, 8000);
							return;
						}
						confirm(a, m, q.get(0).trim());
					}));
				} catch (Throwable ex) {
					Guard.log("mesaj-ses", ex);
				}
			}, 1600);
		}

		private static void confirm(MainActivityDelegate a, M m, String text) {
			if (card == null || card.getParent() == null) show(a, m);
			Context ctx = card.getContext();
			float d = ctx.getResources().getDisplayMetrics().density;
			pendingText = text;
			sendTo = m;
			sendLeft = 5;
			sendAct = new java.lang.ref.WeakReference<>(a);
			tText.setText("Cevap: " + text);
			btns.removeAllViews();
			btns.addView(btn(ctx, d, "Gönder (5)", true, v -> {
				sendLeft = 1;
				MAPS_H.removeCallbacks(SEND_TICK);
				SEND_TICK.run();
			}));
			btns.addView(btn(ctx, d, "Tekrar söyle", false, v -> {
				sendTo = null;
				MAPS_H.removeCallbacks(SEND_TICK);
				voiceReply(a, m);
			}));
			btns.addView(btn(ctx, d, "İptal", false, v -> {
				sendTo = null;
				MAPS_H.removeCallbacks(SEND_TICK);
				tText.setText(m.text);
				normalButtons(a, m, ctx, d);
				MAPS_H.postDelayed(AUTO_HIDE, 10000);
			}));
			SeyirMap.speak(text + ". Gönderiyorum");
			MAPS_H.removeCallbacks(SEND_TICK);
			MAPS_H.postDelayed(SEND_TICK, 1000);
		}

		static boolean send(M m, String text) {
			if (m.smsTo != null) return MsgScreen.sendSms(m.smsTo, text);
			if ((m.reply == null) && (MsgScreen.group(m) == 1)) return MsgScreen.waSendFor(m, text);
			try {
				android.app.RemoteInput[] ris = m.reply.getRemoteInputs();
				Intent i = new Intent();
				Bundle b = new Bundle();
				for (android.app.RemoteInput ri : ris) b.putCharSequence(ri.getResultKey(), text);
				android.app.RemoteInput.addResultsToIntent(ris, i, b);
				m.reply.actionIntent.send(me.aap.fermata.FermataApplication.get(), 0, i);
				if (m.read != null) try {
					m.read.actionIntent.send();
				} catch (Throwable ignore) {
				}
				return true;
			} catch (Throwable ex) {
				Guard.log("mesaj-gonder", ex);
				return false;
			}
		}

		// ---- Tüm mesajlar listesi ----
		static void showAll(MainActivityDelegate a) {
			ViewGroup c = a.findViewById(android.R.id.content);
			if (!(c instanceof FrameLayout fl) || (card == null)) return;
			Context ctx = a.getContext();
			float d = ctx.getResources().getDisplayMetrics().density;
			MAPS_H.removeCallbacks(AUTO_HIDE);
			tApp.setText("SON MESAJLAR");
			tWho.setText("");
			tText.setText("");
			btns.removeAllViews();
			LinearLayout col = (LinearLayout) btns.getParent();
			View old = col.findViewWithTag("seyir_msg_list");
			if (old != null) col.removeView(old);
			android.widget.ScrollView sv = new android.widget.ScrollView(ctx);
			sv.setTag("seyir_msg_list");
			LinearLayout lst = new LinearLayout(ctx);
			lst.setOrientation(LinearLayout.VERTICAL);
			sv.addView(lst);
			java.util.List<M> copy;
			synchronized (list) {
				copy = new java.util.ArrayList<>(list.subList(0, Math.min(12, list.size())));
			}
			if (copy.isEmpty()) {
				TextView t = new TextView(ctx);
				t.setText("Henüz mesaj yok");
				t.setTextColor(0xFF9AA0A6);
				t.setTextSize(16);
				lst.addView(t);
			}
			for (M m : copy) {
				TextView t = new TextView(ctx);
				t.setText(m.who + "  ·  " + m.app + "\n" + m.text);
				t.setTextColor(Color.WHITE);
				t.setTextSize(16);
				t.setMaxLines(3);
				t.setEllipsize(android.text.TextUtils.TruncateAt.END);
				t.setPadding(0, (int) (10 * d), 0, (int) (10 * d));
				t.setOnClickListener(v -> {
					col.removeView(sv);
					show(a, m);
					read(m);
				});
				lst.addView(t);
			}
			col.addView(sv, col.indexOfChild(btns), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
					(int) Math.min(fl.getHeight() * 0.55f, 360 * d)));
			btns.addView(btn(ctx, d, "Kapat", false, v -> {
				col.removeView(sv);
				hide();
			}));
		}
	}

	// =====================================================================================
	// Açılış animasyonu (A · Dönen halka): kehribar halka döner, ortada oynat üçgeni,
	// "SEYİR" yazısı geniş harf aralığından yerine oturarak belirir; ~1,8 sn sonra kaybolur.
	// =====================================================================================
	static final class Splash {
		private static final java.util.WeakHashMap<Object, Boolean> SHOWN = new java.util.WeakHashMap<>();

		static void show(MainActivityDelegate a) {
			try {
				Object key = a.getAppActivity();
				if ((key == null) || SHOWN.containsKey(key)) return;
				SHOWN.put(key, true);
				ViewGroup c = a.findViewById(android.R.id.content);
				if (!(c instanceof FrameLayout fl)) return;
				Context ctx = a.getContext();
				float d = ctx.getResources().getDisplayMetrics().density;
				FrameLayout root = new FrameLayout(ctx);
				root.setBackgroundColor(0xFF0D0E11);
				root.setElevation(200 * d);
				root.setClickable(true);
				LinearLayout row = new LinearLayout(ctx);
				row.setOrientation(LinearLayout.HORIZONTAL);
				row.setGravity(Gravity.CENTER);
				final float[] ang = {0};
				View ring = new View(ctx) {
					final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
					final android.graphics.Path tri = new android.graphics.Path();

					@Override
					protected void onDraw(android.graphics.Canvas cv) {
						float w = getWidth(), h = getHeight(), sw = 6 * d, r = Math.min(w, h) / 2 - sw;
						p.setStyle(android.graphics.Paint.Style.STROKE);
						p.setStrokeWidth(sw);
						p.setStrokeCap(android.graphics.Paint.Cap.ROUND);
						p.setColor(0x33F0A93A);
						cv.drawCircle(w / 2, h / 2, r, p);
						p.setColor(0xFFF0A93A);
						cv.drawArc(w / 2 - r, h / 2 - r, w / 2 + r, h / 2 + r, ang[0], 215, false, p);
						p.setStyle(android.graphics.Paint.Style.FILL);
						float t = r * 0.42f;
						tri.reset();
						tri.moveTo(w / 2 - t * 0.7f, h / 2 - t);
						tri.lineTo(w / 2 + t, h / 2);
						tri.lineTo(w / 2 - t * 0.7f, h / 2 + t);
						tri.close();
						cv.drawPath(tri, p);
					}
				};
				TextView word = new TextView(ctx);
				word.setText("SEYİR");
				word.setTextColor(0xFFF4F1EA);
				word.setTextSize(44);
				word.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL));
				word.setLetterSpacing(0.9f);
				word.setAlpha(0f);
				row.addView(ring, new LinearLayout.LayoutParams((int) (96 * d), (int) (96 * d)));
				var wlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
				wlp.leftMargin = (int) (22 * d);
				row.addView(word, wlp);
				root.addView(row, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
						ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
				fl.addView(root, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
						ViewGroup.LayoutParams.MATCH_PARENT));
				android.animation.ValueAnimator spin = android.animation.ValueAnimator.ofFloat(0, 360);
				spin.setDuration(1100);
				spin.setRepeatCount(android.animation.ValueAnimator.INFINITE);
				spin.setInterpolator(new android.view.animation.LinearInterpolator());
				spin.addUpdateListener(v -> {
					ang[0] = (float) v.getAnimatedValue() - 90;
					ring.invalidate();
				});
				spin.start();
				android.animation.ValueAnimator txt = android.animation.ValueAnimator.ofFloat(0, 1);
				txt.setStartDelay(250);
				txt.setDuration(700);
				txt.setInterpolator(new android.view.animation.DecelerateInterpolator());
				txt.addUpdateListener(v -> {
					float f = (float) v.getAnimatedValue();
					word.setAlpha(f);
					word.setLetterSpacing(0.9f - 0.7f * f);
				});
				txt.start();
				root.postDelayed(() -> root.animate().alpha(0f).setDuration(350).withEndAction(() -> {
					spin.cancel();
					if (root.getParent() instanceof ViewGroup g) g.removeView(root);
				}).start(), 1800);
			} catch (Throwable ex) {
				Guard.log("acilis", ex);
			}
		}
	}

	// =====================================================================================
	// YouTube Müzik uygulamayla: telefondaki YouTube Müzik uygulaması (resmi ya da benzeri) arkada
	// çalar; Seyir kendi müzik ekranında gösterir ve kumanda eder (Android'in müzik kontrolü,
	// Android Auto'nun kullandığı bağlantı). Uygulama yoksa eski web sayfası açılır.
	// =====================================================================================
	static final class MusicApp {
		private static final String TAG = "seyir_music";
		private static android.media.browse.MediaBrowser browser;
		private static android.media.session.MediaController ctrl;
		private static FrameLayout root;
		private static MainActivityDelegate act;
		private static ImageView cover;
		private static TextView tTitle, tArtist, tApp, tPos, tDur;
		private static android.widget.SeekBar seek;
		private static LineIcon playIc;
		private static boolean dragging, builtPortrait;

		static boolean enabled(MainActivityDelegate a) {
			try {
				return a.getPrefs().getBooleanPref(Drive.YTM_APP) && (pkg(a.getContext()) != null);
			} catch (Throwable ex) {
				return false;
			}
		}

		/** Telefondaki YouTube Müzik uygulaması (paket adında youtube.music geçen, müzik servisi olan). */
		static String pkg(Context ctx) {
			try {
				var pm = ctx.getPackageManager();
				String found = null;
				for (var ri : pm.queryIntentServices(new Intent("android.media.browse.MediaBrowserService"), 0)) {
					String p = ri.serviceInfo.packageName;
					if (!p.contains("youtube.music")) continue;
					if (!appEnabled(ctx, p)) continue;
					// Resmi olmayan (reklamsız vb.) sürüm kuruluysa onu tercih et: kullanıcı onu kullanıyor
					if ((found == null) || found.startsWith("com.google.")) found = p;
				}
				return found;
			} catch (Throwable ex) {
				return null;
			}
		}

		private static android.content.ComponentName service(Context ctx, String p) {
			for (var ri : ctx.getPackageManager().queryIntentServices(
					new Intent("android.media.browse.MediaBrowserService").setPackage(p), 0))
				return new android.content.ComponentName(p, ri.serviceInfo.name);
			return null;
		}

		/** Önce çalışan oturum; yoksa uygulamanın müzik servisine bağlan. */
		private static void connect(Context ctx, Runnable then) {
			String p = pkg(ctx);
			if (p == null) return;
			if ((ctrl != null) && p.equals(ctrl.getPackageName())) {
				if (then != null) then.run();
				return;
			}
			try {
				var m = (android.media.session.MediaSessionManager) ctx.getSystemService(Context.MEDIA_SESSION_SERVICE);
				for (var c : m.getActiveSessions(new android.content.ComponentName(ctx,
						me.aap.fermata.media.service.MediaSessionListener.class))) {
					if (p.equals(c.getPackageName())) {
						setCtrl(c);
						if (then != null) then.run();
						return;
					}
				}
			} catch (Throwable ignore) {
			}
			var comp = service(ctx, p);
			if (comp == null) {
				mediaKey(ctx, p);
				return;
			}
			try {
				if (browser != null) browser.disconnect();
			} catch (Throwable ignore) {
			}
			Context app = ctx.getApplicationContext();
			browser = new android.media.browse.MediaBrowser(app, comp,
					new android.media.browse.MediaBrowser.ConnectionCallback() {
						@Override
						public void onConnected() {
							try {
								setCtrl(new android.media.session.MediaController(app, browser.getSessionToken()));
								if (then != null) then.run();
							} catch (Throwable ex) {
								mediaKey(app, p);
							}
						}

						@Override
						public void onConnectionFailed() {
							// Uygulama yabancı bağlantıyı kabul etmiyor: medya tuşuyla başlat, oturum açılınca yakala
							mediaKey(app, p);
							MAPS_H.postDelayed(() -> connectSession(app, p, then), 2500);
						}
					}, null);
			browser.connect();
		}

		private static void connectSession(Context ctx, String p, Runnable then) {
			try {
				var m = (android.media.session.MediaSessionManager) ctx.getSystemService(Context.MEDIA_SESSION_SERVICE);
				for (var c : m.getActiveSessions(new android.content.ComponentName(ctx,
						me.aap.fermata.media.service.MediaSessionListener.class))) {
					if (p.equals(c.getPackageName())) {
						setCtrl(c);
						if (then != null) then.run();
						return;
					}
				}
			} catch (Throwable ignore) {
			}
		}

		private static long quietUntil;

		/**
		 * Araçta müzik uygulamasına bağlanırken uygulama telefonda kendi ekranını açabiliyor.
		 * Shizuku varsa: telefonda önde ne vardıysa (kilit ekranı, ana ekran, başka uygulama) ona geri dön,
		 * müzik arkada çalmaya devam eder.
		 */
		private static void keepPhoneQuiet(Context ctx) {
			String p = pkg(ctx);
			long now = System.currentTimeMillis();
			if ((p == null) || (now < quietUntil) || !seyirShizukuReady()) return;
			quietUntil = now + 8000;
			var pm = (android.os.PowerManager) ctx.getSystemService(Context.POWER_SERVICE);
			boolean wasOff = (pm != null) && !pm.isInteractive();
			new Thread(() -> {
				String before = seyirTopPkg();
				if (p.equals(before)) return; // zaten telefonda açıktı: dokunma
				for (int k = 0; k < 16; k++) {
					try {
						Thread.sleep(500);
					} catch (InterruptedException ex) {
						return;
					}
					if (!p.equals(seyirTopPkg())) continue;
					boolean home = (before == null) || before.contains("launcher") || before.contains("home")
							|| before.equals("com.android.systemui");
					if (home) seyirShell("am start -a android.intent.action.MAIN -c android.intent.category.HOME");
					else seyirShell("monkey -p " + before + " -c android.intent.category.LAUNCHER 1");
					// Ekran kapalıydı ve uygulama açtıysa: ekranı yine kapat
					if (wasOff && pm.isInteractive()) seyirShell("input keyevent 223");
					return;
				}
			}, "SeyirMusicQuiet").start();
		}

		/** Uygulamaya "oynat" medya tuşu gönder (ekran açmadan son çalınanı başlatır). */
		private static void mediaKey(Context ctx, String p) {
			try {
				for (int act : new int[]{android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.ACTION_UP}) {
					Intent i = new Intent(Intent.ACTION_MEDIA_BUTTON).setPackage(p);
					i.putExtra(Intent.EXTRA_KEY_EVENT, new android.view.KeyEvent(act, android.view.KeyEvent.KEYCODE_MEDIA_PLAY));
					ctx.sendBroadcast(i);
				}
			} catch (Throwable ignore) {
			}
		}

		private static final android.media.session.MediaController.Callback CB =
				new android.media.session.MediaController.Callback() {
					@Override
					public void onPlaybackStateChanged(android.media.session.PlaybackState state) {
						MAPS_H.post(MusicApp::paint);
					}

					@Override
					public void onMetadataChanged(android.media.MediaMetadata metadata) {
						MAPS_H.post(MusicApp::paint);
					}

					@Override
					public void onSessionDestroyed() {
						MAPS_H.post(() -> setCtrl(null));
					}
				};

		private static void setCtrl(android.media.session.MediaController c) {
			if (ctrl != null) try {
				ctrl.unregisterCallback(CB);
			} catch (Throwable ignore) {
			}
			ctrl = c;
			if (c != null) c.registerCallback(CB, MAPS_H);
			MAPS_H.post(MusicApp::paint);
		}

		// ---- Komutlar (ses ve düğmeler) ----
		static void play() {
			if (act == null) return;
			connect(act.getContext(), () -> {
				if (!Ext.isPlaying(ctrl)) ctrl.getTransportControls().play();
			});
		}

		static void search(MainActivityDelegate a, String q) {
			act = a;
			show(a);
			connect(a.getContext(), () -> {
				try {
					ctrl.getTransportControls().playFromSearch(q, new Bundle());
				} catch (Throwable ex) {
					Guard.log("muzik-ara", ex);
				}
			});
		}

		private static void voiceSearch(MainActivityDelegate a) {
			try {
				a.startSpeechRecognizer(null, false).onCompletion((q, err) -> MAPS_H.post(() -> {
					if ((q == null) || q.isEmpty() || q.get(0).trim().isEmpty()) return;
					search(a, q.get(0).trim());
				}));
			} catch (Throwable ex) {
				Guard.log("muzik-ses", ex);
			}
		}

		static void openApp(MainActivityDelegate a) {
			String p = pkg(a.getContext());
			if (p == null) return;
			try {
				// Not: oturumun kendi PendingIntent'i Android 14+ arka plan kuralına takılıyordu; uygulamayı
				// doğrudan aç (telefonda Seyir öndeyken engel yok)
				Intent i = a.getContext().getPackageManager().getLaunchIntentForPackage(p);
				if (i == null) return;
				i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
				if (a.isCarActivity()) seyirStartActivity(a.getContext(), i);
				else a.getContext().startActivity(i);
			} catch (Throwable ex) {
				Guard.log("muzik-ac", ex);
			}
		}

		// ---- Ekran ----
		static boolean visible() {
			return (root != null) && (root.getParent() != null);
		}

		static boolean hide(MainActivityDelegate a) {
			if (!visible()) return false;
			((ViewGroup) root.getParent()).removeView(root);
			MAPS_H.removeCallbacks(TICK);
			return true;
		}

		private static final Runnable TICK = new Runnable() {
			@Override
			public void run() {
				paintPos();
				if (visible()) MAPS_H.postDelayed(this, 1000);
			}
		};

		static void show(MainActivityDelegate a) {
			act = a;
			ViewGroup c = a.findViewById(android.R.id.content);
			if (!(c instanceof FrameLayout fl)) return;
			Context ctx = a.getContext();
			float d = ctx.getResources().getDisplayMetrics().density;
			// Dik ekranda düğmeler altta, yatayda (araç ya da yan çevrilmiş telefon) solda
			boolean land = fl.getWidth() > fl.getHeight();
			boolean phone = !land;
			if ((root == null) || (root.getContext() != ctx) || (builtPortrait != phone)) {
				if ((root != null) && (root.getParent() instanceof ViewGroup g0)) g0.removeView(root);
				builtPortrait = phone;
				build(a, ctx, d, phone);
			}
			if (root.getParent() instanceof ViewGroup g && g != fl) g.removeView(root);
			if (root.getParent() == null) fl.addView(root, new FrameLayout.LayoutParams(
					ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
			root.bringToFront();
			if (a.isCarActivity() && (ctrl == null)) keepPhoneQuiet(ctx);
			connect(ctx, null);
			paint();
			MAPS_H.removeCallbacks(TICK);
			MAPS_H.post(TICK);
		}

		private static void build(MainActivityDelegate a, Context ctx, float d, boolean phone) {
			root = new FrameLayout(ctx);
			root.setTag(TAG);
			root.setClickable(true);
			root.setBackgroundColor(0xFF0F1013);
			root.setElevation(55 * d);
			root.setKeepScreenOn(false);

			// Sol / alt şerit: Geri, Ana sayfa, Ara (ses), Uygulamayı aç
			LinearLayout rail = new LinearLayout(ctx);
			rail.setOrientation(phone ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
			rail.setGravity(Gravity.CENTER);
			rail.setPadding((int) (10 * d), (int) (10 * d), (int) (10 * d), (int) (10 * d));
			View bBack = Dock.circle(ctx, d, IC_BACK, 52, GOLD, 0xFF1F2025, 0xFF34353B, 1, v -> hide(a));
			View bHome = Dock.circle(ctx, d, IC_HOME, 52, 0xFFFFFFFF, 0xFF1F2025, 0xFF34353B, 1, v -> {
				hide(a);
				Dock.home(a);
			});
			View bMic = Dock.circle(ctx, d, IC_MIC, 52, 0xFFFFFFFF, 0xFFC9302C, 0xFFC9302C, 1, v -> voiceSearch(a));
			View bApp = Dock.circle(ctx, d, IC_YTMUSIC, 52, 0xFFFFFFFF, 0xFF1F2025, 0xFF34353B, 1, v -> openApp(a));
			bBack.setContentDescription("Geri");
			bHome.setContentDescription("Ana sayfa");
			bMic.setContentDescription("Sesle ara");
			bApp.setContentDescription("YouTube Müzik uygulamasını aç");
			for (View b : new View[]{bBack, bHome, bMic, bApp}) {
				var lp = new LinearLayout.LayoutParams((int) (52 * d), (int) (52 * d));
				if (phone) lp.setMargins((int) (8 * d), 0, (int) (8 * d), 0);
				else lp.setMargins(0, (int) (8 * d), 0, (int) (8 * d));
				rail.addView(b, lp);
			}
			root.addView(rail, phone
					? new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (int) (72 * d), Gravity.BOTTOM)
					: new FrameLayout.LayoutParams((int) (72 * d), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.START));

			// İçerik: kapak + bilgiler + kontroller
			LinearLayout body = new LinearLayout(ctx);
			body.setOrientation(phone ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
			body.setGravity(Gravity.CENTER);
			body.setPadding((int) (20 * d), (int) (16 * d), (int) (20 * d), (int) (16 * d));
			cover = new ImageView(ctx);
			cover.setScaleType(ImageView.ScaleType.CENTER_CROP);
			var cbg = new GradientDrawable();
			cbg.setCornerRadius(18 * d);
			cbg.setColor(0xFF1F2025);
			cover.setBackground(cbg);
			cover.setClipToOutline(true);
			int cs = (int) ((phone ? 260 : 220) * d);
			var clp = new LinearLayout.LayoutParams(cs, cs);
			if (phone) clp.bottomMargin = (int) (20 * d);
			else clp.rightMargin = (int) (28 * d);
			body.addView(cover, clp);

			LinearLayout info = new LinearLayout(ctx);
			info.setOrientation(LinearLayout.VERTICAL);
			info.setGravity(phone ? Gravity.CENTER_HORIZONTAL : Gravity.START);
			tApp = new TextView(ctx);
			tApp.setTextSize(13);
			tApp.setTextColor(0xFFE8413C);
			tApp.setTypeface(Typeface.DEFAULT_BOLD);
			tTitle = new TextView(ctx);
			tTitle.setTextSize(24);
			tTitle.setTextColor(Color.WHITE);
			tTitle.setTypeface(Typeface.DEFAULT_BOLD);
			tTitle.setMaxLines(2);
			tTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
			tArtist = new TextView(ctx);
			tArtist.setTextSize(17);
			tArtist.setTextColor(0xFFB8BAC2);
			tArtist.setSingleLine(true);
			tArtist.setEllipsize(android.text.TextUtils.TruncateAt.END);
			info.addView(tApp);
			info.addView(tTitle);
			info.addView(tArtist);

			seek = new android.widget.SeekBar(ctx);
			seek.setMax(1000);
			seek.setPadding((int) (4 * d), (int) (18 * d), (int) (4 * d), (int) (6 * d));
			seek.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
				@Override
				public void onProgressChanged(android.widget.SeekBar sb, int v, boolean user) {
				}

				@Override
				public void onStartTrackingTouch(android.widget.SeekBar sb) {
					dragging = true;
				}

				@Override
				public void onStopTrackingTouch(android.widget.SeekBar sb) {
					dragging = false;
					long dur = duration();
					if ((ctrl != null) && (dur > 0)) ctrl.getTransportControls().seekTo(dur * sb.getProgress() / 1000);
				}
			});
			info.addView(seek, new LinearLayout.LayoutParams((int) ((phone ? 300 : 380) * d), ViewGroup.LayoutParams.WRAP_CONTENT));
			LinearLayout times = new LinearLayout(ctx);
			tPos = new TextView(ctx);
			tDur = new TextView(ctx);
			for (TextView t : new TextView[]{tPos, tDur}) {
				t.setTextSize(13);
				t.setTextColor(0xFF9A9BA3);
			}
			times.addView(tPos, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
			tDur.setGravity(Gravity.END);
			times.addView(tDur, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
			info.addView(times, new LinearLayout.LayoutParams((int) ((phone ? 300 : 380) * d), ViewGroup.LayoutParams.WRAP_CONTENT));

			LinearLayout ctl = new LinearLayout(ctx);
			ctl.setGravity(Gravity.CENTER);
			ctl.setPadding(0, (int) (14 * d), 0, 0);
			View bPrev = Dock.circle(ctx, d, IC_PREV, 68, 0xFFFFFFFF, 0xFF1F2025, 0xFF34353B, 1, v -> {
				if (ctrl != null) Ext.cmd(ctrl, -1);
				else play();
			});
			playIc = new LineIcon(IC_PLAY2, 0xFF111214, (int) (3f * d));
			ImageView bPlay = new ImageView(ctx);
			bPlay.setImageDrawable(playIc);
			int pp = (int) (28 * d);
			bPlay.setPadding(pp, pp, pp, pp);
			var pbg = new GradientDrawable();
			pbg.setShape(GradientDrawable.OVAL);
			pbg.setColor(AMBER);
			bPlay.setBackground(pbg);
			bPlay.setContentDescription("Oynat / Durdur");
			bPlay.setOnClickListener(v -> {
				if (ctrl != null) Ext.cmd(ctrl, 0);
				else play();
			});
			View bNext = Dock.circle(ctx, d, IC_NEXT, 68, 0xFFFFFFFF, 0xFF1F2025, 0xFF34353B, 1, v -> {
				if (ctrl != null) Ext.cmd(ctrl, 1);
				else play();
			});
			bPrev.setContentDescription("Önceki şarkı");
			bNext.setContentDescription("Sonraki şarkı");
			ctl.addView(bPrev, new LinearLayout.LayoutParams((int) (68 * d), (int) (68 * d)));
			var plp = new LinearLayout.LayoutParams((int) (100 * d), (int) (100 * d));
			plp.setMargins((int) (26 * d), 0, (int) (26 * d), 0);
			ctl.addView(bPlay, plp);
			ctl.addView(bNext, new LinearLayout.LayoutParams((int) (68 * d), (int) (68 * d)));
			info.addView(ctl);
			body.addView(info);

			var blp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
			if (phone) blp.bottomMargin = (int) (72 * d);
			else blp.leftMargin = (int) (72 * d);
			android.widget.ScrollView sv = new android.widget.ScrollView(ctx);
			sv.setFillViewport(true);
			sv.addView(body, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
			root.addView(sv, blp);
		}

		private static long duration() {
			try {
				var md = (ctrl == null) ? null : ctrl.getMetadata();
				return (md == null) ? 0 : md.getLong(android.media.MediaMetadata.METADATA_KEY_DURATION);
			} catch (Throwable ex) {
				return 0;
			}
		}

		private static String fmt(long ms) {
			long t = Math.max(0, ms / 1000);
			return (t / 60) + ":" + String.format(java.util.Locale.ROOT, "%02d", t % 60);
		}

		private static void paintPos() {
			if ((tPos == null) || (ctrl == null)) return;
			var st = ctrl.getPlaybackState();
			long dur = duration();
			long pos = 0;
			if (st != null) {
				pos = st.getPosition();
				if (st.getState() == android.media.session.PlaybackState.STATE_PLAYING)
					pos += (long) ((SystemClock.elapsedRealtime() - st.getLastPositionUpdateTime()) * st.getPlaybackSpeed());
			}
			if (dur > 0) pos = Math.min(pos, dur);
			tPos.setText(fmt(pos));
			tDur.setText((dur > 0) ? fmt(dur) : "");
			if (!dragging) seek.setProgress((dur > 0) ? (int) (pos * 1000 / dur) : 0);
		}

		private static void paint() {
			if ((root == null) || (tTitle == null)) return;
			Context ctx = root.getContext();
			String p = pkg(ctx);
			String appName = "YouTube Müzik";
			try {
				var pm = ctx.getPackageManager();
				if (p != null) appName = String.valueOf(pm.getApplicationLabel(pm.getApplicationInfo(p, 0)));
			} catch (Throwable ignore) {
			}
			tApp.setText(appName.toUpperCase(new java.util.Locale("tr")));
			if (ctrl == null) {
				tTitle.setText("Çalmak için oynat düğmesine bas");
				tArtist.setText("ya da mikrofona dokunup şarkı / sanatçı söyle");
				cover.setImageDrawable(new LineIcon(IC_YTMUSIC, 0xFF55575F, (int) (2 * root.getResources().getDisplayMetrics().density)));
				playIc.setType(IC_PLAY2);
				return;
			}
			var md = ctrl.getMetadata();
			String title = null, artist = null;
			android.graphics.Bitmap art = null;
			if (md != null) {
				title = md.getString(android.media.MediaMetadata.METADATA_KEY_TITLE);
				artist = md.getString(android.media.MediaMetadata.METADATA_KEY_ARTIST);
				art = md.getBitmap(android.media.MediaMetadata.METADATA_KEY_ALBUM_ART);
				if (art == null) art = md.getBitmap(android.media.MediaMetadata.METADATA_KEY_ART);
				if (art == null) art = md.getBitmap(android.media.MediaMetadata.METADATA_KEY_DISPLAY_ICON);
			}
			tTitle.setText(((title == null) || title.isEmpty()) ? appName : title);
			tArtist.setText((artist == null) ? "" : artist);
			if (art != null) cover.setImageBitmap(art);
			else cover.setImageDrawable(new LineIcon(IC_YTMUSIC, 0xFF55575F, (int) (2 * root.getResources().getDisplayMetrics().density)));
			playIc.setType(Ext.isPlaying(ctrl) ? IC_PAUSE : IC_PLAY2);
			paintPos();
		}
	}

	// =====================================================================================
	// Arka ekran (Shizuku): telefon uygulaması görünmez ikinci bir ekranda çalışır, araç ekranında
	// gösterilir. Telefonun ekranı kapalı olabilir ya da telefon başka iş için kullanılabilir.
	// VdService, Shizuku ile kabuk (ADB) yetkisinde ayrı bir süreçte çalışır.
	// =====================================================================================
	@android.annotation.SuppressLint({"NewApi", "PrivateApi", "DiscouragedPrivateApi", "BlockedPrivateApi", "SoonBlockedPrivateApi"})
	public static final class VdService extends android.os.Binder {
		static final String DESC = "seyir.vd";
		static final int T_CREATE = 1, T_LAUNCH = 2, T_TOUCH = 3, T_RELEASE = 4, T_KEY = 5, T_PANEL = 6;
		private final Context base;
		private android.hardware.display.VirtualDisplay vd;
		private int lastFlags;

		public VdService() {
			this(null);
		}

		public VdService(Context ctx) {
			base = ctx;
		}

		/** Kabuk kimliğiyle çalışan bağlam (sistem, paket adının çağıranla eşleşmesini istiyor). */
		private Context shellCtx() throws Exception {
			Context b = base;
			if (b == null) {
				Class<?> at = Class.forName("android.app.ActivityThread");
				Object t = at.getMethod("systemMain").invoke(null);
				b = (Context) at.getMethod("getSystemContext").invoke(t);
			}
			return new android.content.ContextWrapper(b) {
				@Override
				public String getPackageName() {
					return "com.android.shell";
				}

				@Override
				public String getOpPackageName() {
					return "com.android.shell";
				}

				@Override
				public android.content.AttributionSource getAttributionSource() {
					return new android.content.AttributionSource.Builder(android.os.Process.myUid())
							.setPackageName("com.android.shell").build();
				}

				@Override
				public Context getApplicationContext() {
					return this;
				}
			};
		}

		private int create(android.view.Surface sf, int w, int h, int dpi) throws Exception {
			release();
			Context c = shellCtx();
			var ctor = android.hardware.display.DisplayManager.class.getDeclaredConstructor(Context.class);
			ctor.setAccessible(true);
			var dm = ctor.newInstance(c);
			int flags = 1 /*PUBLIC*/ | 8 /*OWN_CONTENT_ONLY*/ | 64 /*SUPPORTS_TOUCH*/ | 256 /*DESTROY_CONTENT_ON_REMOVAL*/
					| 1024 /*TRUSTED*/ | 2048 /*OWN_DISPLAY_GROUP*/ | 4096 /*ALWAYS_UNLOCKED*/ | 8192 /*TOUCH_FEEDBACK_DISABLED*/;
			if (android.os.Build.VERSION.SDK_INT >= 34) flags |= 16384 /*OWN_FOCUS*/;
			// İzinleri tek tek bırakarak dene. Önceden biri reddedilince hepsi birden bırakılıyordu;
			// o zaman telefonun ekranı kapanınca arka ekrandaki uygulama da uyuyordu (kendi ekran grubu yok).
			// Sıra: odak → kilitsiz → kendi ekran grubu → güvenilir.
			int[] drop = {0, 16384, 4096, 2048, 1024};
			SecurityException last = null;
			for (int dr : drop) {
				flags &= ~dr;
				try {
					vd = dm.createVirtualDisplay("seyir-arka-ekran", w, h, dpi, sf, flags);
					lastFlags = flags;
					return vd.getDisplay().getDisplayId();
				} catch (SecurityException ex) {
					last = ex;
				}
			}
			throw last;
		}

		/**
		 * Telefonun ekran panelini kapatır / açar; telefon uyumaz (scrcpy'nin "ekranı kapat" yöntemi).
		 * Güç düğmesiyle kapatınca telefon uyuyor, arka ekrandaki uygulama da kararıyordu.
		 */
		private static String panel(boolean on) {
			try {
				int mode = on ? 2 /*NORMAL*/ : 0 /*OFF*/;
				Class<?> sc = Class.forName("android.view.SurfaceControl");
				java.util.List<android.os.IBinder> tokens = new java.util.ArrayList<>();
				if (android.os.Build.VERSION.SDK_INT >= 34) {
					var mk = Class.forName("com.android.internal.os.ClassLoaderFactory").getDeclaredMethod("createClassLoader",
							String.class, String.class, String.class, ClassLoader.class, int.class, boolean.class, String.class);
					ClassLoader cl = (ClassLoader) mk.invoke(null, "/system/framework/services.jar", null, null,
							ClassLoader.getSystemClassLoader(), 0, true, null);
					Class<?> dc = cl.loadClass("com.android.server.display.DisplayControl");
					var load = Runtime.class.getDeclaredMethod("loadLibrary0", Class.class, String.class);
					load.setAccessible(true);
					load.invoke(Runtime.getRuntime(), dc, "android_servers");
					long[] ids = (long[]) dc.getMethod("getPhysicalDisplayIds").invoke(null);
					for (long id : ids) {
						Object t = dc.getMethod("getPhysicalDisplayToken", long.class).invoke(null, id);
						if (t instanceof android.os.IBinder b) tokens.add(b);
					}
				} else {
					try {
						long[] ids = (long[]) sc.getMethod("getPhysicalDisplayIds").invoke(null);
						for (long id : ids) {
							Object t = sc.getMethod("getPhysicalDisplayToken", long.class).invoke(null, id);
							if (t instanceof android.os.IBinder b) tokens.add(b);
						}
					} catch (Throwable ex) {
						Object t = sc.getMethod("getInternalDisplayToken").invoke(null);
						if (t instanceof android.os.IBinder b) tokens.add(b);
					}
				}
				var set = sc.getMethod("setDisplayPowerMode", android.os.IBinder.class, int.class);
				for (var t : tokens) set.invoke(null, t, mode);
				return tokens.isEmpty() ? "ekran bulunamadı" : "";
			} catch (Throwable ex) {
				return String.valueOf(ex.getCause() != null ? ex.getCause() : ex);
			}
		}

		private void release() {
			if (vd != null) try {
				vd.release();
			} catch (Throwable ignore) {
			}
			vd = null;
		}

		private static String exec(String cmd) {
			try {
				Process p = Runtime.getRuntime().exec(new String[]{"sh", "-c", cmd});
				var out = new java.io.ByteArrayOutputStream();
				byte[] buf = new byte[4096];
				try (var in = p.getInputStream()) {
					for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
				}
				try (var in = p.getErrorStream()) {
					for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
				}
				p.waitFor();
				return out.toString();
			} catch (Throwable ex) {
				return String.valueOf(ex);
			}
		}

		private Object inputMgr;
		private java.lang.reflect.Method inject, setDisp;

		private void inject(android.view.InputEvent e, int display) throws Exception {
			if (inject == null) {
				try {
					Class<?> g = Class.forName("android.hardware.input.InputManagerGlobal");
					inputMgr = g.getMethod("getInstance").invoke(null);
					inject = g.getMethod("injectInputEvent", android.view.InputEvent.class, int.class);
				} catch (Throwable ex) {
					Class<?> g = android.hardware.input.InputManager.class;
					inputMgr = g.getMethod("getInstance").invoke(null);
					inject = g.getMethod("injectInputEvent", android.view.InputEvent.class, int.class);
				}
				setDisp = android.view.InputEvent.class.getMethod("setDisplayId", int.class);
			}
			setDisp.invoke(e, display);
			inject.invoke(inputMgr, e, 0);
		}

		@Override
		protected boolean onTransact(int code, android.os.Parcel data, android.os.Parcel reply, int flags)
				throws android.os.RemoteException {
			if ((code == 16777114) || (code == 16777115)) { // Shizuku: hizmeti kapat
				release();
				System.exit(0);
				return true;
			}
			try {
				switch (code) {
					case T_CREATE -> {
						android.view.Surface sf = android.view.Surface.CREATOR.createFromParcel(data);
						int w = data.readInt(), h = data.readInt(), dpi = data.readInt();
						int id;
						String err = "";
						try {
							id = create(sf, w, h, dpi);
						} catch (Throwable ex) {
							id = -1;
							err = String.valueOf(ex.getCause() != null ? ex.getCause() : ex);
						}
						if (reply != null) {
							reply.writeInt(id);
							reply.writeString(err);
							reply.writeInt(lastFlags);
						}
						return true;
					}
					case T_LAUNCH -> {
						int id = data.readInt();
						String comp = data.readString();
						String r = exec("am start --display " + id + " -W -f 0x10000000 -n '" + comp.replace("'", "") + "'");
						if (reply != null) reply.writeString(r);
						return true;
					}
					case T_TOUCH -> {
						int id = data.readInt(), action = data.readInt();
						float x = data.readFloat(), y = data.readFloat();
						long down = data.readLong();
						long now = android.os.SystemClock.uptimeMillis();
						var e = android.view.MotionEvent.obtain(down, now, action, x, y, 0);
						e.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
						inject(e, id);
						e.recycle();
						return true;
					}
					case T_KEY -> {
						int id = data.readInt(), key = data.readInt();
						long now = android.os.SystemClock.uptimeMillis();
						for (int act : new int[]{android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.ACTION_UP}) {
							var ke = new android.view.KeyEvent(now, now, act, key, 0, 0, -1, 0, 0,
									android.view.InputDevice.SOURCE_KEYBOARD);
							inject(ke, id);
						}
						return true;
					}
					case T_RELEASE -> {
						release();
						panel(true);
						return true;
					}
					case T_PANEL -> {
						boolean on = data.readInt() != 0;
						String r = panel(on);
						// Panel yöntemi bu telefonda olmazsa: telefonu uyut (güç düğmesi gibi). Arka ekran artık
						// telefon uyuyunca da çalışıyor; uyandırmak için güç düğmesi.
						if (!r.isEmpty()) {
							exec("input keyevent " + (on ? "224" : "223"));
							r = "sleep";
						}
						if (reply != null) reply.writeString(r);
						return true;
					}
				}
			} catch (Throwable ex) {
				if (reply != null) try {
					reply.writeInt(-1);
					reply.writeString(String.valueOf(ex));
				} catch (Throwable ignore) {
				}
				return true;
			}
			return super.onTransact(code, data, reply, flags);
		}
	}

	/** Araç ekranında arka ekran görünümü: uygulama burada çalışır, dokunuşlar ona gider. */
	@android.annotation.SuppressLint("NewApi")
	static final class VdScreen {
		private static final String TAG = "seyir_vd";
		private static android.os.IBinder svc;
		private static rikka.shizuku.Shizuku.UserServiceArgs args;
		private static final java.util.List<Runnable> waiting = new java.util.ArrayList<>();
		private static FrameLayout root;
		private static int displayId = -1;
		private static String curComp, curLabel;
		private static long downTime;

		static boolean available() {
			return seyirShizukuReady() && (android.os.Build.VERSION.SDK_INT >= 30);
		}

		private static final android.content.ServiceConnection CONN = new android.content.ServiceConnection() {
			@Override
			public void onServiceConnected(android.content.ComponentName n, android.os.IBinder b) {
				svc = b;
				for (Runnable r : new java.util.ArrayList<>(waiting)) MAPS_H.post(r);
				waiting.clear();
			}

			@Override
			public void onServiceDisconnected(android.content.ComponentName n) {
				svc = null;
				displayId = -1;
			}
		};

		private static void withService(Context ctx, Runnable r) {
			if ((svc != null) && svc.pingBinder()) {
				r.run();
				return;
			}
			waiting.add(r);
			if (args == null) args = new rikka.shizuku.Shizuku.UserServiceArgs(new android.content.ComponentName(
					ctx.getPackageName(), VdService.class.getName())).daemon(false).processNameSuffix("vd")
					.debuggable(false).version(6);
			try {
				rikka.shizuku.Shizuku.bindUserService(args, CONN);
			} catch (Throwable ex) {
				waiting.clear();
				toast(ctx, "Shizuku hizmeti başlatılamadı: " + ex.getMessage());
			}
		}

		private static void toast(Context ctx, String t) {
			MAPS_H.post(() -> Toast.makeText(ctx.getApplicationContext(), t, Toast.LENGTH_LONG).show());
		}

		/** Aynı uygulamayı yeni ekran boyutunda yeniden aç (yan panel açılınca / kapanınca). */
		static void reopen(MainActivityDelegate a) {
			if ((curComp == null) || !curComp.contains("/")) return;
			String[] pc = curComp.split("/", 2);
			String lb = curLabel;
			MAPS_H.postDelayed(() -> open(a, pc[0], pc[1], lb), 300);
		}

		static void open(MainActivityDelegate a, String pkg, String cls, String label) {
			curComp = pkg + "/" + cls;
			curLabel = label;
			// Seyir'de çalan radyo / kanal sesi bırakmazsa telefon uygulamasının sesi çıkmıyor: Seyir'i durdur
			try {
				var cb = a.getMediaSessionCallback();
				if ((cb != null) && cb.isPlaying()) cb.onStop();
			} catch (Throwable ignore) {
			}
			try {
				android.webkit.WebView w = webBrowserView(a);
				if (w != null) w.evaluateJavascript(PAUSE_ALL_JS, null);
				ytmPlaying = false;
			} catch (Throwable ignore) {
			}
			ViewGroup c = a.findViewById(android.R.id.content);
			if (!(c instanceof FrameLayout fl)) return;
			Context ctx = a.getContext();
			float d = ctx.getResources().getDisplayMetrics().density;
			hide(a);
			root = new FrameLayout(ctx);
			root.setTag(TAG);
			root.setBackgroundColor(Color.BLACK);
			root.setElevation(58 * d);
			root.setClickable(true);
			android.view.SurfaceView sv = new android.view.SurfaceView(ctx);
			var slp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
			slp.leftMargin = (int) (64 * d);
			root.addView(sv, slp);
			TextView msg = new TextView(ctx);
			msg.setTextColor(0xFFB8BAC2);
			msg.setTextSize(16);
			msg.setGravity(Gravity.CENTER);
			msg.setText(label + " arka ekranda açılıyor…");
			var mlp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
			mlp.leftMargin = (int) (64 * d);
			root.addView(msg, mlp);
			// Sol şerit: Geri (uygulamada geri), Ana sayfa (kapat), Kapat
			LinearLayout rail = new LinearLayout(ctx);
			rail.setOrientation(LinearLayout.VERTICAL);
			rail.setGravity(Gravity.CENTER_HORIZONTAL);
			rail.setPadding(0, (int) (10 * d), 0, (int) (10 * d));
			rail.setBackgroundColor(0xFF0F1013);
			View bBack = Dock.circle(ctx, d, IC_BACK, 48, GOLD, 0xFF1F2025, 0xFF34353B, 1, v -> key(4));
			View bHome = Dock.circle(ctx, d, IC_HOME, 48, 0xFFFFFFFF, 0xFF1F2025, 0xFF34353B, 1, v -> {
				close(a);
				Dock.home(a);
			});
			View bClose = Dock.circle(ctx, d, IC_CLOSE, 48, 0xFFFFFFFF, 0xFFC9302C, 0xFFC9302C, 1, v -> close(a));
			// Telefonun ekranını kapat (telefon uyumadan): uygulama araba ekranında çalışmaya devam eder
			View bPanel = Dock.circle(ctx, d, IC_LOCK, 48, AMBER, 0xFF1F2025, 0xFF34353B, 1, v -> panelToggle(ctx));
			bPanel.setContentDescription("Telefonun ekranını kapat / aç");
			bHome.setContentDescription("Seyir ana sayfa");
			bClose.setContentDescription("Kapat");
			for (View b : new View[]{bBack, bHome}) {
				var lp = new LinearLayout.LayoutParams((int) (48 * d), (int) (48 * d));
				lp.bottomMargin = (int) (10 * d);
				rail.addView(b, lp);
			}
			rail.addView(new View(ctx), new LinearLayout.LayoutParams(1, 0, 1f));
			var plp = new LinearLayout.LayoutParams((int) (48 * d), (int) (48 * d));
			plp.bottomMargin = (int) (10 * d);
			rail.addView(bPanel, plp);
			rail.addView(bClose, new LinearLayout.LayoutParams((int) (48 * d), (int) (48 * d)));
			root.addView(rail, new FrameLayout.LayoutParams((int) (64 * d), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.START));
			var rlp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
			SidePanel.margins(fl, rlp); // yan panel açıksa uygulama yanında kalır
			SidePanel.remember(ctx, "app:" + curComp, label);
			fl.addView(root, rlp);
			View sp0 = fl.findViewWithTag(SidePanel.TAG);
			if (sp0 != null) sp0.bringToFront();

			sv.getHolder().addCallback(new android.view.SurfaceHolder.Callback() {
				@Override
				public void surfaceCreated(@NonNull android.view.SurfaceHolder h) {
				}

				@Override
				public void surfaceChanged(@NonNull android.view.SurfaceHolder h, int f, int w, int hh) {
					if (displayId >= 0) return;
					int dpi = ctx.getResources().getDisplayMetrics().densityDpi;
					android.view.Surface sf = h.getSurface();
					withService(ctx, () -> new Thread(() -> {
						var data = android.os.Parcel.obtain();
						var rep = android.os.Parcel.obtain();
						try {
							sf.writeToParcel(data, 0);
							data.writeInt(w);
							data.writeInt(hh);
							data.writeInt(dpi);
							svc.transact(VdService.T_CREATE, data, rep, 0);
							int id = rep.readInt();
							String err = rep.readString();
							int fl = 0;
							try {
								fl = rep.readInt();
							} catch (Throwable ignore) {
							}
							final int gotFlags = fl;
							if (id < 0) {
								MAPS_H.post(() -> msg.setText("Arka ekran açılamadı:\n" + err
										+ "\n\nTelefon bu özelliğe izin vermiyor olabilir."));
								return;
							}
							displayId = id;
							var d2 = android.os.Parcel.obtain();
							var r2 = android.os.Parcel.obtain();
							d2.writeInt(id);
							d2.writeString(curComp);
							svc.transact(VdService.T_LAUNCH, d2, r2, 0);
							String out = r2.readString();
							d2.recycle();
							r2.recycle();
							MAPS_H.post(() -> {
								if ((out != null) && out.contains("Error")) msg.setText("Uygulama açılamadı:\n" + out);
								else msg.setVisibility(View.GONE);
								// Kendi ekran grubu ve kilitsiz ekran yoksa telefon kilitlenince uygulama uyur
								if ((id >= 0) && ((gotFlags & (2048 | 4096)) != (2048 | 4096)))
									toast(ctx, "Telefon tam izin vermedi: telefonun ekranı kapanınca uygulama durabilir");
							});
						} catch (Throwable ex) {
							MAPS_H.post(() -> msg.setText("Arka ekran hatası: " + ex));
						} finally {
							data.recycle();
							rep.recycle();
						}
					}, "SeyirVd").start());
				}

				@Override
				public void surfaceDestroyed(@NonNull android.view.SurfaceHolder h) {
					releaseDisplay();
				}
			});
			sv.setOnTouchListener((v, e) -> {
				if ((svc == null) || (displayId < 0)) return true;
				int act = e.getActionMasked();
				if ((act != MotionEvent.ACTION_DOWN) && (act != MotionEvent.ACTION_MOVE) && (act != MotionEvent.ACTION_UP)
						&& (act != MotionEvent.ACTION_CANCEL)) return true;
				if (act == MotionEvent.ACTION_DOWN) downTime = android.os.SystemClock.uptimeMillis();
				var data = android.os.Parcel.obtain();
				try {
					data.writeInt(displayId);
					data.writeInt(act);
					data.writeFloat(e.getX());
					data.writeFloat(e.getY());
					data.writeLong(downTime);
					svc.transact(VdService.T_TOUCH, data, null, android.os.IBinder.FLAG_ONEWAY);
				} catch (Throwable ignore) {
				} finally {
					data.recycle();
				}
				return true;
			});
		}

		private static boolean panelOff;

		private static void panelToggle(Context ctx) {
			if (svc == null) return;
			boolean off = !panelOff;
			new Thread(() -> {
				var data = android.os.Parcel.obtain();
				var rep = android.os.Parcel.obtain();
				try {
					data.writeInt(off ? 0 : 1);
					svc.transact(VdService.T_PANEL, data, rep, 0);
					String r = rep.readString();
					if ("sleep".equals(r)) {
						panelOff = false;
						toast(ctx, off ? "Telefon uyutuldu, uygulama arabada çalışmaya devam ediyor"
								: "Telefon uyandırıldı");
					} else if ((r == null) || r.isEmpty()) {
						panelOff = off;
						toast(ctx, off ? "Telefonun ekranı kapatıldı (telefon uyumuyor). Açmak için bu düğmeye ya da telefonun güç düğmesine bas"
								: "Telefonun ekranı açıldı");
					} else {
						toast(ctx, "Telefonun ekranı kapatılamadı: " + r);
					}
				} catch (Throwable ex) {
					toast(ctx, "Telefonun ekranı kapatılamadı: " + ex);
				} finally {
					data.recycle();
					rep.recycle();
				}
			}, "SeyirPanel").start();
		}

		private static void key(int code) {
			if ((svc == null) || (displayId < 0)) return;
			var data = android.os.Parcel.obtain();
			try {
				data.writeInt(displayId);
				data.writeInt(code);
				svc.transact(VdService.T_KEY, data, null, android.os.IBinder.FLAG_ONEWAY);
			} catch (Throwable ignore) {
			} finally {
				data.recycle();
			}
		}

		private static void releaseDisplay() {
			if ((svc == null) || (displayId < 0)) return;
			displayId = -1;
			panelOff = false; // kapatınca telefonun ekranı geri açılır (hizmet tarafında)
			var data = android.os.Parcel.obtain();
			try {
				svc.transact(VdService.T_RELEASE, data, null, android.os.IBinder.FLAG_ONEWAY);
			} catch (Throwable ignore) {
			} finally {
				data.recycle();
			}
		}

		static boolean hide(MainActivityDelegate a) {
			if ((root == null) || !(root.getParent() instanceof ViewGroup g)) return false;
			g.removeView(root);
			root = null;
			releaseDisplay();
			return true;
		}

		static void close(MainActivityDelegate a) {
			hide(a);
		}
	}

	// ---- Sürücü şeridi: araçta solda dikey, telefonda altta yatay ----
	static final int RAIL_DP = 64;

	/** Telefon ekranı mı (araç ekranı ya da araca yansıtma değil). */
	static boolean phoneRail(MainActivityDelegate a) {
		try {
			return !a.isCarActivity() && !me.aap.fermata.FermataApplication.get().isMirroringMode();
		} catch (Throwable ex) {
			return false;
		}
	}

	static float[] railRadii(boolean phone, float d) {
		return phone ? new float[]{22 * d, 22 * d, 22 * d, 22 * d, 0, 0, 0, 0}
				: new float[]{0, 0, 22 * d, 22 * d, 22 * d, 22 * d, 0, 0};
	}

	/** Yan şeridi ekranın altına yatay çevirir (telefon). */
	static void railToBottom(View rs, LinearLayout rail, float d) {
		rail.setOrientation(LinearLayout.HORIZONTAL);
		rail.setGravity(Gravity.CENTER_VERTICAL);
		rail.setPadding((int) (12 * d), 0, (int) (12 * d), 0);
		for (int i = 0; i < rail.getChildCount(); i++) {
			View c = rail.getChildAt(i);
			var lp = (LinearLayout.LayoutParams) c.getLayoutParams();
			if (lp.weight > 0) {
				c.setLayoutParams(new LinearLayout.LayoutParams(0, 1, lp.weight));
				continue;
			}
			var n = new LinearLayout.LayoutParams(lp.width, lp.height);
			n.setMargins(lp.topMargin, 0, 0, 0);
			c.setLayoutParams(n);
		}
		rs.setLayoutParams(new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
				(int) (RAIL_DP * d), Gravity.BOTTOM));
	}

	static final class Dock {
		private static final String TAG = "seyir_dock";
		/** Ekrana son dokunma zamanı (YT Müzik: şarkı seçildi mi anlamak için). */
		static long lastTouch;
		private static long exitTapTime;

		static void install(MainActivityDelegate a) {
			try {
				Guard.install(a);
			} catch (Throwable ignore) {
			}
			Msgs.attach(a);
			try {
				Call.attach(a);
			} catch (Throwable ex) {
				Guard.log("arama", ex);
			}
			if (a.isCarActivity()) MAPS_H.postDelayed(() -> {
				try {
					Fuel.bakimRemind(a);
				} catch (Throwable ignore) {
				}
			}, 20000);
			if (a.isCarActivity()) MAPS_H.postDelayed(() -> {
				try {
					SidePanel.restore(a);
				} catch (Throwable ex) {
					Guard.log("yan-panel", ex);
				}
			}, 3000);
			Recolor.attach(a);
			Splash.show(a);
			ViewGroup content = a.findViewById(android.R.id.content);
			if (!(content instanceof FrameLayout fl) || fl.findViewWithTag(TAG) != null) return;
			Context ctx = fl.getContext();
			final boolean phoneR = phoneRail(a);
			Extra.start(a);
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
			// Sürücüye yakın: Geri'nin hemen yanında Ana sayfa, onun yanında sesli asistan
			View lhome = circle(ctx, d, IC_HOME, 48, 0xFFFFFFFF, 0xFF1F2025, 0xFF34353B, 1, v -> home(a));
			lhome.setContentDescription("Ana sayfa");
			var lhlp = new LinearLayout.LayoutParams((int) (48 * d), (int) (48 * d));
			lhlp.setMargins((int) (6 * d), 0, 0, 0);
			pill.addView(lhome, lhlp);
			View lmic = circle(ctx, d, IC_MIC, 48, 0xFF111214, AMBER, AMBER, 1, v -> SeyirAi.voice(a));
			lmic.setContentDescription("Sesli asistan");
			var lmlp = new LinearLayout.LayoutParams((int) (48 * d), (int) (48 * d));
			lmlp.setMargins((int) (6 * d), 0, 0, 0);
			pill.addView(lmic, lmlp);

			TextView title = new TextView(ctx);
			title.setTextSize(20);
			title.setTypeface(Typeface.DEFAULT_BOLD);
			title.setTextColor(0xFFFFFFFF);
			title.setSingleLine(true);
			title.setEllipsize(android.text.TextUtils.TruncateAt.END);
			title.setPadding((int) (14 * d), 0, (int) (6 * d), 0);
			pill.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
			LinearLayout dmini = Mini.make(a, ctx, d);
			var dml = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, (int) (50 * d));
			dml.setMargins((int) (6 * d), 0, (int) (6 * d), 0);
			pill.addView(dmini, dml);
			Runnable[] dtick = new Runnable[1];
			dtick[0] = () -> {
				if (!bar.isAttachedToWindow()) return;
				try {
					if ((SystemClock.uptimeMillis() / 1000) % 30 == 0) Night.tick(a);
				} catch (Throwable ignore) {
				}
				try {
					// Dar ekranda (telefon dik) yer yok: mini oynatıcı gizli
					boolean wide = bar.getWidth() > 720 * d;
					if (bar.getVisibility() == View.VISIBLE) Mini.update(dmini, a, wide);
				} catch (Throwable ignore) {
				}
				bar.postDelayed(dtick[0], 1000);
			};
			bar.post(dtick[0]);

			View add = circle(ctx, d, IC_ADD, 44, GOLD, 0xFF1F2025, 0xFF34353B, 1, v -> add(a));
			View mic = circle(ctx, d, IC_MIC, 44, 0xFFFFFFFF, 0xFF1F2025, 0xFF34353B, 1,
					v -> SeyirAi.voice(a));
			// Liste / ızgara görünümü değiştirme düğmesi
			LineIcon gridIcon = new LineIcon(IC_GRID, 0xFFFFFFFF, (int) (2 * d));
			View grid = circle(ctx, d, IC_GRID, 44, 0xFFFFFFFF, 0xFF1F2025, 0xFF34353B, 1, v -> {
				var prefs = a.getPrefs();
				prefs.setGridViewPref(a, !prefs.getGridViewPref(a));
				v.post(() -> v.getRootView().requestLayout());
			});
			((ImageView) grid).setImageDrawable(gridIcon);
			// Ekranı böl: YouTube'da video solda / liste sağda; TV ve radyoda görüntü + liste
			View splitBtn = circle(ctx, d, IC_SPLIT, 44, GOLD, 0xFF1F2025, 0xFF34353B, 1, v -> {
				if (isYoutube(a.getActiveFragment())) toggleYoutubeSplit(a);
				else toggleSplit(a);
			});
			splitBtn.setContentDescription("Ekranı böl");
			for (View b : new View[]{grid, add, splitBtn}) {
				var lp = new LinearLayout.LayoutParams((int) (44 * d), (int) (44 * d));
				lp.setMargins((int) (4 * d), 0, 0, 0);
				pill.addView(b, lp);
			}
			bar.addView(pill, new LinearLayout.LayoutParams(0, pillH, 1f));


			fl.addView(bar, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
					ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));

			// TV / radyo oynatırken üstte (Tasarım B): [Geri]  Kanal adı · CANLI / program   [Mikrofon] [Ana sayfa]
			LinearLayout videoBar = new LinearLayout(ctx) {
				@Override
				public boolean dispatchTouchEvent(android.view.MotionEvent e) {
					if (e.getActionMasked() == android.view.MotionEvent.ACTION_DOWN) keepCp(a);
					return super.dispatchTouchEvent(e);
				}
			};
			videoBar.setOrientation(LinearLayout.HORIZONTAL);
			videoBar.setGravity(Gravity.CENTER_VERTICAL);
			videoBar.setPadding((int) (14 * d), (int) (12 * d), (int) (14 * d), (int) (28 * d));
			videoBar.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
					new int[]{0xE6111214, 0x99111214, 0x00111214}));
			videoBar.setElevation(16 * d);
			videoBar.setVisibility(View.GONE);
			// Geri düğmesi artık sol alt köşede (aşağıda: tvBack)
			LinearLayout vtexts = new LinearLayout(ctx);
			vtexts.setOrientation(LinearLayout.VERTICAL);
			vtexts.setPadding((int) (6 * d), 0, (int) (10 * d), 0);
			LinearLayout vrow = new LinearLayout(ctx);
			vrow.setOrientation(LinearLayout.HORIZONTAL);
			vrow.setGravity(Gravity.CENTER_VERTICAL);
			TextView vtitle = new TextView(ctx);
			vtitle.setTextSize(21);
			vtitle.setTypeface(Typeface.DEFAULT_BOLD);
			vtitle.setTextColor(0xFFF2F2F3);
			vtitle.setSingleLine(true);
			vtitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
			vtitle.setShadowLayer(6 * d, 0, 0, 0xCC000000);
			vrow.addView(vtitle, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
					ViewGroup.LayoutParams.WRAP_CONTENT, 0f));
			TextView live = new TextView(ctx);
			live.setText("●  CANLI");
			live.setTextSize(11);
			live.setTypeface(Typeface.DEFAULT_BOLD);
			live.setTextColor(0xFFFFFFFF);
			live.setPadding((int) (8 * d), (int) (3 * d), (int) (9 * d), (int) (3 * d));
			GradientDrawable lbg = new GradientDrawable();
			lbg.setCornerRadius(8 * d);
			lbg.setColor(0xFFC0392B);
			live.setBackground(lbg);
			var livelp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
					ViewGroup.LayoutParams.WRAP_CONTENT);
			livelp.setMargins((int) (10 * d), 0, 0, 0);
			vrow.addView(live, livelp);
			vtexts.addView(vrow);
			TextView vsub = new TextView(ctx);
			vsub.setTextSize(14);
			vsub.setTextColor(0xFFC9CACE);
			vsub.setSingleLine(true);
			vsub.setEllipsize(android.text.TextUtils.TruncateAt.END);
			vsub.setShadowLayer(6 * d, 0, 0, 0xCC000000);
			vtexts.addView(vsub);
			videoBar.addView(vtexts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
			// Radyo kaydı: tam ekran radyoda
			View vrec = circle(ctx, d, IC_REC, 50, 0xFFFF5252, 0xE61A1B1F, CARD_STROKE, 1, v -> {
				Extra.toggleRecord(a);
				v.postDelayed(() -> recStyle(v), 300);
			});
			vrec.setContentDescription("Radyoyu kaydet");
			vrec.setVisibility(View.GONE);
			var vrlp = new LinearLayout.LayoutParams((int) (50 * d), (int) (50 * d));
			vrlp.setMargins(0, 0, (int) (10 * d), 0);
			videoBar.addView(vrec, vrlp);
			// Kanal listesi (Tasarım C: liste üst çubukta)
			View vlist = circle(ctx, d, IC_LIST, 50, 0xFFE6E6E8, 0xE61A1B1F, CARD_STROKE, 1, v -> {
				// Yayın sürerken kanal / radyo listesini aç; listeden seçilen kanal tam ekran oynar
				try {
					BodyLayout b = a.getBody();
					if (b != null) b.setMode(BodyLayout.Mode.FRAME);
				} catch (Exception ignore) {
				}
			});
			vlist.setContentDescription("Kanal listesi");
			var vllp = new LinearLayout.LayoutParams((int) (50 * d), (int) (50 * d));
			vllp.setMargins(0, 0, (int) (10 * d), 0);
			videoBar.addView(vlist, vllp);
			// Böl: görüntü solda, kanal / radyo listesi sağda (bir daha basınca tam ekran)
			View vsplit = circle(ctx, d, IC_SPLIT, 50, 0xFFE6E6E8, 0xE61A1B1F, CARD_STROKE, 1, v -> toggleSplit(a));
			vsplit.setContentDescription("Ekranı böl");
			var vslp = new LinearLayout.LayoutParams((int) (50 * d), (int) (50 * d));
			vslp.setMargins(0, 0, (int) (10 * d), 0);
			videoBar.addView(vsplit, vslp);
			fl.addView(videoBar, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
					ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP));

			// YouTube / Web / Haritalar: alt çubuk sayfayı kapatıyordu. Orada sol alt köşede
			// yarı saydam yuvarlak Geri, hemen üstünde Ana ekran düğmesi kalsın
			// (YouTube'un alt sekmelerinin üstünde durur, onları kapatmaz).
			// webFs: YouTube / web videosu tam ekranda. O zaman Geri düğmesi ekrana dokununca
			// birkaç saniye görünür ve tam ekrandan çıkarır (küçültme düğmesiyle uğraşmadan).
			final boolean[] webFs = {false};
			final long[] fsShowUntil = {0};
			final Runnable[] this_fsHide = {null};
			final boolean[] ybPaused = {false};
			final int[] liftH = {0};
			View webBack = circle(ctx, d, IC_BACK, 50, GOLD, 0x8C0B0B0C, 0x66D9B25E, 1, v -> {
				if (webFs[0]) {
					fsShowUntil[0] = 0;
					if (!exitWebFullScreen(a)) a.onBackPressed();
				} else {
					back(a);
				}
			});
			webBack.setContentDescription("Geri");
			webBack.setElevation(21 * d);
			webBack.setVisibility(View.GONE);
			final int webBackBottom = (int) (60 * d);
			var wblp = new FrameLayout.LayoutParams((int) (50 * d), (int) (50 * d),
					Gravity.BOTTOM | Gravity.START);
			wblp.setMargins((int) (12 * d), 0, 0, webBackBottom);
			fl.addView(webBack, wblp);
			View webBackHome = circle(ctx, d, IC_HOME, 50, 0xFFFFFFFF, 0x8C0B0B0C, 0x55FFFFFF, 1, v -> home(a));
			webBackHome.setContentDescription("Ana ekran");
			webBackHome.setElevation(21 * d);
			webBackHome.setVisibility(View.GONE);
			var wbhlp = new FrameLayout.LayoutParams((int) (50 * d), (int) (50 * d),
					Gravity.BOTTOM | Gravity.START);
			wbhlp.setMargins((int) (12 * d), 0, 0, webBackBottom + (int) (60 * d));
			fl.addView(webBackHome, wbhlp);
			// YouTube tam ekran: TV'deki gibi büyük düğmeler (10 sn geri · Oynat/Durdur · 10 sn ileri).
			// Ekrana dokununca 4 sn görünür.
			FrameLayout ytBig = new FrameLayout(ctx);
			ytBig.setBackgroundColor(0x59000000);
			ytBig.setElevation(19 * d);
			ytBig.setVisibility(View.GONE);
			LinearLayout ybRow = new LinearLayout(ctx);
			ybRow.setOrientation(LinearLayout.HORIZONTAL);
			ybRow.setGravity(Gravity.CENTER);
			LineIcon ybIc = new LineIcon(IC_PAUSE, 0xFF111214, (int) (3f * d));
			Runnable ybKeep = () -> {
				fsShowUntil[0] = System.currentTimeMillis() + 7000;
			};
			java.util.function.Consumer<String> ytJs = js -> {
				View w = findYoutubeWeb(a);
				if (w instanceof android.webkit.WebView wv) wv.evaluateJavascript(js, r -> {
					if ("true".equals(r)) {
						ybIc.setType(IC_PLAY2);
						ybPaused[0] = true;
					} else if ("false".equals(r)) {
						ybIc.setType(IC_PAUSE);
						ybPaused[0] = false;
					}
				});
			};
			// Önceki / sonraki video: YouTube'un kendi düğmesi, yoksa sıradaki listeden ilk video / geri
			View ybPrevV = circle(ctx, d, IC_PREV, 64, 0xFFFFFFFF, 0xCC0B0B0C, 0x33FFFFFF, 1, v -> {
				ybKeep.run();
				ytJs.accept("(function(){var b=document.querySelector('.player-control-previous-button:not([disabled]),"
						+ ".ytp-prev-button,[aria-label*=\"Önceki\"],[aria-label*=\"Previous\"]');"
						+ "if(b&&b.offsetParent!==null){b.click();}else{history.back();}return null})()");
			});
			View ybNextV = circle(ctx, d, IC_NEXT, 64, 0xFFFFFFFF, 0xCC0B0B0C, 0x33FFFFFF, 1, v -> {
				ybKeep.run();
				ytJs.accept("(function(){var b=document.querySelector('.player-control-next-button:not([disabled]),"
						+ ".ytp-next-button,[aria-label*=\"Sonraki\"],[aria-label*=\"Next\"]');"
						+ "if(b&&b.offsetParent!==null){b.click();return null;}"
						+ "var l=document.querySelectorAll('a[href*=\"/watch?v=\"]'),cur=location.search;"
						+ "for(var i=0;i<l.length;i++){var h=l[i].getAttribute('href');if(h&&cur.indexOf(h.split('v=')[1].split('&')[0])<0){location.href=h;break;}}"
						+ "return null})()");
			});
			ybPrevV.setContentDescription("Önceki video");
			ybNextV.setContentDescription("Sonraki video");
			View ybBack = seekCircle(ctx, d, "−10", v -> {
				ybKeep.run();
				ytJs.accept("(function(){var v=document.querySelector('video');if(v)v.currentTime=Math.max(0,v.currentTime-10);return v?v.paused:null})()");
			});
			ImageView ybPlay = new ImageView(ctx);
			ybPlay.setImageDrawable(ybIc);
			int ybp = (int) (30 * d);
			ybPlay.setPadding(ybp, ybp, ybp, ybp);
			GradientDrawable ybbg = new GradientDrawable();
			ybbg.setShape(GradientDrawable.OVAL);
			ybbg.setColor(AMBER);
			ybPlay.setBackground(ybbg);
			ybPlay.setElevation(6 * d);
			ybPlay.setContentDescription("Oynat / Durdur");
			ybPlay.setOnClickListener(v -> {
				ybKeep.run();
				ytJs.accept("(function(){var v=document.querySelector('video');if(!v)return null;"
						+ "if(v.paused){v.play();return false;}window.__seyirAllowPause=Date.now()+2000;v.pause();return true})()");
			});
			View ybFwd = seekCircle(ctx, d, "+10", v -> {
				ybKeep.run();
				ytJs.accept("(function(){var v=document.querySelector('video');if(v)v.currentTime=Math.min(v.duration||1e9,v.currentTime+10);return v?v.paused:null})()");
			});
			ybBack.setContentDescription("10 saniye geri");
			ybFwd.setContentDescription("10 saniye ileri");
			var pvlp = new LinearLayout.LayoutParams((int) (64 * d), (int) (64 * d));
			pvlp.setMargins(0, 0, (int) (22 * d), 0);
			ybRow.addView(ybPrevV, pvlp);
			ybRow.addView(ybBack, new LinearLayout.LayoutParams((int) (64 * d), (int) (64 * d)));
			var yblp = new LinearLayout.LayoutParams((int) (110 * d), (int) (110 * d));
			yblp.setMargins((int) (26 * d), 0, (int) (26 * d), 0);
			ybRow.addView(ybPlay, yblp);
			ybRow.addView(ybFwd, new LinearLayout.LayoutParams((int) (64 * d), (int) (64 * d)));
			var nvlp = new LinearLayout.LayoutParams((int) (64 * d), (int) (64 * d));
			nvlp.setMargins((int) (22 * d), 0, 0, 0);
			ybRow.addView(ybNextV, nvlp);
			ytBig.addView(ybRow, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
					ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
			// Alt çubuk: geçen süre · ilerleme çubuğu (sürükleyince o yere atlar) · toplam süre
			LinearLayout ybBar = new LinearLayout(ctx);
			ybBar.setOrientation(LinearLayout.HORIZONTAL);
			ybBar.setGravity(Gravity.CENTER_VERTICAL);
			ybBar.setPadding((int) (16 * d), (int) (6 * d), (int) (16 * d), (int) (6 * d));
			GradientDrawable ybBarBg = new GradientDrawable();
			ybBarBg.setCornerRadius(22 * d);
			ybBarBg.setColor(0xB30B0B0C);
			ybBar.setBackground(ybBarBg);
			TextView ybCur = new TextView(ctx), ybDur = new TextView(ctx);
			for (TextView t : new TextView[]{ybCur, ybDur}) {
				t.setTextColor(0xFFFFFFFF);
				t.setTextSize(17);
				t.setTypeface(Typeface.DEFAULT_BOLD);
				t.setText("0:00");
			}
			android.widget.SeekBar ybSeek = new android.widget.SeekBar(ctx);
			ybSeek.setMax(1000);
			ybSeek.setProgressTintList(android.content.res.ColorStateList.valueOf(AMBER));
			ybSeek.setThumbTintList(android.content.res.ColorStateList.valueOf(AMBER));
			ybSeek.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(0x66FFFFFF));
			final double[] ybLen = {0};
			final boolean[] ybDrag = {false};
			ybSeek.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
				@Override
				public void onProgressChanged(android.widget.SeekBar b, int p, boolean user) {
					if (user && (ybLen[0] > 0)) ybCur.setText(ytTime(ybLen[0] * p / 1000));
				}

				@Override
				public void onStartTrackingTouch(android.widget.SeekBar b) {
					ybDrag[0] = true;
					fsShowUntil[0] = System.currentTimeMillis() + 7000;
				}

				@Override
				public void onStopTrackingTouch(android.widget.SeekBar b) {
					ybDrag[0] = false;
					fsShowUntil[0] = System.currentTimeMillis() + 7000;
					if (ybLen[0] <= 0) return;
					double t = ybLen[0] * b.getProgress() / 1000;
					ytJs.accept(String.format(java.util.Locale.US,
							"(function(){var v=document.querySelector('video');if(v)v.currentTime=%.1f;return v?v.paused:null})()", t));
				}
			});
			ybBar.addView(ybCur);
			var sklp = new LinearLayout.LayoutParams(0, (int) (40 * d), 1f);
			sklp.setMargins((int) (6 * d), 0, (int) (6 * d), 0);
			ybBar.addView(ybSeek, sklp);
			ybBar.addView(ybDur);
			var ybblp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
					ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
			ybblp.setMargins((int) (90 * d), 0, (int) (24 * d), (int) (20 * d));
			ytBig.addView(ybBar, ybblp);
			// Görünürken süreyi her yarım saniyede güncelle
			Runnable[] ybTick = {null};
			ybTick[0] = () -> {
				if (ytBig.getVisibility() != View.VISIBLE) return;
				View w = findYoutubeWeb(a);
				if (w instanceof android.webkit.WebView wv) wv.evaluateJavascript(
						"(function(){var v=document.querySelector('video');return v?(v.currentTime+'|'+(v.duration||0)):''})()", r -> {
							try {
								String t = r == null ? "" : r.replace("\"", "");
								int k = t.indexOf('|');
								if (k < 0) return;
								double c = Double.parseDouble(t.substring(0, k)), len = Double.parseDouble(t.substring(k + 1));
								if (Double.isNaN(len) || Double.isInfinite(len)) len = 0;
								ybLen[0] = len;
								if (ybDrag[0]) return;
								ybCur.setText(ytTime(c));
								ybDur.setText(len > 0 ? ytTime(len) : "CANLI");
								ybSeek.setEnabled(len > 0);
								ybSeek.setProgress(len > 0 ? (int) (c * 1000 / len) : 0);
							} catch (Throwable ignore) {
							}
						});
				ytBig.postDelayed(ybTick[0], 500);
			};
			ytBig.getViewTreeObserver().addOnGlobalLayoutListener(() -> {
				if ((ytBig.getVisibility() == View.VISIBLE) && (ytBig.getTag() == null)) {
					ytBig.setTag(Boolean.TRUE);
					ytBig.removeCallbacks(ybTick[0]);
					ytBig.post(ybTick[0]);
				} else if ((ytBig.getVisibility() != View.VISIBLE) && (ytBig.getTag() != null)) {
					ytBig.setTag(null);
					ytBig.removeCallbacks(ybTick[0]);
				}
			});
			fl.addView(ytBig, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
					ViewGroup.LayoutParams.MATCH_PARENT));
			// Düğmeleri açan dokunuş, parmak kalkınca onları hemen kapatmasın
			final long[] ybOpenDown = {-1};
			ytBig.setOnTouchListener((v, e) -> e.getDownTime() == ybOpenDown[0]);
			// Karartmaya (düğmeler dışına) dokununca gizle
			ytBig.setOnClickListener(v -> {
				fsShowUntil[0] = 0;
				setVis(ytBig, false);
				setVis(webBack, false);
			});

			// Ekrana her dokunuşu yakalayan görünmez katman (dokunuşu yutmaz, alttakine geçer)
			Runnable fsHide = () -> {
				// Video durdurulmuşsa büyük düğmeler ekranda kalsın (TV'deki gibi)
				if (webFs[0] && ybPaused[0] && (ytBig.getVisibility() == View.VISIBLE)) {
					fsShowUntil[0] = System.currentTimeMillis() + 2000;
				}
				if (webFs[0] && System.currentTimeMillis() >= fsShowUntil[0]) {
					setVis(webBack, false);
					setVis(ytBig, false);
				} else if (webFs[0]) {
					webBack.postDelayed(this_fsHide[0], fsShowUntil[0] - System.currentTimeMillis() + 100);
				}
			};
			this_fsHide[0] = fsHide;
			View touchCatcher = new View(ctx);
			touchCatcher.setElevation(100 * d);
			touchCatcher.setOnTouchListener((v, e) -> {
				if (e.getActionMasked() == MotionEvent.ACTION_DOWN) lastTouch = SystemClock.uptimeMillis();
				if (webFs[0] && e.getActionMasked() == MotionEvent.ACTION_DOWN) {
					boolean wasShown = System.currentTimeMillis() < fsShowUntil[0];
					fsShowUntil[0] = System.currentTimeMillis() + 4000;
					setVis(webBack, true);
					if (isYoutube(a.getActiveFragment()) && !wasShown) {
						fsShowUntil[0] = System.currentTimeMillis() + 7000;
						ybOpenDown[0] = e.getDownTime();
						setVis(ytBig, true);
						ytJs.accept("(function(){var v=document.querySelector('video');return v?v.paused:null})()");
					}
					webBack.removeCallbacks(fsHide);
					webBack.postDelayed(fsHide, 4100);
				}
				return false;
			});
			fl.addView(touchCatcher, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
					ViewGroup.LayoutParams.MATCH_PARENT));

			// YouTube / web ekranında video tam ekranken bile her zaman görünen küçük "Ana sayfa" düğmesi
			View webHome = circle(ctx, d, IC_HOME, 46, 0xFFFFFFFF, 0xCC17181C, 0xFF3A3B42, 1, v -> home(a));
			webHome.setContentDescription("Ana sayfa");
			webHome.setElevation(18 * d);
			webHome.setVisibility(View.GONE);
			var whlp = new FrameLayout.LayoutParams((int) (46 * d), (int) (46 * d), Gravity.TOP | Gravity.START);
			whlp.setMargins((int) (10 * d), (int) (10 * d), 0, 0);
			fl.addView(webHome, whlp);

			// ---- Tarayıcı (Tasarım B + C): solda sürücü tarafı şerit, altta adres, boş sayfada
			// kısayollar. Renkler seçili temadan.
			// (YouTube, YT Müzik ve Haritalar'da görünmez; onların kendi düzeni var.)
			WebBar wbar = new WebBar(a, ctx, d);
			fl.addView(wbar.root, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
					ViewGroup.LayoutParams.MATCH_PARENT));
			// YouTube Müzik · Sürüş modu (Tasarım C)
			YtmDrive ytmD = new YtmDrive(a, ctx, d);
			fl.addView(ytmD.root, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
					ViewGroup.LayoutParams.MATCH_PARENT));
			// YouTube · açılışta hızlı erişim, izlerken video + yan liste
			YtHub ytH = new YtHub(a, ctx, d);
			fl.addView(ytH.root, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
					ViewGroup.LayoutParams.MATCH_PARENT));
			View ytSplit = circle(ctx, d, IC_SPLIT, 46, 0xFFFFFFFF, 0xCC17181C, 0xFF3A3B42, 1,
					v -> toggleYoutubeSplit(a));
			ytSplit.setContentDescription("YouTube ekranını böl");
			ytSplit.setElevation(18 * d);
			ytSplit.setVisibility(View.GONE);
			var yslp = new FrameLayout.LayoutParams((int) (46 * d), (int) (46 * d), Gravity.TOP | Gravity.START);
			yslp.setMargins((int) (10 * d), (int) (64 * d), 0, 0);
			fl.addView(ytSplit, yslp);

			// Oynatıcı alt paneli (Tasarım B): [Liste]  [Önceki] [ Oynat/Durdur ] [Sonraki]  [Menü]
			// Oynatıcı (Tasarım C · Büyük araç düğmeleri): video hafif kararır, ortada
			//   [Önceki]  [ OYNAT / DURDUR ]  [Sonraki]  — sağ altta küçük Seçenekler düğmesi
			View scrim = new View(ctx);
			scrim.setBackgroundColor(0x59000000);
			scrim.setElevation(10 * d);
			scrim.setVisibility(View.GONE);
			fl.addView(scrim, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
					ViewGroup.LayoutParams.MATCH_PARENT));
			LinearLayout pbar = new LinearLayout(ctx) {
				@Override
				public boolean dispatchTouchEvent(android.view.MotionEvent e) {
					if (e.getActionMasked() == android.view.MotionEvent.ACTION_DOWN) keepCp(a);
					return super.dispatchTouchEvent(e);
				}
			};
			pbar.setOrientation(LinearLayout.HORIZONTAL);
			pbar.setGravity(Gravity.CENTER);
			pbar.setElevation(18 * d);
			pbar.setVisibility(View.GONE);
			View pPrev = circle(ctx, d, IC_PREV, 72, 0xFFFFFFFF, 0xCC0B0B0C, 0x33FFFFFF, 1, v -> {
				var cb = a.getMediaSessionCallback();
				if (cb != null) cb.onSkipToPrevious();
			});
			LineIcon playIc = new LineIcon(IC_PAUSE, 0xFF111214, (int) (3f * d));
			ImageView pPlay = new ImageView(ctx);
			pPlay.setImageDrawable(playIc);
			int ppp = (int) (30 * d);
			pPlay.setPadding(ppp, ppp, ppp, ppp);
			GradientDrawable ppbg = new GradientDrawable();
			ppbg.setShape(GradientDrawable.OVAL);
			ppbg.setColor(AMBER);
			pPlay.setBackground(ppbg);
			pPlay.setElevation(6 * d);
			pPlay.setContentDescription("Oynat / Durdur");
			pPlay.setOnTouchListener((v, e) -> {
				int act = e.getActionMasked();
				if (act == MotionEvent.ACTION_DOWN) v.animate().scaleX(0.92f).scaleY(0.92f).setDuration(70).start();
				else if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL)
					v.animate().scaleX(1f).scaleY(1f).setDuration(120).start();
				return false;
			});
			pPlay.setOnClickListener(v -> {
				var cb = a.getMediaSessionCallback();
				if (cb == null) return;
				if (cb.isPlaying()) {
					ytKeep(findYoutubeWeb(a), 0);
					cb.onPause();
					playIc.setType(IC_PLAY2);
				} else {
					cb.onPlay();
					playIc.setType(IC_PAUSE);
				}
			});
			View pNext = circle(ctx, d, IC_NEXT, 72, 0xFFFFFFFF, 0xCC0B0B0C, 0x33FFFFFF, 1, v -> {
				var cb = a.getMediaSessionCallback();
				if (cb != null) cb.onSkipToNext();
			});
			pPrev.setContentDescription("Önceki kanal");
			pNext.setContentDescription("Sonraki kanal");
			pbar.addView(pPrev, new LinearLayout.LayoutParams((int) (72 * d), (int) (72 * d)));
			var pplp = new LinearLayout.LayoutParams((int) (110 * d), (int) (110 * d));
			pplp.setMargins((int) (32 * d), 0, (int) (32 * d), 0);
			pbar.addView(pPlay, pplp);
			pbar.addView(pNext, new LinearLayout.LayoutParams((int) (72 * d), (int) (72 * d)));
			pbar.setTag(PBAR_TAG);
			fl.addView(pbar, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
					ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
			View pMenu = circle(ctx, d, IC_SETTINGS, 50, 0xFFE6E6E8, 0xCC0B0B0C, 0x33FFFFFF, 1,
					v -> clickCp(a, R.id.control_menu_button));
			pMenu.setContentDescription("Seçenekler");
			pMenu.setElevation(18 * d);
			pMenu.setVisibility(View.GONE);
			var pmlp = new FrameLayout.LayoutParams((int) (50 * d), (int) (50 * d), Gravity.BOTTOM | Gravity.END);
			pmlp.setMargins(0, 0, (int) (16 * d), (int) (16 * d));
			fl.addView(pMenu, pmlp);

			// Tam ekran videoda altta süre çubuğu: geçen süre — kaydırılabilir çubuk — toplam süre
			// (canlı yayında görünmez)
			LinearLayout vSeek = new LinearLayout(ctx) {
				@Override
				public boolean dispatchTouchEvent(android.view.MotionEvent e) {
					keepCp(a);
					return super.dispatchTouchEvent(e);
				}
			};
			vSeek.setOrientation(LinearLayout.HORIZONTAL);
			vSeek.setGravity(Gravity.CENTER_VERTICAL);
			vSeek.setPadding((int) (16 * d), 0, (int) (16 * d), 0);
			GradientDrawable vsbg = new GradientDrawable();
			vsbg.setCornerRadius(24 * d);
			vsbg.setColor(0xCC0B0B0C);
			vsbg.setStroke((int) d, 0x33FFFFFF);
			vSeek.setBackground(vsbg);
			vSeek.setElevation(18 * d);
			vSeek.setVisibility(View.GONE);
			TextView vsPos = new TextView(ctx);
			vsPos.setTextColor(0xFFFFFFFF);
			vsPos.setTextSize(15);
			vsPos.setTypeface(Typeface.DEFAULT_BOLD);
			vsPos.setText("0:00");
			TextView vsDur = new TextView(ctx);
			vsDur.setTextColor(0xFFB8B9BF);
			vsDur.setTextSize(15);
			vsDur.setTypeface(Typeface.DEFAULT_BOLD);
			vsDur.setText("0:00");
			android.widget.SeekBar vsBar = new android.widget.SeekBar(ctx);
			vsBar.setMax(1000);
			vsBar.setProgressTintList(android.content.res.ColorStateList.valueOf(AMBER));
			vsBar.setThumbTintList(android.content.res.ColorStateList.valueOf(AMBER));
			vsBar.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(0x55FFFFFF));
			vsBar.setPadding((int) (14 * d), (int) (10 * d), (int) (14 * d), (int) (10 * d));
			long[] vsDurMs = {0};
			boolean[] vsDrag = {false};
			vsBar.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
				@Override
				public void onProgressChanged(android.widget.SeekBar sb, int p, boolean user) {
					if (user && (vsDurMs[0] > 0)) vsPos.setText(fmtTime(vsDurMs[0] * p / 1000));
				}

				@Override
				public void onStartTrackingTouch(android.widget.SeekBar sb) {
					vsDrag[0] = true;
				}

				@Override
				public void onStopTrackingTouch(android.widget.SeekBar sb) {
					vsDrag[0] = false;
					var cb = a.getMediaSessionCallback();
					if ((cb != null) && (vsDurMs[0] > 0)) cb.onSeekTo(vsDurMs[0] * sb.getProgress() / 1000);
				}
			});
			vSeek.addView(vsPos);
			vSeek.addView(vsBar, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
			vSeek.addView(vsDur);
			var vsklp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (int) (50 * d),
					Gravity.BOTTOM);
			vsklp.setMargins((int) (88 * d), 0, (int) (82 * d), (int) (18 * d));
			fl.addView(vSeek, vsklp);
			boolean[] vsOn = {false};
			Runnable[] vsTick = new Runnable[1];
			vsTick[0] = () -> {
				if (!vsOn[0]) {
					setVis(vSeek, false);
					return;
				}
				long vs_pos = 0, vs_dur = 0;
				boolean vs_live = true;
				try {
					var vs_cb = a.getMediaSessionCallback();
					PlayableItem vs_cur = a.getCurrentPlayable();
					if ((vs_cb != null) && (vs_cur != null) && !vs_cur.isStream()) {
						vs_live = false;
						var vs_st = vs_cb.getPlaybackState();
						if (vs_st != null) {
							vs_pos = vs_st.getPosition();
							if (vs_cb.isPlaying() && (vs_st.getLastPositionUpdateTime() > 0))
								vs_pos += (long) ((SystemClock.elapsedRealtime() - vs_st.getLastPositionUpdateTime())
										* vs_st.getPlaybackSpeed());
						}
						var vs_md = vs_cb.getSession().getController().getMetadata();
						if (vs_md != null) vs_dur = vs_md.getLong(android.support.v4.media.MediaMetadataCompat.METADATA_KEY_DURATION);
					}
				} catch (Exception ignore) {
				}
				boolean vs_show = !vs_live && (vs_dur > 0);
				setVis(vSeek, vs_show);
				if (vs_show) {
					vsDurMs[0] = vs_dur;
					vs_pos = Math.max(0, Math.min(vs_pos, vs_dur));
					if (!vsDrag[0]) {
						vsBar.setProgress((int) (vs_pos * 1000 / vs_dur));
						String vs_ps = fmtTime(vs_pos);
						if (!vs_ps.contentEquals(vsPos.getText())) vsPos.setText(vs_ps);
					}
					String vs_ds = fmtTime(vs_dur);
					if (!vs_ds.contentEquals(vsDur.getText())) vsDur.setText(vs_ds);
				}
				vSeek.postDelayed(vsTick[0], 500);
			};

			View tvBack = circle(ctx, d, IC_BACK, 56, AMBER, 0xCC0B0B0C, 0x66D9B25E, 1,
					v -> { if (!seyirBack(a)) a.onBackPressed(); });
			tvBack.setContentDescription("Geri");
			tvBack.setElevation(18 * d);
			tvBack.setVisibility(View.GONE);
			var tblp = new FrameLayout.LayoutParams((int) (56 * d), (int) (56 * d), Gravity.BOTTOM | Gravity.START);
			tblp.setMargins((int) (16 * d), 0, 0, (int) (16 * d));
			// Sol altta üst üste: Geri (en altta), Ana sayfa, sesli asistan — sürücü tarafı
			View tvHome = circle(ctx, d, IC_HOME, 56, 0xFFFFFFFF, 0xCC0B0B0C, 0x55FFFFFF, 1, v -> home(a));
			tvHome.setContentDescription("Ana sayfa");
			tvHome.setElevation(18 * d);
			tvHome.setVisibility(View.GONE);
			var thlp = new FrameLayout.LayoutParams((int) (56 * d), (int) (56 * d), Gravity.BOTTOM | Gravity.START);
			thlp.setMargins((int) (16 * d), 0, 0, (int) (84 * d));
			fl.addView(tvHome, thlp);
			View tvMic = circle(ctx, d, IC_MIC, 56, 0xFF111214, AMBER, AMBER, 1, v -> SeyirAi.voice(a));
			tvMic.setContentDescription("Sesli asistan");
			tvMic.setElevation(18 * d);
			tvMic.setVisibility(View.GONE);
			var tmlp = new FrameLayout.LayoutParams((int) (56 * d), (int) (56 * d), Gravity.BOTTOM | Gravity.START);
			tmlp.setMargins((int) (16 * d), 0, 0, (int) (152 * d));
			fl.addView(tvMic, tmlp);
			fl.addView(tvBack, tblp);

			// ---- Seyir oynatıcısı: listelerde Fermata'nın eski alt çubuğunun yerine ----
			// Koyu kart: üstte ince altın ilerleme çizgisi, solda kanal / radyo simgesi,
			// ortada ad + "CANLI" / süre, sağda önceki · oynat · sonraki.
			LinearLayout lbar = new LinearLayout(ctx);
			lbar.setOrientation(LinearLayout.VERTICAL);
			GradientDrawable lbbg = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
					new int[]{0xF7232429, 0xF718191D});
			lbbg.setCornerRadius(24 * d);
			lbbg.setStroke((int) d, 0xFF3A332A);
			lbar.setBackground(lbbg);
			lbar.setElevation(14 * d);
			lbar.setClipToOutline(true);
			lbar.setVisibility(View.GONE);
			FrameLayout ltrack = new FrameLayout(ctx);
			ltrack.setBackgroundColor(0x22FFFFFF);
			View lfill = new View(ctx);
			lfill.setBackgroundColor(AMBER);
			lfill.setPivotX(0);
			lfill.setScaleX(0f);
			ltrack.addView(lfill, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
					ViewGroup.LayoutParams.MATCH_PARENT));
			lbar.addView(ltrack, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (int) (3 * d)));
			LinearLayout lrow = new LinearLayout(ctx);
			lrow.setOrientation(LinearLayout.HORIZONTAL);
			lrow.setGravity(Gravity.CENTER_VERTICAL);
			lrow.setPadding((int) (10 * d), (int) (8 * d), (int) (10 * d), (int) (8 * d));
			lbar.addView(lrow, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
					ViewGroup.LayoutParams.WRAP_CONTENT));
			// Sol: simge + ad (dokununca oynatıcıya / tam ekrana geçer)
			LinearLayout linfo = new LinearLayout(ctx);
			linfo.setOrientation(LinearLayout.HORIZONTAL);
			linfo.setGravity(Gravity.CENTER_VERTICAL);
			linfo.setClickable(true);
			linfo.setOnClickListener(v -> a.goToCurrent());
			LineIcon artIc = new LineIcon(IC_RADIO, AMBER, (int) (2 * d));
			ImageView lart = new ImageView(ctx);
			lart.setImageDrawable(artIc);
			int lap = (int) (13 * d);
			lart.setPadding(lap, lap, lap, lap);
			GradientDrawable labg = new GradientDrawable();
			labg.setCornerRadius(16 * d);
			labg.setColor(0xFF2A2418);
			labg.setStroke((int) d, 0x66E0A34A);
			lart.setBackground(labg);
			linfo.addView(lart, new LinearLayout.LayoutParams((int) (52 * d), (int) (52 * d)));
			LinearLayout ltexts = new LinearLayout(ctx);
			ltexts.setOrientation(LinearLayout.VERTICAL);
			ltexts.setPadding((int) (12 * d), 0, (int) (8 * d), 0);
			TextView ltitle = new TextView(ctx);
			ltitle.setTextSize(17);
			ltitle.setTypeface(Typeface.DEFAULT_BOLD);
			ltitle.setTextColor(0xFFF2F2F3);
			ltitle.setSingleLine(true);
			ltitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
			ltexts.addView(ltitle);
			LinearLayout lsubRow = new LinearLayout(ctx);
			lsubRow.setOrientation(LinearLayout.HORIZONTAL);
			lsubRow.setGravity(Gravity.CENTER_VERTICAL);
			TextView llive = new TextView(ctx);
			llive.setText("● CANLI");
			llive.setTextSize(10);
			llive.setTypeface(Typeface.DEFAULT_BOLD);
			llive.setTextColor(0xFFFFFFFF);
			llive.setPadding((int) (6 * d), (int) (2 * d), (int) (7 * d), (int) (2 * d));
			GradientDrawable llbg = new GradientDrawable();
			llbg.setCornerRadius(6 * d);
			llbg.setColor(0xFFC0392B);
			llive.setBackground(llbg);
			var lllp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
					ViewGroup.LayoutParams.WRAP_CONTENT);
			lllp.setMargins(0, 0, (int) (8 * d), 0);
			lsubRow.addView(llive, lllp);
			TextView lsub = new TextView(ctx);
			lsub.setTextSize(13);
			lsub.setTextColor(0xFFA9AAB0);
			lsub.setSingleLine(true);
			lsub.setEllipsize(android.text.TextUtils.TruncateAt.END);
			lsubRow.addView(lsub);
			ltexts.addView(lsubRow);
			linfo.addView(ltexts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
			lrow.addView(linfo, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
			// Sağ: önceki · oynat · sonraki
			View lPrev = circle(ctx, d, IC_PREV, 52, 0xFFE6E6E8, 0x00000000, 0x00000000, 0, v -> {
				var cb = a.getMediaSessionCallback();
				if (cb != null) cb.onSkipToPrevious();
			});
			LineIcon lplayIc = new LineIcon(IC_PAUSE, 0xFF111214, (int) (2.4f * d));
			ImageView lPlay = new ImageView(ctx);
			lPlay.setImageDrawable(lplayIc);
			lPlay.setPadding((int) (22 * d), (int) (14 * d), (int) (22 * d), (int) (14 * d));
			GradientDrawable lpbg = new GradientDrawable();
			lpbg.setCornerRadius(28 * d);
			lpbg.setColor(AMBER);
			lPlay.setBackground(lpbg);
			lPlay.setContentDescription("Oynat / Durdur");
			View lNext = circle(ctx, d, IC_NEXT, 52, 0xFFE6E6E8, 0x00000000, 0x00000000, 0, v -> {
				var cb = a.getMediaSessionCallback();
				if (cb != null) cb.onSkipToNext();
			});
			lrow.addView(lPrev, new LinearLayout.LayoutParams((int) (52 * d), (int) (52 * d)));
			var lplp = new LinearLayout.LayoutParams((int) (76 * d), (int) (54 * d));
			lplp.setMargins((int) (6 * d), 0, (int) (6 * d), 0);
			lrow.addView(lPlay, lplp);
			lrow.addView(lNext, new LinearLayout.LayoutParams((int) (52 * d), (int) (52 * d)));
			// Radyo kaydı (yalnız radyoda görünür; kayıtta kırmızı)
			View lRec = circle(ctx, d, IC_REC, 46, 0xFFFF5252, 0xFF1F2025, 0xFF34353B, 1, v -> {
				Extra.toggleRecord(a);
				v.postDelayed(() -> recStyle(v), 300);
			});
			lRec.setContentDescription("Radyoyu kaydet");
			lRec.setVisibility(View.GONE);
			var lrlp = new LinearLayout.LayoutParams((int) (46 * d), (int) (46 * d));
			lrlp.setMargins((int) (6 * d), 0, 0, 0);
			lrow.addView(lRec, lrlp);
			var lblp = new FrameLayout.LayoutParams((int) (720 * d), ViewGroup.LayoutParams.WRAP_CONTENT,
					Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
			fl.addView(lbar, lblp);

			// Oynatıcı kartının yazılarını / düğmesini / ilerlemesini güncelle
			Runnable lUpdate = () -> {
				var lCb = a.getMediaSessionCallback();
				PlayableItem lCur = a.getCurrentPlayable();
				if ((lCb == null) || (lCur == null)) return;
				String lNm = (lCur.getName() == null) ? "" : lCur.getName().replaceFirst("^\\d+\\.\\s*", "");
				if (!lNm.contentEquals(ltitle.getText())) ltitle.setText(lNm);
				setVis(lRec, Extra.canRecord(lCur) || Extra.recOn);
				recStyle(lRec);
				boolean lPlaying = lCb.isPlaying();
				lplayIc.setType(lPlaying ? IC_PAUSE : IC_PLAY2);
				boolean lTvItem = lCur.getClass().getName().contains(".addon.tv.");
				boolean lLive = lCur.isStream();
				artIc.setType(lTvItem ? IC_TV : lLive ? IC_RADIO : lCur.isVideo() ? IC_PLAY : IC_MUSIC);
				setVis(llive, lLive);
				String lSubTxt;
				float lFrac = 0f;
				if (lLive) {
					lSubTxt = lPlaying ? (lTvItem ? "Canlı yayın" : "Canlı radyo") : "Duraklatıldı";
				} else {
					long lPos = 0, lDur = 0;
					try {
						var lSt = lCb.getPlaybackState();
						if (lSt != null) {
							lPos = lSt.getPosition();
							if (lPlaying && (lSt.getLastPositionUpdateTime() > 0))
								lPos += (long) ((SystemClock.elapsedRealtime() - lSt.getLastPositionUpdateTime())
										* lSt.getPlaybackSpeed());
						}
						var lMd = lCb.getSession().getController().getMetadata();
						if (lMd != null) lDur = lMd.getLong(android.support.v4.media.MediaMetadataCompat.METADATA_KEY_DURATION);
					} catch (Exception ignore) {
					}
					if (lDur > 0) {
						lPos = Math.max(0, Math.min(lPos, lDur));
						lFrac = lPos / (float) lDur;
						lSubTxt = fmtTime(lPos) + " / " + fmtTime(lDur);
					} else {
						lSubTxt = lPlaying ? "Çalıyor" : "Duraklatıldı";
					}
				}
				if (!lSubTxt.contentEquals(lsub.getText())) lsub.setText(lSubTxt);
				ltrack.setVisibility(lLive ? View.INVISIBLE : View.VISIBLE);
				if (lfill.getScaleX() != lFrac) lfill.setScaleX(lFrac);
			};
			lPlay.setOnClickListener(v -> {
				var cb = a.getMediaSessionCallback();
				if (cb == null) return;
				if (cb.isPlaying()) {
					ytKeep(findYoutubeWeb(a), 0);
					cb.onPause();
				}
				else cb.onPlay();
				v.postDelayed(lUpdate, 250);
			});
			Runnable[] lTick = new Runnable[1];
			lTick[0] = () -> {
				if (lbar.getVisibility() != View.VISIBLE) return;
				try {
					lUpdate.run();
				} catch (Throwable ex) {
					Guard.log("oynatıcı kartı", ex);
				}
				lbar.postDelayed(lTick[0], 500);
			};

			ViewTreeObserver.OnGlobalLayoutListener l0 = () -> {
				menuFront(a, fl, d);
				ActivityFragment f = a.getActiveFragment();
				boolean home0 = f instanceof HomeFragment;
				boolean video = a.isVideoMode();
				Extra.track(a);
				// Bölünmüş görünüm: bir yanda oynatıcı, öbür yanda kanal / müzik listesi
				BodyLayout bl = a.getBody();
				boolean split = video && (bl != null) && bl.isBothMode();
				boolean full = video && !split;
				boolean show = (f != null) && !home0 && !full;

				// Fermata'nın alt menüsü her zaman gizli
				View nb = a.getNavBar();
				if (nb != null && nb.getVisibility() != View.GONE) nb.setVisibility(View.GONE);

				// Fermata'nın yuvarlak düğmesi: video dışında gizli (işini alt çubuk yapıyor)
				View fb = a.getFloatingButton();
				if (fb != null && fb.getVisibility() == View.VISIBLE) fb.setVisibility(View.GONE);

				// Video izlerken Fermata'nın üst çubuğu da gizli: ekranda sadece video ve oynatıcı kartı
				ToolBarView vtb = a.getToolBar();
				if (full && vtb != null && vtb.getVisibility() != View.GONE) vtb.setVisibility(View.GONE);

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

				boolean webMin = show && isWeb(f);
				boolean barShow = show && !webMin;
				boolean browser = show && WebBar.isBrowser(a, f);
				wbar.update(browser);
				boolean ytm = show && Dock.isYtMusic(a, f);
				ytmD.update(ytm);
				// Normal YouTube (ayar): Seyir'in YouTube ekranı (hızlı erişim, yan liste, bölme) kapalı,
				// YouTube kendi sayfası ve oynatıcısıyla açılır; Seyir'in Geri / Ana sayfa düğmeleri kalır
				boolean ytp = show && isYoutube(f) && !ytPlain(a);
				ytH.update(ytp);
				if (bar.getVisibility() != (barShow ? View.VISIBLE : View.GONE))
					bar.setVisibility(barShow ? View.VISIBLE : View.GONE);
				setVis(webBackHome, webMin && !browser && !ytm && !ytp);

				// Seyir oynatıcısı: listelerde / ayarlarda bir şey çalıyorsa (YouTube ve web hariç)
				boolean lShow = show && !isWeb(f) && !isYoutube(f) && !isYoutubePlaying(a)
						&& (a.getCurrentPlayable() != null);
				if (lShow != (lbar.getVisibility() == View.VISIBLE)) {
					setVis(lbar, lShow);
					if (lShow) {
						lbar.removeCallbacks(lTick[0]);
						lbar.post(lTick[0]);
					}
				}
				int lbarSpace = lShow ? (((lbar.getHeight() > 0) ? lbar.getHeight() : (int) (73 * d))
						+ (int) (8 * d)) : 0;

				// İçerik alt çubuğun altında kalmasın
				int reserve = barShow ? barH : 0;
				View cp = a.getControlPanel();
				if (cp != null) styleControlPanel(cp, d);
				int side = (int) (10 * d);
				int cpBottom = barShow ? (reserve + lbarSpace) : (home0 ? 0 : side);
				if (cp != null && cp.getLayoutParams() instanceof
						androidx.constraintlayout.widget.ConstraintLayout.LayoutParams clp
						&& (clp.bottomMargin != cpBottom || clp.leftMargin != side)) {
					clp.bottomMargin = cpBottom;
					clp.leftMargin = side;
					clp.rightMargin = side;
					cp.setLayoutParams(clp);
				}
				View body = a.getBody();
				int wbarSpace = (browser ? wbar.height() : 0) + ytH.bottomSpace()
						+ ((phoneR && (browser || ytm || ytp)) ? (int) (RAIL_DP * d) : 0);
				if (body != null && body.getLayoutParams() instanceof
						androidx.constraintlayout.widget.ConstraintLayout.LayoutParams blp
						&& blp.goneBottomMargin != reserve + lbarSpace + wbarSpace) {
					blp.goneBottomMargin = reserve + lbarSpace + wbarSpace;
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
					liftH[0] = lift;
					// Oynatıcı kartı alt çubuğun hemen üstünde, ekran genişliğine sığsın
					var llp = (FrameLayout.LayoutParams) lbar.getLayoutParams();
					int lbm = lift + barH + (int) (4 * d);
					int lw = Math.min((int) (720 * d), Math.max(0, fl.getWidth() - (int) (20 * d)));
					if ((llp.bottomMargin != lbm) || ((lw > 0) && (llp.width != lw))) {
						llp.bottomMargin = lbm;
						if (lw > 0) llp.width = lw;
						lbar.setLayoutParams(llp);
					}
				}

				updateRadioVisual(a, fl, video);
				View cpv = a.getControlPanel();
				boolean web = isWeb(f);
				boolean vbShow = full && !web && !home0
						&& ((cpv == null) || (cpv.getVisibility() == View.VISIBLE));
				fitPlayerBar(pbar, fl, d);
				setVis(videoBar, vbShow);
				hideVideoInfo(a, vbShow, vsub);
				if (web) hideYoutubeInfo(a);
				// Tam ekran TV'de Fermata'nın ince paneli yerine bizim büyük panelimiz
				setVis(pbar, vbShow);
				setVis(scrim, vbShow);
				setVis(pMenu, vbShow);
				if (vbShow != vsOn[0]) {
					vsOn[0] = vbShow;
					vSeek.removeCallbacks(vsTick[0]);
					vsTick[0].run();
				}
				setVis(tvBack, vbShow);
				setVis(tvHome, vbShow);
				setVis(tvMic, vbShow);
				Extra.tvFull = full && !web && !home0;
				setVis(vrec, vbShow && (Extra.canRecord(a.getCurrentPlayable()) || Extra.recOn));
				if (vbShow) recStyle(vrec);
				boolean ytCur = isYoutubePlaying(a);
				if (cpv != null) {
					// Fermata'nın eski alt oynatıcı çubuğu ana sayfada, web / YouTube / YT Müzik
					// sayfalarında ve YouTube çalarken görünmesin. Ekrandan kaydırmak yetmiyordu:
					// yeri boş kalıp sayfanın altında siyah bir bant bırakıyordu, boyunu da sıfırla.
					// Yalnız TV / radyo / müzik listelerinde kalsın (ayarlar vb. ekranlarda da görünmesin)
					boolean hideCp = true; // eski oynatıcı hiçbir yerde görünmesin: yerine Seyir oynatıcısı
					float ty = hideCp ? cpv.getHeight() * 3f + 400 : 0f;
					if (cpv.getTranslationY() != ty) cpv.setTranslationY(ty);
					ViewGroup.LayoutParams cph = cpv.getLayoutParams();
					int wantH = hideCp ? 1 : ViewGroup.LayoutParams.WRAP_CONTENT;
					if ((cph != null) && (cph.height != wantH)) {
						cph.height = wantH;
						cpv.setLayoutParams(cph);
					}
					float wantA = hideCp ? 0f : 1f;
					if (cpv.getAlpha() != wantA) cpv.setAlpha(wantA);
				}
				if (vbShow) {
					var cbp = a.getMediaSessionCallback();
					playIc.setType(((cbp != null) && cbp.isPlaying()) ? IC_PAUSE : IC_PLAY2);
				}
				if (vbShow) {
					PlayableItem cur = a.getCurrentPlayable();
					String vt = ((cur == null) || (cur.getName() == null)) ? "" : cur.getName();
					vt = vt.replaceFirst("^\\d+\\.\\s*", ""); // "1. TRT 1" → "TRT 1"
					if (!vt.contentEquals(vtitle.getText())) vtitle.setText(vt);
					setVis(live, (cur != null) && cur.isStream());
				}

				// Video tam ekranken alt çubuk gizli: YouTube / web'de köşedeki ana sayfa düğmesi kalsın
				setVis(webHome, isWeb(f) && !show && !vbShow);
				// Geri düğmesi: normal web ekranında hep, tam ekranda dokununca 4 sn
				webFs[0] = isWeb(f) && !show && !vbShow;
				if (!(webFs[0] && isYoutube(f))) setVis(ytBig, false);
				// YouTube tam ekranda YouTube'un kendi oynatıcı düğmeleri gizli: yalnızca Seyir'in büyük düğmeleri
				ytHideOwn(a, webFs[0] && isYoutube(f));
				setVis(webBack, ((show && isWeb(f)) && !browser && !ytm && !ytp)
						|| (webFs[0] && System.currentTimeMillis() < fsShowUntil[0]));
				// Yatay ekranda web sayfası soldan 64 dp kayar: düğmeler bu boş şeritte durur,
				// YT Müzik / Haritalar'ın sol menüsünü kapatmaz.
				boolean land = fl.getWidth() > fl.getHeight();
				boolean strip = (show && isWeb(f)) && land && !browser;
				int stripW = (strip || ((ytm || ytp) && !phoneR)) ? (int) (64 * d) : (browser ? wbar.railW : 0);
				int rightW = ytH.rightSpace();
				if (body != null && body.getLayoutParams() instanceof
						androidx.constraintlayout.widget.ConstraintLayout.LayoutParams slp
						&& ((slp.leftMargin != stripW) || (slp.rightMargin != rightW))) {
					slp.leftMargin = stripW;
					slp.setMarginStart(stripW);
					slp.rightMargin = rightW;
					slp.setMarginEnd(rightW);
					body.setLayoutParams(slp);
				}
				int wbWant = liftH[0] + ((webFs[0] || strip) ? (int) (16 * d) : webBackBottom);
				int wbLeft = strip ? (int) (7 * d) : (int) (12 * d);
				var wb1 = (FrameLayout.LayoutParams) webBack.getLayoutParams();
				if ((wb1.bottomMargin != wbWant) || (wb1.leftMargin != wbLeft)) {
					wb1.bottomMargin = wbWant;
					wb1.leftMargin = wbLeft;
					webBack.setLayoutParams(wb1);
				}
				var wb3 = (FrameLayout.LayoutParams) webBackHome.getLayoutParams();
				int whWant = wbWant + (int) (64 * d);
				if ((wb3.bottomMargin != whWant) || (wb3.leftMargin != wbLeft)) {
					wb3.bottomMargin = whWant;
					wb3.leftMargin = wbLeft;
					webBackHome.setLayoutParams(wb3);
				}
				setVis(ytSplit, isYoutube(f) && !show && !vbShow && !ytPlain(a));
				setVis(splitBtn, isYoutube(f) || (video && !home0 && !isWeb(f)));
				if (isYoutube(f)) applyYoutubeSplit(a, false);

				if (!show) return;
				CharSequence t = f.getTitle();
				if (t == null) t = "";
				if (!t.toString().contentEquals(title.getText())) title.setText(t);

				BrowsableItem root = rootParent(f);
				boolean tv = f.getClass().getSimpleName().startsWith("Tv");
				setVis(add, (root != null) && (tv || f instanceof FoldersFragment));
				boolean lib = f instanceof MediaLibFragment;
				setVis(grid, lib);
				if (lib) gridIcon.setType(a.isGridView() ? IC_ROWS : IC_GRID);
			};
			// Yerleşim döngüye girip ekranı dondurmasın (saniyede en çok 40 kez) ve
			// buradaki bir hata uygulamayı kapatmasın
			long[] lBudget = {0, 0};
			ViewTreeObserver.OnGlobalLayoutListener l = () -> {
				long now = SystemClock.uptimeMillis();
				if (now - lBudget[0] > 1000) {
					lBudget[0] = now;
					lBudget[1] = 0;
				}
				if (++lBudget[1] > 40) {
					if (lBudget[1] == 41) {
						Guard.log("yerleşim döngüsü", new IllegalStateException("layout loop"));
						fl.postDelayed(fl::requestLayout, 1200);
					}
					return;
				}
				try {
					l0.onGlobalLayout();
				} catch (Throwable ex) {
					Guard.log("yerleşim", ex);
				}
			};
			fl.getViewTreeObserver().addOnGlobalLayoutListener(l);
			fl.requestLayout();
		}

		private static final String PBAR_TAG = "seyir_pbar";

		private static String fmtTime(long ms) {
			long t = ms / 1000;
			long h = t / 3600, m = (t / 60) % 60, sec = t % 60;
			return (h > 0) ? String.format(java.util.Locale.ROOT, "%d:%02d:%02d", h, m, sec)
					: String.format(java.util.Locale.ROOT, "%d:%02d", m, sec);
		}
		private static long ytSplitApplied;

		/** TV / radyo: görüntü + liste yan yana ↔ tam ekran. */
		static void toggleSplit(MainActivityDelegate a) {
			try {
				BodyLayout b = a.getBody();
				if (b == null) return;
				if (b.isBothMode()) {
					b.setMode(BodyLayout.Mode.VIDEO);
				} else {
					b.setMode(BodyLayout.Mode.BOTH);
				}
			} catch (Exception ignore) {
			}
		}

		private static boolean ytSplitOn(MainActivityDelegate a) {
			if (ytPlain(a)) return false;
			return a.getContext().getSharedPreferences("seyir_home", Context.MODE_PRIVATE)
					.getBoolean("yt_split", false);
		}

		/** YouTube: video solda, sıradaki videolar / sayfa sağda. Seçim hatırlanır. */
		/** Ayar: YouTube normal (kendi sayfası ve oynatıcısı) mı açılsın. */
		static boolean ytPlain(MainActivityDelegate a) {
			try {
				return a.getPrefs().getBooleanPref(Drive.YT_PLAIN);
			} catch (Throwable ex) {
				return true;
			}
		}

		static void toggleYoutubeSplit(MainActivityDelegate a) {
			boolean on = !ytSplitOn(a);
			a.getContext().getSharedPreferences("seyir_home", Context.MODE_PRIVATE).edit()
					.putBoolean("yt_split", on).apply();
			applyYoutubeSplit(a, true);
		}

		static void applyYoutubeSplit(MainActivityDelegate a, boolean now) {
			long t = SystemClock.uptimeMillis();
			if (!now && (t - ytSplitApplied < 1500)) return;
			ytSplitApplied = t;
			View v = findYoutubeWeb(a);
			if (!(v instanceof android.webkit.WebView wv)) return;
			// Küçük ekrandayken bölme yok: orada video tüm alanı kaplasın
			boolean on = ytSplitOn(a) && isYoutube(a.getActiveFragment());
			wv.evaluateJavascript(YT_LAYOUT_JS + "document.documentElement.classList.toggle('seyir-split', " + on + ");" +
					"window.dispatchEvent(new Event('resize'));", null);
		}
		private static boolean ytExitPosted;

		/**
		 * Oynatıcı paneli genişliği uygulama açılırken bir kez hesaplanıyordu: telefon dik
		 * açıldıysa yatayda da dar kalıyor, sağdaki ayar düğmesi kenara sıkışıyordu.
		 * Her yerleşimde ekran genişliğine göre yeniden ayarla; dar ekranda düğmeleri küçült.
		 */
		/**
		 * Fermata'nın menüleri (uzun basma menüsü, araç / kontrol menüleri, asistan penceresi)
		 * açıkken Seyir'in oynatıcı kartı ve düğmeleri menünün önüne geçmesin: menü açıkken
		 * Fermata ekranını tümüyle öne alır, kapanınca eski yerine bırakır.
		 */
		private static void menuFront(MainActivityDelegate a, FrameLayout fl, float d) {
			try {
				View root = a.findViewById(R.id.main_activity);
				if (root == null) return;
				View top = root;
				while ((top.getParent() instanceof View pv) && (pv != fl)) top = pv;
				if (top.getParent() != fl) return;
				boolean open = menuOpen(a, R.id.context_menu) || menuOpen(a, R.id.tool_menu)
						|| menuOpen(a, R.id.control_menu) || menuOpen(a, R.id.nav_menu_view);
				float z = open ? (200 * d) : 0f;
				if (top.getTranslationZ() != z) top.setTranslationZ(z);
			} catch (Throwable ignore) {
			}
		}

		private static boolean menuOpen(MainActivityDelegate a, int id) {
			View m = a.findViewById(id);
			return (m != null) && (m.getVisibility() == View.VISIBLE);
		}

		private static void fitPlayerBar(LinearLayout pbar, FrameLayout fl, float d) {
			int w = fl.getWidth(), h = fl.getHeight();
			if ((w <= 0) || (h <= 0)) return;
			// Tasarım C: kısa kenara göre büyüklük (dar / alçak ekranda biraz küçülür)
			float m = Math.min(w, h) / d;
			boolean compact = m < 360;
			int side = (int) ((compact ? 60 : 72) * d);
			int play = (int) ((compact ? 88 : 110) * d);
			int gap = (int) ((compact ? 22 : 32) * d);
			for (int i = 0, n = pbar.getChildCount(); i < n; i++) {
				View c = pbar.getChildAt(i);
				var clp = (LinearLayout.LayoutParams) c.getLayoutParams();
				boolean isPlay = (i == 1);
				int sz = isPlay ? play : side;
				int mg = isPlay ? gap : 0;
				if (clp.width != sz || clp.height != sz || clp.leftMargin != mg) {
					clp.width = sz;
					clp.height = sz;
					clp.leftMargin = mg;
					clp.rightMargin = mg;
					c.setLayoutParams(clp);
					if (isPlay) {
						int pp = (int) (sz * 0.28f);
						c.setPadding(pp, pp, pp, pp);
					} else {
						int pp = (int) (sz * 0.27f);
						c.setPadding(pp, pp, pp, pp);
					}
				}
			}
		}

		/** YouTube tam ekranında Fermata'nın üste yazdığı başlık / küçük resim / "ExtRoot" yazısı gizli. */
		private static void hideYoutubeInfo(MainActivityDelegate a) {
			try {
				Context ctx = a.getContext();
				int id = ctx.getResources().getIdentifier("ytVideoView", "id", ctx.getPackageName());
				View v = (id == 0) ? null : a.findViewById(id);
				if (!(v instanceof VideoView vv)) return;
				View info = vv.getVideoInfoView();
				if ((info != null) && (info.getAlpha() != 0f)) info.setAlpha(0f);
			} catch (Throwable ignore) {
			}
		}

		/**
		 * Panel birkaç saniye dokunulmayınca gizleniyor. Bizim panele dokunulduğunu Fermata
		 * bilmediği için tam basarken gizlenebiliyordu: dokunur dokunmaz süreyi yeniden başlat.
		 */
		private static void keepCp(MainActivityDelegate a) {
			View cp = a.getControlPanel();
			if (!(cp instanceof ViewGroup g)) return;
			android.view.MotionEvent ev = android.view.MotionEvent.obtain(0, 0,
					android.view.MotionEvent.ACTION_CANCEL, 0, 0, 0);
			try {
				g.onInterceptTouchEvent(ev);
			} catch (Exception ignore) {
			} finally {
				ev.recycle();
			}
		}

		/** Fermata panelindeki bir düğmeye (liste, menü) bizim panelden basar. */
		private static void clickCp(MainActivityDelegate a, int id) {
			View cp = a.getControlPanel();
			View b = (cp == null) ? null : cp.findViewById(id);
			if (b != null) b.performClick();
		}

		/**
		 * Fermata'nın videonun üstüne yazdığı soluk başlık / program yazısı bizim çubuğumuzla üst üste
		 * biniyordu: çubuk görünürken onu gizle, program bilgisini çubuğun alt satırına al.
		 */
		private static void hideVideoInfo(MainActivityDelegate a, boolean barShown, TextView sub) {
			VideoView vv;
			try {
				vv = a.getBody().getVideoView();
			} catch (Exception ex) {
				return;
			}
			if (vv == null) return;
			View info = vv.getVideoInfoView();
			if (info == null) return;
			if (barShown) {
				java.util.List<String> texts = new java.util.ArrayList<>();
				collectTexts(info, texts);
				String prog = "";
				for (int i = 1; i < texts.size(); i++) {
					if (!texts.get(i).isEmpty()) {
						prog = texts.get(i);
						break;
					}
				}
				if (!prog.contentEquals(sub.getText())) sub.setText(prog);
				setVis(sub, !prog.isEmpty());
				if (info.getAlpha() != 0f) info.setAlpha(0f);
			} else if (info.getAlpha() != 1f) {
				info.setAlpha(1f);
			}
		}

		private static void collectTexts(View v, java.util.List<String> out) {
			if (v instanceof TextView tv) {
				CharSequence t = tv.getText();
				out.add((t == null) ? "" : t.toString().trim());
			} else if (v instanceof ViewGroup g) {
				for (int i = 0; i < g.getChildCount(); i++) collectTexts(g.getChildAt(i), out);
			}
		}

		private static boolean videoWasOn;
		/** Kendiliğinden bölünmüş görünüme alınan son yayın (aynı yayında tekrar zorlamamak için). */
		private static PlayableItem autoSplitItem;
		private static long videoStart;

		/**
		 * Radyo (görüntüsüz yayın) çalarken siyah ekran yerine animasyon gösterir.
		 * Görüntü gelmezse 2,5 saniye sonra animasyon açılır; görüntü gelince kapanır.
		 */
		private static void updateRadioVisual(MainActivityDelegate a, FrameLayout fl, boolean video) {
			VideoView vv;
			try {
				vv = a.getBody().getVideoView();
			} catch (Exception ex) {
				return;
			}
			if (vv == null) return;
			View ov = vv.findViewWithTag(RadioVisual.TAG);
			boolean radio = false;
			String name = "";
			long now = SystemClock.uptimeMillis();

			if (video) {
				if (!videoWasOn) {
					videoWasOn = true;
					videoStart = now;
					fl.postDelayed(fl::requestLayout, 2600);
				}
				PlayableItem p = a.getCurrentPlayable();
				MediaEngine eng = null;
				try {
					eng = a.getMediaSessionCallback().getEngine();
				} catch (Exception ignore) {
				}
				boolean noPicture = (eng == null) || (eng.getVideoWidth() <= 0) || (eng.getVideoHeight() <= 0);
				// TV kanallarında (görüntü geç gelse de) radyo animasyonu hiç çıkmasın
				boolean tv = (p != null) && p.getClass().getName().contains(".addon.tv.");
				// Radyo / müzik öğesiyse görüntü boyutuna bakma: önceki TV kanalının boyutu
				// kalabiliyor, o zaman radyoda eski TV karesi görünüyordu
				boolean audio = isRadioItem(p);
				radio = !tv && (audio || (noPicture && (now - videoStart > 2500)));
				// Radyoda video yüzeyini gizle: son TV karesi animasyonun üstünde kalmasın
				try {
					View sv = vv.getVideoSurface();
					// TV kanalı açılıyorsa yüzeyi gizleme: Fermata kanalı başlatmak için yüzeyi bekliyor
					boolean pending = SystemClock.uptimeMillis() < videoPendingUntil;
					int want = (radio && !pending) ? View.INVISIBLE : View.VISIBLE;
					if ((sv != null) && (sv.getVisibility() != want)) sv.setVisibility(want);
				} catch (Exception ignore) {
				}
				if (p != null) name = p.getName();
				autoSplit(a, fl, p, radio, noPicture);
				if (radio && (ov == null)) {
					ov = new RadioVisual(vv.getContext());
					vv.addView(ov, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
							ViewGroup.LayoutParams.MATCH_PARENT));
				}
			} else {
				videoWasOn = false;
				try {
					View sv = vv.getVideoSurface();
					if ((sv != null) && (sv.getVisibility() != View.VISIBLE)) sv.setVisibility(View.VISIBLE);
				} catch (Exception ignore) {
				}
			}

			if (ov instanceof RadioVisual rv) {
				rv.setStation(name);
				int vis = radio ? View.VISIBLE : View.GONE;
				if (rv.getVisibility() != vis) rv.setVisibility(vis);
			}
		}

		/**
		 * Radyo / müzik (görüntüsüz) çalarken tam ekran yerine bölünmüş görünüm:
		 * bir yanda animasyon ve oynatıcı, öbür yanda radyolar / müzikler listesi.
		 * Görüntü gelirse (TV kanalı) yeniden tam ekrana döner. Çalan yayına tekrar
		 * dokunulursa Fermata yine tam ekran açar; o yayında bir daha zorlanmaz.
		 */
		private static void autoSplit(MainActivityDelegate a, FrameLayout fl, PlayableItem p,
																	boolean radio, boolean noPicture) {
			BodyLayout b = a.getBody();
			if ((b == null) || (p == null)) return;
			if (radio && b.isVideoMode() && !p.equals(autoSplitItem)
					&& (a.getActiveMediaLibFragment() != null)) {
				autoSplitItem = p;
				fl.post(() -> {
					BodyLayout bb = a.getBody();
					if ((bb != null) && bb.isVideoMode()) bb.setMode(BodyLayout.Mode.BOTH);
				});
			} else if (!radio && !noPicture && b.isBothMode() && p.equals(autoSplitItem)) {
				autoSplitItem = null;
				fl.post(() -> {
					BodyLayout bb = a.getBody();
					if ((bb != null) && bb.isBothMode()) bb.setMode(BodyLayout.Mode.VIDEO);
				});
			}
		}

		/** Oynatıcı paneli: altta yüzen koyu "cam kart", altın oynat düğmesi, beyaz ikonlar. */
		private static void styleControlPanel(View cp, float d) {
			if ("seyir_cp".equals(cp.getTag())) return;
			cp.setTag("seyir_cp");
			GradientDrawable bg = new GradientDrawable();
			bg.setCornerRadius(28 * d);
			bg.setColor(0xF21A1B1F);
			bg.setStroke((int) d, CARD_STROKE);
			cp.setBackground(bg);
			cp.setElevation(12 * d);
			// Dikey boşluk eklemiyoruz: panelin yüksekliği sabit, düğmeler kesilmesin
			cp.setPadding((int) (8 * d), cp.getPaddingTop(), (int) (8 * d), cp.getPaddingBottom());
			tintTree(cp, d);
		}

		private static void tintTree(View v, float d) {
			if (v instanceof android.widget.SeekBar sb) {
				var gold = android.content.res.ColorStateList.valueOf(AMBER);
				sb.setProgressTintList(gold);
				sb.setThumbTintList(gold);
				sb.setProgressBackgroundTintList(
						android.content.res.ColorStateList.valueOf(0x55FFFFFF));
			} else if (v instanceof ImageView iv) {
				if (iv.getId() == R.id.control_play_pause) {
					// Oynat/Duraklat: altın daire, ortasında küçük koyu simge
					int dia = (int) (54 * d);
					int iconSize = (int) (24 * d);
					iv.setBackground(new CenterPill(AMBER, (int) (72 * d), dia));
					iv.setImageTintList(android.content.res.ColorStateList.valueOf(0xFF111214));
					iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
					iv.addOnLayoutChangeListener((v1, l, t, r, b, ol, ot, or, ob) -> {
						int pv = Math.max(0, (v1.getHeight() - iconSize) / 2);
						int ph = Math.max(0, (v1.getWidth() - iconSize) / 2);
						if ((v1.getPaddingTop() != pv) || (v1.getPaddingLeft() != ph))
							v1.setPadding(ph, pv, ph, pv);
					});
					iv.requestLayout();
				} else {
					iv.setImageTintList(android.content.res.ColorStateList.valueOf(0xFFE6E6E8));
				}
			} else if (v instanceof TextView tv) {
				tv.setTextColor(0xFFC9CACE);
			}
			if (v instanceof ViewGroup g) {
				for (int i = 0; i < g.getChildCount(); i++) tintTree(g.getChildAt(i), d);
			}
		}

		/** Kayıt düğmesi: kayıt sürerken içi kırmızı. */
		private static void recStyle(View v) {
			if ((v == null) || !(v.getBackground() instanceof GradientDrawable g)) return;
			Object want = Extra.recOn;
			if (want.equals(v.getTag())) return;
			v.setTag(want);
			g.setColor(Extra.recOn ? 0xFFC0392B : 0xE61A1B1F);
			if (v instanceof ImageView iv) iv.setImageDrawable(new LineIcon(IC_REC,
					Extra.recOn ? 0xFFFFFFFF : 0xFFFF5252, (int) (2 * v.getResources().getDisplayMetrics().density)));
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

		/** Yazılı yuvarlak düğme (−10 / +10 saniye). */
		private static View seekCircle(Context ctx, float d, String text, View.OnClickListener l) {
			TextView t = new TextView(ctx);
			t.setText(text);
			t.setTextColor(0xFFFFFFFF);
			t.setTextSize(19);
			t.setTypeface(Typeface.DEFAULT_BOLD);
			t.setGravity(Gravity.CENTER);
			GradientDrawable bg = new GradientDrawable();
			bg.setShape(GradientDrawable.OVAL);
			bg.setColor(0xCC0B0B0C);
			bg.setStroke((int) d, 0x33FFFFFF);
			t.setBackground(bg);
			t.setClickable(true);
			t.setOnClickListener(l);
			return t;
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
			if (isYoutube(f) || isYtMusic(a, f)) {
				closeWebAndHome(a, f);
				return;
			}
			if (isWeb(f)) {
				// Tarayıcı / Haritalar: geri yalnız kendi sayfalarında; geçmişteki YT Müzik'e dönmez
				if (!webBackInSection(webViewOf(a, f.getFragmentId()))) home(a);
				return;
			}
			if (f != null && f.onBackPressed()) return;
			if (isMediaScreen(f)) stopAndHome(a);
			else home(a);
		}

		/** TV, radyo / müzik klasörleri, favoriler, listeler: medya ekranları. */
		static boolean isMediaScreen(ActivityFragment f) {
			if (f == null || isWeb(f) || (f instanceof HomeFragment)) return false;
			String n = f.getClass().getName();
			return n.contains(".addon.tv.") || n.contains("Folders") || n.contains("Favorites")
					|| n.contains("Playlists") || n.contains("Tv");
		}

		/**
		 * Geri ile ana sayfaya dönüş: çalan TV / radyo kapanır, küçük ekrana taşınmaz.
		 * (YouTube ve web sayfaları bu kuraldan ayrı.)
		 */
		static void stopAndHome(MainActivityDelegate a) {
			try {
				var cb = a.getMediaSessionCallback();
				PlayableItem p = cb.getCurrentItem();
				Object eng = cb.getEngine();
				boolean web = (eng != null) && eng.getClass().getName().contains(".addon.web.");
				// Video (TV) kapanır; ses oynatıcıları (radyo, müzik) çalmaya devam eder
				if ((p != null) && !web && !isRadioItem(p)) cb.onStop();
			} catch (Exception ignore) {
			}
			home(a);
		}

		/** Etkin ekran YouTube Müzik sayfası mı? */
		static boolean isYtMusic(MainActivityDelegate a, ActivityFragment f) {
			if ((f == null) || isYoutube(f) || !isWeb(f)) return false;
			android.webkit.WebView wv = webViewOf(a, f.getFragmentId());
			String u = (wv == null) ? null : wv.getUrl();
			return (u != null) && u.contains("music.youtube.com");
		}

		/** YouTube (video): kapatıp ana sayfaya dön. YT Müzik (ses): çalmaya devam, ana sayfaya dön. */
		static void closeWebAndHome(MainActivityDelegate a, ActivityFragment f) {
			try {
				if (isYoutube(f)) {
					View w = findYoutubeWeb(a);
					ytKeep(w, 0);
					if (w instanceof android.webkit.WebView wv) wv.evaluateJavascript(PAUSE_ALL_JS, null);
					var cb = a.getMediaSessionCallback();
					Object eng = cb.getEngine();
					if ((eng != null) && eng.getClass().getSimpleName().contains("Youtube")) cb.onStop();
				}
				// YT Müzik bir ses oynatıcısı: Geri ile ana sayfaya gelir, çalmaya devam eder
			} catch (Exception ignore) {
			}
			home(a);
		}

		static void home(MainActivityDelegate a) {
			a.hideActiveMenu();
			exitWebFullScreen(a);
			// Seyir haritası üstte açıksa kapansın (navigasyon arkada sesli devam eder); bölünmüş ekran / yan panelde kalır
			try {
				if (!SidePanel.on) SeyirMap.hideForHome(a);
			} catch (Throwable ignore) {
			}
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

	/**
	 * Radyo ekranı: yavaşça renk değiştiren gün batımı zemini, nabız gibi atan halkalar,
	 * ortada güneş, istasyon adı ve hareketli ses çubukları. Dokunmaları engellemez.
	 */
	/**
	 * "Uygulamalarım": telefondaki uygulamalardan seçtiklerinizi gösterir.
	 * + ile ekle/kaldır ekranı açılır; uygulamaya basılı tutunca listeden kaldırılır.
	 */
	/** Ana ekranı düzenle: arka plan, Şimdi çalıyor kartı, kartları göster/gizle ve sırala. */
	// =====================================================================================
	// Fermata Ayarlar > "Seyir" bölümü (SettingsFragment buradan ekler)
	// =====================================================================================
	static final me.aap.utils.pref.PreferenceStore.Pref<me.aap.utils.function.Supplier<String>> PERMS_DUMMY =
			me.aap.utils.pref.PreferenceStore.Pref.s("SEYIR_PERMS_DUMMY", "");
	static final me.aap.utils.pref.PreferenceStore.Pref<me.aap.utils.function.Supplier<String>> VERSION_DUMMY =
			me.aap.utils.pref.PreferenceStore.Pref.s("SEYIR_VERSION_DUMMY", "");

	/** Aynı WebView'i paylaşan bölümler: tarayıcı, YT Müzik, Haritalar ayrı tutulur. */
	static int webSection(String u) {
		if (u == null) return 0;
		if (u.contains("music.youtube.com")) return 1;
		if (u.contains("google.com/maps") || u.contains("maps.google.") || u.contains("maps.app.goo.gl")) return 2;
		return 0;
	}

	/** Geri: yalnız aynı bölümün geçmişinde gezinir (tarayıcıdan YT Müzik'e dönmesin). */
	static boolean webBackInSection(android.webkit.WebView wv) {
		if ((wv == null) || !wv.canGoBack()) return false;
		try {
			var h = wv.copyBackForwardList();
			int i = h.getCurrentIndex();
			String prev = h.getItemAtIndex(i - 1).getUrl();
			if (webSection(prev) != webSection(wv.getUrl())) return false;
		} catch (Throwable ex) {
			return false;
		}
		wv.goBack();
		return true;
	}

	static boolean webFwdInSection(android.webkit.WebView wv) {
		if ((wv == null) || !wv.canGoForward()) return false;
		try {
			var h = wv.copyBackForwardList();
			int i = h.getCurrentIndex();
			return webSection(h.getItemAtIndex(i + 1).getUrl()) == webSection(wv.getUrl());
		} catch (Throwable ex) {
			return false;
		}
	}

	// ---- Tarayıcı alt kumandası (Tasarım C) ----
	static final class WebBar {
		final FrameLayout root;
		private final MainActivityDelegate a;
		private final float d;
		private final LinearLayout rail, bottom, bar, chips;
		private final ImageView bBack, bFwd, bReload, bStar, bMic, bHome, bClose;
		private final TextView addr;
		private final LineIcon lock;
		private final ImageView lockV;
		private int styledTheme = -1;
		private boolean shown;
		private boolean editing;
		final int railW;
		private final boolean phone;

		WebBar(MainActivityDelegate a, Context ctx, float d) {
			this.a = a;
			this.d = d;
			phone = phoneRail(a);
			railW = phone ? 0 : (int) (64 * d);
			root = new FrameLayout(ctx);
			root.setElevation(16 * d);
			root.setVisibility(View.GONE);

			// B · Sürücü tarafında yan şerit: üstte Geri · İleri · Yenile · Yer imleri,
			// altta Mikrofon · Ana sayfa · Kapat
			rail = new LinearLayout(ctx);
			rail.setOrientation(LinearLayout.VERTICAL);
			rail.setGravity(Gravity.CENTER_HORIZONTAL);
			rail.setPadding(0, (int) (10 * d), 0, (int) (10 * d));
			bBack = btn(ctx, IC_BACK, "Geri", v -> back());
			bFwd = btn(ctx, IC_NEXT, "İleri", v -> {
				android.webkit.WebView wv = web();
				if (webFwdInSection(wv)) wv.goForward();
			});
			bReload = btn(ctx, IC_REFRESH, "Yenile", v -> {
				android.webkit.WebView wv = web();
				if (wv != null) wv.reload();
			});
			bStar = btn(ctx, IC_STAR, "Yer imleri", v -> {
				View bk = a.findViewById(me.aap.fermata.R.id.bookmarks);
				if (bk != null) bk.performClick();
			});
			bMic = btn(ctx, IC_MIC, "Sesli asistan", v -> SeyirAi.voice(a));
			bHome = btn(ctx, IC_HOME, "Ana sayfa", v -> Dock.home(a));
			bClose = btn(ctx, IC_CLOSE, "Tarayıcıyı kapat", v -> Dock.home(a));
			rail.addView(bBack, blp(0));
			rail.addView(bFwd, blp(8));
			rail.addView(bReload, blp(8));
			rail.addView(bStar, blp(8));
			rail.addView(new View(ctx), new LinearLayout.LayoutParams(1, 0, 1f));
			rail.addView(bMic, blp(8));
			rail.addView(bHome, blp(8));
			rail.addView(bClose, blp(8));
			android.widget.ScrollView rs = new android.widget.ScrollView(ctx);
			rs.setFillViewport(true);
			rs.setVerticalScrollBarEnabled(false);
			rs.addView(rail, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
					ViewGroup.LayoutParams.MATCH_PARENT));
			rs.setTag("rail");
			root.addView(rs, new FrameLayout.LayoutParams((int) (64 * d), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.START));
			if (phone) railToBottom(rs, rail, d);

			// C · Altta adres + boş sayfada kısayollar (şeridin sağında)
			bottom = new LinearLayout(ctx);
			bottom.setOrientation(LinearLayout.VERTICAL);
			chips = new LinearLayout(ctx);
			chips.setOrientation(LinearLayout.HORIZONTAL);
			chips.setGravity(Gravity.CENTER);
			chips.setPadding(0, 0, 0, (int) (8 * d));
			String[][] sc = {{"Hava durumu", "https://www.google.com/search?q=hava+durumu"},
					{"Haberler", "https://news.google.com/?hl=tr&gl=TR&ceid=TR:tr"},
					{"Akaryakıt", "https://www.google.com/search?q=akaryak%C4%B1t+fiyatlar%C4%B1"},
					{"Maç sonuçları", "https://www.google.com/search?q=ma%C3%A7+sonu%C3%A7lar%C4%B1"},
					{"Trafik", "https://www.google.com/search?q=yol+durumu+trafik"}};
			for (String[] c : sc) {
				TextView t = new TextView(ctx);
				t.setText(c[0]);
				t.setTextSize(14);
				t.setTypeface(Typeface.DEFAULT_BOLD);
				t.setGravity(Gravity.CENTER);
				t.setPadding((int) (16 * d), 0, (int) (16 * d), 0);
				t.setOnClickListener(v -> load(c[1]));
				var lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, (int) (40 * d));
				lp.setMargins((int) (4 * d), 0, (int) (4 * d), 0);
				chips.addView(t, lp);
			}
			android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(ctx);
			hs.setHorizontalScrollBarEnabled(false);
			hs.addView(chips, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
					ViewGroup.LayoutParams.WRAP_CONTENT));
			var hlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
					ViewGroup.LayoutParams.WRAP_CONTENT);
			hlp.gravity = Gravity.CENTER_HORIZONTAL;
			bottom.addView(hs, hlp);

			bar = new LinearLayout(ctx);
			bar.setOrientation(LinearLayout.HORIZONTAL);
			bar.setGravity(Gravity.CENTER_VERTICAL);
			bar.setPadding((int) (12 * d), (int) (8 * d), (int) (12 * d), (int) (8 * d));
			LinearLayout pill = new LinearLayout(ctx);
			pill.setOrientation(LinearLayout.HORIZONTAL);
			pill.setGravity(Gravity.CENTER_VERTICAL);
			pill.setPadding((int) (16 * d), 0, (int) (16 * d), 0);
			lock = new LineIcon(IC_LOCK, 0xFF3DDC84, (int) (2 * d));
			lockV = new ImageView(ctx);
			lockV.setImageDrawable(lock);
			pill.addView(lockV, new LinearLayout.LayoutParams((int) (18 * d), (int) (18 * d)));
			addr = new TextView(ctx);
			addr.setTextSize(15);
			addr.setSingleLine(true);
			addr.setEllipsize(android.text.TextUtils.TruncateAt.END);
			addr.setPadding((int) (10 * d), 0, 0, 0);
			pill.addView(addr, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
			ImageView srch = new ImageView(ctx);
			srch.setImageDrawable(new LineIcon(IC_SEARCH, 0xFF9A9BA1, (int) (2 * d)));
			srch.setTag("srch");
			pill.addView(srch, new LinearLayout.LayoutParams((int) (20 * d), (int) (20 * d)));
			pill.setContentDescription("Adres: yazmak ya da aramak için dokunun");
			pill.setOnClickListener(v -> editAddress());
			pill.setTag("pill");
			bar.addView(pill, new LinearLayout.LayoutParams(0, (int) (46 * d), 1f));
			bottom.addView(bar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
					ViewGroup.LayoutParams.WRAP_CONTENT));
			var blp0 = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
					ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
			blp0.leftMargin = railW;
			if (phone) blp0.bottomMargin = (int) (RAIL_DP * d); // telefonda adres çubuğu şeridin üstünde
			root.addView(bottom, blp0);
		}

		private LinearLayout.LayoutParams blp(int topDp) {
			var lp = new LinearLayout.LayoutParams((int) (46 * d), (int) (46 * d));
			lp.setMargins(0, (int) (topDp * d), 0, 0);
			return lp;
		}

		private ImageView btn(Context ctx, int icon, String desc, View.OnClickListener l) {
			ImageView b = new ImageView(ctx);
			b.setImageDrawable(new LineIcon(icon, 0xFFFFFFFF, (int) (2.2f * d)));
			int p = (int) (12 * d);
			b.setPadding(p, p, p, p);
			b.setContentDescription(desc);
			b.setOnClickListener(l);
			b.setOnTouchListener((v, e) -> {
				int act = e.getActionMasked();
				if (act == MotionEvent.ACTION_DOWN) v.animate().scaleX(0.9f).scaleY(0.9f).setDuration(70).start();
				else if ((act == MotionEvent.ACTION_UP) || (act == MotionEvent.ACTION_CANCEL))
					v.animate().scaleX(1f).scaleY(1f).setDuration(120).start();
				return false;
			});
			return b;
		}

		/** Seçili temanın renkleri: koyu zemin, kart rengi, vurgu (altın / tema rengi). */
		private void style() {
			if (styledTheme == themeId) return;
			styledTheme = themeId;
			int[] c = THEME_COLORS[themeId];
			GradientDrawable rb = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
					new int[]{(c[0] & 0x00FFFFFF) | 0xFA000000, (c[1] & 0x00FFFFFF) | 0xF2000000});
			rb.setCornerRadii(railRadii(phone, d));
			rb.setStroke((int) d, (CARD_STROKE & 0x00FFFFFF) | 0x66000000);
			View rs = root.findViewWithTag("rail");
			if (rs != null) rs.setBackground(rb);
			GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
					new int[]{(c[1] & 0x00FFFFFF) | 0xE6000000, (c[0] & 0x00FFFFFF) | 0xFA000000});
			bg.setCornerRadii(new float[]{22 * d, 22 * d, 0, 0, 0, 0, 0, 0});
			bar.setBackground(bg);
			for (ImageView v : new ImageView[]{bFwd, bReload, bHome}) {
				circleBg(v, c[1], c[2]);
				((LineIcon) v.getDrawable()).setColor(TEXT);
			}
			circleBg(bBack, c[1], 0xFFE24B4A);
			((LineIcon) bBack.getDrawable()).setColor(0xFFFF6B6B);
			circleBg(bClose, c[1], 0xFFE24B4A);
			((LineIcon) bClose.getDrawable()).setColor(0xFFFF6B6B);
			circleBg(bStar, c[1], c[2]);
			((LineIcon) bStar.getDrawable()).setColor(AMBER);
			GradientDrawable mg = new GradientDrawable();
			mg.setShape(GradientDrawable.OVAL);
			mg.setColor(AMBER);
			bMic.setBackground(mg);
			((LineIcon) bMic.getDrawable()).setColor(0xFF111214);
			View pill = bar.findViewWithTag("pill");
			GradientDrawable pg = new GradientDrawable();
			pg.setCornerRadius(23 * d);
			pg.setColor(c[0]);
			pg.setStroke((int) (1.5f * d), (AMBER & 0x00FFFFFF) | 0x99000000);
			if (pill != null) pill.setBackground(pg);
			addr.setTextColor(TEXT);
			for (int i = 0; i < chips.getChildCount(); i++) {
				View ch = chips.getChildAt(i);
				GradientDrawable cg = new GradientDrawable();
				cg.setCornerRadius(20 * d);
				cg.setColor((c[1] & 0x00FFFFFF) | 0xF0000000);
				cg.setStroke((int) d, (AMBER & 0x00FFFFFF) | 0x80000000);
				ch.setBackground(cg);
				((TextView) ch).setTextColor(TEXT);
			}
		}

		private void circleBg(View v, int fill, int stroke) {
			GradientDrawable g = new GradientDrawable();
			g.setShape(GradientDrawable.OVAL);
			g.setColor(fill);
			g.setStroke((int) d, stroke);
			v.setBackground(g);
		}

		int height() {
			return (bar.getHeight() > 0) ? bar.getHeight() : (int) (62 * d);
		}

		/** Genel tarayıcı mı (YouTube, YT Müzik, Haritalar değil). */
		static boolean isBrowser(MainActivityDelegate a, ActivityFragment f) {
			if ((f == null) || !isWeb(f) || isYoutube(f)) return false;
			android.webkit.WebView wv = webViewOf(a, f.getFragmentId());
			String u = (wv == null) ? null : wv.getUrl();
			if (u == null) return true;
			return !(u.contains("music.youtube.com") || u.contains("google.com/maps") || u.contains("maps.google.")
					|| u.contains("youtube.com"));
		}

		android.webkit.WebView web() {
			ActivityFragment f = a.getActiveFragment();
			return (f == null) ? null : webViewOf(a, f.getFragmentId());
		}

		void update(boolean on) {
			// Adres yazılırken Fermata'nın üst adres çubuğu açık kalır
			ToolBarView tb = a.getToolBar();
			if (editing) {
				View et = (tb == null) ? null : tb.findViewById(addrId());
				if ((et == null) || !et.hasFocus()) editing = false;
			}
			if (on && !editing && (tb != null) && (tb.getVisibility() != View.GONE)) tb.setVisibility(View.GONE);
			if (on) style();
			if (on != shown) {
				shown = on;
				root.setVisibility(on ? View.VISIBLE : View.GONE);
			}
			if (!on) return;
			android.webkit.WebView wv = web();
			String u = (wv == null) ? null : wv.getUrl();
			String host = "";
			boolean secure = false, start = true;
			if (u != null) {
				android.net.Uri uri = android.net.Uri.parse(u);
				host = (uri.getHost() == null) ? u : uri.getHost();
				if (host.startsWith("www.")) host = host.substring(4);
				secure = "https".equals(uri.getScheme());
				String path = (uri.getPath() == null) ? "" : uri.getPath();
				start = host.equals("google.com") && (path.isEmpty() || path.equals("/") || path.equals("/webhp"));
			}
			if (host.isEmpty()) host = "Ara ya da adres yaz";
			if (!host.contentEquals(addr.getText())) addr.setText(host);
			lockV.setVisibility(secure ? View.VISIBLE : View.GONE);
			bFwd.setAlpha(webFwdInSection(wv) ? 1f : 0.35f);
			View hs = (View) chips.getParent();
			Dock.setVis(hs, start);
		}

		private int addrId() {
			Context ctx = root.getContext();
			return ctx.getResources().getIdentifier("browser_addr", "id", ctx.getPackageName());
		}

		/** Adrese dokununca: Fermata'nın adres kutusu üstte açılır, klavye gelir. */
		private void editAddress() {
			ToolBarView tb = a.getToolBar();
			if (tb == null) return;
			View et = tb.findViewById(addrId());
			if (!(et instanceof android.widget.EditText e)) return;
			editing = true;
			tb.setVisibility(View.VISIBLE);
			e.requestFocus();
			e.selectAll();
			var imm = (android.view.inputmethod.InputMethodManager) e.getContext()
					.getSystemService(Context.INPUT_METHOD_SERVICE);
			if (imm != null) e.post(() -> imm.showSoftInput(e, 0));
		}

		private void load(String url) {
			android.webkit.WebView wv = web();
			if (wv != null) wv.loadUrl(url);
		}

		private void back() {
			if (webBackInSection(web())) return;
			Dock.home(a);
		}
	}

	// ---- YouTube Müzik: liste + açılır oynatıcı (arama, sekmeler, Sıradaki, Video) ----
	// Şarkıları YouTube Müzik sayfasının kendisi çalar (reklam engelleyici açık); Seyir listeleri
	// sayfanın kendi bağlantısıyla (giriş yaptıysan hesabınla) alır, oynatıcıyı sayfaya komut vererek yönetir.
	static final class YtmDrive {
		final FrameLayout root;
		private final MainActivityDelegate a;
		private final float d;
		private final LinearLayout rail, main, panel, listCol, listBox, tabsRow, backRow, msgBox, queueList;
		private final FrameLayout queueBox;
		private final View handle;
		private final android.widget.ScrollView listScroll;
		private FrameLayout artBox;
		private LinearLayout right, ctl, chips;
		private int orient = -1;
		private final ImageView bBack, bPage, bSearch, bMic, bHome, sMic;
		private final ImageView art, bLike, bPrev, bPlay, bNext, bRepeat;
		private final LineIcon playIc, pageIc;
		private final TextView title, artist, tPos, tDur, backTitle, msgText, msgBtn, cQueue, cVideo, cSize, sSite;
		private final android.widget.EditText search;
		private final android.widget.SeekBar seek;
		private int styledTheme = -1;
		private boolean shown, drive = true, dragging, firstPoll, hasSong, loadedOnce;
		private String seenTitle = "", curVid = "", curList = "";
		private final boolean phone;
		private double dur;
		private String artUrl = "";
		private final Runnable poll = this::poll;

		private static final int M_LIST = 0, M_SPLIT = 1, M_FULL = 2;
		private int mode = M_LIST, cols = -1;

		// Sekmeler: ad, browseId, giriş gerekir mi
		private static final String[][] TABS = {
				{"Önerilenler", "FEmusic_home", "0"},
				{"Son çalınanlar", "FEmusic_history", "1"},
				{"Beğenilenler", "VLLM", "1"},
				{"Oynatma listeleri", "FEmusic_liked_playlists", "1"},
				{"Abonelikler", "FEmusic_library_corpus_artists", "1"},
		};
		private int tab = 0;

		/** Bir liste isteği: uç (browse / search), gövde, başlık, giriş gerekir mi. */
		private static final class Req {
			final String ep, body, title;
			final boolean login;

			Req(String ep, String body, String title, boolean login) {
				this.ep = ep;
				this.body = body;
				this.title = title;
				this.login = login;
			}

			String key() {
				return ep + body;
			}
		}

		private Req cur;
		private final java.util.ArrayList<Req> stack = new java.util.ArrayList<>();

		// ---- Dışarıdan kontrol: sesli komut, kaldığı yerden devam, direksiyon düğmeleri ----
		static java.lang.ref.WeakReference<YtmDrive> inst;
		static java.lang.ref.WeakReference<android.webkit.WebView> lastWeb;
		static volatile String pendingQuery, pendingV, pendingL;
		static volatile boolean sPlaying, sHasSong;
		static volatile String sTitle = "", sArtist = "", sArt = "";
		static volatile long extPauseAt, lastPlayingAt, userSeekAt, closedAt;

		/** Küçük ekran X / "kapat": YT Müzik dursun ve bekçiler yeniden başlatmasın (kullanıcı tekrar çalana kadar). */
		static void closeAll() {
			long now = SystemClock.uptimeMillis();
			closedAt = now;
			extPauseAt = now;
			sPlaying = false;
			try {
				YtmDrive d = (inst == null) ? null : inst.get();
				if (d != null) d.userPaused = true;
			} catch (Throwable ignore) {
			}
			android.webkit.WebView w = (lastWeb == null) ? null : lastWeb.get();
			if (w != null) w.evaluateJavascript("(function(){try{window.__seyirAllowPause=Date.now()+5000;var vs=document.querySelectorAll('video');"
					+ "for(var i=0;i<vs.length;i++)vs[i].pause();}catch(e){}})()", null);
		}
		private double jumpPrevC, stallC = -1;
		private long stallSince;
		private String stallVid = "";
		private String jumpVid = "";
		private long jumpFixAt;
		private boolean autoPlayFirst;
		private String savedVid = "";

		/**
		 * Arka plan bekçisi: YT Müzik ekranı kapalıyken (ana sayfada, haritada, başka uygulamada) da çalan şarkıyı
		 * izler. Kullanıcı durdurmadan durursa, takılırsa ya da şarkı sonunda kalırsa kaldığı yerden devam ettirir.
		 */
		static final class BgGuard {
			private static boolean on;
			private static boolean wasPlaying;
			private static double lastC = -1, pauseC;
			private static long stuckAt, pausedAt, lastFix;
			private static String vid = "";
			private static int fixes, stalls;
			private static final String JS = "(function(){try{var v=document.querySelector('video');if(!v)return '';"
					+ "var vid='';try{vid=new URLSearchParams(location.search).get('v')||'';}catch(e){}"
					+ "var ad=!!document.querySelector('.ad-showing,.ad-interrupting,ytmusic-player[player-ui-state=AD]');"
					+ "return JSON.stringify({p:!v.paused,c:v.currentTime,d:isFinite(v.duration)?v.duration:0,e:v.ended,rs:v.readyState,ad:ad,v:vid});"
					+ "}catch(e){return '';}})()";

			static void start() {
				if (on) return;
				on = true;
				MAPS_H.postDelayed(BgGuard::tick, 3000);
			}

			private static void tick() {
				MAPS_H.postDelayed(BgGuard::tick, 2500);
				try {
					YtmDrive d = (inst == null) ? null : inst.get();
					if ((d != null) && d.shown) { // ekran açık: kendi bekçisi çalışıyor
						wasPlaying = sPlaying;
						return;
					}
					android.webkit.WebView w = (lastWeb == null) ? null : lastWeb.get();
					if ((w == null) || !sHasSong) return;
					w.evaluateJavascript(JS, BgGuard::check);
				} catch (Throwable ignore) {
				}
			}

			private static void check(String res) {
				try {
					String js = unqS(res);
					if (js.isEmpty()) return;
					org.json.JSONObject o = new org.json.JSONObject(js);
					boolean p = o.optBoolean("p"), e = o.optBoolean("e"), ad = o.optBoolean("ad");
					double c = o.optDouble("c", 0), dur = o.optDouble("d", 0);
					int rs = o.optInt("rs");
					String v = o.optString("v", "");
					long now = SystemClock.uptimeMillis();
					if (!v.equals(vid)) {
						vid = v;
						fixes = 0;
					}
					sPlaying = p;
					// Kullanıcı (ya da Seyir'deki başka yayın, arama, asistan) durdurduysa karışma
					if (p && (closedAt > 0) && (now - closedAt > 6000)) closedAt = 0; // kapatıldıktan sonra kullanıcı yeniden çaldı
					if (p && (closedAt > 0)) { // kapatıldı ama hâlâ çalıyor: durdur
						closeAll();
						closedAt = now - 1;
						return;
					}
					boolean userStop = (closedAt > 0) || (now - extPauseAt < 8000) || (seyirFermataPlayAt > lastPlayingAt - 1000)
							|| SeyirAi.chatting || SeyirAi.callAsking || (Call.state != 0);
					if (ad) {
						lastC = -1;
						stuckAt = now;
						wasPlaying = true;
						return;
					}
					// Kendiliğinden başa sardı (~40. saniye sorunu): kaldığı saniyeye dön, olmazsa sayfayı o saniyeden aç
					if ((lastC > 5) && (c < 1.5) && ((dur <= 0) || (lastC < dur - 4)) && (now - userSeekAt > 4000) && (now - lastFix > 8000)
							&& (fixes < 6) && !userStop) {
						lastFix = now;
						fixes++;
						double at = lastC;
						String rv = v;
						seekTo(at);
						MAPS_H.postDelayed(() -> {
							android.webkit.WebView w2 = (lastWeb == null) ? null : lastWeb.get();
							if (w2 != null) w2.evaluateJavascript("(function(){var v=document.querySelector('video');return v?v.currentTime:0})()", r -> {
								double cc = 0;
								try {
									cc = Double.parseDouble(r);
								} catch (Throwable ignore) {
								}
								if ((cc < 1.5) && !rv.isEmpty()) w2.loadUrl("https://music.youtube.com/watch?v=" + rv
										+ "&t=" + (int) at + "s");
							});
						}, 3500);
						return; // lastC korunsun
					}
					// Şarkı sonunda kaldı, sıradakine geçmedi
					if (!p && (e || ((dur > 0) && (c >= dur - 0.8))) && !userStop) {
						if ((now - lastFix > 4000) && (fixes < 4)) {
							lastFix = now;
							fixes++;
							next();
						}
						wasPlaying = false;
						return;
					}
					// Kendiliğinden durdu (çalıyordu, kullanıcı durdurmadı)
					if (wasPlaying && !p && !userStop && (c > 1) && ((dur <= 0) || (c < dur - 2))) {
						pausedAt = now;
						pauseC = c;
					}
					if (!p && (pausedAt > 0) && !userStop && (now - pausedAt > 2000) && (now - pausedAt < 120000)
							&& (now - lastFix > 4000) && (fixes < 6)) {
						lastFix = now;
						fixes++;
						play(pauseC);
						wasPlaying = false;
						lastC = c;
						return;
					}
					if (p || userStop) pausedAt = 0;
					// Çalıyor görünüyor ama süre ilerlemiyor (takıldı)
					if (p && (Math.abs(c - lastC) < 0.05) && (c > 1)) {
						if ((now - stuckAt > 7000) && (now - lastFix > 6000) && (fixes < 6)) {
							lastFix = now;
							fixes++;
							stuckAt = now;
							if (++stalls >= 2) { // oynat işe yaramadı: sayfayı o saniyeden yeniden aç
								stalls = 0;
								android.webkit.WebView w2 = (lastWeb == null) ? null : lastWeb.get();
								if ((w2 != null) && !v.isEmpty()) w2.loadUrl("https://music.youtube.com/watch?v=" + v + "&t=" + (int) c + "s");
							} else play(-1);
						}
					} else {
						stuckAt = now;
						if (p && (Math.abs(c - lastC) >= 0.05)) stalls = 0;
					}
					lastC = c;
					wasPlaying = p;
					if (p) lastPlayingAt = now;
				} catch (Throwable ignore) {
				}
			}

			private static void play(double at) {
				android.webkit.WebView w = (lastWeb == null) ? null : lastWeb.get();
				if (w == null) return;
				String seek = (at > 1) ? "if(v.currentTime<1)v.currentTime=" + String.format(java.util.Locale.US, "%.1f", at) + ";" : "";
				w.evaluateJavascript("(function(){try{var v=document.querySelector('video');if(!v)return;" + seek
						+ "var pr=v.play();if(pr&&pr.catch)pr.catch(function(){var b=document.querySelector('ytmusic-player-bar #play-pause-button');"
						+ "if(b)b.click();});}catch(e){}})()", null);
			}

			private static void seekTo(double at) {
				android.webkit.WebView w = (lastWeb == null) ? null : lastWeb.get();
				if (w == null) return;
				w.evaluateJavascript("(function(){try{var v=document.querySelector('video');if(!v)return;v.currentTime="
						+ String.format(java.util.Locale.US, "%.1f", at) + ";var pr=v.play();if(pr&&pr.catch)pr.catch(function(){});}catch(e){}})()", null);
			}

			private static void next() {
				android.webkit.WebView w = (lastWeb == null) ? null : lastWeb.get();
				if (w == null) return;
				w.evaluateJavascript("(function(){try{var n=document.querySelector('ytmusic-player-bar .next-button');if(n)n.click();}catch(e){}})()", null);
			}
		}

		/** YT Müzik sesli komutları: bu şarkı ne, beğen, beğenme, benzerlerini çal, bu sanatçıdan çal. */
		static boolean voiceCmd(MainActivityDelegate a, String s) {
			boolean ytmOn = sHasSong && (lastWeb != null) && (lastWeb.get() != null)
					&& (sPlaying || (SystemClock.uptimeMillis() - lastPlayingAt < 10 * 60000L));
			// "Bu şarkı ne?" — YT Müzik değilse çalan yayının adını söyler
			if (has(s, "bu sarki ne", "bu ne sarkisi", "bu hangi sarki", "hangi sarki caliyor", "ne caliyor", "bu sarkinin adi ne",
					"sarkinin adi ne", "bu kimin sarkisi", "kim soyluyor", "bu sarkiyi kim soyluyor", "calan ne", "ne dinliyoruz")) {
				String t = null;
				var ec = Ext.forVoice(a);
				if (ec != null) {
					String[] in = Ext.info(a.getContext(), ec);
					t = in[0] + ", " + in[1].replace(" · ", ", ").replace("Duraklatıldı, ", "");
				} else if (ytmOn && !sTitle.isEmpty()) t = sTitle + (sArtist.isEmpty() ? "" : ", " + sArtist);
				else try {
					var md = a.getMediaSessionCallback().getSession().getController().getMetadata();
					if (md != null) {
						String tt = String.valueOf(md.getString(android.media.MediaMetadata.METADATA_KEY_TITLE));
						String ar = md.getString(android.media.MediaMetadata.METADATA_KEY_ARTIST);
						if (!"null".equals(tt)) t = tt + ((ar == null || ar.isEmpty()) ? "" : ", " + ar);
					}
				} catch (Throwable ignore) {
				}
				SeyirAi.speak(a, (t == null) ? "Şu an çalan bir şarkı bulamadım." : "Çalan şarkı: " + t);
				return true;
			}
			if (!ytmOn) {
				if (has(s, "bu sarkiyi begen", "sarkiyi begen", "begendim", "begen bunu", "bunu begen", "benzer sarkilar", "buna benzer",
						"bu sanatcidan", "sanatcinin sarkilari", "begenmedim", "bunu sevmedim")) {
					SeyirAi.speak(a, "Bunun için YouTube Müzik'te bir şarkı çalıyor olmalı.");
					return true;
				}
				return false;
			}
			android.webkit.WebView w = lastWeb.get();
			if (has(s, "bu sarkiyi begen", "sarkiyi begen", "begendim", "begen bunu", "bunu begen", "begenilenlere ekle", "favorilere ekle bu sarkiyi",
					"bu sarkiyi sevdim", "sevdim bunu", "bunu sevdim")) {
				w.evaluateJavascript(click("ytmusic-player-bar ytmusic-like-button-renderer #button-shape-like button, "
						+ "ytmusic-player-bar ytmusic-like-button-renderer .like"), null);
				SeyirAi.speak(a, "Beğendim. " + (sTitle.isEmpty() ? "" : sTitle + " beğenilenlere eklendi."));
				return true;
			}
			if (has(s, "begenmedim", "bunu sevmedim", "bunu begenmedim", "bu sarkiyi sevmedim", "bunu bir daha calma", "bunu calma")) {
				w.evaluateJavascript(click("ytmusic-player-bar ytmusic-like-button-renderer #button-shape-dislike button, "
						+ "ytmusic-player-bar ytmusic-like-button-renderer .dislike"), null);
				w.postDelayed(() -> w.evaluateJavascript(click("ytmusic-player-bar .next-button"), null), 600);
				SeyirAi.speak(a, "Tamam, bunu bir daha önermem. Sıradakine geçiyorum.");
				return true;
			}
			if (has(s, "benzer sarkilar", "buna benzer", "benzerlerini cal", "bunun gibi", "bu tarz sarkilar", "radyosunu ac", "bu sarkinin radyosu")) {
				closedAt = 0;
				w.evaluateJavascript("(function(){try{var v=new URLSearchParams(location.search).get('v');"
						+ "if(v){location.href='https://music.youtube.com/watch?v='+v+'&list=RDAMVM'+v;return v;}}catch(e){}return '';})()", null);
				SeyirAi.speak(a, "Buna benzer şarkılar çalıyorum.");
				return true;
			}
			if (has(s, "bu sanatcidan", "bu sanatcinin", "sanatcinin sarkilari", "ayni sanatcidan", "bu sarkicidan", "bu sarkicinin")) {
				if (sArtist.isEmpty()) {
					SeyirAi.speak(a, "Sanatçının adını bulamadım.");
					return true;
				}
				closedAt = 0;
				voicePlay(a, sArtist);
				SeyirAi.speak(a, sArtist + " şarkıları çalıyorum.");
				return true;
			}
			return false;
		}

		/** Sesli komut: YouTube Müzik'te arar ve ilk şarkıyı çalar. */
		static void voicePlay(MainActivityDelegate a, String q) {
			closedAt = 0;
			pendingQuery = q;
			pendingV = null;
			openYtm(a);
		}

		/** Kaldığı yerden: son şarkıyı açar. */
		static void resume(MainActivityDelegate a, String v, String l) {
			pendingV = v;
			pendingL = (l == null) ? "" : l;
			pendingQuery = null;
			openYtm(a);
		}

		private static void openYtm(MainActivityDelegate a) {
			openWebStatic(a, "https://music.youtube.com");
			YtmDrive y = (inst == null) ? null : inst.get();
			if ((y != null) && y.shown) y.root.postDelayed(y::consumePending, 400);
		}

		private void consumePending() {
			if (!shown) return;
			String v = pendingV, q = pendingQuery;
			pendingV = null;
			pendingQuery = null;
			if (!drive) setDrive(true);
			if ((v != null) && !v.isEmpty()) {
				play(id(v), id(pendingL == null ? "" : pendingL), -1);
				hasSong = true;
				setMode(M_FULL);
			} else if ((q != null) && !q.isEmpty()) {
				search.setText(q);
				autoPlayFirst = true;
				doSearch(q);
			}
		}

		/** Çalan şarkıyı kaldığı yerden devam için sakla. */
		private void saveLast(String vid, String t) {
			if (vid.isEmpty() || vid.equals(savedVid)) return;
			savedVid = vid;
			try {
				root.getContext().getSharedPreferences("seyir_extra", Context.MODE_PRIVATE).edit()
						.putString("last_src", "ytm").putString("ytm_v", vid).putString("ytm_l", curList)
						.putString("ytm_t", t).apply();
			} catch (Throwable ignore) {
			}
		}
		private final java.util.HashMap<String, org.json.JSONArray> cache = new java.util.HashMap<>();
		private org.json.JSONArray items = new org.json.JSONArray();
		private int reqSeq, cfgTries;
		private String pendV, pendL;
		private long pendAt;

		private final android.util.LruCache<String, android.graphics.Bitmap> thumbs = new android.util.LruCache<>(120);
		private static final java.util.concurrent.ExecutorService IMG = java.util.concurrent.Executors.newFixedThreadPool(3);

		private static final String STATE_JS = "(function(){try{var v=document.querySelector('video');"
				+ "var m=navigator.mediaSession&&navigator.mediaSession.metadata;var a='';"
				+ "if(m&&m.artwork&&m.artwork.length){a=m.artwork[m.artwork.length-1].src;}"
				+ "if(!a){var im=document.querySelector('ytmusic-player-bar img.image, ytmusic-player-bar img');if(im)a=im.src||'';}"
				+ "var vid='',ls='';try{var q=new URLSearchParams(location.search);vid=q.get('v')||'';ls=q.get('list')||'';}catch(e){}"
				+ "var lk=document.querySelector('ytmusic-player-bar ytmusic-like-button-renderer');"
				+ "var rp=document.querySelector('ytmusic-player-bar .repeat');"
				+ "var tt=m?m.title:'',aa=m?m.artist:'';"
				+ "if(!tt){var te=document.querySelector('ytmusic-player-bar .title');if(te)tt=te.textContent.trim();}"
				+ "if(!aa){var be=document.querySelector('ytmusic-player-bar .byline');if(be)aa=be.textContent.trim().split(' • ')[0];}"
				// Veri az gitsin, daha hızlı açılsın / takılmasın: videolu şarkılarda düşük görüntü kalitesi
				+ "try{var mp=document.getElementById('movie_player');if(mp&&vid&&window.__syQ!=vid&&mp.setPlaybackQualityRange){"
				+ "window.__syQ=vid;mp.setPlaybackQualityRange('small','small');if(mp.setPlaybackQuality)mp.setPlaybackQuality('small');}}catch(e){}"
				+ "var ad=!!document.querySelector('#movie_player.ad-showing, .html5-video-player.ad-showing, ytmusic-player[player-ui-state=AD]');"
				+ "if(ad){try{var sk=document.querySelector('.ytp-ad-skip-button, .ytp-ad-skip-button-modern, .ytp-skip-ad-button');if(sk)sk.click();}catch(e){}}"
				+ "return JSON.stringify({ad:ad,t:tt,ar:aa,art:a,vid:vid,ls:ls,c:v?v.currentTime:0,rs:v?v.readyState:0,e:v?v.ended:false,"
				+ "d:(v&&isFinite(v.duration))?v.duration:0,p:v?!v.paused:false,"
				+ "lk:lk?(lk.getAttribute('like-status')||''):'',"
				+ "rp:rp?(rp.getAttribute('title')||rp.getAttribute('aria-label')||''):''});}catch(e){return '{}';}})()";

		/**
		 * Sayfaya bir kere kurulan yardımcı: YouTube Müzik'in kendi iç bağlantısı (youtubei) ile
		 * liste ister, sonucu sade bir listeye çevirip window.__syr[id] içine koyar.
		 */
		private static final String API_JS = "(function(){if(window.__syq)return;window.__syr={};"
				+ "function tx(o){if(!o)return '';if(o.simpleText)return o.simpleText;if(o.runs)return o.runs.map(function(r){return r.text}).join('');return ''}"
				+ "function th(o){var b='';(function f(x,dp){if(b||!x||typeof x!='object'||dp>7)return;if(x.thumbnails&&x.thumbnails.length){b=x.thumbnails[x.thumbnails.length-1].url;return}for(var k in x)f(x[k],dp+1)})(o,0);return b}"
				+ "function fe(o,key){var r=null;(function f(x,dp){if(r||!x||typeof x!='object'||dp>14)return;if(x[key]){r=x[key];return}for(var k in x){if(k=='menu')continue;f(x[k],dp+1)}})(o,0);return r}"
				+ "function it(r,kind){var t='',s='';if(kind==1){var fc=r.flexColumns||[];var ss=[];for(var i=0;i<fc.length;i++){var c=fc[i].musicResponsiveListItemFlexColumnRenderer;var v=c?tx(c.text):'';if(i==0)t=v;else if(v)ss.push(v)}s=ss.join(' • ')}"
				+ "else if(kind==2){t=tx(r.title);s=tx(r.subtitle)}else{t=tx(r.title);s=tx(r.shortBylineText)||tx(r.longBylineText)}"
				+ "var o={t:t,s:s,i:th(r.thumbnail||r.thumbnailRenderer||{})};"
				+ "if(r.playlistItemData&&r.playlistItemData.videoId)o.v=r.playlistItemData.videoId;if(r.videoId)o.v=r.videoId;"
				+ "var ne=r.navigationEndpoint||{};if(ne.browseEndpoint&&ne.browseEndpoint.browseId)o.b=ne.browseEndpoint.browseId;"
				+ "if(ne.watchEndpoint){o.v=ne.watchEndpoint.videoId||o.v;if(ne.watchEndpoint.playlistId)o.l=ne.watchEndpoint.playlistId;if(ne.watchEndpoint.index!=null)o.x=ne.watchEndpoint.index}"
				+ "if(!o.b){var w=fe(r,'watchEndpoint');if(w){if(!o.v)o.v=w.videoId;if(!o.l&&w.playlistId)o.l=w.playlistId}}"
				+ "if(!o.v&&!o.b){var wp=fe(r,'watchPlaylistEndpoint');if(wp&&wp.playlistId)o.l=wp.playlistId}"
				+ "if(r.selected)o.cur=1;if(!o.v)delete o.v;return o}"
				+ "function walk(j){var out=[];(function f(x,dp){if(!x||typeof x!='object'||dp>45||out.length>=90)return;"
				+ "if(Array.isArray(x)){for(var i=0;i<x.length;i++)f(x[i],dp+1);return}"
				+ "if(x.musicCarouselShelfBasicHeaderRenderer){var h=tx(x.musicCarouselShelfBasicHeaderRenderer.title);if(h)out.push({h:h});return}"
				+ "if(x.musicCardShelfRenderer){var c=x.musicCardShelfRenderer;var o={t:tx(c.title),s:tx(c.subtitle),i:th(c.thumbnail||{})};"
				+ "var n=(c.title&&c.title.runs&&c.title.runs[0].navigationEndpoint)||{};if(n.watchEndpoint)o.v=n.watchEndpoint.videoId;"
				+ "if(n.browseEndpoint)o.b=n.browseEndpoint.browseId;if(o.t){out.push({h:'En iyi sonuç'});out.push(o)}if(c.contents)f(c.contents,dp+1);return}"
				+ "if(x.musicShelfRenderer){var mh=tx(x.musicShelfRenderer.title);if(mh)out.push({h:mh});f(x.musicShelfRenderer.contents,dp+1);return}"
				+ "if(x.musicResponsiveListItemRenderer){out.push(it(x.musicResponsiveListItemRenderer,1));return}"
				+ "if(x.musicTwoRowItemRenderer){out.push(it(x.musicTwoRowItemRenderer,2));return}"
				+ "if(x.playlistPanelVideoRenderer){out.push(it(x.playlistPanelVideoRenderer,3));return}"
				+ "for(var k in x){if(k=='frameworkUpdates'||k=='responseContext'||k=='trackingParams'||k=='menu')continue;f(x[k],dp+1)}})(j,0);return out}"
				+ "function hd(){return new Promise(function(res){var h={'Content-Type':'application/json',"
				+ "'X-Goog-AuthUser':String(ytcfg.get('SESSION_INDEX')||0),'X-Origin':location.origin,"
				+ "'X-Youtube-Client-Name':String(ytcfg.get('INNERTUBE_CONTEXT_CLIENT_NAME')||67),"
				+ "'X-Youtube-Client-Version':String(ytcfg.get('INNERTUBE_CLIENT_VERSION')||'')};"
				+ "var m=document.cookie.match(/(?:^|;\\s*)SAPISID=([^;]+)/)||document.cookie.match(/(?:^|;\\s*)__Secure-3PAPISID=([^;]+)/);"
				+ "if(!m||!window.crypto||!crypto.subtle){res(h);return}var ts=Math.floor(Date.now()/1000);"
				+ "crypto.subtle.digest('SHA-1',new TextEncoder().encode(ts+' '+m[1]+' '+location.origin)).then(function(b){"
				+ "var s=Array.from(new Uint8Array(b)).map(function(x){return ('0'+x.toString(16)).slice(-2)}).join('');"
				+ "h.Authorization='SAPISIDHASH '+ts+'_'+s;res(h)}).catch(function(){res(h)})})}"
				+ "window.__syq=function(id,ep,body){try{if(!window.ytcfg||!ytcfg.get||!ytcfg.get('INNERTUBE_CONTEXT')){window.__syr[id]='{\"e\":\"noconfig\"}';return}"
				+ "body.context=JSON.parse(JSON.stringify(ytcfg.get('INNERTUBE_CONTEXT')));"
				+ "hd().then(function(h){return fetch('/youtubei/v1/'+ep+'?prettyPrint=false&key='+(ytcfg.get('INNERTUBE_API_KEY')||''),"
				+ "{method:'POST',credentials:'include',headers:h,body:JSON.stringify(body)})}).then(function(r){return r.json()})"
				+ ".then(function(j){window.__syr[id]=JSON.stringify({li:!!ytcfg.get('LOGGED_IN'),items:walk(j),err:j.error?String(j.error.message||j.error.code):''})})"
				+ ".catch(function(e){window.__syr[id]=JSON.stringify({e:String(e)})})}catch(e){window.__syr[id]=JSON.stringify({e:String(e)})}}})();";

		private static String click(String sel) {
			return "(function(){try{var b=document.querySelector(\"" + sel + "\");if(b)b.click();}catch(e){}})()";
		}

		private static String id(String s) {
			return (s == null) ? "" : s.replaceAll("[^\\w-]", "");
		}

		YtmDrive(MainActivityDelegate a, Context ctx, float d) {
			this.a = a;
			this.d = d;
			inst = new java.lang.ref.WeakReference<>(this);
			BgGuard.start();
			phone = phoneRail(a);
			root = new FrameLayout(ctx);
			root.setElevation(16 * d);
			root.setVisibility(View.GONE);

			// Sürücü tarafı şerit: Geri · Sayfa/Seyir · Ara ... Mikrofon · Ana sayfa
			rail = new LinearLayout(ctx);
			rail.setOrientation(LinearLayout.VERTICAL);
			rail.setGravity(Gravity.CENTER_HORIZONTAL);
			rail.setPadding(0, (int) (10 * d), 0, (int) (10 * d));
			bBack = btn(ctx, IC_BACK, "Geri", 46, v -> back());
			pageIc = new LineIcon(IC_GRID, 0xFFFFFFFF, (int) (2.2f * d));
			bPage = btn(ctx, IC_GRID, "YouTube Müzik sayfası / Seyir ekranı", 46, v -> setDrive(!drive));
			bPage.setImageDrawable(pageIc);
			bSearch = btn(ctx, IC_SEARCH, "Ara", 46, v -> focusSearch());
			bMic = btn(ctx, IC_MIC, "Sesli asistan", 46, v -> SeyirAi.voice(a));
			bMic.setVisibility(View.GONE); // istek üzerine şeritteki mikrofon kaldırıldı
			bHome = btn(ctx, IC_HOME, "Ana sayfa", 46, v -> Dock.home(a));
			rail.addView(bBack, lp(46, 0));
			rail.addView(bPage, lp(46, 8));
			rail.addView(bSearch, lp(46, 8));
			rail.addView(new View(ctx), new LinearLayout.LayoutParams(1, 0, 1f));
			rail.addView(bMic, lp(46, 8));
			rail.addView(bHome, lp(46, 8));
			android.widget.ScrollView rs = new android.widget.ScrollView(ctx);
			rs.setFillViewport(true);
			rs.setVerticalScrollBarEnabled(false);
			rs.addView(rail, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
					ViewGroup.LayoutParams.MATCH_PARENT));
			rs.setTag("rail");
			root.addView(rs, new FrameLayout.LayoutParams((int) (64 * d), ViewGroup.LayoutParams.MATCH_PARENT,
					Gravity.START));
			if (phone) railToBottom(rs, rail, d);

			main = new LinearLayout(ctx);
			main.setOrientation(LinearLayout.VERTICAL);
			main.setClickable(true);

			// ---- Oynatıcı paneli: kapak · ad / sanatçı · süre · düğmeler · Sıradaki / Video ----
			panel = new LinearLayout(ctx);
			panel.setOrientation(LinearLayout.VERTICAL);
			panel.setGravity(Gravity.CENTER);
			panel.setPadding((int) (18 * d), (int) (14 * d), (int) (18 * d), (int) (8 * d));
			panel.setClickable(true);
			art = new ImageView(ctx);
			art.setScaleType(ImageView.ScaleType.CENTER_CROP);
			art.setClipToOutline(true);
			art.setOutlineProvider(round(18));
			artBox = new FrameLayout(ctx) {
				@Override
				protected void onMeasure(int w, int h) {
					int ww = MeasureSpec.getSize(w), hh = MeasureSpec.getSize(h);
					int sz = (hh == 0) ? ww : Math.min(ww, hh);
					int spec = MeasureSpec.makeMeasureSpec(sz, MeasureSpec.EXACTLY);
					super.onMeasure(spec, spec);
					setMeasuredDimension(ww, (hh == 0) ? sz : hh);
				}

				@Override
				protected void onLayout(boolean ch, int l, int t, int r, int b) {
					View c = getChildAt(0);
					if (c == null) return;
					int sz = Math.min(r - l, b - t);
					int x = ((r - l) - sz) / 2, y = ((b - t) - sz) / 2;
					c.layout(x, y, x + sz, y + sz);
				}
			};
			artBox.addView(art, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
					ViewGroup.LayoutParams.MATCH_PARENT));
			Mini.swipe(art, () -> seyirYtmMedia(3, false), () -> seyirYtmMedia(4, false));
			panel.addView(artBox, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

			right = new LinearLayout(ctx);
			right.setOrientation(LinearLayout.VERTICAL);
			right.setGravity(Gravity.CENTER_VERTICAL);
			title = new TextView(ctx);
			title.setTextSize(22);
			title.setTypeface(Typeface.DEFAULT_BOLD);
			title.setMaxLines(2);
			title.setEllipsize(android.text.TextUtils.TruncateAt.END);
			right.addView(title);
			artist = new TextView(ctx);
			artist.setTextSize(15);
			artist.setSingleLine(true);
			artist.setEllipsize(android.text.TextUtils.TruncateAt.END);
			artist.setPadding(0, (int) (2 * d), 0, (int) (6 * d));
			right.addView(artist);
			seek = new android.widget.SeekBar(ctx);
			seek.setMax(1000);
			seek.setPadding((int) (6 * d), (int) (8 * d), (int) (6 * d), (int) (8 * d));
			seek.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
				@Override
				public void onProgressChanged(android.widget.SeekBar sb, int p, boolean user) {
					if (user && (dur > 0)) tPos.setText(fmt(dur * p / 1000));
				}

				@Override
				public void onStartTrackingTouch(android.widget.SeekBar sb) {
					dragging = true;
				}

				@Override
				public void onStopTrackingTouch(android.widget.SeekBar sb) {
					dragging = false;
					userSeekAt = SystemClock.uptimeMillis();
					if (dur > 0) js("(function(){try{var v=document.querySelector('video');if(v)v.currentTime="
							+ String.format(java.util.Locale.US, "%.1f", dur * sb.getProgress() / 1000) + ";}catch(e){}})()");
				}
			});
			right.addView(seek);
			LinearLayout times = new LinearLayout(ctx);
			times.setOrientation(LinearLayout.HORIZONTAL);
			tPos = new TextView(ctx);
			tPos.setTextSize(13);
			tDur = new TextView(ctx);
			tDur.setTextSize(13);
			tDur.setGravity(Gravity.END);
			times.addView(tPos, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
			times.addView(tDur, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
			times.setPadding((int) (6 * d), 0, (int) (6 * d), (int) (4 * d));
			right.addView(times);

			ctl = new LinearLayout(ctx);
			ctl.setOrientation(LinearLayout.HORIZONTAL);
			ctl.setGravity(Gravity.CENTER);
			bLike = btn(ctx, IC_HEART, "Beğen", 50, v -> {
				js(click("ytmusic-player-bar ytmusic-like-button-renderer #button-shape-like button, "
						+ "ytmusic-player-bar ytmusic-like-button-renderer .like"));
				v.postDelayed(poll, 400);
			});
			bPrev = btn(ctx, IC_PREV, "Önceki", 64, v -> {
				userSeekAt = SystemClock.uptimeMillis();
				js(click("ytmusic-player-bar .previous-button"));
			});
			playIc = new LineIcon(IC_PAUSE, 0xFF111214, (int) (3 * d));
			bPlay = btn(ctx, IC_PAUSE, "Oynat / Durdur", 84, v -> {
				userPaused = lastPlaying;
				if (!lastPlaying) {
					// Durmuşsa doğrudan videoyu başlat (YouTube Müzik'in düğmesi yüklenmemiş şarkıda tutmayabiliyor)
					js("(function(){try{var v=document.querySelector('video');if(v&&v.paused){var p=v.play();if(p&&p.catch)p.catch(function(){});return;}}catch(e){}"
							+ "var b=document.querySelector('ytmusic-player-bar #play-pause-button');if(b)b.click();})()");
					v.postDelayed(poll, 300);
					return;
				}
				js(click("ytmusic-player-bar #play-pause-button"));
				v.postDelayed(poll, 300);
			});
			bPlay.setImageDrawable(playIc);
			bNext = btn(ctx, IC_NEXT, "Sonraki", 64, v -> js(click("ytmusic-player-bar .next-button")));
			bRepeat = btn(ctx, IC_REPEAT, "Tekrarla", 50, v -> {
				js(click("ytmusic-player-bar .repeat"));
				v.postDelayed(poll, 400);
			});
			ctl.addView(bLike);
			ctl.addView(bPrev);
			ctl.addView(bPlay);
			ctl.addView(bNext);
			ctl.addView(bRepeat);
			right.addView(ctl);

			chips = new LinearLayout(ctx);
			chips.setOrientation(LinearLayout.HORIZONTAL);
			chips.setGravity(Gravity.CENTER);
			chips.setPadding(0, (int) (10 * d), 0, 0);
			cQueue = chip(ctx, "☰  Sıradaki", v -> openQueue());
			cVideo = chip(ctx, "▭  Video", v -> showVideo());
			cSize = chip(ctx, "Liste", v -> setMode((mode == M_FULL) ? M_SPLIT : M_FULL));
			chips.addView(cQueue);
			chips.addView(cVideo, chipLp());
			chips.addView(cSize, chipLp());
			right.addView(chips);
			// Sıradaki şarkı: oynatıcının altında hep görünür, dokununca ona geçer
			nextTv = new TextView(ctx);
			nextTv.setTextSize(15);
			nextTv.setTextColor(TEXT);
			nextTv.setSingleLine(true);
			nextTv.setEllipsize(android.text.TextUtils.TruncateAt.END);
			nextTv.setGravity(Gravity.CENTER);
			nextTv.setPadding((int) (14 * d), (int) (8 * d), (int) (14 * d), (int) (8 * d));
			GradientDrawable ntg = new GradientDrawable();
			ntg.setCornerRadius(18 * d);
			ntg.setColor(0x33FFFFFF);
			nextTv.setBackground(ntg);
			nextTv.setVisibility(View.GONE);
			nextTv.setOnClickListener(v -> {
				if (nextItem != null) onItem(nextItem, false);
			});
			var ntl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
			ntl.gravity = Gravity.CENTER_HORIZONTAL;
			ntl.topMargin = (int) (10 * d);
			right.addView(nextTv, ntl);
			panel.addView(right, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
					ViewGroup.LayoutParams.WRAP_CONTENT));
			main.addView(panel);

			// Tutamak: oynatıcıyı büyüt / listeyle böl (telefonda dikeyde)
			handle = new View(ctx) {
				private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

				@Override
				protected void onDraw(Canvas c) {
					p.setColor(AMBER);
					p.setStrokeWidth(2.5f * d);
					p.setStrokeCap(Paint.Cap.ROUND);
					float cx = getWidth() / 2f, cy = getHeight() / 2f;
					c.drawLine(cx - 14 * d, cy - 3 * d, cx + 14 * d, cy - 3 * d, p);
					c.drawLine(cx - 14 * d, cy + 3 * d, cx + 14 * d, cy + 3 * d, p);
				}
			};
			handle.setOnClickListener(v -> setMode((mode == M_FULL) ? M_SPLIT : M_FULL));
			handle.setOnTouchListener(new View.OnTouchListener() {
				float y0;

				@Override
				public boolean onTouch(View v, MotionEvent e) {
					switch (e.getActionMasked()) {
						case MotionEvent.ACTION_DOWN:
							y0 = e.getRawY();
							return false;
						case MotionEvent.ACTION_UP:
							float dy = e.getRawY() - y0;
							if (dy > 40 * d) {
								setMode(M_FULL);
								return true;
							} else if (dy < -40 * d) {
								setMode(M_SPLIT);
								return true;
							}
							return false;
						default:
							return false;
					}
				}
			});
			main.addView(handle, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (int) (26 * d)));

			// ---- Liste: arama · sekmeler · şarkılar ----
			listCol = new LinearLayout(ctx);
			listCol.setOrientation(LinearLayout.VERTICAL);
			listCol.setPadding((int) (12 * d), (int) (10 * d), (int) (12 * d), 0);

			LinearLayout sp = new LinearLayout(ctx);
			sp.setOrientation(LinearLayout.HORIZONTAL);
			sp.setGravity(Gravity.CENTER_VERTICAL);
			sp.setPadding((int) (16 * d), 0, (int) (6 * d), 0);
			sp.setTag("pill");
			ImageView si = new ImageView(ctx);
			si.setImageDrawable(new LineIcon(IC_SEARCH, 0xFF9A9BA1, (int) (2.2f * d)));
			sp.addView(si, new LinearLayout.LayoutParams((int) (20 * d), (int) (20 * d)));
			search = new android.widget.EditText(ctx);
			search.setHint("Şarkı veya sanatçı ara");
			micify(search);
			search.setHintTextColor(0xFF8A8B91);
			search.setTextSize(16);
			search.setSingleLine(true);
			search.setBackground(null);
			search.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
			search.setPadding((int) (10 * d), 0, 0, 0);
			search.setOnEditorActionListener((v, aid, ev) -> {
				String q = v.getText().toString().trim();
				if (q.isEmpty()) return true;
				hideKb(v);
				doSearch(q);
				return true;
			});
			sp.addView(search, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
			sMic = new ImageView(ctx);
			sMic.setImageDrawable(new LineIcon(IC_MIC, 0xFF111214, (int) (2.2f * d)));
			int mp = (int) (8 * d);
			sMic.setPadding(mp, mp, mp, mp);
			sMic.setContentDescription("Sesle ara");
			sMic.setOnClickListener(v -> voiceSearch());
			sp.addView(sMic, new LinearLayout.LayoutParams((int) (38 * d), (int) (38 * d)));
			sSite = new TextView(ctx);
			sSite.setText("Siteyi aç");
			sSite.setTextSize(13);
			sSite.setPadding((int) (12 * d), 0, (int) (8 * d), 0);
			sSite.setGravity(Gravity.CENTER);
			sSite.setOnClickListener(v -> setDrive(false));
			sp.addView(sSite, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
					ViewGroup.LayoutParams.MATCH_PARENT));
			// İstek üzerine arama çubuğundaki mikrofon ve "Siteyi aç" kaldırıldı
			// (giriş için "Siteyi aç" yalnızca giriş gerekince listede çıkar; sayfa şeritteki ızgara ile açılır)
			sMic.setVisibility(View.GONE);
			sSite.setVisibility(View.GONE);
			sp.setPadding((int) (16 * d), 0, (int) (16 * d), 0);
			listCol.addView(sp, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (int) (48 * d)));

			tabsRow = new LinearLayout(ctx);
			tabsRow.setOrientation(LinearLayout.HORIZONTAL);
			tabsRow.setPadding(0, (int) (10 * d), 0, (int) (8 * d));
			for (int i = 0; i < TABS.length; i++) {
				final int ti = i;
				TextView t = chip(ctx, TABS[i][0], v -> selectTab(ti, true));
				tabsRow.addView(t, (i == 0) ? new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
						(int) (38 * d)) : chipLp());
			}
			android.widget.HorizontalScrollView th = new android.widget.HorizontalScrollView(ctx);
			th.setHorizontalScrollBarEnabled(false);
			th.addView(tabsRow);
			listCol.addView(th);

			backRow = new LinearLayout(ctx);
			backRow.setOrientation(LinearLayout.HORIZONTAL);
			backRow.setGravity(Gravity.CENTER_VERTICAL);
			backRow.setPadding((int) (4 * d), 0, 0, (int) (6 * d));
			ImageView bi = new ImageView(ctx);
			bi.setImageDrawable(new LineIcon(IC_BACK, 0xFFFFFFFF, (int) (2.2f * d)));
			backRow.addView(bi, new LinearLayout.LayoutParams((int) (22 * d), (int) (22 * d)));
			backTitle = new TextView(ctx);
			backTitle.setTextSize(16);
			backTitle.setTypeface(Typeface.DEFAULT_BOLD);
			backTitle.setSingleLine(true);
			backTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
			backTitle.setPadding((int) (10 * d), 0, 0, 0);
			backRow.addView(backTitle);
			backRow.setOnClickListener(v -> popList());
			backRow.setVisibility(View.GONE);
			listCol.addView(backRow, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (int) (40 * d)));

			FrameLayout lf = new FrameLayout(ctx);
			listScroll = new android.widget.ScrollView(ctx);
			listScroll.setVerticalScrollBarEnabled(false);
			listBox = new LinearLayout(ctx);
			listBox.setOrientation(LinearLayout.VERTICAL);
			listBox.setPadding(0, 0, 0, (int) (16 * d));
			listScroll.addView(listBox);
			lf.addView(listScroll, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
					ViewGroup.LayoutParams.MATCH_PARENT));
			msgBox = new LinearLayout(ctx);
			msgBox.setOrientation(LinearLayout.VERTICAL);
			msgBox.setGravity(Gravity.CENTER);
			msgText = new TextView(ctx);
			msgText.setTextSize(14);
			msgText.setGravity(Gravity.CENTER);
			msgBox.addView(msgText);
			msgBtn = new TextView(ctx);
			msgBtn.setText("Siteyi aç");
			msgBtn.setTextSize(14);
			msgBtn.setTypeface(Typeface.DEFAULT_BOLD);
			msgBtn.setTextColor(0xFF111214);
			msgBtn.setPadding((int) (22 * d), (int) (10 * d), (int) (22 * d), (int) (10 * d));
			msgBtn.setOnClickListener(v -> setDrive(false));
			var mbl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
			mbl.topMargin = (int) (14 * d);
			msgBox.addView(msgBtn, mbl);
			msgBox.setVisibility(View.GONE);
			lf.addView(msgBox, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
					ViewGroup.LayoutParams.MATCH_PARENT));
			listCol.addView(lf, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
			main.addView(listCol);

			var mlp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
			if (phone) mlp.bottomMargin = (int) (RAIL_DP * d);
			else mlp.leftMargin = (int) (64 * d);
			root.addView(main, mlp);

			// ---- Sıradaki: yandan açılan liste ----
			queueBox = new FrameLayout(ctx);
			queueBox.setClickable(true);
			queueBox.setVisibility(View.GONE);
			queueBox.setOnClickListener(v -> closeQueue());
			LinearLayout qp = new LinearLayout(ctx);
			qp.setOrientation(LinearLayout.VERTICAL);
			qp.setClickable(true);
			qp.setTag("qpanel");
			qp.setPadding((int) (14 * d), (int) (12 * d), (int) (10 * d), 0);
			LinearLayout qh = new LinearLayout(ctx);
			qh.setOrientation(LinearLayout.HORIZONTAL);
			qh.setGravity(Gravity.CENTER_VERTICAL);
			TextView qt = new TextView(ctx);
			qt.setText("Sıradaki");
			qt.setTextSize(17);
			qt.setTypeface(Typeface.DEFAULT_BOLD);
			qt.setTag("qtitle");
			qh.addView(qt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
			ImageView qx = btn(ctx, IC_CLOSE, "Kapat", 40, v -> closeQueue());
			qh.addView(qx, new LinearLayout.LayoutParams((int) (40 * d), (int) (40 * d)));
			qp.addView(qh);
			android.widget.ScrollView qs = new android.widget.ScrollView(ctx);
			qs.setVerticalScrollBarEnabled(false);
			queueList = new LinearLayout(ctx);
			queueList.setOrientation(LinearLayout.VERTICAL);
			queueList.setPadding(0, (int) (6 * d), 0, (int) (16 * d));
			qs.addView(queueList);
			qp.addView(qs, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
			queueBox.addView(qp, new FrameLayout.LayoutParams((int) (340 * d), ViewGroup.LayoutParams.MATCH_PARENT,
					Gravity.END));
			var qlp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
			if (phone) qlp.bottomMargin = (int) (RAIL_DP * d);
			else qlp.leftMargin = (int) (64 * d);
			root.addView(queueBox, qlp);

			root.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
				if ((r - l != or - ol) || (b - t != ob - ot)) v.post(() -> {
					if (shown && orient()) applyLayout();
				});
			});
			applyLayout();
		}

		private android.view.ViewOutlineProvider round(float r) {
			return new android.view.ViewOutlineProvider() {
				@Override
				public void getOutline(View v, android.graphics.Outline o) {
					o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), r * d);
				}
			};
		}

		private LinearLayout.LayoutParams lp(int sz, int top) {
			var l = new LinearLayout.LayoutParams((int) (sz * d), (int) (sz * d));
			l.setMargins(0, (int) (top * d), 0, 0);
			return l;
		}

		private LinearLayout.LayoutParams chipLp() {
			var l = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, (int) (38 * d));
			l.setMargins((int) (8 * d), 0, 0, 0);
			return l;
		}

		private ImageView btn(Context ctx, int icon, String desc, int sz, View.OnClickListener l) {
			ImageView b = new ImageView(ctx);
			b.setImageDrawable(new LineIcon(icon, 0xFFFFFFFF, (int) (2.2f * d)));
			int p = (int) (sz * d * 0.26f);
			b.setPadding(p, p, p, p);
			b.setContentDescription(desc);
			b.setOnClickListener(l);
			b.setOnTouchListener((v, e) -> {
				int act = e.getActionMasked();
				if (act == MotionEvent.ACTION_DOWN) v.animate().scaleX(0.9f).scaleY(0.9f).setDuration(70).start();
				else if ((act == MotionEvent.ACTION_UP) || (act == MotionEvent.ACTION_CANCEL))
					v.animate().scaleX(1f).scaleY(1f).setDuration(120).start();
				return false;
			});
			return b;
		}

		private TextView chip(Context ctx, String text, View.OnClickListener l) {
			TextView t = new TextView(ctx);
			t.setText(text);
			t.setTextSize(14);
			t.setTypeface(Typeface.DEFAULT_BOLD);
			t.setSingleLine(true);
			t.setGravity(Gravity.CENTER);
			t.setPadding((int) (16 * d), 0, (int) (16 * d), 0);
			t.setMinHeight((int) (38 * d));
			t.setOnClickListener(l);
			return t;
		}

		private void chipStyle(TextView t, boolean on) {
			int[] c = THEME_COLORS[themeId];
			GradientDrawable g = new GradientDrawable();
			g.setCornerRadius(19 * d);
			g.setColor(on ? AMBER : (c[1] & 0x00FFFFFF) | 0xF0000000);
			if (!on) g.setStroke((int) d, c[2]);
			t.setBackground(g);
			t.setTextColor(on ? 0xFF111214 : TEXT);
		}

		private void style() {
			if (styledTheme == themeId) return;
			styledTheme = themeId;
			int[] c = THEME_COLORS[themeId];
			GradientDrawable rb = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
					new int[]{(c[0] & 0x00FFFFFF) | 0xFA000000, (c[1] & 0x00FFFFFF) | 0xF2000000});
			rb.setCornerRadii(railRadii(phone, d));
			rb.setStroke((int) d, (CARD_STROKE & 0x00FFFFFF) | 0x66000000);
			View rs = root.findViewWithTag("rail");
			if (rs != null) rs.setBackground(rb);
			main.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
					new int[]{c[0], mix(c[0], c[1], 0.6f)}));
			for (ImageView v : new ImageView[]{bPage, bSearch, bHome, bLike, bPrev, bNext, bRepeat})
				circleBg(v, c[1], c[2]);
			circleBg(bBack, c[1], 0xFFE24B4A);
			((LineIcon) bBack.getDrawable()).setColor(0xFFFF6B6B);
			for (View v : new View[]{bMic, bPlay, sMic}) {
				GradientDrawable g = new GradientDrawable();
				g.setShape(GradientDrawable.OVAL);
				g.setColor(AMBER);
				v.setBackground(g);
			}
			((LineIcon) bMic.getDrawable()).setColor(0xFF111214);
			bPlay.setElevation(6 * d);
			GradientDrawable ab = new GradientDrawable();
			ab.setCornerRadius(18 * d);
			ab.setColor(c[1]);
			art.setBackground(ab);
			title.setTextColor(TEXT);
			artist.setTextColor(TEXT_DIM);
			tPos.setTextColor(TEXT_DIM);
			tDur.setTextColor(TEXT_DIM);
			backTitle.setTextColor(TEXT);
			msgText.setTextColor(TEXT_DIM);
			GradientDrawable mb = new GradientDrawable();
			mb.setCornerRadius(20 * d);
			mb.setColor(AMBER);
			msgBtn.setBackground(mb);
			seek.setProgressTintList(android.content.res.ColorStateList.valueOf(AMBER));
			seek.setThumbTintList(android.content.res.ColorStateList.valueOf(AMBER));
			seek.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(0x44FFFFFF));
			search.setTextColor(TEXT);
			View pill = listCol.findViewWithTag("pill");
			if (pill != null) {
				GradientDrawable pg = new GradientDrawable();
				pg.setCornerRadius(24 * d);
				pg.setColor((c[1] & 0x00FFFFFF) | 0xF0000000);
				pg.setStroke((int) d, c[2]);
				pill.setBackground(pg);
			}
			sSite.setTextColor(TEXT_DIM);
			for (TextView t : new TextView[]{cQueue, cVideo, cSize}) chipStyle(t, false);
			styleTabs();
			View qp = queueBox.findViewWithTag("qpanel");
			if (qp != null) {
				GradientDrawable qg = new GradientDrawable();
				qg.setCornerRadii(new float[]{20 * d, 20 * d, 0, 0, 0, 0, 20 * d, 20 * d});
				qg.setColor((c[0] & 0x00FFFFFF) | 0xF8000000);
				qg.setStroke((int) d, c[2]);
				qp.setBackground(qg);
				qp.setElevation(12 * d);
			}
			View qt = queueBox.findViewWithTag("qtitle");
			if (qt instanceof TextView t) t.setTextColor(TEXT);
			queueBox.setBackgroundColor(0x66000000);
			handle.invalidate();
			cols = -1;
			render();
		}

		private void styleTabs() {
			boolean sub = !stack.isEmpty() || ((cur != null) && "search".equals(cur.ep));
			for (int i = 0; i < tabsRow.getChildCount(); i++)
				chipStyle((TextView) tabsRow.getChildAt(i), !sub && (i == tab));
		}

		private void circleBg(View v, int fill, int stroke) {
			GradientDrawable g = new GradientDrawable();
			g.setShape(GradientDrawable.OVAL);
			g.setColor(fill);
			g.setStroke((int) d, stroke);
			v.setBackground(g);
		}

		/** true: yön değişti. */
		private boolean orient() {
			View p = (View) root.getParent();
			if ((p == null) || (p.getWidth() <= 0)) return false;
			int o = (p.getHeight() > p.getWidth()) ? 1 : 0;
			if (o == orient) return false;
			orient = o;
			return true;
		}

		private void setMode(int m) {
			if (!hasSong && (m != M_LIST)) m = M_LIST;
			if (m == mode) return;
			mode = m;
			applyLayout();
		}

		/**
		 * Dikey (telefon): oynatıcı üstte, liste altta; tutamakla büyür / bölünür.
		 * Yatay (araç): bölünmüşte oynatıcı solda, liste sağda; büyükte kapak ve düğmeler yan yana.
		 */
		private void applyLayout() {
			boolean land = (orient == 0);
			boolean full = (mode == M_FULL), split = (mode == M_SPLIT), list = (mode == M_LIST);
			main.setOrientation(land ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
			panel.setVisibility(list ? View.GONE : View.VISIBLE);
			listCol.setVisibility(full ? View.GONE : View.VISIBLE);
			handle.setVisibility((!land && !list) ? View.VISIBLE : View.GONE);
			if (land) {
				panel.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, full ? 1f : 0.42f));
				listCol.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, list ? 1f : 0.58f));
			} else {
				panel.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, full ? 1f : 0.56f));
				listCol.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, list ? 1f : 0.44f));
			}
			boolean side = land && full;
			panel.setOrientation(side ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
			if (side) {
				panel.setPadding((int) (24 * d), (int) (16 * d), (int) (24 * d), (int) (16 * d));
				artBox.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.42f));
				right.setPadding((int) (24 * d), 0, 0, 0);
				right.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.58f));
				title.setGravity(Gravity.START);
				artist.setGravity(Gravity.START);
			} else {
				panel.setPadding((int) (16 * d), (int) (12 * d), (int) (16 * d), (int) (6 * d));
				artBox.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
				right.setPadding(0, (int) (10 * d), 0, 0);
				right.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
						ViewGroup.LayoutParams.WRAP_CONTENT));
				title.setGravity(Gravity.CENTER_HORIZONTAL);
				artist.setGravity(Gravity.CENTER_HORIZONTAL);
			}
			// Dar panelde (bölünmüş) düğmeler küçülür, beğen / tekrar gizlenir
			boolean compact = split;
			title.setTextSize(compact ? 17 : 22);
			title.setMaxLines(compact ? 1 : 2);
			int side1 = compact ? 50 : 64, mid = compact ? 66 : 84, gap = compact ? 14 : 18;
			setBtn(bLike, 50, 0, !compact);
			setBtn(bPrev, side1, compact ? 0 : gap, true);
			setBtn(bPlay, mid, gap, true);
			setBtn(bNext, side1, gap, true);
			setBtn(bRepeat, 50, gap, !compact);
			int pp = (int) (mid * d * 0.28f);
			bPlay.setPadding(pp, pp, pp, pp);
			cSize.setText(full ? "☰  Liste" : "⤢  Büyüt");
			int nc = (land && list) ? 2 : 1;
			if (nc != cols) {
				cols = nc;
				render();
			}
		}

		private void setBtn(View b, int sz, int left, boolean vis) {
			var l = new LinearLayout.LayoutParams((int) (sz * d), (int) (sz * d));
			l.setMargins((int) (left * d), 0, 0, 0);
			b.setLayoutParams(l);
			b.setVisibility(vis ? View.VISIBLE : View.GONE);
		}

		void update(boolean on) {
			if (on) {
				style();
				if (orient()) applyLayout();
			}
			if (on != shown) {
				shown = on;
				root.setVisibility(on ? View.VISIBLE : View.GONE);
				root.removeCallbacks(poll);
				if (on) {
					drive = true;
					firstPoll = true;
					applyDrive();
					poll();
					if (!loadedOnce) {
						loadedOnce = true;
						selectTab(0, false);
					}
					if ((pendingV != null) || (pendingQuery != null)) root.postDelayed(this::consumePending, 600);
				} else {
					closeQueue();
				}
			}
		}

		private void setDrive(boolean on) {
			drive = on;
			applyDrive();
			if (on) {
				poll();
				if ((items.length() == 0) && (cur != null)) load(cur, false);
			}
		}

		private void applyDrive() {
			main.setVisibility(drive ? View.VISIBLE : View.GONE);
			if (!drive) closeQueue();
			pageIc.setType(drive ? IC_GRID : IC_PLAY);
			bPage.setContentDescription(drive ? "YouTube Müzik sayfası" : "Seyir ekranı");
		}

		android.webkit.WebView web() {
			ActivityFragment f = a.getActiveFragment();
			android.webkit.WebView w = (f == null) ? null : webViewOf(a, f.getFragmentId());
			if (w != null) lastWeb = new java.lang.ref.WeakReference<>(w);
			return w;
		}

		private void js(String code) {
			android.webkit.WebView wv = web();
			if (wv != null) wv.evaluateJavascript(code, null);
		}

		private static void hideKb(View v) {
			var imm = (android.view.inputmethod.InputMethodManager) v.getContext()
					.getSystemService(Context.INPUT_METHOD_SERVICE);
			if (imm != null) imm.hideSoftInputFromWindow(v.getWindowToken(), 0);
		}

		// ---- Arama ----
		private void focusSearch() {
			if (!drive) setDrive(true);
			if (mode == M_FULL) setMode(M_SPLIT);
			search.requestFocus();
			var imm = (android.view.inputmethod.InputMethodManager) search.getContext()
					.getSystemService(Context.INPUT_METHOD_SERVICE);
			if (imm != null) search.post(() -> imm.showSoftInput(search, 0));
		}

		private void voiceSearch() {
			try {
				sMic.animate().scaleX(1.15f).scaleY(1.15f).setDuration(150).start();
				a.startSpeechRecognizer(null, false).onCompletion((q, err) -> root.post(() -> {
					sMic.animate().scaleX(1f).scaleY(1f).setDuration(150).start();
					if ((q == null) || q.isEmpty()) return;
					String s = q.get(0).trim();
					if (s.isEmpty()) return;
					search.setText(s);
					doSearch(s);
				}));
			} catch (Throwable ex) {
				Guard.log("ytm-ses", ex);
			}
		}

		private void doSearch(String q) {
			if (mode == M_FULL) setMode(M_SPLIT);
			try {
				org.json.JSONObject b = new org.json.JSONObject();
				b.put("query", q);
				stack.clear();
				load(new Req("search", b.toString(), "“" + q + "” için sonuçlar", false), true);
			} catch (Throwable ignore) {
			}
		}

		// ---- Listeler ----
		private void selectTab(int i, boolean user) {
			tab = i;
			stack.clear();
			try {
				org.json.JSONObject b = new org.json.JSONObject();
				b.put("browseId", TABS[i][1]);
				Req r = new Req("browse", b.toString(), TABS[i][0], "1".equals(TABS[i][2]));
				// Aynı sekmeye yeniden dokunmak listeyi yeniler
				if (user && (cur != null) && cur.key().equals(r.key())) cache.remove(r.key());
				load(r, true);
			} catch (Throwable ignore) {
			}
		}

		private void openBrowse(String browseId, String t) {
			try {
				org.json.JSONObject b = new org.json.JSONObject();
				b.put("browseId", browseId);
				if (cur != null) stack.add(cur);
				load(new Req("browse", b.toString(), t, false), true);
			} catch (Throwable ignore) {
			}
		}

		private void popList() {
			if (!stack.isEmpty()) load(stack.remove(stack.size() - 1), true);
			else selectTab(tab, false);
		}

		private void load(Req r, boolean top) {
			cur = r;
			cfgTries = 0;
			styleTabs();
			boolean sub = !stack.isEmpty() || "search".equals(r.ep);
			backRow.setVisibility(sub ? View.VISIBLE : View.GONE);
			backTitle.setText(r.title);
			org.json.JSONArray c = cache.get(r.key());
			if (c != null) {
				items = c;
				cols = -1;
				applyLayout();
				render();
				if (top) listScroll.scrollTo(0, 0);
				return;
			}
			items = new org.json.JSONArray();
			render();
			message("Yükleniyor…", false);
			request(r);
		}

		private void request(Req r) {
			int rid = ++reqSeq;
			android.webkit.WebView wv = web();
			if (wv == null) {
				root.postDelayed(() -> {
					if (rid == reqSeq) request(r);
				}, 800);
				return;
			}
			wv.evaluateJavascript(API_JS + "window.__syq('" + rid + "','" + r.ep + "'," + r.body + ");", null);
			pollReq(r, rid, 0);
		}

		private void pollReq(Req r, int rid, int n) {
			root.postDelayed(() -> {
				if ((rid != reqSeq) || !shown) return;
				android.webkit.WebView wv = web();
				if (wv == null) return;
				wv.evaluateJavascript("(function(){var s=window.__syr&&window.__syr['" + rid + "'];if(s){delete window.__syr['"
						+ rid + "'];return s;}return '';})()", res -> {
					if (rid != reqSeq) return;
					String s = unq(res);
					if (s.isEmpty()) {
						if (n < 40) pollReq(r, rid, n + 1);
						else message("Yanıt gelmedi. Tekrar denemek için sekmeye dokun.", false);
						return;
					}
					got(r, s);
				});
			}, (n == 0) ? 250 : 300);
		}

		static String unqS(String res) {
			return unq(res);
		}

		private static String unq(String res) {
			try {
				if ((res == null) || res.equals("null")) return "";
				return new org.json.JSONArray("[" + res + "]").getString(0);
			} catch (Throwable ex) {
				return "";
			}
		}

		private void got(Req r, String s) {
			try {
				org.json.JSONObject o = new org.json.JSONObject(s);
				String e = o.optString("e", "");
				if (!e.isEmpty()) {
					// Sayfa daha açılıyor: biraz sonra tekrar
					if (cfgTries++ < 20) {
						root.postDelayed(() -> {
							if (cur == r) request(r);
						}, 1000);
					} else {
						message("YouTube Müzik açılamadı. İnternet bağlantısını kontrol et.", false);
					}
					return;
				}
				boolean li = o.optBoolean("li", false);
				org.json.JSONArray in = o.optJSONArray("items");
				org.json.JSONArray out = new org.json.JSONArray();
				if (in != null) {
					for (int i = 0; i < in.length(); i++) {
						org.json.JSONObject x = in.optJSONObject(i);
						if (x == null) continue;
						if (x.has("h")) {
							// Boş başlıkları at (art arda iki başlık: öncekini sil)
							if ((out.length() > 0) && out.optJSONObject(out.length() - 1).has("h")) out.remove(out.length() - 1);
							out.put(x);
							continue;
						}
						if (x.optString("t", "").isEmpty()) continue;
						if (!x.has("v") && !x.has("b") && !x.has("l")) continue;
						out.put(x);
					}
					if ((out.length() > 0) && out.optJSONObject(out.length() - 1).has("h")) out.remove(out.length() - 1);
				}
				if (out.length() == 0) {
					autoPlayFirst = false;
					items = out;
					render();
					if (!li && (r.login || !o.optString("err", "").isEmpty()))
						message("YouTube hesabına giriş yapılmamış.\nGiriş yapmak için siteyi aç.", true);
					else message("Burada gösterilecek bir şey yok.", false);
					return;
				}
				if (autoPlayFirst && "search".equals(r.ep)) {
					autoPlayFirst = false;
					for (int i = 0; i < out.length(); i++) {
						org.json.JSONObject x = out.optJSONObject(i);
						if ((x != null) && x.has("v") && !x.has("h")) {
							org.json.JSONObject fx = x;
							root.post(() -> onItem(fx, false));
							break;
						}
					}
				}
				cache.put(r.key(), out);
				if (!prefetched) {
					prefetched = true;
					root.postDelayed(() -> prefetch(0), 600);
				}
				if (cur == r) {
					items = out;
					render();
					listScroll.scrollTo(0, 0);
				}
			} catch (Throwable ex) {
				message("Liste okunamadı.", false);
			}
		}

		private boolean prefetched;

		/** Diğer sekmeleri arka planda sırayla önceden al: sekmeye geçince hemen açılsın. */
		private void prefetch(int i) {
			if (i >= TABS.length || !shown) return;
			try {
				org.json.JSONObject b = new org.json.JSONObject();
				b.put("browseId", TABS[i][1]);
				Req r = new Req("browse", b.toString(), TABS[i][0], "1".equals(TABS[i][2]));
				android.webkit.WebView wv = web();
				if (cache.containsKey(r.key()) || (wv == null)) {
					prefetch(i + 1);
					return;
				}
				String rid = "p" + i;
				wv.evaluateJavascript(API_JS + "window.__syq('" + rid + "','browse'," + r.body + ");", null);
				pollPre(r, rid, i, 0);
			} catch (Throwable ignore) {
			}
		}

		private void pollPre(Req r, String rid, int i, int n) {
			root.postDelayed(() -> {
				android.webkit.WebView wv = web();
				if (wv == null || !shown) return;
				wv.evaluateJavascript("(function(){var s=window.__syr&&window.__syr['" + rid + "'];if(s){delete window.__syr['"
						+ rid + "'];return s;}return '';})()", res -> {
					String s = unq(res);
					if (s.isEmpty()) {
						if (n < 40) pollPre(r, rid, i, n + 1);
						else prefetch(i + 1);
						return;
					}
					try {
						org.json.JSONArray in = new org.json.JSONObject(s).optJSONArray("items");
						org.json.JSONArray out = clean(in);
						if (out.length() > 0) {
							cache.put(r.key(), out);
							// Kullanıcı bu sekmede bekliyorsa hemen göster
							if ((cur != null) && cur.key().equals(r.key()) && (items.length() == 0)) {
								items = out;
								render();
							}
						}
					} catch (Throwable ignore) {
					}
					prefetch(i + 1);
				});
			}, 300);
		}

		private static org.json.JSONArray clean(org.json.JSONArray in) {
			org.json.JSONArray out = new org.json.JSONArray();
			if (in == null) return out;
			for (int i = 0; i < in.length(); i++) {
				org.json.JSONObject x = in.optJSONObject(i);
				if (x == null) continue;
				if (x.has("h")) {
					if ((out.length() > 0) && out.optJSONObject(out.length() - 1).has("h")) out.remove(out.length() - 1);
					out.put(x);
					continue;
				}
				if (x.optString("t", "").isEmpty()) continue;
				if (!x.has("v") && !x.has("b") && !x.has("l")) continue;
				out.put(x);
			}
			if ((out.length() > 0) && out.optJSONObject(out.length() - 1).has("h")) out.remove(out.length() - 1);
			return out;
		}

		private void message(String m, boolean login) {
			msgText.setText(m);
			msgBtn.setVisibility(login ? View.VISIBLE : View.GONE);
			msgBox.setVisibility(View.VISIBLE);
		}

		private void render() {
			listBox.removeAllViews();
			if (items.length() > 0) msgBox.setVisibility(View.GONE);
			Context ctx = root.getContext();
			int nc = Math.max(1, cols);
			LinearLayout row = null;
			int inRow = 0;
			for (int i = 0; i < items.length(); i++) {
				org.json.JSONObject x = items.optJSONObject(i);
				if (x == null) continue;
				if (x.has("h")) {
					row = null;
					TextView h = new TextView(ctx);
					h.setText(x.optString("h"));
					h.setTextSize(16);
					h.setTypeface(Typeface.DEFAULT_BOLD);
					h.setTextColor(TEXT);
					h.setPadding((int) (4 * d), (int) (14 * d), 0, (int) (6 * d));
					listBox.addView(h);
					continue;
				}
				View card = itemView(ctx, x, false);
				if (nc == 1) {
					var l = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
					l.topMargin = (int) (8 * d);
					listBox.addView(card, l);
					continue;
				}
				if ((row == null) || (inRow >= nc)) {
					row = new LinearLayout(ctx);
					row.setOrientation(LinearLayout.HORIZONTAL);
					var rl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
					rl.topMargin = (int) (8 * d);
					listBox.addView(row, rl);
					inRow = 0;
				}
				var cl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
				if (inRow > 0) cl.leftMargin = (int) (8 * d);
				row.addView(card, cl);
				inRow++;
			}
			// Son satırı doldur (kartlar aynı genişlikte kalsın)
			if ((row != null) && (nc > 1)) {
				while (inRow++ < nc) {
					var cl = new LinearLayout.LayoutParams(0, 1, 1f);
					cl.leftMargin = (int) (8 * d);
					row.addView(new View(ctx), cl);
				}
			}
		}

		private View itemView(Context ctx, org.json.JSONObject x, boolean queue) {
			int[] c = THEME_COLORS[themeId];
			boolean curItem = queue ? x.optInt("cur", 0) == 1 : x.optString("v", "-").equals(curVid);
			LinearLayout r = new LinearLayout(ctx);
			r.setOrientation(LinearLayout.HORIZONTAL);
			r.setGravity(Gravity.CENTER_VERTICAL);
			r.setPadding((int) (8 * d), (int) (8 * d), (int) (10 * d), (int) (8 * d));
			GradientDrawable g = new GradientDrawable();
			g.setCornerRadius(16 * d);
			g.setColor((c[1] & 0x00FFFFFF) | 0xE6000000);
			g.setStroke((int) (curItem ? 2 * d : d), curItem ? AMBER : c[2]);
			r.setBackground(g);
			int ts = queue ? 52 : 60;
			ImageView im = new ImageView(ctx);
			im.setScaleType(ImageView.ScaleType.CENTER_CROP);
			im.setClipToOutline(true);
			im.setOutlineProvider(round(10));
			GradientDrawable ib = new GradientDrawable();
			ib.setCornerRadius(10 * d);
			ib.setColor(c[0]);
			im.setBackground(ib);
			String b = x.optString("b", "");
			boolean artistRow = b.startsWith("UC");
			if (artistRow) im.setOutlineProvider(round(ts / 2f));
			r.addView(im, new LinearLayout.LayoutParams((int) (ts * d), (int) (ts * d)));
			thumb(im, x.optString("i", ""));
			LinearLayout tx = new LinearLayout(ctx);
			tx.setOrientation(LinearLayout.VERTICAL);
			tx.setPadding((int) (12 * d), 0, 0, 0);
			TextView t = new TextView(ctx);
			t.setText(x.optString("t"));
			t.setTextSize(queue ? 14 : 15);
			t.setTypeface(Typeface.DEFAULT_BOLD);
			t.setTextColor(curItem ? AMBER : TEXT);
			t.setMaxLines(2);
			t.setEllipsize(android.text.TextUtils.TruncateAt.END);
			tx.addView(t);
			String sub = x.optString("s", "");
			if (!sub.isEmpty()) {
				TextView s = new TextView(ctx);
				s.setText(sub);
				s.setTextSize(12.5f);
				s.setTextColor(TEXT_DIM);
				s.setSingleLine(true);
				s.setEllipsize(android.text.TextUtils.TruncateAt.END);
				s.setPadding(0, (int) (2 * d), 0, 0);
				tx.addView(s);
			}
			r.addView(tx, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
			// Liste / albüm / sanatçı: içine girilir (ok); şarkı: çal
			boolean folder = !b.isEmpty() && !x.has("v");
			ImageView ic = new ImageView(ctx);
			ic.setImageDrawable(new LineIcon(folder ? IC_CHEVRON : IC_PLAY2, folder ? TEXT_DIM : AMBER, (int) (2 * d)));
			int ip = (int) (6 * d);
			ic.setPadding(ip, ip, ip, ip);
			r.addView(ic, new LinearLayout.LayoutParams((int) (30 * d), (int) (30 * d)));
			r.setOnClickListener(v -> onItem(x, queue));
			r.setOnTouchListener((v, e) -> {
				int act = e.getActionMasked();
				if (act == MotionEvent.ACTION_DOWN) v.animate().scaleX(0.98f).scaleY(0.98f).setDuration(70).start();
				else if ((act == MotionEvent.ACTION_UP) || (act == MotionEvent.ACTION_CANCEL))
					v.animate().scaleX(1f).scaleY(1f).setDuration(120).start();
				return false;
			});
			return r;
		}

		private void thumb(ImageView im, String url) {
			if (url.isEmpty()) {
				im.setImageDrawable(new LineIcon(IC_YTMUSIC, 0xFF55575F, (int) (2 * d)));
				int p = (int) (14 * d);
				im.setPadding(p, p, p, p);
				return;
			}
			if (url.startsWith("//")) url = "https:" + url;
			// Küçük resim yerine biraz büyüğü (ekranda net dursun)
			final String u = url.replaceAll("=w\\d+-h\\d+", "=w226-h226");
			im.setTag(u);
			android.graphics.Bitmap bm = thumbs.get(u);
			if (bm != null) {
				im.setImageBitmap(bm);
				return;
			}
			IMG.execute(() -> {
				android.graphics.Bitmap b = fetchBitmap(u);
				if (b == null) return;
				im.post(() -> {
					thumbs.put(u, b);
					if (u.equals(im.getTag())) im.setImageBitmap(b);
				});
			});
		}

		private TextView nextTv;
		private org.json.JSONObject nextItem;
		private String nextFor = "";
		private int nSeq;
		static volatile String sNext = "";

		/** Çalan şarkının ardından gelecek şarkıyı getir ("Sıradaki: …"). */
		private void fetchNext() {
			android.webkit.WebView wv = web();
			if ((wv == null) || curVid.isEmpty()) return;
			try {
				org.json.JSONObject b = new org.json.JSONObject();
				b.put("videoId", curVid);
				if (!curList.isEmpty()) b.put("playlistId", curList);
				b.put("isAudioOnly", true);
				String rid = "n" + (++nSeq);
				int my = nSeq;
				wv.evaluateJavascript(API_JS + "window.__syq('" + rid + "','next'," + b + ");", null);
				pollNext(rid, my, 0);
			} catch (Throwable ignore) {
			}
		}

		private void pollNext(String rid, int my, int n) {
			nextTv.postDelayed(() -> {
				if (my != nSeq) return;
				android.webkit.WebView wv = web();
				if (wv == null) return;
				wv.evaluateJavascript("(function(){var s=window.__syr&&window.__syr['" + rid + "'];if(s){delete window.__syr['"
						+ rid + "'];return s;}return '';})()", res -> {
					String s = unq(res);
					if (s.isEmpty()) {
						if (n < 40) pollNext(rid, my, n + 1);
						return;
					}
					try {
						org.json.JSONArray in = new org.json.JSONObject(s).optJSONArray("items");
						org.json.JSONObject nx = null;
						boolean after = false;
						java.util.List<org.json.JSONObject> songs = new java.util.ArrayList<>();
						if (in != null) for (int i = 0; i < in.length(); i++) {
							org.json.JSONObject x = in.optJSONObject(i);
							if ((x == null) || x.has("h") || !x.has("v") || x.optString("t", "").isEmpty()) continue;
							songs.add(x);
							if (after && (nx == null)) nx = x;
							if ((x.optInt("cur", 0) == 1) || id(x.optString("v", "")).equals(curVid)) after = true;
						}
						if ((nx == null) && (songs.size() > 1) && !after) nx = songs.get(1);
						nextItem = nx;
						if (nx == null) {
							nextTv.setVisibility(View.GONE);
							sNext = "";
							return;
						}
						String ar = nx.optString("s", "");
						int dot = ar.indexOf(" • ");
						if (dot > 0) ar = ar.substring(0, dot);
						sNext = nx.optString("t") + (ar.isEmpty() ? "" : ", " + ar);
						nextTv.setText("Sıradaki ›  " + nx.optString("t") + (ar.isEmpty() ? "" : "  ·  " + ar));
						nextTv.setVisibility(View.VISIBLE);
					} catch (Throwable ignore) {
					}
				});
			}, 300);
		}

		private void onItem(org.json.JSONObject x, boolean queue) {
			String v = id(x.optString("v", "")), l = id(x.optString("l", "")), b = id(x.optString("b", ""));
			if (!b.isEmpty() && v.isEmpty()) {
				if (b.startsWith("FE") || b.startsWith("VL") || b.startsWith("MPRE") || b.startsWith("UC")
						|| b.startsWith("MPLA") || b.startsWith("MPSP")) {
					openBrowse(b, x.optString("t", ""));
					return;
				}
			}
			if (v.isEmpty() && l.isEmpty()) return;
			int idx = x.has("x") ? x.optInt("x", -1) : -1;
			play(v, l, idx);
			if (queue) {
				queueList.postDelayed(this::loadQueue, 1500);
			} else {
				hasSong = true;
				setMode(M_FULL);
			}
		}

		/** Sayfayı yeniden yüklemeden çal (YouTube Müzik'in kendi gezinmesi); olmazsa adresle aç. */
		private void play(String v, String l, int idx) {
			pendV = v;
			pendL = l;
			pendAt = SystemClock.uptimeMillis();
			songAt = pendAt;
			userPaused = false;
			startTries = 0;
			String ep = "{" + (v.isEmpty() ? "" : "videoId:'" + v + "',") + (l.isEmpty() ? "" : "playlistId:'" + l + "',")
					+ ((idx >= 0) ? "index:" + idx + "," : "") + "}";
			js("(function(){try{var a=document.querySelector('ytmusic-app');if(a)a.dispatchEvent(new CustomEvent('yt-navigate',"
					+ "{bubbles:true,composed:true,detail:{endpoint:{watchEndpoint:" + ep + "}}}));}catch(e){}})()");
			title.setText("Açılıyor…");
			root.postDelayed(() -> {
				if ((pendV == null) || !shown) return;
				boolean ok = v.isEmpty() ? l.equals(curList) : v.equals(curVid);
				if (ok) {
					pendV = null;
					return;
				}
				android.webkit.WebView wv = web();
				if (wv != null) wv.loadUrl("https://music.youtube.com/watch?" + (v.isEmpty() ? "" : "v=" + v + "&")
						+ (l.isEmpty() ? "" : "list=" + l));
				pendV = null;
			}, 3500);
		}

		// ---- Sıradaki ----
		private void openQueue() {
			queueBox.setVisibility(View.VISIBLE);
			queueBox.setAlpha(0f);
			queueBox.animate().alpha(1f).setDuration(150).start();
			View qp = queueBox.findViewWithTag("qpanel");
			int w = Math.min((int) (340 * d), (int) (root.getWidth() * 0.86f));
			if ((qp != null) && (w > 0)) {
				qp.getLayoutParams().width = w;
				qp.requestLayout();
			}
			loadQueue();
		}

		private void closeQueue() {
			if (queueBox.getVisibility() == View.VISIBLE) queueBox.setVisibility(View.GONE);
		}

		private int qSeq;

		private void loadQueue() {
			if (queueBox.getVisibility() != View.VISIBLE) return;
			if (curVid.isEmpty() && curList.isEmpty()) {
				queueMsg("Şu an çalan bir şarkı yok.");
				return;
			}
			if (queueList.getChildCount() == 0) queueMsg("Yükleniyor…");
			android.webkit.WebView wv = web();
			if (wv == null) return;
			try {
				org.json.JSONObject b = new org.json.JSONObject();
				if (!curVid.isEmpty()) b.put("videoId", curVid);
				if (!curList.isEmpty()) b.put("playlistId", curList);
				b.put("isAudioOnly", true);
				String rid = "q" + (++qSeq);
				int my = qSeq;
				wv.evaluateJavascript(API_JS + "window.__syq('" + rid + "','next'," + b + ");", null);
				pollQueue(rid, my, 0);
			} catch (Throwable ignore) {
			}
		}

		private void pollQueue(String rid, int my, int n) {
			queueList.postDelayed(() -> {
				if (my != qSeq) return;
				android.webkit.WebView wv = web();
				if (wv == null) return;
				wv.evaluateJavascript("(function(){var s=window.__syr&&window.__syr['" + rid + "'];if(s){delete window.__syr['"
						+ rid + "'];return s;}return '';})()", res -> {
					String s = unq(res);
					if (s.isEmpty()) {
						if (n < 40) pollQueue(rid, my, n + 1);
						return;
					}
					showQueue(s);
				});
			}, 300);
		}

		private void showQueue(String s) {
			try {
				org.json.JSONArray in = new org.json.JSONObject(s).optJSONArray("items");
				queueList.removeAllViews();
				Context ctx = root.getContext();
				int n = 0, curAt = -1;
				if (in != null) for (int i = 0; i < in.length(); i++) {
					org.json.JSONObject x = in.optJSONObject(i);
					if ((x == null) || x.has("h") || !x.has("v") || x.optString("t", "").isEmpty()) continue;
					if (x.optInt("cur", 0) == 1) curAt = n;
					var l = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
					l.topMargin = (int) (8 * d);
					queueList.addView(itemView(ctx, x, true), l);
					n++;
				}
				if (n == 0) queueMsg("Sırada şarkı yok.");
				else if (curAt > 1) {
					int at = curAt;
					queueList.post(() -> {
						View v = queueList.getChildAt(at - 1);
						if ((v != null) && (queueList.getParent() instanceof android.widget.ScrollView sv))
							sv.scrollTo(0, v.getTop());
					});
				}
			} catch (Throwable ex) {
				queueMsg("Sıra okunamadı.");
			}
		}

		private void queueMsg(String m) {
			queueList.removeAllViews();
			TextView t = new TextView(root.getContext());
			t.setText(m);
			t.setTextSize(14);
			t.setTextColor(TEXT_DIM);
			t.setPadding((int) (4 * d), (int) (20 * d), 0, 0);
			queueList.addView(t);
		}

		// ---- Video: YouTube Müzik'in kendi oynatıcısı, video görünümünde ----
		private void showVideo() {
			setDrive(false);
			js("(function(){try{var l=document.querySelector('ytmusic-app-layout');"
					+ "if(!(l&&l.hasAttribute('player-page-open'))){var t=document.querySelector('ytmusic-player-bar .toggle-player-page-button')"
					+ "||document.querySelector('ytmusic-player-bar .middle-controls');if(t)t.click();}"
					+ "setTimeout(function(){var b=document.querySelector('ytmusic-av-toggle .video-button');if(b)b.click();},500);}catch(e){}})()");
		}

		private void poll() {
			root.removeCallbacks(poll);
			if (!shown) return;
			android.webkit.WebView wv = web();
			if (wv != null) wv.evaluateJavascript(STATE_JS, this::apply);
			root.postDelayed(poll, 800);
		}

		private void apply(String res) {
			try {
				String json = unq(res);
				if (json.isEmpty()) return;
				org.json.JSONObject o = new org.json.JSONObject(json);
				String t = o.optString("t", ""), ar = o.optString("ar", "");
				boolean playing = o.optBoolean("p", false);
				String vid = o.optString("vid", "");
				curList = o.optString("ls", "");
				boolean song = !t.isEmpty() || !vid.isEmpty() || (pendV != null);
				if (!vid.equals(curVid)) {
					curVid = vid;
					songAt = SystemClock.uptimeMillis();
					userPaused = false;
					nudges = 0;
					startTries = 0;
					reopens = 0;
					if ((pendV != null) && !vid.isEmpty() && pendV.equals(vid)) pendV = null;
					// Çalan şarkı listede vurgulansın
					render();
					if (queueBox.getVisibility() == View.VISIBLE) queueList.postDelayed(this::loadQueue, 600);
				}
				if (song != hasSong) {
					hasSong = song;
					if (song && (mode == M_LIST)) setMode(M_SPLIT);
					else if (!song) setMode(M_LIST);
				}
				if (firstPoll) {
					firstPoll = false;
					seenTitle = t;
				} else if (!t.isEmpty() && !t.equals(seenTitle)) {
					seenTitle = t;
					// Sayfada gezinirken şarkı seçildi (az önce dokundu): Seyir ekranına dön
					if (!drive && (SystemClock.uptimeMillis() - Dock.lastTouch < 10000)) {
						setDrive(true);
						setMode(M_FULL);
					}
				}
				if (t.isEmpty() && (pendV != null)) t = "Açılıyor…";
				if (t.isEmpty()) t = "YouTube Müzik";
				if (!t.contentEquals(title.getText())) title.setText(t);
				if (!ar.contentEquals(artist.getText())) artist.setText(ar);
				double c = o.optDouble("c", 0);
				dur = o.optDouble("d", 0);
				if (o.optBoolean("ad", false)) {
					// Reklam: sessiz ve hızlı geçiyor; ekranda gösterme, bekçiler karışmasın
					adAt = SystemClock.uptimeMillis();
					if (!"Reklam geçiliyor…".contentEquals(title.getText())) title.setText("Reklam geçiliyor…");
					artist.setText("Şarkı birazdan başlayacak");
					seek.setProgress(0);
					tPos.setText("");
					tDur.setText("");
					playIc.setType(IC_PAUSE);
					lastC = -1;
					stuckSince = SystemClock.uptimeMillis();
					return;
				}
				if (SystemClock.uptimeMillis() - extPauseAt < 3000) userPaused = true;
				// YouTube'un web oynatıcısı bazen ~40. saniyede şarkıyı kendiliğinden başa sarıp susuyor (çalıyor görünürken):
				// kullanıcı geri almadıysa kaldığı saniyeden yeniden aç
				{
					long jn = SystemClock.uptimeMillis();
					if (vid.equals(jumpVid) && (jumpPrevC > 5) && (c < 1.5) && ((dur <= 0) || (jumpPrevC < dur - 4)) && !dragging
							&& (jn - userSeekAt > 4000) && (jn - jumpFixAt > 8000)) {
						jumpFixAt = jn;
						double at = jumpPrevC;
						js("(function(){try{var v=document.querySelector('video');if(v){v.currentTime=" + String.format(java.util.Locale.US, "%.1f", at)
								+ ";var p=v.play();if(p&&p.catch)p.catch(function(){});}}catch(e){}})()");
						root.postDelayed(() -> {
							if (vid.equals(curVid) && (nowC < 1.5) && !userPaused) reopen(at);
						}, 3500);
					}
					if (!vid.equals(jumpVid)) {
						jumpVid = vid;
						jumpPrevC = 0;
					}
					if (c >= 1.5) jumpPrevC = c;
					// Çalıyor görünüyor ama süre ilerlemiyor (YouTube akışı kesti, süre bilgisi de gitti): 7 sn sonra o saniyeden yeniden aç
					if (playing && vid.equals(stallVid) && (Math.abs(c - stallC) < 0.05) && (c > 1) && !dragging) {
						if ((jn - stallSince > 7000) && (jn - jumpFixAt > 10000)) {
							jumpFixAt = jn;
							stallSince = jn;
							reopen(c);
						}
					} else {
						stallSince = jn;
						stallC = c;
						stallVid = vid;
					}
				}
				conflict(playing, c, vid);
				lastPlaying = playing;
				sPlaying = playing;
				sHasSong = !vid.isEmpty();
				if (playing) {
					lastPlayingAt = SystemClock.uptimeMillis();
					saveLast(vid, title.getText().toString());
				}
				if ((seekTo > 0) && vid.equals(seekVid) && (dur > 0)) {
					js("(function(){try{var v=document.querySelector('video');if(v){v.currentTime=" + (int) seekTo
							+ ";var p=v.play();if(p&&p.catch)p.catch(function(){});}}catch(e){}})()");
					seekTo = 0;
				}
				nowC = c;
				watchdog(playing, c, o.optBoolean("e", false), o.optInt("rs", 0));
				if (!dragging) {
					seek.setProgress((dur > 0) ? (int) (c * 1000 / dur) : 0);
					tPos.setText(fmt(c));
				}
				tDur.setText((dur > 0) ? fmt(dur) : "");
				playIc.setType(playing ? IC_PAUSE : IC_PLAY2);
				boolean liked = "LIKE".equals(o.optString("lk", ""));
				((LineIcon) bLike.getDrawable()).setColor(liked ? 0xFFFF5C7A : 0xFFFFFFFF);
				String rp = o.optString("rp", "").toLowerCase(java.util.Locale.ROOT);
				boolean rOn = !rp.isEmpty() && !(rp.contains("kapalı") || rp.contains("off"));
				((LineIcon) bRepeat.getDrawable()).setColor(rOn ? AMBER : 0xFFFFFFFF);
				String au = o.optString("art", "");
				if (au.startsWith("data:") || au.startsWith("blob:")) au = "";
				au = au.replaceAll("=w\\d+-h\\d+", "=w544-h544");
				if (au.isEmpty() && !vid.isEmpty()) au = "https://i.ytimg.com/vi/" + vid + "/hqdefault.jpg";
				loadArt(au);
				if (!"Açılıyor…".equals(t) && !"YouTube Müzik".equals(t)) sTitle = t;
				sArtist = ar;
				sArt = au;
				if (!vid.isEmpty() && !vid.equals(nextFor)) {
					nextFor = vid;
					nextTv.postDelayed(this::fetchNext, 1500);
				}
			} catch (Throwable ignore) {
			}
		}

		private double lastC = -1, seekTo;
		private String seekVid = "";
		private long stuckSince, lastNudge, songAt, lastStart;
		private double nowC;
		private int nudges, startTries, reopens;
		private boolean userPaused, lastPlaying;

		/**
		 * Takılma bekçisi.
		 * 1) Şarkı seçildi ama başlamadı (0:00'da duruyor): videoyu başlat; 3 denemede olmazsa sayfayı yeniden aç.
		 * 2) Çalıyor görünürken süre 3 sn ilerlemiyor: yarım saniye ileri alıp yeniden başlat;
		 *    iki dürtmede düzelmezse şarkıyı kaldığı yerden yeniden aç.
		 */
		private void watchdog(boolean playing, double c, boolean ended, int rs) {
			long now = SystemClock.uptimeMillis();
			// 1b) Reklam / şarkı sonunda durup kaldı (sıradakine geçmedi): oynatıcıyı yeniden başlat
			if (!curVid.isEmpty() && !dragging && !playing && !userPaused && (ended || ((dur > 0) && (c >= dur - 0.6))) && (now - songAt > 2500)) {
				if (now - stuckSince > 2500 && now - lastNudge > 3000) {
					lastNudge = now;
					stuckSince = now;
					js("(function(){try{var b=document.querySelector('ytmusic-player-bar #play-pause-button');if(b)b.click();"
							+ "setTimeout(function(){var v=document.querySelector('video');if(v&&v.paused&&v.duration-v.currentTime<1){"
							+ "var n=document.querySelector('ytmusic-player-bar .next-button');if(n)n.click();}},1500);}catch(e){}})()");
				}
				lastC = c;
				return;
			}
			if (curVid.isEmpty() || ended || dragging) {
				lastC = c;
				stuckSince = now;
				return;
			}
			// 1) Başlamayan şarkı
			if (!playing && !userPaused && (c < 1) && (now - songAt > 2500) && (now - songAt < 40000)) {
				if (now - lastStart > 3000) {
					lastStart = now;
					if (startTries++ < 3) {
						js("(function(){try{var v=document.querySelector('video');if(v&&v.paused){var p=v.play();"
								+ "if(p&&p.catch)p.catch(function(){var b=document.querySelector('ytmusic-player-bar #play-pause-button');if(b)b.click();});}}catch(e){}})()");
					} else if (startTries == 4) {
						reopen(0);
					}
				}
				lastC = c;
				stuckSince = now;
				return;
			}
			// 2) Çalarken takılma. İleri almak (dürtmek) tamponu silip daha çok takılmaya yol açıyordu,
			//    sayfayı yeniden açmak da şarkıyı başa sarıp durduruyordu. Artık: yükleniyorsa (veri yok)
			//    bekle; veri varken ilerlemiyorsa yalnızca yeniden başlat, ileri alma yok.
			if (!playing || (dur <= 0) || (c >= dur - 2) || (Math.abs(c - lastC) > 0.05)) {
				lastC = c;
				stuckSince = now;
				return;
			}
			if ((rs >= 3) && (now - stuckSince > 4000) && (now - lastNudge > 5000)) {
				lastNudge = now;
				stuckSince = now;
				js("(function(){try{var v=document.querySelector('video');if(v&&!v.ended){"
						+ "var p=v.play();if(p&&p.catch)p.catch(function(){});}}catch(e){}})()");
			}
		}

		private long lastOtherCheck, otherSeenAt, adAt;
		private double prevC;
		private String prevVid = "";
		private int resumes;

		/**
		 * Telefondaki YouTube Müzik uygulaması da çalarsa (aynı hesap aynı anda iki yerde çalamaz,
		 * YouTube birini durdurur) uygulamayı duraklatır. Seyir'deki şarkı bu yüzden durduysa ya da
		 * başa sardıysa kaldığı yerden devam ettirir.
		 */
		private void conflict(boolean playing, double c, String vid) {
			long now = SystemClock.uptimeMillis();
			if (playing && (now - lastOtherCheck > 2000)) {
				lastOtherCheck = now;
				if (pauseOtherYtm()) otherSeenAt = now;
			}
			if (!vid.equals(prevVid)) {
				prevVid = vid;
				resumes = 0;
			} else if (lastPlaying && !playing && !userPaused && (prevC > 3) && (dur > 0) && (prevC < dur - 3)
					&& (resumes < 3)) {
				// Kendiliğinden durdu: başa sardıysa (YouTube "başka cihazda çalıyor" diye durdurunca böyle oluyor)
				// ya da az önce telefondaki uygulama da çalıyordu
				boolean reset = c < 1;
				if (!pauseOtherYtm() && !reset && (now - otherSeenAt > 6000)) {
					prevC = c;
					return;
				}
				resumes++;
				final double at = reset ? prevC : c;
				final String rv = vid;
				// Kaldığı yere almak işe yaramazsa (oynatıcı bozuldu, 0:00'da duruyor) şarkıyı o saniyeden yeniden aç
				root.postDelayed(() -> {
					if (rv.equals(curVid) && !userPaused && (!sPlaying || (nowC < 1))) reopen(at);
				}, 4500);
				root.postDelayed(() -> js("(function(){try{var v=document.querySelector('video');if(v){if(v.currentTime<1)v.currentTime="
						+ String.format(java.util.Locale.US, "%.1f", at) + ";var p=v.play();if(p&&p.catch)p.catch(function(){"
						+ "var b=document.querySelector('ytmusic-player-bar #play-pause-button');if(b)b.click();});}}catch(e){}})()"), 700);
			}
			prevC = c;
		}

		/** Telefondaki YouTube Müzik uygulaması çalıyorsa duraklatır; true: çalıyordu. */
		private boolean pauseOtherYtm() {
			try {
				Context ctx = root.getContext();
				if (!Ext.granted(ctx)) return false;
				var m = (android.media.session.MediaSessionManager) ctx.getSystemService(Context.MEDIA_SESSION_SERVICE);
				if (m == null) return false;
				boolean any = false;
				for (var mc : m.getActiveSessions(new android.content.ComponentName(ctx,
						me.aap.fermata.media.service.MediaSessionListener.class))) {
					String p = mc.getPackageName();
					if ((p == null) || p.equals(ctx.getPackageName()) || !p.contains("youtube.music")) continue;
					if (Ext.isPlaying(mc)) {
						mc.getTransportControls().pause();
						any = true;
					}
				}
				return any;
			} catch (Throwable ex) {
				return false;
			}
		}

		/** Çalan şarkıyı sayfayı yenileyerek yeniden açar; at > 0 ise o saniyeden devam eder. */
		private void reopen(double at) {
			android.webkit.WebView wv = web();
			if ((wv == null) || curVid.isEmpty() || (reopens >= 4)) return;
			reopens++;
			seekVid = curVid;
			seekTo = (at > 3) ? at : 0;
			songAt = SystemClock.uptimeMillis();
			startTries = 0; // yeniden açılınca kendiliğinden başlamazsa bekçi başlatsın
			userPaused = false;
			wv.loadUrl("https://music.youtube.com/watch?v=" + id(curVid) + (curList.isEmpty() ? "" : "&list=" + id(curList)));
		}

		private void loadArt(String url) {
			if (url.equals(artUrl)) return;
			artUrl = url;
			if (url.isEmpty()) {
				art.setImageDrawable(null);
				return;
			}
			IMG.execute(() -> {
				android.graphics.Bitmap bm = fetchBitmap(url);
				if (bm != null) art.post(() -> {
					if (!url.equals(artUrl)) return;
					art.setImageBitmap(bm);
					// Oynatıcının arka planı kapağın rengini alsın
					try {
						int c = android.graphics.Bitmap.createScaledBitmap(bm, 1, 1, true).getPixel(0, 0);
						int r = (Color.red(c) * 45 + 14 * 55) / 100, g = (Color.green(c) * 45 + 15 * 55) / 100,
								b = (Color.blue(c) * 45 + 18 * 55) / 100;
						panel.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
								new int[]{Color.rgb(r, g, b), 0x000E0F12}));
					} catch (Throwable ignore) {
					}
				});
			});
		}

		static android.graphics.Bitmap fetchBitmap(String url) {
			try {
				var con = (java.net.HttpURLConnection) new java.net.URL(url).openConnection();
				con.setConnectTimeout(8000);
				con.setReadTimeout(8000);
				con.setInstanceFollowRedirects(true);
				con.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 "
						+ "(KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36");
				try (var in = con.getInputStream()) {
					return android.graphics.BitmapFactory.decodeStream(in);
				}
			} catch (Throwable ex) {
				return null;
			}
		}

		static String fmt(double sec) {
			long s0 = (long) Math.max(0, sec);
			return (s0 >= 3600) ? String.format(java.util.Locale.US, "%d:%02d:%02d", s0 / 3600, (s0 / 60) % 60, s0 % 60)
					: String.format(java.util.Locale.US, "%d:%02d", s0 / 60, s0 % 60);
		}

		private void back() {
			if (queueBox.getVisibility() == View.VISIBLE) {
				closeQueue();
				return;
			}
			if (!drive) {
				if (webBackInSection(web())) return;
				setDrive(true);
				return;
			}
			if (!stack.isEmpty() || ((cur != null) && "search".equals(cur.ep))) {
				if (mode == M_FULL) setMode(M_SPLIT);
				popList();
				return;
			}
			if (!seyirBack(a)) a.onBackPressed();
		}
	}

	// ---- YouTube: açılışta hızlı erişim (B), izlerken video + yan liste (C) ----
	static final class YtHub {
		final FrameLayout root;
		private final MainActivityDelegate a;
		private final float d;
		private final LinearLayout rail, hub, side, recentRow, list;
		private LinearLayout gridBox, row1, row2;
		private final View[] bigs = new View[4];
		private int orient = -1, sideH;
		private final ImageView bBack, bHub, bSearch, bSplit, bMic, bHome;
		private final ImageView sPrev, sPlay, sNext, sFull;
		private final LineIcon sPlayIc;
		private final TextView sTitle, sTime, recentLabel;
		private final android.widget.EditText search;
		private final android.util.LruCache<String, android.graphics.Bitmap> thumbs = new android.util.LruCache<>(40);
		private int styledTheme = -1;
		private boolean shown, hubMode = true, watch;
		private int sideW;
		private String listSig = "", firstNext = "", lastSaveV = "";
		private long lastSave;
		private final Runnable poll = this::poll;
		private static final String STATE_JS = "(function(){try{var v=document.querySelector('video');var u=location.href;var w=u.indexOf('/watch')>=0;var cur='';try{cur=new URLSearchParams(location.search).get('v')||'';}catch(e){}var t='';var h=document.querySelector('.slim-video-information-title, .slim-video-metadata-header h2, h2.slim-video-information-title');if(h)t=h.textContent.trim();if(!t){t=document.title.replace(/ - YouTube$/,'');}var items=[],seen={};seen[cur]=1;if(w){var as=document.querySelectorAll('a[href*=\"/watch?v=\"]');for(var i=0;i<as.length&&items.length<12;i++){var a=as[i];var m=(a.getAttribute('href')||'').match(/[?&]v=([\\w-]{11})/);if(!m||seen[m[1]])continue;var tt='';var p=a.closest('ytm-video-with-context-renderer, ytm-compact-video-renderer, ytm-media-item, ytm-rich-item-renderer');var hh=(p||a).querySelector('h3, .media-item-headline, .compact-media-item-headline');if(hh)tt=hh.textContent.trim();if(!tt)tt=(a.getAttribute('aria-label')||'').trim();if(!tt)continue;seen[m[1]]=1;var ch='';if(p){var y=p.querySelector('.media-item-byline, .compact-media-item-byline, ytm-badge-and-byline-renderer');if(y)ch=y.textContent.trim().split('\\n')[0];}items.push({v:m[1],t:tt.substring(0,140),ch:ch.substring(0,60)});}}return JSON.stringify({u:u,w:w,v:cur,t:t,c:v?v.currentTime:0,d:(v&&isFinite(v.duration))?v.duration:0,p:v?!v.paused:false,items:items});}catch(e){return '{}';}})()";

		private final boolean phone;

		YtHub(MainActivityDelegate a, Context ctx, float d) {
			phone = phoneRail(a);
			this.a = a;
			this.d = d;
			root = new FrameLayout(ctx);
			root.setElevation(16 * d);
			root.setVisibility(View.GONE);

			rail = new LinearLayout(ctx);
			rail.setOrientation(LinearLayout.VERTICAL);
			rail.setGravity(Gravity.CENTER_HORIZONTAL);
			rail.setPadding(0, (int) (10 * d), 0, (int) (10 * d));
			bBack = btn(ctx, IC_BACK, "Geri", 46, v -> back());
			bHub = btn(ctx, IC_GRID, "YouTube hızlı erişim", 46, v -> {
				hubMode = true;
				android.webkit.WebView wv = web();
				if (watch && (wv != null)) wv.loadUrl(YT_HOME);
				refresh();
			});
			bSearch = btn(ctx, IC_SEARCH, "Ara", 46, v -> {
				hubMode = true;
				android.webkit.WebView wv = web();
				if (watch && (wv != null)) wv.loadUrl(YT_HOME);
				refresh();
				focusSearch();
			});
			bSplit = btn(ctx, IC_SPLIT, "Ekranı böl", 46, v -> Dock.toggleYoutubeSplit(a));
			bMic = btn(ctx, IC_MIC, "Sesli asistan", 46, v -> SeyirAi.voice(a));
			bHome = btn(ctx, IC_HOME, "Ana sayfa", 46, v -> Dock.home(a));
			rail.addView(bBack, lp(46, 0));
			rail.addView(bHub, lp(46, 8));
			rail.addView(bSearch, lp(46, 8));
			rail.addView(bSplit, lp(46, 8));
			rail.addView(new View(ctx), new LinearLayout.LayoutParams(1, 0, 1f));
			rail.addView(bMic, lp(46, 8));
			rail.addView(bHome, lp(46, 8));
			android.widget.ScrollView rs = new android.widget.ScrollView(ctx);
			rs.setFillViewport(true);
			rs.setVerticalScrollBarEnabled(false);
			rs.addView(rail, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
					ViewGroup.LayoutParams.MATCH_PARENT));
			rs.setTag("rail");
			root.addView(rs, new FrameLayout.LayoutParams((int) (64 * d), ViewGroup.LayoutParams.MATCH_PARENT,
					Gravity.START));
			if (phone) railToBottom(rs, rail, d);

			// ---- B · Hızlı erişim ----
			hub = new LinearLayout(ctx);
			hub.setOrientation(LinearLayout.VERTICAL);
			hub.setPadding((int) (22 * d), (int) (16 * d), (int) (22 * d), (int) (16 * d));
			hub.setClickable(true);
			LinearLayout sp = new LinearLayout(ctx);
			sp.setOrientation(LinearLayout.HORIZONTAL);
			sp.setGravity(Gravity.CENTER_VERTICAL);
			sp.setPadding((int) (18 * d), 0, (int) (8 * d), 0);
			sp.setTag("pill");
			ImageView si = new ImageView(ctx);
			si.setImageDrawable(new LineIcon(IC_SEARCH, 0xFF9A9BA1, (int) (2.2f * d)));
			sp.addView(si, new LinearLayout.LayoutParams((int) (22 * d), (int) (22 * d)));
			search = new android.widget.EditText(ctx);
			search.setHint("YouTube'da ara");
			micify(search);
			search.setHintTextColor(0xFF8A8B91);
			search.setTextSize(17);
			search.setSingleLine(true);
			search.setBackground(null);
			search.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
			search.setPadding((int) (12 * d), 0, 0, 0);
			search.setOnEditorActionListener((v, id, ev) -> {
				String q = v.getText().toString().trim();
				if (q.isEmpty()) return true;
				hideKeyboard(v);
				v.setText("");
				open("https://m.youtube.com/results?search_query=" + android.net.Uri.encode(q));
				return true;
			});
			sp.addView(search, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
			hub.addView(sp, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (int) (54 * d)));
			recentLabel = label(ctx, "İzlemeye devam et");
			hub.addView(recentLabel);
			recentRow = new LinearLayout(ctx);
			recentRow.setOrientation(LinearLayout.HORIZONTAL);
			android.widget.HorizontalScrollView rh = new android.widget.HorizontalScrollView(ctx);
			rh.setHorizontalScrollBarEnabled(false);
			rh.addView(recentRow);
			rh.setTag("recentScroll");
			hub.addView(rh, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
					ViewGroup.LayoutParams.WRAP_CONTENT));
			// Büyük düğmeler: yatayda tek sıra (4), dikeyde 2 x 2
			gridBox = new LinearLayout(ctx);
			gridBox.setOrientation(LinearLayout.VERTICAL);
			gridBox.setPadding(0, (int) (16 * d), 0, 0);
			row1 = new LinearLayout(ctx);
			row1.setOrientation(LinearLayout.HORIZONTAL);
			row2 = new LinearLayout(ctx);
			row2.setOrientation(LinearLayout.HORIZONTAL);
			bigs[0] = big(ctx, IC_PLAY, "Ana sayfa", YT_HOME);
			bigs[1] = big(ctx, IC_LIST, "Abonelikler", "https://m.youtube.com/feed/subscriptions");
			bigs[2] = big(ctx, IC_TIMER, "Sonra izle", "https://m.youtube.com/playlist?list=WL");
			bigs[3] = big(ctx, IC_REFRESH, "Geçmiş", "https://m.youtube.com/feed/history");
			gridBox.addView(row1);
			gridBox.addView(row2);
			hub.addView(gridBox, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
			layoutGrid(false);
			android.widget.ScrollView hs = new android.widget.ScrollView(ctx);
			hs.setFillViewport(true);
			hs.addView(hub, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
					ViewGroup.LayoutParams.MATCH_PARENT));
			hs.setTag("hub");
			var hlp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
			if (phone) hlp.bottomMargin = (int) (RAIL_DP * d);
			else hlp.leftMargin = (int) (64 * d);
			root.addView(hs, hlp);

			// ---- C · İzlerken sağda: başlık, büyük düğmeler, sıradakiler ----
			side = new LinearLayout(ctx);
			side.setOrientation(LinearLayout.VERTICAL);
			side.setPadding((int) (14 * d), (int) (12 * d), (int) (14 * d), (int) (8 * d));
			side.setClickable(true);
			sTitle = new TextView(ctx);
			sTitle.setTextSize(16);
			sTitle.setTypeface(Typeface.DEFAULT_BOLD);
			sTitle.setMaxLines(2);
			sTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
			side.addView(sTitle);
			sTime = new TextView(ctx);
			sTime.setTextSize(12);
			sTime.setPadding(0, (int) (2 * d), 0, (int) (8 * d));
			side.addView(sTime);
			LinearLayout ctl = new LinearLayout(ctx);
			ctl.setOrientation(LinearLayout.HORIZONTAL);
			ctl.setGravity(Gravity.CENTER);
			sPrev = btn(ctx, IC_PREV, "Önceki video", 52, v -> {
				android.webkit.WebView wv = web();
				if ((wv != null) && wv.canGoBack()) wv.goBack();
			});
			sPlayIc = new LineIcon(IC_PAUSE, 0xFF111214, (int) (3 * d));
			sPlay = btn(ctx, IC_PAUSE, "Oynat / Durdur", 66, v -> {
				js("(function(){var v=document.querySelector('video');if(v){if(v.paused)v.play();else v.pause();}})()");
				v.postDelayed(poll, 300);
			});
			sPlay.setImageDrawable(sPlayIc);
			int pp = (int) (19 * d);
			sPlay.setPadding(pp, pp, pp, pp);
			sNext = btn(ctx, IC_NEXT, "Sonraki video", 52, v -> {
				if (!firstNext.isEmpty()) open("https://m.youtube.com/watch?v=" + firstNext);
			});
			sFull = btn(ctx, IC_UP, "Tam ekran", 46, v -> js("(function(){try{var b=document.querySelector("
					+ "'.fullscreen-icon, button.fullscreen-icon, .ytp-fullscreen-button');if(b){b.click();return;}"
					+ "var p=document.querySelector('#player-container-id, #player, .player-container')"
					+ "||document.querySelector('video');if(p&&p.requestFullscreen)p.requestFullscreen();}catch(e){}})()"));
			ctl.addView(sPrev, hlp(52, 0));
			ctl.addView(sPlay, hlp(66, 14));
			ctl.addView(sNext, hlp(52, 14));
			ctl.addView(sFull, hlp(46, 14));
			side.addView(ctl);
			side.addView(label(ctx, "Sıradaki"));
			list = new LinearLayout(ctx);
			list.setOrientation(LinearLayout.VERTICAL);
			android.widget.ScrollView ls = new android.widget.ScrollView(ctx);
			ls.addView(list);
			side.addView(ls, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
			root.addView(side, new FrameLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.END));
		}

		private void layoutGrid(boolean port) {
			row1.removeAllViews();
			row2.removeAllViews();
			for (int i = 0; i < 4; i++) {
				LinearLayout row = (port && (i >= 2)) ? row2 : row1;
				int left = ((port ? (i % 2) : i) == 0) ? 0 : 12;
				row.addView(bigs[i], glp(left));
			}
			if (port) {
				gridBox.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
						ViewGroup.LayoutParams.WRAP_CONTENT));
				row1.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (int) (120 * d)));
				var r2 = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (int) (120 * d));
				r2.topMargin = (int) (12 * d);
				row2.setLayoutParams(r2);
				row2.setVisibility(View.VISIBLE);
			} else {
				if (gridBox.getParent() != null) gridBox.setLayoutParams(new LinearLayout.LayoutParams(
						ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
				row1.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
						ViewGroup.LayoutParams.MATCH_PARENT));
				row2.setVisibility(View.GONE);
			}
		}

		/** Dikey: izlerken liste videonun altında; yatay: sağda. */
		private void orient() {
			View p = (View) root.getParent();
			if ((p == null) || (p.getWidth() <= 0)) return;
			int o = (p.getHeight() > p.getWidth()) ? 1 : 0;
			int h = p.getHeight();
			int wantH = (o == 1) ? (int) (h * 0.5f) : 0;
			if ((o == orient) && (wantH == sideH)) return;
			orient = o;
			sideH = wantH;
			layoutGrid(o == 1);
			FrameLayout.LayoutParams sl;
			if (o == 1) {
				sl = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, sideH, Gravity.BOTTOM);
				if (phone) sl.bottomMargin = (int) (RAIL_DP * d);
				else sl.leftMargin = (int) (64 * d);
			} else {
				sl = new FrameLayout.LayoutParams(sideW, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.END);
			}
			side.setLayoutParams(sl);
		}

		/** Dikeyde izlerken alttaki listenin yüksekliği (sayfa bu kadar kısalır). */
		int bottomSpace() {
			return (shown && watch && (orient == 1)) ? sideH : 0;
		}

		private TextView label(Context ctx, String t) {
			TextView l = new TextView(ctx);
			l.setText(t);
			l.setTextSize(14);
			l.setTypeface(Typeface.DEFAULT_BOLD);
			l.setPadding(0, (int) (14 * d), 0, (int) (8 * d));
			l.setTag("label");
			return l;
		}

		private LinearLayout.LayoutParams lp(int sz, int top) {
			var l = new LinearLayout.LayoutParams((int) (sz * d), (int) (sz * d));
			l.setMargins(0, (int) (top * d), 0, 0);
			return l;
		}

		private LinearLayout.LayoutParams hlp(int sz, int left) {
			var l = new LinearLayout.LayoutParams((int) (sz * d), (int) (sz * d));
			l.setMargins((int) (left * d), 0, 0, 0);
			return l;
		}

		private LinearLayout.LayoutParams glp(int left) {
			var l = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
			l.setMargins((int) (left * d), 0, 0, 0);
			return l;
		}

		private ImageView btn(Context ctx, int icon, String desc, int sz, View.OnClickListener l) {
			ImageView b = new ImageView(ctx);
			b.setImageDrawable(new LineIcon(icon, 0xFFFFFFFF, (int) (2.2f * d)));
			int p = (int) (sz * d * 0.26f);
			b.setPadding(p, p, p, p);
			b.setContentDescription(desc);
			b.setOnClickListener(l);
			b.setOnTouchListener((v, e) -> {
				int act = e.getActionMasked();
				if (act == MotionEvent.ACTION_DOWN) v.animate().scaleX(0.9f).scaleY(0.9f).setDuration(70).start();
				else if ((act == MotionEvent.ACTION_UP) || (act == MotionEvent.ACTION_CANCEL))
					v.animate().scaleX(1f).scaleY(1f).setDuration(120).start();
				return false;
			});
			return b;
		}

		private View big(Context ctx, int icon, String name, String url) {
			LinearLayout q = new LinearLayout(ctx);
			q.setOrientation(LinearLayout.VERTICAL);
			q.setGravity(Gravity.CENTER);
			q.setMinimumHeight((int) (96 * d));
			ImageView ic = new ImageView(ctx);
			ic.setImageDrawable(new LineIcon(icon, AMBER, (int) (2.4f * d)));
			q.addView(ic, new LinearLayout.LayoutParams((int) (34 * d), (int) (34 * d)));
			TextView t = new TextView(ctx);
			t.setText(name);
			t.setTextSize(15);
			t.setTypeface(Typeface.DEFAULT_BOLD);
			t.setGravity(Gravity.CENTER);
			t.setPadding(0, (int) (8 * d), 0, 0);
			q.addView(t);
			q.setTag("big");
			q.setContentDescription(name);
			q.setOnClickListener(v -> open(url));
			q.setOnTouchListener((v, e) -> {
				int act = e.getActionMasked();
				if (act == MotionEvent.ACTION_DOWN) v.animate().scaleX(0.95f).scaleY(0.95f).setDuration(70).start();
				else if ((act == MotionEvent.ACTION_UP) || (act == MotionEvent.ACTION_CANCEL))
					v.animate().scaleX(1f).scaleY(1f).setDuration(120).start();
				return false;
			});
			return q;
		}

		private void style() {
			if (styledTheme == themeId) return;
			styledTheme = themeId;
			int[] c = THEME_COLORS[themeId];
			GradientDrawable rb = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
					new int[]{(c[0] & 0x00FFFFFF) | 0xFA000000, (c[1] & 0x00FFFFFF) | 0xF2000000});
			rb.setCornerRadii(railRadii(phone, d));
			rb.setStroke((int) d, (CARD_STROKE & 0x00FFFFFF) | 0x66000000);
			root.findViewWithTag("rail").setBackground(rb);
			root.findViewWithTag("hub").setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
					new int[]{c[0], mix(c[0], c[1], 0.6f)}));
			GradientDrawable sb = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
					new int[]{(c[1] & 0x00FFFFFF) | 0xF5000000, (c[0] & 0x00FFFFFF) | 0xFA000000});
			sb.setStroke((int) d, (CARD_STROKE & 0x00FFFFFF) | 0x55000000);
			side.setBackground(sb);
			for (ImageView v : new ImageView[]{bHub, bSearch, bSplit, bHome, sPrev, sNext, sFull})
				circleBg(v, c[1], c[2]);
			circleBg(bBack, c[1], 0xFFE24B4A);
			((LineIcon) bBack.getDrawable()).setColor(0xFFFF6B6B);
			GradientDrawable mg = new GradientDrawable();
			mg.setShape(GradientDrawable.OVAL);
			mg.setColor(AMBER);
			bMic.setBackground(mg);
			((LineIcon) bMic.getDrawable()).setColor(0xFF111214);
			GradientDrawable pg = new GradientDrawable();
			pg.setShape(GradientDrawable.OVAL);
			pg.setColor(AMBER);
			sPlay.setBackground(pg);
			View pill = hub.findViewWithTag("pill");
			GradientDrawable pl = new GradientDrawable();
			pl.setCornerRadius(27 * d);
			pl.setColor(c[1]);
			pl.setStroke((int) (1.5f * d), (AMBER & 0x00FFFFFF) | 0x99000000);
			pill.setBackground(pl);
			search.setTextColor(TEXT);
			sTitle.setTextColor(TEXT);
			sTime.setTextColor(TEXT_DIM);
			paint(root, c);
		}

		private void paint(ViewGroup g, int[] c) {
			for (int i = 0; i < g.getChildCount(); i++) {
				View v = g.getChildAt(i);
				if ("label".equals(v.getTag())) {
					((TextView) v).setTextColor(TEXT_DIM);
				} else if ("big".equals(v.getTag())) {
					GradientDrawable q = new GradientDrawable();
					q.setCornerRadius(20 * d);
					q.setColor((c[1] & 0x00FFFFFF) | 0xF0000000);
					q.setStroke((int) d, c[2]);
					v.setBackground(q);
					ViewGroup qg = (ViewGroup) v;
					((LineIcon) ((ImageView) qg.getChildAt(0)).getDrawable()).setColor(AMBER);
					((TextView) qg.getChildAt(1)).setTextColor(TEXT);
				} else if (v instanceof ViewGroup vg) {
					paint(vg, c);
				}
			}
		}

		private void circleBg(View v, int fill, int stroke) {
			GradientDrawable g = new GradientDrawable();
			g.setShape(GradientDrawable.OVAL);
			g.setColor(fill);
			g.setStroke((int) d, stroke);
			v.setBackground(g);
		}

		/** İzlerken sağdaki listenin genişliği (sayfa bu kadar daralır). */
		int rightSpace() {
			return (shown && watch && (orient != 1)) ? sideW : 0;
		}

		void update(boolean on) {
			if (on) style();
			if (on != shown) {
				shown = on;
				root.setVisibility(on ? View.VISIBLE : View.GONE);
				root.removeCallbacks(poll);
				if (on) {
					hubMode = !isWatchUrl();
					fillRecent();
					poll();
				} else {
					hideKeyboard(search);
				}
			}
			int w = root.getWidth();
			int want = (w > 0) ? Math.max((int) (240 * d), (int) (w * 0.34f)) : (int) (280 * d);
			if (want != sideW) {
				sideW = want;
				orient = -1;
			}
			if (on) {
				orient();
				refresh();
			}
		}

		private boolean isWatchUrl() {
			android.webkit.WebView wv = web();
			String u = (wv == null) ? null : wv.getUrl();
			return (u != null) && u.contains("/watch");
		}

		private void refresh() {
			watch = isWatchUrl();
			if (watch) hubMode = false;
			Dock.setVis(root.findViewWithTag("hub"), shown && hubMode && !watch);
			Dock.setVis(side, shown && watch);
		}

		android.webkit.WebView web() {
			ActivityFragment f = a.getActiveFragment();
			return (f == null) ? null : webViewOf(a, f.getFragmentId());
		}

		private void js(String code) {
			android.webkit.WebView wv = web();
			if (wv != null) wv.evaluateJavascript(code, null);
		}

		private void open(String url) {
			hubMode = false;
			android.webkit.WebView wv = web();
			if (wv != null) wv.loadUrl(url);
			refresh();
		}

		private void focusSearch() {
			search.requestFocus();
			var imm = (android.view.inputmethod.InputMethodManager) search.getContext()
					.getSystemService(Context.INPUT_METHOD_SERVICE);
			if (imm != null) search.post(() -> imm.showSoftInput(search, 0));
		}

		private static void hideKeyboard(View v) {
			var imm = (android.view.inputmethod.InputMethodManager) v.getContext()
					.getSystemService(Context.INPUT_METHOD_SERVICE);
			if (imm != null) imm.hideSoftInputFromWindow(v.getWindowToken(), 0);
		}

		/**
		 * Geri: YouTube'u kapatıp doğrudan Seyir ana sayfasına döner (videoyu da kapatır).
		 * Eskiden sayfa geçmişinde geri gidiyordu; izlenen videolar arasında dönüp duruyor,
		 * YouTube'dan çıkılamıyordu.
		 */
		private void back() {
			if (!seyirBack(a)) a.onBackPressed();
		}

		private void poll() {
			root.removeCallbacks(poll);
			if (!shown) return;
			refresh();
			if (watch) {
				android.webkit.WebView wv = web();
				if (wv != null) wv.evaluateJavascript(STATE_JS, this::apply);
			}
			root.postDelayed(poll, 1000);
		}

		private void apply(String res) {
			try {
				if ((res == null) || res.equals("null")) return;
				org.json.JSONObject o = new org.json.JSONObject(new org.json.JSONArray("[" + res + "]").getString(0));
				if (!o.optBoolean("w", false)) return;
				String t = o.optString("t", "");
				if (!t.contentEquals(sTitle.getText())) sTitle.setText(t);
				double c = o.optDouble("c", 0), du = o.optDouble("d", 0);
				sTime.setText((du > 0) ? (YtmDrive.fmt(c) + " / " + YtmDrive.fmt(du)) : "");
				sPlayIc.setType(o.optBoolean("p", false) ? IC_PAUSE : IC_PLAY2);
				String v = o.optString("v", "");
				saveRecent(v, t, c, du);
				org.json.JSONArray items = o.optJSONArray("items");
				StringBuilder sig = new StringBuilder();
				if (items != null) for (int i = 0; i < items.length(); i++) sig.append(items.getJSONObject(i).optString("v"));
				if (!sig.toString().equals(listSig)) {
					listSig = sig.toString();
					fillList(items);
				}
			} catch (Throwable ignore) {
			}
		}

		private void fillList(org.json.JSONArray items) throws org.json.JSONException {
			list.removeAllViews();
			firstNext = "";
			if (items == null) return;
			Context ctx = list.getContext();
			for (int i = 0; i < items.length(); i++) {
				org.json.JSONObject it = items.getJSONObject(i);
				String id = it.optString("v");
				if (i == 0) firstNext = id;
				list.addView(videoRow(ctx, id, it.optString("t"), it.optString("ch")));
			}
		}

		private View videoRow(Context ctx, String id, String t, String ch) {
			LinearLayout r = new LinearLayout(ctx);
			r.setOrientation(LinearLayout.HORIZONTAL);
			r.setPadding(0, (int) (5 * d), 0, (int) (5 * d));
			ImageView th = thumb(ctx, id, 8);
			r.addView(th, new LinearLayout.LayoutParams((int) (112 * d), (int) (63 * d)));
			LinearLayout tx = new LinearLayout(ctx);
			tx.setOrientation(LinearLayout.VERTICAL);
			tx.setPadding((int) (10 * d), 0, 0, 0);
			TextView tt = new TextView(ctx);
			tt.setText(t);
			tt.setTextSize(13);
			tt.setTextColor(TEXT);
			tt.setMaxLines(2);
			tt.setEllipsize(android.text.TextUtils.TruncateAt.END);
			tx.addView(tt);
			if (!ch.isEmpty()) {
				TextView c = new TextView(ctx);
				c.setText(ch);
				c.setTextSize(11);
				c.setTextColor(TEXT_DIM);
				c.setSingleLine(true);
				tx.addView(c);
			}
			r.addView(tx, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
			r.setOnClickListener(v -> open("https://m.youtube.com/watch?v=" + id));
			return r;
		}

		private ImageView thumb(Context ctx, String id, int radiusDp) {
			ImageView th = new ImageView(ctx);
			th.setScaleType(ImageView.ScaleType.CENTER_CROP);
			GradientDrawable bg = new GradientDrawable();
			bg.setCornerRadius(radiusDp * d);
			bg.setColor(THEME_COLORS[themeId][1]);
			th.setBackground(bg);
			th.setClipToOutline(true);
			th.setOutlineProvider(new android.view.ViewOutlineProvider() {
				@Override
				public void getOutline(View v, android.graphics.Outline o) {
					o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), radiusDp * d);
				}
			});
			android.graphics.Bitmap bm = thumbs.get(id);
			if (bm != null) {
				th.setImageBitmap(bm);
			} else {
				new Thread(() -> {
					android.graphics.Bitmap b = YtmDrive.fetchBitmap("https://i.ytimg.com/vi/" + id + "/mqdefault.jpg");
					if (b == null) return;
					thumbs.put(id, b);
					th.post(() -> th.setImageBitmap(b));
				}, "SeyirYtThumb").start();
			}
			return th;
		}

		// ---- İzlemeye devam et: Seyir'de izlediklerin (yerinden devam) ----
		private void saveRecent(String v, String t, double c, double du) {
			if (v.isEmpty() || (du <= 0)) return;
			long now = SystemClock.uptimeMillis();
			if (v.equals(lastSaveV) && (now - lastSave < 5000)) return;
			lastSaveV = v;
			lastSave = now;
			try {
				var prefs = homePrefs(root.getContext());
				org.json.JSONArray old = new org.json.JSONArray(prefs.getString("yt_recent", "[]"));
				org.json.JSONArray nw = new org.json.JSONArray();
				// Neredeyse bitmiş videolar listeden çıkar
				if (c < du - 30) nw.put(new org.json.JSONObject().put("v", v).put("t", t).put("c", c).put("d", du));
				for (int i = 0; (i < old.length()) && (nw.length() < 8); i++) {
					org.json.JSONObject o = old.getJSONObject(i);
					if (!v.equals(o.optString("v"))) nw.put(o);
				}
				prefs.edit().putString("yt_recent", nw.toString()).apply();
			} catch (Throwable ignore) {
			}
		}

		private void fillRecent() {
			recentRow.removeAllViews();
			Context ctx = recentRow.getContext();
			int n = 0;
			try {
				org.json.JSONArray arr = new org.json.JSONArray(homePrefs(ctx).getString("yt_recent", "[]"));
				for (int i = 0; i < arr.length(); i++) {
					org.json.JSONObject o = arr.getJSONObject(i);
					String id = o.optString("v");
					double c = o.optDouble("c", 0), du = o.optDouble("d", 0);
					LinearLayout card = new LinearLayout(ctx);
					card.setOrientation(LinearLayout.VERTICAL);
					FrameLayout tb = new FrameLayout(ctx);
					tb.addView(thumb(ctx, id, 12), new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
							ViewGroup.LayoutParams.MATCH_PARENT));
					View prog = new View(ctx);
					prog.setBackgroundColor(0xFFE24B4A);
					prog.setPivotX(0);
					prog.setScaleX((du > 0) ? (float) Math.min(1, c / du) : 0f);
					tb.addView(prog, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (int) (4 * d),
							Gravity.BOTTOM));
					card.addView(tb, new LinearLayout.LayoutParams((int) (190 * d), (int) (107 * d)));
					TextView tt = new TextView(ctx);
					tt.setText(o.optString("t"));
					tt.setTextSize(13);
					tt.setTextColor(TEXT);
					tt.setMaxLines(2);
					tt.setEllipsize(android.text.TextUtils.TruncateAt.END);
					tt.setPadding(0, (int) (6 * d), 0, 0);
					card.addView(tt, new LinearLayout.LayoutParams((int) (190 * d), ViewGroup.LayoutParams.WRAP_CONTENT));
					long at = (long) Math.max(0, c - 3);
					card.setOnClickListener(v -> open("https://m.youtube.com/watch?v=" + id + "&t=" + at + "s"));
					var clp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
							ViewGroup.LayoutParams.WRAP_CONTENT);
					clp.setMargins((n == 0) ? 0 : (int) (12 * d), 0, 0, 0);
					recentRow.addView(card, clp);
					n++;
				}
			} catch (Throwable ignore) {
			}
			Dock.setVis(recentLabel, n > 0);
			Dock.setVis(root.findViewWithTag("recentScroll"), n > 0);
		}
	}

	// ---- Mesajlar ekranı: sohbet listesi + seçili sohbet (oku, sesle cevap, hazır cevaplar, ara) ----
	static final class MsgScreen {
		private static final String TAG = "seyir_msgs";
		private static final String[] QUICK = {"Yoldayım", "Birazdan ararım", "Müsait değilim, sonra yazarım",
				"Tamam", "10 dakikaya oradayım"};
		private static String openKey;
		private static java.lang.ref.WeakReference<MainActivityDelegate> actRef;
		static FrameLayout host; // Görev çubuğu penceresi (null: tam ekran)

		static void showIn(MainActivityDelegate a, FrameLayout h) {
			host = h;
			openKey = null;
			newMode = false;
			filter = 0; // her açılışta "Tümü" (telefonda seçilen grup araçta boş liste gösteriyordu)
			build(a);
		}
		// Gruplar: 0 tümü, 1 WhatsApp, 2 Mesajlar (SMS), 3 diğer uygulamalar
		private static int filter;
		private static final String[] GROUPS = {"Tümü", "WhatsApp", "Mesajlar", "Diğer", "🎥 Videolar"};

		static int group(Msgs.M m) {
			String p = (m.pkg == null) ? "" : m.pkg;
			if (p.contains("whatsapp")) return 1;
			if (p.equals("seyir.sms") || p.contains("messaging") || p.equals("com.android.mms")
					|| p.contains(".mms") || p.contains("sms")) return 2;
			return 3;
		}

		private static FrameLayout content(MainActivityDelegate a) {
			View c = a.findViewById(android.R.id.content);
			return (c instanceof FrameLayout f) ? f : null;
		}

		static String key(Msgs.M m) {
			return (m.tid > 0) ? "sms|" + m.tid : m.pkg + "|" + m.who;
		}

		/**
		 * Klavye açılınca ekranın altı klavyenin üstüne çıksın (yazılan görünsün). Şerit (alttaki
		 * düğmeler) klavye açıkken gizlenir.
		 */
		static void imeAware(View root, View rail) {
			root.setOnApplyWindowInsetsListener((v, in) -> {
				int ime;
				if (android.os.Build.VERSION.SDK_INT >= 30) ime = in.getInsets(android.view.WindowInsets.Type.ime()).bottom;
				else ime = in.getSystemWindowInsetBottom();
				int over = 0;
				if (ime > 0) {
					int[] loc = new int[2];
					v.getLocationInWindow(loc);
					int bottom = loc[1] + v.getHeight();
					int winH = v.getRootView().getHeight();
					over = Math.max(0, bottom - (winH - ime));
				}
				if (v.getPaddingBottom() != over) v.setPadding(v.getPaddingLeft(), v.getPaddingTop(), v.getPaddingRight(), over);
				if ((rail != null) && (rail.getParent() instanceof LinearLayout ll)
						&& (ll.getOrientation() == LinearLayout.VERTICAL)) rail.setVisibility((over > 0) ? View.GONE : View.VISIBLE);
				return in;
			});
			root.post(root::requestApplyInsets);
		}

		// ---- Telefonun SMS kayıtları (eski ve yeni bütün SMS'ler) ----
		static boolean smsOk(Context ctx) {
			return ctx.checkSelfPermission(android.Manifest.permission.READ_SMS)
					== android.content.pm.PackageManager.PERMISSION_GRANTED;
		}

		private static final java.util.Map<String, String> NAMES = new java.util.HashMap<>();
		private static final java.util.Set<Long> smsSeen = new java.util.HashSet<>();

		static String contactName(Context ctx, String addr) {
			if (addr == null) return "";
			String c = NAMES.get(addr);
			if (c != null) return c;
			String n = addr;
			try (android.database.Cursor cr = ctx.getContentResolver().query(
					android.net.Uri.withAppendedPath(android.provider.ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
							android.net.Uri.encode(addr)),
					new String[]{android.provider.ContactsContract.PhoneLookup.DISPLAY_NAME}, null, null, null)) {
				if ((cr != null) && cr.moveToFirst() && (cr.getString(0) != null)) n = cr.getString(0);
			} catch (Throwable ignore) {
			}
			NAMES.put(addr, n);
			return n;
		}

		private static Msgs.M smsRow(Context ctx, android.database.Cursor c) {
			Msgs.M m = new Msgs.M();
			m.tid = c.getLong(0);
			m.smsTo = c.getString(1);
			m.text = (c.getString(2) == null) ? "" : c.getString(2);
			m.at = c.getLong(3);
			int type = c.getInt(4);
			m.mine = (type != android.provider.Telephony.Sms.MESSAGE_TYPE_INBOX);
			m.seen = m.mine || (c.getInt(5) != 0) || smsSeen.contains(m.tid);
			m.pkg = "seyir.sms";
			m.app = "SMS";
			m.who = contactName(ctx, m.smsTo);
			return m;
		}

		private static final String[] SMS_COLS = {"thread_id", "address", "body", "date", "type", "read"};

		/** Her SMS sohbetinin en yeni mesajı. */
		static java.util.List<Msgs.M> smsThreads(Context ctx, int max) {
			java.util.List<Msgs.M> l = new java.util.ArrayList<>();
			java.util.Set<Long> seenT = new java.util.HashSet<>();
			try (android.database.Cursor c = ctx.getContentResolver().query(android.provider.Telephony.Sms.CONTENT_URI,
					SMS_COLS, null, null, "date DESC")) {
				int rows = 0;
				while ((c != null) && c.moveToNext() && (l.size() < max) && (rows++ < 4000)) {
					if (seenT.contains(c.getLong(0)) || (c.getString(1) == null)) continue;
					Msgs.M row = smsRow(ctx, c);
					if (hidden(ctx, row)) continue; // Seyir'den silindi
					seenT.add(row.tid);
					l.add(row);
				}
			} catch (Throwable ex) {
				Guard.log("sms-oku", ex);
			}
			return l;
		}

		/** Bir SMS sohbetinin mesajları (eskiden yeniye, son 150). */
		static java.util.List<Msgs.M> smsThread(Context ctx, long tid) {
			java.util.List<Msgs.M> l = new java.util.ArrayList<>();
			try (android.database.Cursor c = ctx.getContentResolver().query(android.provider.Telephony.Sms.CONTENT_URI,
					SMS_COLS, "thread_id=?", new String[]{String.valueOf(tid)}, "date DESC")) {
				while ((c != null) && c.moveToNext() && (l.size() < 150)) l.add(0, smsRow(ctx, c));
			} catch (Throwable ex) {
				Guard.log("sms-sohbet", ex);
			}
			return l;
		}

		private static boolean observing, caught, grantTried;

		/** WhatsApp mesajı gelmiyorsa: nedenini ve çözüm düğmelerini göster. */
		private static void waHelp(MainActivityDelegate a, Context ctx, float d, LinearLayout lst) {
			TextView t = new TextView(ctx);
			t.setTextSize(14);
			t.setTextColor(TEXT);
			t.setPadding(0, (int) (16 * d), 0, (int) (8 * d));
			String st;
			if (!msgListenerOn(ctx)) st = "\"Seyir Mesajlar\" bildirim erişimi kapalı. WhatsApp mesajları için açılması gerekiyor: "
					+ "Ayarlar > Uygulamalar > ⋮ > Özel erişim > Bildirim erişimi > Seyir Mesajlar.";
			else if (!Ext.granted(ctx)) st = "Seyir'in bildirim erişimi kapalı, WhatsApp mesajlarını göremiyor.";
			else if (!Msgs.listening()) st = "Bildirim erişimi açık ama Seyir şu an bildirimleri alamıyor.";
			else st = "Seyir bildirimleri dinliyor. Yeni WhatsApp mesajları birkaç saniye içinde burada görünür.";
			t.setText(st);
			lst.addView(t);
			TextView dg = new TextView(ctx);
			dg.setText("Durum: Seyir Mesajlar " + (msgListenerOn(ctx) ? "açık" : "kapalı")
					+ " · dinleyici " + (Msgs.listening() ? "bağlı" : "bağlı değil")
					+ " · son bildirim " + (Msgs.anyAt == 0 ? "yok" : Phone.agoText(Msgs.anyAt))
					+ " · son WhatsApp bildirimi " + (Msgs.waAt == 0 ? "yok" : Phone.agoText(Msgs.waAt))
					+ " · bildirim çubuğundaki WhatsApp: " + (Msgs.waActive < 0 ? "?" : String.valueOf(Msgs.waActive)));
			dg.setTextSize(12);
			dg.setTextColor(0xFF8A8B91);
			dg.setPadding(0, 0, 0, (int) (8 * d));
			lst.addView(dg);
			TextView h = new TextView(ctx);
			h.setText("WhatsApp'ın kendi ayarlarında da bildirimler açık olmalı. Mesaj okunmadan bildirim "
					+ "olarak durursa Seyir onu alır.");
			h.setTextSize(13);
			h.setTextColor(TEXT_DIM);
			lst.addView(h);
			LinearLayout br = new LinearLayout(ctx);
			br.setOrientation(LinearLayout.HORIZONTAL);
			br.setPadding(0, (int) (12 * d), 0, 0);
			br.addView(bigBtn(ctx, d, IC_SETTINGS, "Bildirim erişimi", true, v -> {
				try {
					Intent i = new Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS);
					i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
					ctx.startActivity(i);
					if (a.isCarActivity()) Toast.makeText(ctx, "Ayar telefonda açıldı", Toast.LENGTH_SHORT).show();
				} catch (Throwable ex) {
					ctx.startActivity(new Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
							.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
				}
			}), new LinearLayout.LayoutParams(0, (int) (50 * d), 1f));
			if (seyirShizukuReady()) {
				var rl = new LinearLayout.LayoutParams(0, (int) (50 * d), 1f);
				rl.leftMargin = (int) (8 * d);
				br.addView(bigBtn(ctx, d, IC_REFRESH, "Erişimi yenile", false, v -> {
					String comp = msgListener(ctx).flattenToString();
					new Thread(() -> {
						seyirShell("cmd notification disallow_listener '" + comp + "'");
						try {
							Thread.sleep(800);
						} catch (InterruptedException ignore) {
						}
						seyirShell("cmd notification allow_listener '" + comp + "'");
						MAPS_H.postDelayed(() -> {
							Toast.makeText(ctx, "Bildirim erişimi yenilendi", Toast.LENGTH_SHORT).show();
							build(a);
						}, 1500);
					}, "SeyirNotifReset").start();
				}), rl);
			}
			lst.addView(br);
		}
		private static final Runnable REFRESH = MsgScreen::refresh;

		/** SMS gelince / gidince açık ekran yenilensin. */
		private static void observe(Context ctx) {
			if (observing || !smsOk(ctx)) return;
			observing = true;
			try {
				ctx.getApplicationContext().getContentResolver().registerContentObserver(
						android.net.Uri.parse("content://sms"), true, new android.database.ContentObserver(MAPS_H) {
							@Override
							public void onChange(boolean self) {
								MAPS_H.removeCallbacks(REFRESH);
								MAPS_H.postDelayed(REFRESH, 700);
							}
						});
			} catch (Throwable ex) {
				observing = false;
			}
		}

		// ---- WhatsApp'a yazma: cevap bildirimi yoksa WhatsApp sohbetini mesaj yazılı açar ----
		/** Erişilebilirlik açıksa Seyir Gönder'e kendisi basar (bu süre içinde). */
		static volatile long waSendUntil;

		static String intl(String num) {
			String d = (num == null) ? "" : num.replaceAll("[^0-9+]", "");
			if (d.startsWith("+")) return d.substring(1);
			if (d.startsWith("00")) return d.substring(2);
			if (d.startsWith("0")) return "90" + d.substring(1);
			if ((d.length() == 10) && d.startsWith("5")) return "90" + d;
			return d;
		}

		static boolean waSend(Context ctx, String number, String text) {
			try {
				android.net.Uri u = android.net.Uri.parse("https://api.whatsapp.com/send?phone=" + intl(number)
						+ "&text=" + android.net.Uri.encode(text));
				Intent i = new Intent(Intent.ACTION_VIEW, u).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
				i.setPackage("com.whatsapp");
				try {
					waSendUntil = SystemClock.uptimeMillis() + 15000;
					ctx.startActivity(i);
				} catch (android.content.ActivityNotFoundException ex) {
					i.setPackage("com.whatsapp.w4b");
					ctx.startActivity(i);
				}
				if (!accessibilityOn(ctx)) {
					waSendUntil = 0;
					Toast.makeText(ctx, "Telefonda WhatsApp açıldı: Gönder'e basın (Seyir'e Erişilebilirlik izni "
							+ "verirseniz kendisi basar)", Toast.LENGTH_LONG).show();
				}
				return true;
			} catch (Throwable ex) {
				waSendUntil = 0;
				Guard.log("wa-gonder", ex);
				return false;
			}
		}

		/** Sohbetteki kişinin numarasıyla WhatsApp'tan gönder (grup sohbetinde olmaz). */
		static boolean waSendFor(Msgs.M m, String text) {
			Context ctx = me.aap.fermata.FermataApplication.get();
			if ((m.who == null) || (m.who.contains(" · ") && (m.waNum == null))) {
				SeyirMap.speak("Grup sohbetine buradan yazılamıyor");
				return false;
			}
			if ((m.waNum != null) && !m.waNum.isEmpty()) return waSend(ctx, m.waNum, text);
			String[] c = Phone.granted(ctx) ? Phone.find(ctx, m.who) : null;
			if (c == null) {
				SeyirMap.speak("Rehberde numarasını bulamadım: " + m.who);
				return false;
			}
			return waSend(ctx, c[1], text);
		}

		/** Sohbete yaz: SMS → doğrudan; WhatsApp → cevap bildirimi ya da WhatsApp sohbeti. */
		static boolean sendAny(Msgs.M last, String text) {
			if ((text == null) || text.trim().isEmpty()) return false;
			text = text.trim();
			if (last.smsTo != null) {
				boolean ok = sendSms(last.smsTo, text);
				if (ok && (last.tid <= 0)) Msgs.addMine(last, text);
				return ok;
			}
			boolean ok = Msgs.send(last, text);
			if (ok) Msgs.addMine(last, text);
			return ok;
		}

		static void show(MainActivityDelegate a) {
			if (taskWinOpen(a, 15)) return;
			openKey = null;
			newMode = false;
			filter = 0;
			build(a);
		}

		/** Yeni mesaj: önce nereden (WhatsApp / SMS), sonra kime (rehber ya da sesle). */
		private static View newView(MainActivityDelegate a, Context ctx, float d) {
			LinearLayout col = new LinearLayout(ctx);
			col.setOrientation(LinearLayout.VERTICAL);
			TextView t = new TextView(ctx);
			t.setText("Yeni mesaj");
			t.setTextSize(22);
			t.setTypeface(Typeface.DEFAULT_BOLD);
			t.setTextColor(TEXT);
			col.addView(t);
			LinearLayout cr = new LinearLayout(ctx);
			cr.setOrientation(LinearLayout.HORIZONTAL);
			cr.setPadding(0, (int) (10 * d), 0, 0);
			String[] cn = {"WhatsApp", "SMS"};
			int[] cc = {0xFF25D366, 0xFF5AA9F0};
			for (int i = 0; i < 2; i++) {
				final int ci = i + 1;
				boolean on = (newChan == ci);
				TextView c = new TextView(ctx);
				c.setText(cn[i]);
				c.setTextSize(16);
				c.setTypeface(Typeface.DEFAULT_BOLD);
				c.setGravity(Gravity.CENTER);
				GradientDrawable g = new GradientDrawable();
				g.setCornerRadius(24 * d);
				g.setColor(on ? cc[i] : THEME_COLORS[themeId][1]);
				g.setStroke((int) (2 * d), cc[i]);
				c.setBackground(g);
				c.setTextColor(on ? 0xFF111214 : TEXT);
				c.setOnClickListener(v -> {
					newChan = ci;
					build(a);
				});
				var lp = new LinearLayout.LayoutParams(0, (int) (48 * d), 1f);
				if (i > 0) lp.leftMargin = (int) (8 * d);
				cr.addView(c, lp);
			}
			View mic = bigBtn(ctx, d, IC_MIC, "Sesle söyle", true, v -> newMsgVoice(a, newChan));
			var ml = new LinearLayout.LayoutParams(0, (int) (48 * d), 1f);
			ml.leftMargin = (int) (8 * d);
			cr.addView(mic, ml);
			col.addView(cr);
			android.widget.EditText q = new android.widget.EditText(ctx);
			q.setHint("Kişi ara");
			micify(q);
			q.setHintTextColor(0xFF8A8B91);
			q.setTextColor(TEXT);
			q.setTextSize(16);
			q.setSingleLine(true);
			q.setPadding((int) (18 * d), 0, (int) (18 * d), 0);
			GradientDrawable qg = new GradientDrawable();
			qg.setCornerRadius(24 * d);
			qg.setColor(THEME_COLORS[themeId][1]);
			qg.setStroke((int) d, THEME_COLORS[themeId][2]);
			q.setBackground(qg);
			var ql = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (int) (48 * d));
			ql.topMargin = (int) (10 * d);
			col.addView(q, ql);
			android.widget.ScrollView sv = new android.widget.ScrollView(ctx);
			sv.setVerticalScrollBarEnabled(false);
			LinearLayout lst = new LinearLayout(ctx);
			lst.setOrientation(LinearLayout.VERTICAL);
			lst.setPadding(0, (int) (4 * d), 0, (int) (20 * d));
			sv.addView(lst);
			col.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
			if (!Phone.granted(ctx)) {
				Phone.ensurePerms(a, () -> build(a));
				return col;
			}
			new Thread(() -> {
				java.util.List<Phone.C> all = Phone.loadContacts(ctx);
				MAPS_H.post(() -> {
					Runnable fill = () -> {
						lst.removeAllViews();
						String f = norm(q.getText().toString());
						int n = 0;
						for (Phone.C c : all) {
							if (!f.isEmpty() && !norm(c.name).contains(f) && !Phone.digits(c.number).contains(f)) continue;
							if (n++ >= 120) break;
							LinearLayout r = new LinearLayout(ctx);
							r.setOrientation(LinearLayout.HORIZONTAL);
							r.setGravity(Gravity.CENTER_VERTICAL);
							r.setBackground(card(d, false));
							r.setPadding((int) (10 * d), (int) (8 * d), (int) (10 * d), (int) (8 * d));
							r.addView(Phone.avatarView(ctx, d, c.name, c.photo, 40));
							LinearLayout tx = new LinearLayout(ctx);
							tx.setOrientation(LinearLayout.VERTICAL);
							tx.setPadding((int) (10 * d), 0, 0, 0);
							TextView nm = new TextView(ctx);
							nm.setText(c.name);
							nm.setTextSize(16);
							nm.setTypeface(Typeface.DEFAULT_BOLD);
							nm.setTextColor(TEXT);
							nm.setSingleLine(true);
							tx.addView(nm);
							TextView nb = new TextView(ctx);
							nb.setText(c.number);
							nb.setTextSize(13);
							nb.setTextColor(TEXT_DIM);
							tx.addView(nb);
							r.addView(tx, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
							r.setOnClickListener(v -> openDraft(a, c.name, c.number, newChan));
							var lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
							lp.topMargin = (int) (8 * d);
							lst.addView(r, lp);
						}
					};
					fill.run();
					q.addTextChangedListener(new android.text.TextWatcher() {
						@Override
						public void beforeTextChanged(CharSequence x, int st, int c, int af) {
						}

						@Override
						public void onTextChanged(CharSequence x, int st, int b, int c) {
						}

						@Override
						public void afterTextChanged(android.text.Editable x) {
							MAPS_H.removeCallbacks(fill);
							MAPS_H.postDelayed(fill, 250);
						}
					});
				});
			}, "SeyirNewMsg").start();
			return col;
		}

		/** Kişiye yeni yazışma: SMS sohbeti varsa onu, yoksa boş bir taslak açar. */
		static void openDraft(MainActivityDelegate a, String name, String number, int ch) {
			newMode = false;
			Context ctx = a.getContext();
			if ((ch == 2) && smsOk(ctx)) {
				String dg = Phone.digits(number);
				for (Msgs.M x : smsThreads(ctx, 300))
					if (Phone.digits(x.smsTo).equals(dg)) {
						openKey = key(x);
						chan = 2;
						build(a);
						return;
					}
			}
			Msgs.M base = new Msgs.M();
			base.who = name;
			base.text = "";
			base.at = System.currentTimeMillis();
			base.seen = true;
			base.pkg = (ch == 2) ? "seyir.sms" : "com.whatsapp";
			base.app = (ch == 2) ? "SMS" : "WhatsApp";
			if (ch == 2) base.smsTo = number;
			else base.waNum = number;
			draft = base;
			chan = ch;
			openKey = "draft";
			build(a);
		}

		/** Sesle yeni mesaj: kime → ne yazayım → onay; seçilen kanaldan (WhatsApp / SMS). */
		static void newMsgVoice(MainActivityDelegate a, int ch) {
			Context ctx = a.getContext();
			if (!Phone.granted(ctx)) {
				Phone.ensurePerms(a, () -> newMsgVoice(a, ch));
				return;
			}
			SeyirMap.speak("Kime yazayım?");
			MAPS_H.postDelayed(() -> {
				try {
					a.startSpeechRecognizer(null, false).onCompletion((q, err) -> MAPS_H.post(() -> {
						if ((q == null) || q.isEmpty() || q.get(0).trim().isEmpty()) {
							SeyirMap.speak("Anlayamadım");
							return;
						}
						String[] c = Phone.find(ctx, q.get(0).trim());
						if (c == null) {
							SeyirMap.speak("Rehberde bulamadım: " + q.get(0));
							return;
						}
						openDraft(a, c[0], c[1], ch);
						Msgs.M t = (draft != null) ? target(draft, ch, c[1]) : null;
						if (t == null) {
							Msgs.M x = new Msgs.M();
							x.who = c[0];
							t = target(x, ch, c[1]);
						}
						Msgs.voiceReply(a, t);
					}));
				} catch (Throwable ex) {
					Guard.log("mesaj-kime", ex);
				}
			}, 1300);
		}

		static boolean hide(MainActivityDelegate a) {
			FrameLayout fl = content(a);
			View v = (fl == null) ? null : fl.findViewWithTag(TAG);
			if (v == null) return false;
			if (newMode) {
				newMode = false;
				build(a);
				return true;
			}
			if ((host != null) && (v.getParent() == host)) {
				// Pencerede: dar pencerede sohbetten listeye, sonra pencereyi kapat
				float dd = host.getResources().getDisplayMetrics().density;
				if ((openKey != null) && (host.getWidth() < 560 * dd)) {
					openKey = null;
					build(a);
				} else {
					openKey = null;
					taskWinClose(15);
				}
				return true;
			}
			// Telefonda sohbet açıksa önce listeye
			if ((openKey != null) && (fl.getHeight() > fl.getWidth())) {
				openKey = null;
				build(a);
			} else {
				openKey = null;
				fl.removeView(v);
			}
			return true;
		}

		/** Mesajlar ekranı ya da penceresi açık mı (bildirim kartı onun üstüne binmesin). */
		static boolean visible() {
			MainActivityDelegate a = (actRef == null) ? null : actRef.get();
			if (a == null) return false;
			FrameLayout fl = content(a);
			View v = (fl == null) ? null : fl.findViewWithTag(TAG);
			return (v != null) && v.isShown();
		}

		// ---- Silme: yalnız Seyir'den (WhatsApp'taki ve telefondaki mesajlar yerinde kalır) ----
		private static final String HIDE = "seyir_msgs_hide";

		private static long clearedAt(Context ctx, String k) {
			return ctx.getSharedPreferences(HIDE, Context.MODE_PRIVATE).getLong("c|" + k, 0);
		}

		private static boolean hiddenOne(Context ctx, String k, long at) {
			return ctx.getSharedPreferences(HIDE, Context.MODE_PRIVATE).contains("o|" + k + "|" + at);
		}

		static boolean hidden(Context ctx, Msgs.M m) {
			String k = key(m);
			return (m.at <= clearedAt(ctx, k)) || hiddenOne(ctx, k, m.at);
		}

		private static void delConv(Context ctx, String k) {
			long max = 0;
			for (Msgs.M x : thread(ctx, k)) max = Math.max(max, x.at);
			ctx.getSharedPreferences(HIDE, Context.MODE_PRIVATE).edit()
					.putLong("c|" + k, Math.max(max, System.currentTimeMillis() - 1000)).apply();
			synchronized (Msgs.list) {
				Msgs.list.removeIf(x -> key(x).equals(k));
			}
			Msgs.persist();
		}

		private static void delOne(Context ctx, String k, Msgs.M m) {
			ctx.getSharedPreferences(HIDE, Context.MODE_PRIVATE).edit().putBoolean("o|" + k + "|" + m.at, true).apply();
			synchronized (Msgs.list) {
				Msgs.list.removeIf(x -> (x == m) || (key(x).equals(k) && (x.at == m.at) && java.util.Objects.equals(x.text, m.text)));
			}
			Msgs.persist();
		}

		/** "Silinsin mi?" kutusu: ekranın ortasında büyük Sil / Vazgeç. */
		private static void askDelete(View anchor, String title, String sub, Runnable yes) {
			View r = anchor.getRootView();
			FrameLayout fl = (r.findViewById(android.R.id.content) instanceof FrameLayout f) ? f : null;
			if (fl == null) return;
			Context ctx = fl.getContext();
			float d = ctx.getResources().getDisplayMetrics().density;
			FrameLayout dim = new FrameLayout(ctx);
			dim.setBackgroundColor(0x99000000);
			dim.setClickable(true);
			dim.setElevation(120 * d);
			dim.setOnClickListener(v -> fl.removeView(dim));
			LinearLayout box = new LinearLayout(ctx);
			box.setOrientation(LinearLayout.VERTICAL);
			box.setClickable(true);
			int p = (int) (22 * d);
			box.setPadding(p, p, p, p);
			GradientDrawable g = new GradientDrawable();
			g.setCornerRadius(24 * d);
			g.setColor(THEME_COLORS[themeId][1] | 0xFF000000);
			g.setStroke((int) (2 * d), 0xFFE24B4A);
			box.setBackground(g);
			TextView t = new TextView(ctx);
			t.setText(title);
			t.setTextSize(22);
			t.setTypeface(Typeface.DEFAULT_BOLD);
			t.setTextColor(TEXT);
			box.addView(t);
			TextView st = new TextView(ctx);
			st.setText(sub);
			st.setTextSize(15);
			st.setTextColor(TEXT_DIM);
			st.setMaxLines(3);
			st.setEllipsize(android.text.TextUtils.TruncateAt.END);
			st.setPadding(0, (int) (6 * d), 0, (int) (18 * d));
			box.addView(st);
			LinearLayout br = new LinearLayout(ctx);
			for (int i = 0; i < 2; i++) {
				boolean del = (i == 0);
				TextView b = new TextView(ctx);
				b.setText(del ? "Sil" : "Vazgeç");
				b.setTextSize(18);
				b.setTypeface(Typeface.DEFAULT_BOLD);
				b.setTextColor(Color.WHITE);
				b.setGravity(Gravity.CENTER);
				GradientDrawable bg = new GradientDrawable();
				bg.setCornerRadius(28 * d);
				bg.setColor(del ? 0xFFD93B3B : 0xFF3A3D44);
				b.setBackground(bg);
				b.setOnClickListener(v -> {
					fl.removeView(dim);
					if (del) yes.run();
				});
				var lp = new LinearLayout.LayoutParams(0, (int) (58 * d), 1f);
				if (i > 0) lp.leftMargin = (int) (10 * d);
				br.addView(b, lp);
			}
			box.addView(br);
			dim.addView(box, new FrameLayout.LayoutParams((int) Math.min(fl.getWidth() * 0.85f, 520 * d),
					ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
			fl.addView(dim, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
		}

		/** Yeni mesaj gelince açık ekranı yenile. */
		static void refresh() {
			MainActivityDelegate a = (actRef == null) ? null : actRef.get();
			if (a == null) return;
			FrameLayout fl = content(a);
			if ((fl != null) && (fl.findViewWithTag(TAG) != null)) build(a);
		}

		/** Sohbetler: her kişi için en yeni mesaj (en yeni sohbet üstte). */
		// ---- Nereden gönderilsin: WhatsApp mı, SMS mi ----
		private static int chan; // 0: sohbetin kendi uygulaması, 1: WhatsApp, 2: SMS
		private static Msgs.M draft; // Yeni mesaj: henüz yazışma olmayan kişi
		private static boolean newMode;
		private static int newChan = 1;

		/** Seçilen kanala göre gönderilecek hedef. */
		static Msgs.M target(Msgs.M base, int ch, String num) {
			if (ch == 2) {
				if (base.smsTo != null) return base;
				Msgs.M t = new Msgs.M();
				t.pkg = "seyir.sms";
				t.app = "SMS";
				t.who = base.who;
				t.text = "";
				t.at = System.currentTimeMillis();
				t.smsTo = num;
				t.seen = true;
				return t;
			}
			if (ch == 1) {
				if ((group(base) == 1) && (base.reply != null)) return base;
				Msgs.M t = new Msgs.M();
				t.pkg = "com.whatsapp";
				t.app = "WhatsApp";
				t.who = base.who;
				t.text = "";
				t.at = System.currentTimeMillis();
				t.waNum = num;
				t.seen = true;
				return t;
			}
			return base;
		}

		/** Gönderdikten sonra yeni yazışmayı aç (WhatsApp → kendi sohbeti, SMS → telefonun SMS sohbeti). */
		private static void afterSend(MainActivityDelegate a, Msgs.M t) {
			draft = null;
			if (t.smsTo != null) {
				String dg = Phone.digits(t.smsTo);
				MAPS_H.postDelayed(() -> {
					for (Msgs.M x : smsThreads(a.getContext(), 80))
						if (Phone.digits(x.smsTo).equals(dg)) {
							openKey = key(x);
							break;
						}
					build(a);
				}, 1200);
			} else {
				openKey = key(t);
				MAPS_H.postDelayed(() -> build(a), 600);
			}
		}

		private static java.util.List<Msgs.M> convs(Context ctx) {
			boolean sms = smsOk(ctx);
			java.util.LinkedHashMap<String, Msgs.M> m = new java.util.LinkedHashMap<>();
			synchronized (Msgs.list) {
				for (Msgs.M x : Msgs.list) {
					if ((filter != 0) && (group(x) != filter)) continue;
					if (sms && (group(x) == 2)) continue; // SMS'ler telefonun kaydından geliyor
					if (Msgs.isSelf(x.who, null)) continue; // eski sürümde "Siz" diye kaydedilenler
					if (hidden(ctx, x)) continue; // Seyir'den silindi
					m.putIfAbsent(key(x), x);
				}
			}
			java.util.List<Msgs.M> l = new java.util.ArrayList<>(m.values());
			if (sms && ((filter == 0) || (filter == 2))) l.addAll(smsThreads(ctx, 80));
			l.sort((p, q) -> Long.compare(q.at, p.at));
			return l;
		}

		private static java.util.List<Msgs.M> thread(Context ctx, String k) {
			if ("draft".equals(k)) {
				java.util.List<Msgs.M> l = new java.util.ArrayList<>();
				if (draft != null) l.add(draft);
				return l;
			}
			if (k.startsWith("sms|")) {
				try {
					long tid = Long.parseLong(k.substring(4));
					smsSeen.add(tid);
					java.util.List<Msgs.M> sl = smsThread(ctx, tid);
					sl.removeIf(x -> hidden(ctx, x));
					return sl;
				} catch (Exception ex) {
					return new java.util.ArrayList<>();
				}
			}
			java.util.List<Msgs.M> l = new java.util.ArrayList<>();
			synchronized (Msgs.list) {
				for (Msgs.M x : Msgs.list) if (key(x).equals(k) && !hidden(ctx, x)) l.add(0, x); // eskiden yeniye
			}
			return l;
		}

		private static void build(MainActivityDelegate a) {
			if ((host != null) && !host.isAttachedToWindow()) host = null;
			FrameLayout fl = (host != null) ? host : content(a);
			if (fl == null) return;
			actRef = new java.lang.ref.WeakReference<>(a);
			Msgs.hide();
			View old = fl.findViewWithTag(TAG);
			if ((old != null) && (old.getParent() instanceof ViewGroup og)) og.removeView(old);
			Context ctx = fl.getContext();
			float d = ctx.getResources().getDisplayMetrics().density;
			boolean win = (fl == host);
			// Pencerede tek bölme: önce liste, sohbete girince sohbet (geri düğmesiyle listeye)
			// Ekran yönü: görünüm henüz yeni boyutunu almamış olabilir (döndürmeden hemen sonra); sistem yönüne bak
			boolean portrait = win || ((fl.getWidth() > 0) && (fl.getHeight() > 0)
					? (fl.getHeight() > fl.getWidth())
					: (ctx.getResources().getConfiguration().orientation == android.content.res.Configuration.ORIENTATION_PORTRAIT));
			if (!win && (ctx.getResources().getConfiguration().orientation == android.content.res.Configuration.ORIENTATION_PORTRAIT)
					&& !a.isCarActivity()) portrait = true;
			int[] tc = THEME_COLORS[themeId];
			Msgs.ensureLoaded(ctx);
			observe(ctx);
			if (!caught) {
				caught = true;
				Msgs.catchUp();
			}
			Msgs.startPoll();
			if (!msgListenerOn(ctx) && !grantTried) {
				grantTried = true;
				msgListenerGrant(ctx, () -> {
					Msgs.catchUp();
					refresh();
				});
			}
			java.util.List<Msgs.M> cv = convs(ctx);
			if ((openKey == null) && !portrait && !cv.isEmpty()) openKey = key(cv.get(0));

			LinearLayout root = new LinearLayout(ctx);
			root.setTag(TAG);
			root.setOrientation(portrait ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
			root.setBackgroundColor(tc[0] | 0xFF000000);
			root.setClickable(true);
			root.setElevation(24 * d);

			LinearLayout rail = new LinearLayout(ctx);
			rail.setOrientation(portrait ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
			rail.setGravity(Gravity.CENTER);
			int rp = (int) (10 * d);
			rail.setPadding(rp, rp, rp, rp);
			rail.setBackgroundColor(tc[1] | 0xFF000000);
			rail.addView(Dock.circle(ctx, d, IC_BACK, 48, 0xFFFF6B6B, tc[1], 0xFFE24B4A, 1, v -> hide(a)));
			rail.addView(new View(ctx), portrait ? new LinearLayout.LayoutParams((int) (10 * d), 1)
					: new LinearLayout.LayoutParams(1, (int) (10 * d)));
			rail.addView(Dock.circle(ctx, d, IC_HOME, 48, 0xFFFFFFFF, tc[1], tc[2], 1, v -> {
				openKey = null;
				fl.removeView(root);
				Dock.home(a);
			}));
			rail.addView(new View(ctx), portrait ? new LinearLayout.LayoutParams(0, 1, 1f)
					: new LinearLayout.LayoutParams(1, 0, 1f));
			rail.addView(Dock.circle(ctx, d, IC_MIC, 48, 0xFF111214, AMBER, AMBER, 1, v -> SeyirAi.voice(a)));

			LinearLayout main = new LinearLayout(ctx);
			main.setOrientation(LinearLayout.HORIZONTAL);
			int p12 = (int) (12 * d);
			main.setPadding(p12, p12, p12, p12);

			boolean showList = !portrait || (openKey == null);
			boolean showThread = (openKey != null);
			if (newMode) {
				main.addView(newView(a, ctx, d), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
				showList = false;
				showThread = false;
			} else if (showList) {
				View lst = listView(a, ctx, d, cv);
				main.addView(lst, portrait ? new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
						: new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.4f));
			}
			if (showThread) {
				View th = threadView(a, ctx, d, openKey, portrait);
				var lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, portrait ? 1f : 0.6f);
				if (showList) lp.leftMargin = p12;
				main.addView(th, lp);
			} else if (!portrait && !newMode) {
				TextView e = new TextView(ctx);
				e.setText("Seyir açıkken gelen mesajlar burada görünür");
				e.setTextColor(TEXT_DIM);
				e.setGravity(Gravity.CENTER);
				var lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.6f);
				main.addView(e, lp);
			}

			if (portrait) {
				root.addView(main, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
				root.addView(rail, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
						ViewGroup.LayoutParams.WRAP_CONTENT));
			} else {
				root.addView(rail, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
						ViewGroup.LayoutParams.MATCH_PARENT));
				root.addView(main, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
			}
			fl.addView(root, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
					ViewGroup.LayoutParams.MATCH_PARENT));
			if (win) {
				// Pencerede: şerit yok (görev çubuğu var), zemin pencerenin kendisi
				rail.setVisibility(View.GONE);
				root.setBackgroundColor(0);
				root.setElevation(0);
				if (root.getChildCount() > 0) for (int ci = 0; ci < root.getChildCount(); ci++) {
					View ch = root.getChildAt(ci);
					if (ch != rail) ch.setPadding(0, 0, 0, 0);
				}
			}
			MsgScreen.imeAware(root, win ? null : rail);
			if (!win) {
				final boolean pf = portrait;
				root.addOnLayoutChangeListener((v, l1, t1, r1, b1, ol, ot, or, ob) -> {
					int w = r1 - l1, hh = b1 - t1;
					if ((w > 0) && (hh > 0) && ((hh > w) != pf) && v.isAttachedToWindow()) v.post(() -> build(a)); // yön değişti: yeniden diz
				});
			}
		}

		private static GradientDrawable card(float d, boolean sel) {
			int[] tc = THEME_COLORS[themeId];
			GradientDrawable g = new GradientDrawable();
			g.setCornerRadius(16 * d);
			g.setColor(tc[1]);
			g.setStroke((int) ((sel ? 2 : 1) * d), sel ? AMBER : tc[2]);
			return g;
		}

		private static View listView(MainActivityDelegate a, Context ctx, float d, java.util.List<Msgs.M> cv) {
			boolean win = (host != null);
			LinearLayout col = new LinearLayout(ctx);
			col.setOrientation(LinearLayout.VERTICAL);
			LinearLayout head = new LinearLayout(ctx);
			head.setOrientation(LinearLayout.HORIZONTAL);
			head.setGravity(Gravity.CENTER_VERTICAL);
			TextView t = new TextView(ctx);
			t.setText(win ? "" : "Mesajlar"); // pencerede başlık pencerenin üstünde zaten var
			t.setTextSize(22);
			t.setTypeface(Typeface.DEFAULT_BOLD);
			t.setTextColor(TEXT);
			t.setSingleLine(true);
			head.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
			TextView nw = new TextView(ctx);
			nw.setText("Yeni mesaj");
			nw.setTextSize(14);
			nw.setTypeface(Typeface.DEFAULT_BOLD);
			nw.setTextColor(0xFF111214);
			nw.setGravity(Gravity.CENTER);
			nw.setPadding((int) (14 * d), 0, (int) (14 * d), 0);
			GradientDrawable ng = new GradientDrawable();
			ng.setCornerRadius(20 * d);
			ng.setColor(AMBER);
			nw.setBackground(ng);
			nw.setOnClickListener(v -> {
				newMode = true;
				build(a);
			});
			head.addView(nw, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, (int) (40 * d)));
			col.addView(head);

			// Gruplar: Tümü · WhatsApp · Mesajlar · Diğer (okunmamış sayısıyla)
			int[] unread = new int[GROUPS.length];
			boolean smsP = smsOk(ctx);
			synchronized (Msgs.list) {
				java.util.Set<String> seenK = new java.util.HashSet<>();
				for (Msgs.M x : Msgs.list) {
					if (x.mine || x.seen || !seenK.add(key(x))) continue;
					if (smsP && (group(x) == 2)) continue;
					unread[0]++;
					unread[group(x)]++;
				}
			}
			if (smsP) for (Msgs.M x : smsThreads(ctx, 80)) {
				if (x.seen) continue;
				unread[0]++;
				unread[2]++;
			}
			android.widget.HorizontalScrollView gs = new android.widget.HorizontalScrollView(ctx);
			gs.setHorizontalScrollBarEnabled(false);
			LinearLayout gr = new LinearLayout(ctx);
			gr.setOrientation(LinearLayout.HORIZONTAL);
			gr.setPadding(0, win ? 0 : (int) (10 * d), 0, 0);
			gs.addView(gr);
			if (win) {
				// Pencerede yer kazanmak için: gruplar ve "Yeni mesaj" tek satırda
				head.removeView(t);
				head.removeView(nw);
				head.addView(gs, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
				var nl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, (int) (40 * d));
				nl.leftMargin = (int) (8 * d);
				head.addView(nw, nl);
			}
			int[] gcol = {AMBER, 0xFF25D366, 0xFF5AA9F0, 0xFFAFA9EC, 0xFFED93B1};
			for (int i = 0; i < GROUPS.length; i++) {
				final int gi = i;
				boolean on = (filter == i);
				TextView c = new TextView(ctx);
				c.setText(GROUPS[i] + ((unread[i] > 0) ? "  " + unread[i] : ""));
				c.setTextSize(14);
				c.setTypeface(Typeface.DEFAULT_BOLD);
				c.setGravity(Gravity.CENTER);
				c.setSingleLine(true);
				c.setPadding((int) (14 * d), 0, (int) (14 * d), 0);
				GradientDrawable g = new GradientDrawable();
				g.setCornerRadius(20 * d);
				g.setColor(on ? gcol[i] : THEME_COLORS[themeId][1]);
				g.setStroke((int) (1.5f * d), on ? gcol[i] : (gcol[i] & 0x00FFFFFF) | 0x88000000);
				c.setBackground(g);
				c.setTextColor(on ? 0xFF111214 : TEXT);
				c.setOnClickListener(v -> {
					filter = gi;
					openKey = null;
					build(a);
				});
				c.setOnLongClickListener(v -> {
					// Basılı tutunca: bu gruptakilerin hepsi okundu sayılsın
					synchronized (Msgs.list) {
						for (Msgs.M x : Msgs.list) if ((gi == 0) || (group(x) == gi)) x.seen = true;
					}
					if ((gi == 0) || (gi == 2)) for (Msgs.M x : smsThreads(ctx, 200)) smsSeen.add(x.tid);
					Msgs.persist();
					Toast.makeText(ctx, GROUPS[gi] + ": hepsi okundu sayıldı", Toast.LENGTH_SHORT).show();
					build(a);
					return true;
				});
				var lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, (int) (40 * d));
				lp.rightMargin = (int) (8 * d);
				gr.addView(c, lp);
			}
			if (!win) col.addView(gs);
			final int selG = filter;
			gs.post(() -> {
				View sc = gr.getChildAt(selG);
				if (sc != null) gs.smoothScrollTo(Math.max(0, sc.getLeft() - (int) (12 * d)), 0);
			});
			android.widget.ScrollView sv = new android.widget.ScrollView(ctx);
			sv.setVerticalScrollBarEnabled(false);
			LinearLayout lst = new LinearLayout(ctx);
			lst.setOrientation(LinearLayout.VERTICAL);
			lst.setPadding(0, (int) (6 * d), 0, (int) (20 * d));
			sv.addView(lst);
			var slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
			slp.topMargin = (int) (8 * d);
			col.addView(sv, slp);
			boolean waIn = false;
			synchronized (Msgs.list) {
				for (Msgs.M x : Msgs.list) if ((group(x) == 1) && !x.mine && (System.currentTimeMillis() - x.at < 3 * 3600000L)) {
					waIn = true;
					break;
				}
			}
			if (filter == 4) {
				WaVideo.into(a, ctx, d, lst, () -> build(a));
				return col;
			}
			if ((filter == 1) && (cv.isEmpty() || !waIn)) waHelp(a, ctx, d, lst);
			if (cv.isEmpty() && (filter != 1)) {
				TextView e = new TextView(ctx);
				e.setText((filter == 0) ? "Henüz mesaj yok. Seyir açıkken WhatsApp, SMS, Telegram gibi uygulamalardan gelen mesajlar burada toplanır."
						: ("\"" + GROUPS[filter] + "\" grubunda mesaj yok. Bütün mesajlar için \"Tümü\"ne dokunun."));
				e.setTextColor(TEXT_DIM);
				e.setTextSize(14);
				e.setPadding(0, (int) (16 * d), 0, 0);
				lst.addView(e);
				if (!Ext.granted(ctx)) {
					TextView w = new TextView(ctx);
					w.setText("Bunun için bildirim erişimi gerekli: Ayarlar > Seyir izinleri > Bildirim erişimi.");
					w.setTextColor(0xFFF09595);
					w.setTextSize(14);
					w.setPadding(0, (int) (10 * d), 0, 0);
					lst.addView(w);
				}
			}
			for (Msgs.M m : cv) {
				String k = key(m);
				boolean sel = k.equals(openKey);
				LinearLayout r = new LinearLayout(ctx);
				r.setOrientation(LinearLayout.HORIZONTAL);
				r.setGravity(Gravity.CENTER_VERTICAL);
				r.setBackground(card(d, sel));
				r.setPadding((int) (12 * d), (int) (12 * d), (int) (12 * d), (int) (12 * d));
				r.addView(Phone.avatarView(ctx, d, name(m), null, 50));
				LinearLayout tx = new LinearLayout(ctx);
				tx.setOrientation(LinearLayout.VERTICAL);
				tx.setPadding((int) (10 * d), 0, 0, 0);
				LinearLayout l1 = new LinearLayout(ctx);
				l1.setOrientation(LinearLayout.HORIZONTAL);
				TextView n = new TextView(ctx);
				n.setText(name(m));
				n.setTextSize(18);
				n.setTypeface(Typeface.DEFAULT_BOLD);
				n.setTextColor(TEXT);
				n.setSingleLine(true);
				n.setEllipsize(android.text.TextUtils.TruncateAt.END);
				l1.addView(n, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
				TextView tm = new TextView(ctx);
				tm.setText(Phone.agoText(m.at));
				tm.setTextSize(12);
				tm.setTextColor(TEXT_DIM);
				l1.addView(tm);
				tx.addView(l1);
				TextView s = new TextView(ctx);
				int gc = new int[]{AMBER, 0xFF25D366, 0xFF5AA9F0, 0xFFAFA9EC}[group(m)];
				android.text.SpannableString ss = new android.text.SpannableString(m.app + " · " + m.text);
				ss.setSpan(new android.text.style.ForegroundColorSpan(gc), 0, m.app.length(), 0);
				ss.setSpan(new android.text.style.StyleSpan(Typeface.BOLD), 0, m.app.length(), 0);
				s.setText(ss);
				s.setTextSize(15);
				s.setPadding(0, (int) (2 * d), 0, 0);
				s.setTextColor(m.seen ? TEXT_DIM : TEXT);
				s.setSingleLine(true);
				s.setEllipsize(android.text.TextUtils.TruncateAt.END);
				tx.addView(s);
				r.addView(tx, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
				if (!m.seen) {
					View dot = new View(ctx);
					GradientDrawable dg = new GradientDrawable();
					dg.setShape(GradientDrawable.OVAL);
					dg.setColor(AMBER);
					dot.setBackground(dg);
					var dl = new LinearLayout.LayoutParams((int) (10 * d), (int) (10 * d));
					dl.leftMargin = (int) (8 * d);
					r.addView(dot, dl);
				}
				r.setOnClickListener(v -> {
					openKey = k;
					chan = 0;
					build(a);
				});
				r.setOnLongClickListener(v -> {
					askDelete(v, "Sohbet silinsin mi?", name(m) + "\nYalnız Seyir'den silinir; WhatsApp'ta ve telefonda kalır.", () -> {
						delConv(ctx, k);
						if (k.equals(openKey)) openKey = null;
						SeyirMap.speak("Sohbet silindi");
						build(a);
					});
					return true;
				});
				var lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
				lp.topMargin = (int) (8 * d);
				lst.addView(r, lp);
			}
			return col;
		}

		/** Grup mesajında "Grup · Gönderen": listede grup adı. */
		private static String name(Msgs.M m) {
			return m.who;
		}

		private static View threadView(MainActivityDelegate a, Context ctx, float d, String k, boolean portrait) {
			java.util.List<Msgs.M> th = thread(ctx, k);
			LinearLayout col = new LinearLayout(ctx);
			col.setOrientation(LinearLayout.VERTICAL);
			if (th.isEmpty()) return col;
			// Cevap için: tercihen cevap bildirimi olan son mesaj, yoksa son gelen mesaj
			Msgs.M last = th.get(th.size() - 1);
			for (int i = th.size() - 1; i >= 0; i--) if (!th.get(i).mine) {
				last = th.get(i);
				break;
			}
			for (int i = th.size() - 1; i >= 0; i--) if (th.get(i).reply != null) {
				last = th.get(i);
				break;
			}
			// Seyir'de okununca WhatsApp'ta da "okundu" say: karşı taraf mavi tiki görür, telefondaki bildirim kalkar
			for (Msgs.M x : th) {
				if (!x.seen && !x.mine && (x.read != null)) {
					try {
						x.read.actionIntent.send();
					} catch (Throwable ignore) {
					}
					for (Msgs.M y : th) if (y.read == x.read) y.read = null;
				}
				x.seen = true;
			}
			Msgs.persist();
			final Msgs.M lastF = last;

			// Başlık: ad · uygulama · ara
			LinearLayout head = new LinearLayout(ctx);
			head.setOrientation(LinearLayout.HORIZONTAL);
			head.setGravity(Gravity.CENTER_VERTICAL);
			if (portrait) {
				int[] tcb = THEME_COLORS[themeId];
				View bk = Dock.circle(ctx, d, IC_BACK, 46, 0xFFFF6B6B, tcb[1], 0xFFE24B4A, 1, v -> {
					openKey = null;
					build(a);
				});
				bk.setContentDescription("Mesajlara dön");
				var bkl = new LinearLayout.LayoutParams((int) (46 * d), (int) (46 * d));
				bkl.rightMargin = (int) (10 * d);
				head.addView(bk, bkl);
			}
			head.addView(Phone.avatarView(ctx, d, lastF.who, null, 40));
			LinearLayout ht = new LinearLayout(ctx);
			ht.setOrientation(LinearLayout.VERTICAL);
			ht.setPadding((int) (10 * d), 0, 0, 0);
			TextView n = new TextView(ctx);
			n.setText(lastF.who);
			n.setTextSize(18);
			n.setTypeface(Typeface.DEFAULT_BOLD);
			n.setTextColor(TEXT);
			n.setSingleLine(true);
			n.setEllipsize(android.text.TextUtils.TruncateAt.END);
			ht.addView(n);
			TextView ap = new TextView(ctx);
			ap.setText(lastF.app);
			ap.setTextSize(13);
			ap.setTextColor(TEXT_DIM);
			ht.addView(ap);
			head.addView(ht, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
			// Kişi rehberde varsa: ara
			String who = lastF.who.contains(" · ") ? "" : lastF.who;
			if (!who.isEmpty() && Phone.granted(ctx)) {
				View callB = Dock.circle(ctx, d, IC_PHONE, 44, 0xFFFFFFFF, 0xFF1D9E75, 0xFF1D9E75, 1, v -> {
					String[] c = Phone.find(ctx, who);
					if (c != null) Phone.call(ctx, c[0], c[1]);
					else Toast.makeText(ctx, "Rehberde bulunamadı: " + who, Toast.LENGTH_SHORT).show();
				});
				head.addView(callB);
			}
			col.addView(head);

			// Mesaj balonları
			android.widget.ScrollView sv = new android.widget.ScrollView(ctx);
			sv.setVerticalScrollBarEnabled(false);
			LinearLayout lst = new LinearLayout(ctx);
			lst.setOrientation(LinearLayout.VERTICAL);
			lst.setPadding(0, (int) (6 * d), 0, (int) (6 * d));
			sv.addView(lst);
			for (Msgs.M x : th) {
				if ((x.text == null) || x.text.isEmpty()) continue; // yeni mesaj taslağı
				LinearLayout b = new LinearLayout(ctx);
				b.setOrientation(LinearLayout.VERTICAL);
				b.setPadding((int) (14 * d), (int) (10 * d), (int) (14 * d), (int) (8 * d));
				GradientDrawable g = new GradientDrawable();
				g.setCornerRadii(new float[]{4 * d, 4 * d, 18 * d, 18 * d, 18 * d, 18 * d, 18 * d, 18 * d});
				g.setColor(x.mine ? (AMBER & 0x00FFFFFF) | 0x33000000 : THEME_COLORS[themeId][1]);
				b.setBackground(g);
				TextView t = new TextView(ctx);
				t.setText(x.mine ? "Sen: " + x.text : x.text);
				t.setTextSize(17);
				t.setTextColor(TEXT);
				b.addView(t);
				TextView tm = new TextView(ctx);
				tm.setText(Phone.agoText(x.at));
				tm.setTextSize(11);
				tm.setTextColor(TEXT_DIM);
				tm.setPadding(0, (int) (4 * d), 0, 0);
				b.addView(tm);
				if (!x.mine && (group(x) == 1) && (x.text != null)
						&& x.text.matches("(?is).*(\uD83C\uDFA5|\uD83D\uDCF9|video).*") && WaVideo.ok(ctx)) {
					java.io.File vf = WaVideo.near(x.at);
					if (vf != null) {
						TextView vb = new TextView(ctx);
						vb.setText("▶  Videoyu oynat");
						vb.setTextSize(15);
						vb.setTypeface(Typeface.DEFAULT_BOLD);
						vb.setTextColor(0xFF111214);
						vb.setGravity(Gravity.CENTER);
						vb.setPadding((int) (16 * d), 0, (int) (16 * d), 0);
						GradientDrawable vg = new GradientDrawable();
						vg.setCornerRadius(20 * d);
						vg.setColor(AMBER);
						vb.setBackground(vg);
						vb.setOnClickListener(v -> WaVideo.play(a, vf));
						var vl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, (int) (42 * d));
						vl.topMargin = (int) (6 * d);
						b.addView(vb, vl);
					}
				}
				b.setOnClickListener(v -> Msgs.read(x));
				b.setOnLongClickListener(v -> {
					askDelete(v, "Mesaj silinsin mi?", x.text, () -> {
						delOne(ctx, k, x);
						build(a);
					});
					return true;
				});
				var lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
				lp.topMargin = (int) (8 * d);
				lp.gravity = x.mine ? Gravity.END : Gravity.START;
				lst.addView(b, lp);
			}
			var slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
			slp.topMargin = (int) (6 * d);
			col.addView(sv, slp);
			sv.post(() -> sv.fullScroll(View.FOCUS_DOWN));
			// Klavye açılıp alan küçülünce son mesajlar görünür kalsın
			sv.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
				if ((b - t) < (ob - ot)) sv.post(() -> sv.fullScroll(View.FOCUS_DOWN));
			});

			// Büyük düğmeler: oku · sesle cevap
			LinearLayout acts = new LinearLayout(ctx);
			acts.setOrientation(LinearLayout.HORIZONTAL);
			acts.setPadding(0, (int) (8 * d), 0, 0);
			// Alçak pencerede "Sesli oku" yok (mesaja dokununca okunur): mesajlara yer kalsın
			if ((host == null) || (host.getHeight() > 430 * d))
				acts.addView(bigBtn(ctx, d, IC_PLAY2, "Sesli oku", false, v -> Msgs.read(lastF)),
						new LinearLayout.LayoutParams(0, (int) (52 * d), 1f));
			// Kişinin numarası (WhatsApp / SMS seçimi için)
			String num = (lastF.smsTo != null) ? lastF.smsTo : lastF.waNum;
			if ((num == null) && Phone.granted(ctx) && !lastF.who.contains(" · ")) {
				String[] c = Phone.find(ctx, lastF.who);
				if (c != null) num = c[1];
			}
			int defCh = (group(lastF) == 1) ? 1 : (group(lastF) == 2) ? 2 : 0;
			int ch = (chan != 0) && (num != null) ? chan : defCh;
			final Msgs.M tgt = (num == null) ? lastF : target(lastF, ch, num);
			boolean canReply = (tgt.reply != null) || (tgt.smsTo != null)
					|| ((group(tgt) == 1) && ((tgt.waNum != null) || !tgt.who.contains(" · ")));
			var rl = new LinearLayout.LayoutParams(0, (int) (52 * d), 1.3f);
			rl.leftMargin = (int) (8 * d);
			acts.addView(bigBtn(ctx, d, IC_MIC, canReply ? "Sesle cevap ver" : "Cevap verilemiyor", true, v -> {
				if (!canReply) {
					SeyirMap.speak(lastF.app + " bu mesaja buradan cevap vermeye izin vermiyor");
					return;
				}
				Msgs.voiceReply(a, tgt);
			}), rl);
			col.addView(acts);

			// Nereden gönderilsin: WhatsApp · SMS
			if ((num != null) && (defCh != 0)) {
				boolean inline = (host != null) && (host.getHeight() <= 430 * d);
				LinearLayout cr = inline ? acts : new LinearLayout(ctx);
				cr.setOrientation(LinearLayout.HORIZONTAL);
				cr.setGravity(Gravity.CENTER_VERTICAL);
				cr.setPadding(0, (int) (8 * d), 0, 0);
				TextView lb = new TextView(ctx);
				lb.setText("Gönder:");
				lb.setTextSize(14);
				lb.setTextColor(TEXT_DIM);
				lb.setPadding(0, 0, (int) (8 * d), 0);
				cr.addView(lb);
				String[] cn = {"WhatsApp", "SMS"};
				int[] cc = {0xFF25D366, 0xFF5AA9F0};
				for (int i = 0; i < 2; i++) {
					final int ci = i + 1;
					boolean on = (ch == ci);
					TextView c = new TextView(ctx);
					c.setText(cn[i]);
					c.setTextSize(14);
					c.setTypeface(Typeface.DEFAULT_BOLD);
					c.setGravity(Gravity.CENTER);
					c.setPadding((int) (16 * d), 0, (int) (16 * d), 0);
					GradientDrawable g = new GradientDrawable();
					g.setCornerRadius(20 * d);
					g.setColor(on ? cc[i] : THEME_COLORS[themeId][1]);
					g.setStroke((int) (1.5f * d), cc[i]);
					c.setBackground(g);
					c.setTextColor(on ? 0xFF111214 : TEXT);
					c.setOnClickListener(v -> {
						chan = ci;
						build(a);
					});
					var lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, inline ? (int) (52 * d) : (int) (40 * d));
					if (inline) lp.leftMargin = (int) (8 * d);
					else lp.rightMargin = (int) (8 * d);
					cr.addView(c, lp);
				}
				if (inline) cr.removeView(lb);
				else col.addView(cr);
			}

			// Yazarak cevap: kutu + gönder
			if (canReply) {
				LinearLayout cmp = new LinearLayout(ctx);
				cmp.setOrientation(LinearLayout.HORIZONTAL);
				cmp.setGravity(Gravity.CENTER_VERTICAL);
				cmp.setPadding(0, (int) (8 * d), 0, 0);
				android.widget.EditText et = new android.widget.EditText(ctx);
				et.setHint("Mesaj yaz");
				micify(et);
				et.setHintTextColor(0xFF8A8B91);
				et.setTextColor(TEXT);
				et.setTextSize(16);
				et.setMaxLines(3);
				et.setPadding((int) (16 * d), (int) (8 * d), (int) (16 * d), (int) (8 * d));
				GradientDrawable eg = new GradientDrawable();
				eg.setCornerRadius(24 * d);
				eg.setColor(THEME_COLORS[themeId][1]);
				eg.setStroke((int) d, THEME_COLORS[themeId][2]);
				et.setBackground(eg);
				cmp.addView(et, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
				View sendB = Dock.circle(ctx, d, IC_NEXT, 48, 0xFF111214, AMBER, AMBER, 1, v -> {
					String txt = et.getText().toString();
					if (txt.trim().isEmpty()) return;
					if (sendAny(tgt, txt)) {
						et.setText("");
						var imm = (android.view.inputmethod.InputMethodManager) ctx.getSystemService(Context.INPUT_METHOD_SERVICE);
						if (imm != null) imm.hideSoftInputFromWindow(et.getWindowToken(), 0);
						afterSend(a, tgt);
					} else {
						Toast.makeText(ctx, "Gönderilemedi", Toast.LENGTH_SHORT).show();
					}
				});
				var sl = new LinearLayout.LayoutParams((int) (48 * d), (int) (48 * d));
				sl.leftMargin = (int) (8 * d);
				cmp.addView(sendB, sl);
				col.addView(cmp);
			}

			// Hazır cevaplar (pencere çok alçaksa yer açmak için gizli)
			boolean tall = (host == null) || (host.getHeight() > 430 * d);
			if (canReply && tall) {
				android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(ctx);
				hs.setHorizontalScrollBarEnabled(false);
				LinearLayout qr = new LinearLayout(ctx);
				qr.setOrientation(LinearLayout.HORIZONTAL);
				qr.setPadding(0, (int) (8 * d), 0, 0);
				hs.addView(qr);
				for (String q : QUICK) {
					TextView c = new TextView(ctx);
					c.setText(q);
					c.setTextSize(14);
					c.setTypeface(Typeface.DEFAULT_BOLD);
					c.setTextColor(TEXT);
					c.setGravity(Gravity.CENTER);
					c.setPadding((int) (14 * d), 0, (int) (14 * d), 0);
					c.setBackground(card(d, false));
					c.setOnClickListener(v -> {
						String qq = "Yoldayım".equals(q) ? Msgs.yoldayim() : q;
						if (sendAny(tgt, qq)) {
							SeyirMap.speak("Gönderildi");
							afterSend(a, tgt);
						} else {
							SeyirMap.speak("Gönderilemedi");
						}
					});
					var lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, (int) (44 * d));
					lp.rightMargin = (int) (8 * d);
					qr.addView(c, lp);
				}
				col.addView(hs);
			}
			return col;
		}

		private static View bigBtn(Context ctx, float d, int icon, String text, boolean primary, View.OnClickListener l) {
			LinearLayout b = new LinearLayout(ctx);
			b.setOrientation(LinearLayout.HORIZONTAL);
			b.setGravity(Gravity.CENTER);
			GradientDrawable g = new GradientDrawable();
			g.setCornerRadius(26 * d);
			g.setColor(primary ? AMBER : THEME_COLORS[themeId][1]);
			if (!primary) g.setStroke((int) d, THEME_COLORS[themeId][2]);
			b.setBackground(g);
			ImageView ic = new ImageView(ctx);
			ic.setImageDrawable(new LineIcon(icon, primary ? 0xFF111214 : TEXT, (int) (2.2f * d)));
			b.addView(ic, new LinearLayout.LayoutParams((int) (22 * d), (int) (22 * d)));
			TextView t = new TextView(ctx);
			t.setText(text);
			t.setTextSize(15);
			t.setTypeface(Typeface.DEFAULT_BOLD);
			t.setTextColor(primary ? 0xFF111214 : TEXT);
			t.setSingleLine(true);
			t.setPadding((int) (8 * d), 0, 0, 0);
			b.addView(t);
			b.setOnClickListener(l);
			return b;
		}

		/** "Yeni SMS": kime? (sesle) → ne yazayım? (sesle) → onay → gönder. */
		static void newSmsVoice(MainActivityDelegate a) {
			Context ctx = a.getContext();
			if (!Phone.granted(ctx)) {
				Phone.ensurePerms(a, () -> newSmsVoice(a));
				return;
			}
			SeyirMap.speak("Kime yazayım?");
			MAPS_H.postDelayed(() -> {
				try {
					a.startSpeechRecognizer(null, false).onCompletion((q, err) -> MAPS_H.post(() -> {
						if ((q == null) || q.isEmpty() || q.get(0).trim().isEmpty()) {
							SeyirMap.speak("Anlayamadım");
							return;
						}
						smsTo(a, q.get(0).trim(), "");
					}));
				} catch (Throwable ex) {
					Guard.log("sms-kime", ex);
				}
			}, 1300);
		}

		/** Kişiye SMS: metin boşsa sesle sorar; sonra onaylı gönderir. */
		static void smsTo(MainActivityDelegate a, String who, String text) {
			Context ctx = a.getContext();
			String[] c = Phone.find(ctx, who);
			if (c == null) {
				SeyirMap.speak("Rehberde bulamadım: " + who);
				return;
			}
			Msgs.M m = new Msgs.M();
			m.pkg = "seyir.sms";
			m.app = "SMS";
			m.who = c[0];
			m.text = "";
			m.at = System.currentTimeMillis();
			m.smsTo = c[1];
			m.seen = true;
			if ((text != null) && !text.isEmpty()) {
				Msgs.confirmPublic(a, m, text);
			} else {
				Msgs.voiceReply(a, m);
			}
		}

		/** Gerçek SMS gönderimi (izin: SEND_SMS). */
		static boolean sendSms(String number, String text) {
			try {
				android.telephony.SmsManager sm = (android.os.Build.VERSION.SDK_INT >= 31)
						? me.aap.fermata.FermataApplication.get().getSystemService(android.telephony.SmsManager.class)
						: android.telephony.SmsManager.getDefault();
				java.util.ArrayList<String> parts = sm.divideMessage(text);
				if (parts.size() > 1) sm.sendMultipartTextMessage(number, null, parts, null, null);
				else sm.sendTextMessage(number, null, text, null, null);
				return true;
			} catch (Throwable ex) {
				Guard.log("sms-gonder", ex);
				return false;
			}
		}
	}

	// ---- Gelen arama: Seyir'de büyük kart (Aç / Reddet / "Yoldayım" mesajıyla reddet), görüşmede süre ve Kapat ----
	static final class Call {
		private static java.lang.ref.WeakReference<MainActivityDelegate> carAct, phoneAct;
		private static boolean listening, granting;
		private static int state; // 0 boşta, 1 çalıyor, 2 görüşmede
		private static String num = "";
		private static long since;
		private static FrameLayout card;
		private static TextView tState, tWho, tTime;
		private static LinearLayout bts;
		static final String[] PERMS = {android.Manifest.permission.READ_PHONE_STATE,
				android.Manifest.permission.READ_CALL_LOG, android.Manifest.permission.ANSWER_PHONE_CALLS};

		static void attach(MainActivityDelegate a) {
			if (a.isCarActivity()) carAct = new java.lang.ref.WeakReference<>(a);
			else phoneAct = new java.lang.ref.WeakReference<>(a);
			start(a.getContext().getApplicationContext());
		}

		private static boolean has(Context ctx, String p) {
			return ctx.checkSelfPermission(p) == android.content.pm.PackageManager.PERMISSION_GRANTED;
		}

		private static void start(Context app) {
			if (listening) return;
			boolean all = true;
			for (String p : PERMS) if (!has(app, p)) all = false;
			if (all) {
				listen(app);
				return;
			}
			if (granting || !seyirShizukuReady()) {
				if (has(app, android.Manifest.permission.READ_PHONE_STATE)) listen(app);
				return;
			}
			granting = true;
			new Thread(() -> {
				for (String p : PERMS) seyirShell("pm grant " + app.getPackageName() + " " + p);
				MAPS_H.post(() -> listen(app));
			}, "SeyirCallPerm").start();
		}

		@SuppressWarnings("deprecation")
		private static void listen(Context app) {
			if (listening || !has(app, android.Manifest.permission.READ_PHONE_STATE)) return;
			try {
				var tm = (android.telephony.TelephonyManager) app.getSystemService(Context.TELEPHONY_SERVICE);
				tm.listen(new android.telephony.PhoneStateListener() {
					@Override
					public void onCallStateChanged(int st, String n) {
						try {
							changed(app, st, n);
						} catch (Throwable ex) {
							Guard.log("arama", ex);
						}
					}
				}, android.telephony.PhoneStateListener.LISTEN_CALL_STATE);
				listening = true;
			} catch (Throwable ex) {
				Guard.log("arama", ex);
			}
		}

		private static void changed(Context app, int st, String n) {
			if ((n != null) && !n.isEmpty()) num = n;
			if (st == android.telephony.TelephonyManager.CALL_STATE_RINGING) {
				boolean fresh = state != 1;
				state = 1;
				since = System.currentTimeMillis();
				show(app);
				// Araçtayken Jarvis sorsun: "Ahmet arıyor, açayım mı?"
				MainActivityDelegate ca = (carAct == null) ? null : carAct.get();
				if (fresh && (ca != null)) MAPS_H.postDelayed(() -> {
					try {
						if ((state == 1) && (ca.getAppActivity() != null)) SeyirAi.callFlow(ca, name(app, num), num);
					} catch (Throwable ignore) {
					}
				}, 1500);
			} else if (st == android.telephony.TelephonyManager.CALL_STATE_OFFHOOK) {
				SeyirAi.callDone();
				if (state != 2) since = System.currentTimeMillis();
				state = 2;
				show(app);
			} else {
				SeyirAi.callDone();
				state = 0;
				num = "";
				hide();
			}
		}

		private static MainActivityDelegate act() {
			for (var r : new java.lang.ref.WeakReference[]{carAct, phoneAct}) {
				MainActivityDelegate a = (r == null) ? null : (MainActivityDelegate) r.get();
				try {
					if ((a != null) && (a.getAppActivity() != null)) return a;
				} catch (Throwable ignore) {
				}
			}
			return null;
		}

		static String name(Context ctx, String number) {
			if ((number == null) || number.isEmpty()) return "Bilinmeyen numara";
			try (android.database.Cursor c = ctx.getContentResolver().query(
					android.net.Uri.withAppendedPath(android.provider.ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
							android.net.Uri.encode(number)),
					new String[]{android.provider.ContactsContract.PhoneLookup.DISPLAY_NAME}, null, null, null)) {
				if ((c != null) && c.moveToFirst() && (c.getString(0) != null)) return c.getString(0);
			} catch (Throwable ignore) {
			}
			return number;
		}

		private static TextView btn(Context ctx, float d, String t, int bg, View.OnClickListener l) {
			TextView b = new TextView(ctx);
			b.setText(t);
			b.setTextSize(17);
			b.setTypeface(Typeface.DEFAULT_BOLD);
			b.setTextColor(Color.WHITE);
			b.setGravity(Gravity.CENTER);
			b.setPadding((int) (14 * d), 0, (int) (14 * d), 0);
			var g = new GradientDrawable();
			g.setCornerRadius(28 * d);
			g.setColor(bg);
			b.setBackground(g);
			b.setOnClickListener(l);
			return b;
		}

		private static final Runnable TICK = new Runnable() {
			@Override
			public void run() {
				if ((state != 2) || (tTime == null)) return;
				long s = (System.currentTimeMillis() - since) / 1000;
				tTime.setText(String.format(java.util.Locale.ROOT, "%d:%02d", s / 60, s % 60));
				MAPS_H.postDelayed(this, 1000);
			}
		};

		private static void show(Context app) {
			MainActivityDelegate a = act();
			if (a == null) return;
			ViewGroup c = a.findViewById(android.R.id.content);
			if (!(c instanceof FrameLayout fl)) return;
			Context ctx = a.getContext();
			float d = ctx.getResources().getDisplayMetrics().density;
			if ((card == null) || (card.getContext() != ctx)) {
				card = new FrameLayout(ctx);
				card.setClickable(true);
				var bg = new GradientDrawable();
				bg.setCornerRadius(26 * d);
				bg.setColor(0xF51B1D21);
				bg.setStroke((int) (2 * d), 0xFF3DDC84);
				card.setBackground(bg);
				card.setElevation(90 * d);
				LinearLayout col = new LinearLayout(ctx);
				col.setOrientation(LinearLayout.VERTICAL);
				col.setPadding((int) (22 * d), (int) (16 * d), (int) (22 * d), (int) (18 * d));
				LinearLayout top = new LinearLayout(ctx);
				top.setGravity(Gravity.CENTER_VERTICAL);
				tState = new TextView(ctx);
				tState.setTextSize(14);
				tState.setTypeface(Typeface.DEFAULT_BOLD);
				tState.setTextColor(0xFF3DDC84);
				top.addView(tState, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
				tTime = new TextView(ctx);
				tTime.setTextSize(16);
				tTime.setTypeface(Typeface.DEFAULT_BOLD);
				tTime.setTextColor(Color.WHITE);
				top.addView(tTime);
				tWho = new TextView(ctx);
				tWho.setTextSize(28);
				tWho.setTypeface(Typeface.DEFAULT_BOLD);
				tWho.setTextColor(Color.WHITE);
				tWho.setSingleLine(true);
				tWho.setEllipsize(android.text.TextUtils.TruncateAt.END);
				tWho.setPadding(0, (int) (4 * d), 0, (int) (14 * d));
				bts = new LinearLayout(ctx);
				col.addView(top);
				col.addView(tWho);
				col.addView(bts);
				card.addView(col);
			}
			tWho.setText(name(ctx, num));
			bts.removeAllViews();
			int h = (int) (60 * d);
			if (state == 1) {
				tState.setText("GELEN ARAMA");
				tTime.setText("");
				var l1 = new LinearLayout.LayoutParams(0, h, 1f);
				bts.addView(btn(ctx, d, "Aç", 0xFF1E9E55, v -> answer(ctx)), l1);
				var l2 = new LinearLayout.LayoutParams(0, h, 1f);
				l2.leftMargin = (int) (10 * d);
				bts.addView(btn(ctx, d, "Reddet", 0xFFD93B3B, v -> end(ctx)), l2);
				if (!num.isEmpty()) {
					var l3 = new LinearLayout.LayoutParams(0, h, 1.3f);
					l3.leftMargin = (int) (10 * d);
					final String n = num;
					bts.addView(btn(ctx, d, "Reddet · Yoldayım", 0xFF3A3D44, v -> {
						end(ctx);
						boolean ok = MsgScreen.sendSms(n, Msgs.yoldayim());
						SeyirMap.speak(ok ? "Yoldayım mesajı gönderildi" : "Mesaj gönderilemedi");
					}), l3);
				}
			} else {
				tState.setText("GÖRÜŞMEDE");
				MAPS_H.removeCallbacks(TICK);
				TICK.run();
				var l1 = new LinearLayout.LayoutParams(0, h, 1f);
				bts.addView(btn(ctx, d, "Kapat", 0xFFD93B3B, v -> end(ctx)), l1);
				var l2 = new LinearLayout.LayoutParams((int) (120 * d), h);
				l2.leftMargin = (int) (10 * d);
				bts.addView(btn(ctx, d, "Gizle", 0xFF3A3D44, v -> hide()), l2);
			}
			if ((card.getParent() instanceof ViewGroup g) && (g != fl)) g.removeView(card);
			if (card.getParent() == null) {
				var lp = new FrameLayout.LayoutParams((int) Math.min(Math.max(fl.getWidth() * 0.6f, 340 * d), 660 * d),
						ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
				lp.topMargin = (int) (14 * d);
				fl.addView(card, lp);
				card.setAlpha(0f);
				card.setTranslationY(-30 * d);
				card.animate().alpha(1f).translationY(0).setDuration(180).start();
			}
			card.bringToFront();
		}

		static void hide() {
			MAPS_H.removeCallbacks(TICK);
			if ((card != null) && (card.getParent() instanceof ViewGroup g)) g.removeView(card);
		}

		@SuppressWarnings("deprecation")
		private static void answer(Context ctx) {
			try {
				var tm = (android.telecom.TelecomManager) ctx.getSystemService(Context.TELECOM_SERVICE);
				tm.acceptRingingCall();
				return;
			} catch (Throwable ignore) {
			}
			if (seyirShizukuReady()) new Thread(() -> seyirShell("input keyevent 5"), "SeyirAnswer").start();
		}

		@SuppressWarnings("deprecation")
		private static void end(Context ctx) {
			try {
				var tm = (android.telecom.TelecomManager) ctx.getSystemService(Context.TELECOM_SERVICE);
				if ((android.os.Build.VERSION.SDK_INT >= 28) && tm.endCall()) return;
			} catch (Throwable ignore) {
			}
			if (seyirShizukuReady()) new Thread(() -> seyirShell("input keyevent 6"), "SeyirEndCall").start();
		}
	}

	// ---- Yakıt defteri: litre ve tutar girilir; tüketim (L/100 km) GPS ile ölçülen yoldan hesaplanır ----
	static final class Fuel {
		private static final String TAG = "seyir_fuel";
		static FrameLayout host;
		private static java.lang.ref.WeakReference<MainActivityDelegate> hostAct;
		private static boolean full = true;
		private static long delAsk;

		static final class E {
			long at;
			double l, tl, odo;
			boolean full;
		}

		static java.util.List<E> load(Context ctx) {
			java.util.List<E> r = new java.util.ArrayList<>();
			try {
				org.json.JSONArray ja = new org.json.JSONArray(ctx.getSharedPreferences(TAG, Context.MODE_PRIVATE)
						.getString("log", "[]"));
				for (int i = 0; i < ja.length(); i++) {
					org.json.JSONObject o = ja.getJSONObject(i);
					E e = new E();
					e.at = o.optLong("at");
					e.l = o.optDouble("l", 0);
					e.tl = o.optDouble("tl", 0);
					e.odo = o.optDouble("odo", 0);
					e.full = o.optBoolean("f", true);
					r.add(e);
				}
			} catch (Throwable ignore) {
			}
			r.sort((x, y) -> Long.compare(x.at, y.at));
			return r;
		}

		static void save(Context ctx, java.util.List<E> es) {
			try {
				org.json.JSONArray ja = new org.json.JSONArray();
				for (E e : es) {
					org.json.JSONObject o = new org.json.JSONObject();
					o.put("at", e.at).put("l", e.l).put("tl", e.tl).put("odo", e.odo).put("f", e.full);
					ja.put(o);
				}
				ctx.getSharedPreferences(TAG, Context.MODE_PRIVATE).edit().putString("log", ja.toString()).apply();
			} catch (Throwable ignore) {
			}
		}

		/** Her dolum için tüketim (L/100 km); hesaplanamıyorsa NaN. [son, ortalama] da döner. */
		static double[] cons(java.util.List<E> es, double[] per) {
			double sumL = 0, sumKm = 0, last = Double.NaN;
			int prev = -1;
			for (int i = 0; i < es.size(); i++) {
				per[i] = Double.NaN;
				E e = es.get(i);
				if (!e.full) continue;
				if ((prev >= 0) && (e.odo > 0) && (es.get(prev).odo > 0)) {
					double km = e.odo - es.get(prev).odo;
					double l = 0;
					for (int k = prev + 1; k <= i; k++) l += es.get(k).l;
					if ((km > 20) && (l > 0)) {
						per[i] = l / km * 100;
						last = per[i];
						sumL += l;
						sumKm += km;
					}
				}
				prev = i;
			}
			return new double[]{last, (sumKm > 0) ? sumL / sumKm * 100 : Double.NaN};
		}

		static void show(MainActivityDelegate a) {
			if (taskWinOpen(a, 12)) return;
			host = null;
			build(a);
		}

		static void showIn(MainActivityDelegate a, FrameLayout h) {
			host = h;
			hostAct = new java.lang.ref.WeakReference<>(a);
			build(a);
		}

		static void rebuildIn() {
			MainActivityDelegate a = (hostAct == null) ? null : hostAct.get();
			if ((a != null) && (host != null) && host.isAttachedToWindow()) build(a);
		}

		static boolean hide(MainActivityDelegate a) {
			View c = a.findViewById(android.R.id.content);
			if (!(c instanceof FrameLayout fl)) return false;
			View v = fl.findViewWithTag(TAG);
			if (v == null) return false;
			if ((host != null) && (v.getParent() == host)) taskWinClose(12);
			else if (v.getParent() instanceof ViewGroup g) g.removeView(v);
			return true;
		}

		private static String tl(double v) {
			return "₺" + String.format(TR, (v >= 1000) ? "%,.0f" : "%.2f", v);
		}

		static TextView stat(Context ctx, float d, String big, String small) {
			TextView t = new TextView(ctx);
			var sb = new android.text.SpannableStringBuilder(big + "\n" + small);
			sb.setSpan(new android.text.style.RelativeSizeSpan(0.6f), big.length(), sb.length(), 0);
			sb.setSpan(new android.text.style.ForegroundColorSpan(TEXT_DIM), big.length(), sb.length(), 0);
			t.setText(sb);
			t.setTextSize(22);
			t.setTypeface(Typeface.DEFAULT_BOLD);
			t.setTextColor(TEXT);
			t.setGravity(Gravity.CENTER);
			t.setPadding((int) (6 * d), (int) (10 * d), (int) (6 * d), (int) (10 * d));
			t.setBackground(MsgScreen.card(d, false));
			return t;
		}

		private static android.widget.EditText field(Context ctx, float d, String hint) {
			android.widget.EditText e = new android.widget.EditText(ctx);
			e.setHint(hint);
			micify(e);
			e.setHintTextColor(TEXT_DIM);
			e.setTextColor(TEXT);
			e.setTextSize(20);
			e.setSingleLine(true);
			e.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
			e.setPadding((int) (14 * d), 0, (int) (14 * d), 0);
			e.setBackground(MsgScreen.card(d, false));
			return e;
		}

		private static double num(android.widget.EditText e) {
			try {
				return Double.parseDouble(e.getText().toString().trim().replace(" ", "").replace(",", "."));
			} catch (Throwable ex) {
				return 0;
			}
		}

		// ---- Bakım: yağ değişimi (km), muayene / sigorta / kasko (tarih) ----
		static final String[][] BAKIM = {{"yag", "Yağ değişimi"}, {"muayene", "Muayene"}, {"sigorta", "Trafik sigortası"}, {"kasko", "Kasko"}};

		/** {metin, aciliyet 0 iyi / 1 yaklaşıyor / 2 geçti / -1 ayarlanmadı} */
		static Object[] bakimState(Context ctx, String k) {
			SharedPreferences p = ctx.getSharedPreferences(TAG, Context.MODE_PRIVATE);
			if ("yag".equals(k)) {
				if (!p.contains("yag_odo")) return new Object[]{"Değiştirince \"Yapıldı\"ya basın", -1};
				double left = Double.longBitsToDouble(p.getLong("yag_odo", 0)) + p.getInt("yag_km", 10000) - Extra.odoKm;
				long days = 365 - (System.currentTimeMillis() - p.getLong("yag_at", 0)) / 86400000L;
				if ((left <= 0) || (days <= 0)) return new Object[]{"Zamanı geldi", 2};
				return new Object[]{String.format(TR, "%,.0f km kaldı", left), (left < 500) || (days < 15) ? 1 : 0};
			}
			long due = p.getLong(k + "_due", 0);
			if (due == 0) return new Object[]{"Tarihi girin", -1};
			long days = (long) Math.ceil((due - System.currentTimeMillis()) / 86400000.0);
			if (days < 0) return new Object[]{"Süresi geçti!", 2};
			if (days == 0) return new Object[]{"Bugün son gün", 2};
			return new Object[]{days + " gün kaldı · " + new java.text.SimpleDateFormat("d MMM yyyy", TR).format(new java.util.Date(due)),
					(days <= 15) ? 1 : 0};
		}

		/** En acil bakım uyarısı (yoksa boş). */
		static String bakimWarn(Context ctx) {
			String best = "";
			int bl = 0;
			for (String[] b : BAKIM) {
				Object[] s = bakimState(ctx, b[0]);
				int lv = (Integer) s[1];
				if (lv > bl) {
					bl = lv;
					best = b[1] + ": " + s[0];
				}
			}
			return best;
		}

		private static void bakimSection(MainActivityDelegate a, Context ctx, float d, LinearLayout col) {
			TextView hh = new TextView(ctx);
			hh.setText("Bakım hatırlatıcı");
			hh.setTextColor(TEXT_DIM);
			hh.setTextSize(14);
			hh.setPadding((int) (4 * d), (int) (16 * d), 0, (int) (2 * d));
			col.addView(hh);
			SharedPreferences p = ctx.getSharedPreferences(TAG, Context.MODE_PRIVATE);
			for (String[] b : BAKIM) {
				String k = b[0];
				Object[] st = bakimState(ctx, k);
				int lv = (Integer) st[1];
				LinearLayout r = new LinearLayout(ctx);
				r.setGravity(Gravity.CENTER_VERTICAL);
				r.setPadding((int) (14 * d), (int) (8 * d), (int) (8 * d), (int) (8 * d));
				GradientDrawable g = MsgScreen.card(d, false);
				if (lv == 2) g.setStroke((int) (2 * d), 0xFFE24B4A);
				else if (lv == 1) g.setStroke((int) (2 * d), AMBER);
				r.setBackground(g);
				LinearLayout tx = new LinearLayout(ctx);
				tx.setOrientation(LinearLayout.VERTICAL);
				TextView t1 = new TextView(ctx);
				t1.setText(b[1]);
				t1.setTextSize(17);
				t1.setTypeface(Typeface.DEFAULT_BOLD);
				t1.setTextColor(TEXT);
				TextView t2 = new TextView(ctx);
				t2.setText((String) st[0]);
				t2.setTextSize(14);
				t2.setTextColor((lv == 2) ? 0xFFFF6B6B : (lv == 1) ? AMBER : TEXT_DIM);
				tx.addView(t1);
				tx.addView(t2);
				r.addView(tx, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
				if ("yag".equals(k)) {
					android.widget.EditText km = field(ctx, d, "Her … km");
					km.setText(String.valueOf(p.getInt("yag_km", 10000)));
					km.setTextSize(16);
					km.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
					r.addView(km, new LinearLayout.LayoutParams((int) (96 * d), (int) (46 * d)));
					TextView done = smallBtn(ctx, d, "Yapıldı", v -> {
						int iv = (int) num(km);
						p.edit().putLong("yag_odo", Double.doubleToRawLongBits(Extra.odoKm)).putLong("yag_at", System.currentTimeMillis())
								.putInt("yag_km", (iv >= 1000) ? iv : 10000).apply();
						SeyirMap.speak("Yağ değişimi kaydedildi");
						build(a);
					});
					var dl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, (int) (46 * d));
					dl.leftMargin = (int) (6 * d);
					r.addView(done, dl);
				} else {
					android.widget.EditText dt = field(ctx, d, "gg.aa.yyyy");
					long due = p.getLong(k + "_due", 0);
					if (due > 0) dt.setText(new java.text.SimpleDateFormat("dd.MM.yyyy", TR).format(new java.util.Date(due)));
					dt.setTextSize(16);
					dt.setInputType(android.text.InputType.TYPE_CLASS_DATETIME | android.text.InputType.TYPE_DATETIME_VARIATION_DATE);
					r.addView(dt, new LinearLayout.LayoutParams((int) (132 * d), (int) (46 * d)));
					TextView sv = smallBtn(ctx, d, "Kaydet", v -> {
						try {
							java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("d.M.yyyy", TR);
							f.setLenient(false);
							String s = dt.getText().toString().trim().replace('/', '.').replace('-', '.').replace(' ', '.');
							java.util.Date dd = f.parse(s);
							if (dd == null) throw new Exception();
							p.edit().putLong(k + "_due", dd.getTime() + 23 * 3600000L).apply();
							SeyirMap.speak(b[1] + " tarihi kaydedildi");
							build(a);
						} catch (Throwable ex) {
							Toast.makeText(ctx, "Tarihi gün.ay.yıl olarak yazın (ör. 15.03.2027)", Toast.LENGTH_SHORT).show();
						}
					});
					var sl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, (int) (46 * d));
					sl.leftMargin = (int) (6 * d);
					r.addView(sv, sl);
				}
				var rl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
				rl.topMargin = (int) (8 * d);
				col.addView(r, rl);
			}
		}

		static TextView smallBtn(Context ctx, float d, String t, View.OnClickListener l) {
			TextView b = new TextView(ctx);
			b.setText(t);
			b.setTextSize(15);
			b.setTypeface(Typeface.DEFAULT_BOLD);
			b.setTextColor(0xFF111214);
			b.setGravity(Gravity.CENTER);
			b.setPadding((int) (14 * d), 0, (int) (14 * d), 0);
			GradientDrawable g = new GradientDrawable();
			g.setCornerRadius(23 * d);
			g.setColor(AMBER);
			b.setBackground(g);
			b.setOnClickListener(l);
			return b;
		}

		/** Günde bir kez: yaklaşan / geçen bakımı sesle söyle. */
		static void bakimRemind(MainActivityDelegate a) {
			Context ctx = a.getContext();
			SharedPreferences p = ctx.getSharedPreferences(TAG, Context.MODE_PRIVATE);
			String day = Extra.today();
			if (day.equals(p.getString("warn_day", ""))) return;
			String w = bakimWarn(ctx);
			if (w.isEmpty()) return;
			p.edit().putString("warn_day", day).apply();
			say(a, "Hatırlatma. " + w);
		}

		static void build(MainActivityDelegate a) {
			if ((host != null) && !host.isAttachedToWindow()) host = null;
			View cv = a.findViewById(android.R.id.content);
			FrameLayout fl = (host != null) ? host : ((cv instanceof FrameLayout f) ? f : null);
			if (fl == null) return;
			View old = fl.findViewWithTag(TAG);
			if ((old != null) && (old.getParent() instanceof ViewGroup og)) og.removeView(old);
			Context ctx = fl.getContext();
			float d = ctx.getResources().getDisplayMetrics().density;
			boolean win = (fl == host);
			int[] tc = THEME_COLORS[themeId];
			java.util.List<E> es = load(ctx);
			double[] per = new double[es.size()];
			double[] cs = cons(es, per);
			double month = 0;
			java.util.Calendar now = java.util.Calendar.getInstance();
			java.util.Calendar k = java.util.Calendar.getInstance();
			for (E e : es) {
				k.setTimeInMillis(e.at);
				if ((k.get(java.util.Calendar.YEAR) == now.get(java.util.Calendar.YEAR))
						&& (k.get(java.util.Calendar.MONTH) == now.get(java.util.Calendar.MONTH))) month += e.tl;
			}

			LinearLayout root = new LinearLayout(ctx);
			root.setTag(TAG);
			root.setOrientation(LinearLayout.VERTICAL);
			root.setClickable(true);
			if (!win) {
				root.setBackgroundColor(tc[0] | 0xFF000000);
				root.setElevation(24 * d);
				int p = (int) (14 * d);
				root.setPadding(p, p, p, p);
				LinearLayout head = new LinearLayout(ctx);
				head.setGravity(Gravity.CENTER_VERTICAL);
				head.addView(Dock.circle(ctx, d, IC_BACK, 48, 0xFFFF6B6B, tc[1], 0xFFE24B4A, 1, v -> hide(a)));
				TextView t = new TextView(ctx);
				t.setText("Araç defteri");
				t.setTextSize(24);
				t.setTypeface(Typeface.DEFAULT_BOLD);
				t.setTextColor(TEXT);
				t.setPadding((int) (14 * d), 0, 0, 0);
				head.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
				root.addView(head);
			}
			android.widget.ScrollView sv = new android.widget.ScrollView(ctx);
			sv.setVerticalScrollBarEnabled(false);
			LinearLayout col = new LinearLayout(ctx);
			col.setOrientation(LinearLayout.VERTICAL);
			col.setPadding(0, win ? 0 : (int) (10 * d), 0, (int) (10 * d));
			sv.addView(col);
			root.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

			// Özet
			LinearLayout sr = new LinearLayout(ctx);
			String[][] st = {
					{Double.isNaN(cs[0]) ? "—" : String.format(TR, "%.1f", cs[0]), "Son · L/100 km"},
					{Double.isNaN(cs[1]) ? "—" : String.format(TR, "%.1f", cs[1]), "Ortalama · L/100 km"},
					{tl(month), "Bu ay"}};
			for (int i = 0; i < st.length; i++) {
				var lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
				if (i > 0) lp.leftMargin = (int) (8 * d);
				sr.addView(stat(ctx, d, st[i][0], st[i][1]), lp);
			}
			col.addView(sr);

			// Yeni dolum
			LinearLayout fr = new LinearLayout(ctx);
			fr.setGravity(Gravity.CENTER_VERTICAL);
			fr.setPadding(0, (int) (10 * d), 0, 0);
			android.widget.EditText eL = field(ctx, d, "Litre");
			android.widget.EditText eT = field(ctx, d, "Tutar ₺");
			int fh = (int) (56 * d);
			fr.addView(eL, new LinearLayout.LayoutParams(0, fh, 1f));
			var tlp = new LinearLayout.LayoutParams(0, fh, 1f);
			tlp.leftMargin = (int) (8 * d);
			fr.addView(eT, tlp);
			TextView fu = new TextView(ctx);
			fu.setTextSize(15);
			fu.setTypeface(Typeface.DEFAULT_BOLD);
			fu.setGravity(Gravity.CENTER);
			fu.setPadding((int) (12 * d), 0, (int) (12 * d), 0);
			Runnable paintFull = () -> {
				fu.setText(full ? "✓ Depo dolu" : "Yarım");
				fu.setTextColor(full ? 0xFF111214 : TEXT);
				var g = MsgScreen.card(d, full);
				if (full) g.setColor(AMBER);
				fu.setBackground(g);
			};
			paintFull.run();
			fu.setOnClickListener(v -> {
				full = !full;
				paintFull.run();
			});
			var fup = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, fh);
			fup.leftMargin = (int) (8 * d);
			fr.addView(fu, fup);
			col.addView(fr);

			TextView price = new TextView(ctx);
			price.setTextColor(TEXT_DIM);
			price.setTextSize(14);
			price.setPadding((int) (4 * d), (int) (6 * d), 0, 0);
			Runnable upd = () -> {
				double l = num(eL), t = num(eT);
				price.setText(((l > 0) && (t > 0)) ? ("Litresi " + tl(t / l)) : "Pompa fişindeki litre ve tutarı girin");
			};
			upd.run();
			android.text.TextWatcher tw = new android.text.TextWatcher() {
				public void beforeTextChanged(CharSequence s, int a1, int b, int c) {
				}

				public void onTextChanged(CharSequence s, int a1, int b, int c) {
				}

				public void afterTextChanged(android.text.Editable s) {
					upd.run();
				}
			};
			eL.addTextChangedListener(tw);
			eT.addTextChangedListener(tw);
			col.addView(price);

			LinearLayout br = new LinearLayout(ctx);
			br.setPadding(0, (int) (10 * d), 0, 0);
			TextView sb = new TextView(ctx);
			sb.setText("Kaydet");
			sb.setTextSize(18);
			sb.setTypeface(Typeface.DEFAULT_BOLD);
			sb.setTextColor(0xFF111214);
			sb.setGravity(Gravity.CENTER);
			var sg = new GradientDrawable();
			sg.setCornerRadius(28 * d);
			sg.setColor(AMBER);
			sb.setBackground(sg);
			sb.setOnClickListener(v -> {
				double l = num(eL), t = num(eT);
				if ((l <= 0) || (t <= 0) || (l > 300)) {
					Toast.makeText(ctx, "Litre ve tutarı girin", Toast.LENGTH_SHORT).show();
					return;
				}
				E e = new E();
				e.at = System.currentTimeMillis();
				e.l = l;
				e.tl = t;
				e.odo = Extra.odoKm;
				e.full = full;
				java.util.List<E> all = load(ctx);
				all.add(e);
				save(ctx, all);
				try {
					((android.view.inputmethod.InputMethodManager) ctx.getSystemService(Context.INPUT_METHOD_SERVICE))
							.hideSoftInputFromWindow(v.getWindowToken(), 0);
				} catch (Throwable ignore) {
				}
				SeyirMap.speak("Yakıt kaydedildi");
				build(a);
			});
			br.addView(sb, new LinearLayout.LayoutParams(0, (int) (56 * d), 1f));
			TextView nb = new TextView(ctx);
			nb.setText("Yakındaki benzinlikler");
			nb.setTextSize(16);
			nb.setTypeface(Typeface.DEFAULT_BOLD);
			nb.setTextColor(TEXT);
			nb.setGravity(Gravity.CENTER);
			nb.setBackground(MsgScreen.card(d, false));
			nb.setOnClickListener(v -> {
				hide(a);
				openFuelStatic(a);
			});
			var nbl = new LinearLayout.LayoutParams(0, (int) (56 * d), 1f);
			nbl.leftMargin = (int) (8 * d);
			br.addView(nb, nbl);
			col.addView(br);

			bakimSection(a, ctx, d, col);
			Trips.section(ctx, d, col);

			// Geçmiş
			TextView hh = new TextView(ctx);
			hh.setText(es.isEmpty() ? "Henüz kayıt yok. Tüketim, iki \"depo dolu\" kaydı arasında GPS ile ölçülen yoldan hesaplanır."
					: String.format(TR, "Dolumlar · GPS sayaç %,.0f km", Extra.odoKm));
			hh.setTextColor(TEXT_DIM);
			hh.setTextSize(14);
			hh.setPadding((int) (4 * d), (int) (16 * d), 0, (int) (6 * d));
			col.addView(hh);
			java.text.SimpleDateFormat df = new java.text.SimpleDateFormat("d MMM HH:mm", TR);
			for (int i = es.size() - 1; i >= 0; i--) {
				E e = es.get(i);
				LinearLayout r = new LinearLayout(ctx);
				r.setGravity(Gravity.CENTER_VERTICAL);
				r.setPadding((int) (14 * d), (int) (10 * d), (int) (14 * d), (int) (10 * d));
				r.setBackground(MsgScreen.card(d, false));
				LinearLayout tx = new LinearLayout(ctx);
				tx.setOrientation(LinearLayout.VERTICAL);
				TextView a1 = new TextView(ctx);
				a1.setText(String.format(TR, "%.1f L · %s", e.l, tl(e.tl)));
				a1.setTextSize(18);
				a1.setTypeface(Typeface.DEFAULT_BOLD);
				a1.setTextColor(TEXT);
				TextView a2 = new TextView(ctx);
				a2.setText(df.format(new java.util.Date(e.at)) + " · litresi " + tl(e.tl / e.l) + (e.full ? "" : " · yarım"));
				a2.setTextSize(14);
				a2.setTextColor(TEXT_DIM);
				tx.addView(a1);
				tx.addView(a2);
				r.addView(tx, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
				TextView c = new TextView(ctx);
				c.setText(Double.isNaN(per[i]) ? "" : String.format(TR, "%.1f\nL/100", per[i]));
				c.setTextSize(16);
				c.setTypeface(Typeface.DEFAULT_BOLD);
				c.setTextColor(AMBER);
				c.setGravity(Gravity.CENTER);
				r.addView(c);
				final long at = e.at;
				r.setOnLongClickListener(v -> {
					long t = System.currentTimeMillis();
					if (t - delAsk > 4000) {
						delAsk = t;
						Toast.makeText(ctx, "Silmek için tekrar basılı tutun", Toast.LENGTH_SHORT).show();
						return true;
					}
					delAsk = 0;
					java.util.List<E> all = load(ctx);
					all.removeIf(x -> x.at == at);
					save(ctx, all);
					build(a);
					return true;
				});
				var rl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
				rl.topMargin = (int) (8 * d);
				col.addView(r, rl);
			}
			fl.addView(root, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
			MsgScreen.imeAware(root, null);
		}
	}

	// ---- Telefon: favori kişiler (büyük kartlar), son aramalar, kişiler, tuş takımı, sesle arama ----
	static final class Phone {
		private static final String TAG = "seyir_phone";
		private static final String PREFS = "seyir_phone";
		static final String[] PERMS = {android.Manifest.permission.READ_CONTACTS,
				android.Manifest.permission.READ_CALL_LOG, android.Manifest.permission.CALL_PHONE,
				android.Manifest.permission.SEND_SMS, android.Manifest.permission.READ_SMS};

		static View avatarView(Context ctx, float d, String name, String photo, int sizeDp) {
			return avatar(ctx, d, name, photo, sizeDp);
		}

		static String agoText(long t) {
			return ago(t);
		}
		private static final int M_HOME = 0, M_CONTACTS = 1, M_KEYPAD = 2;
		private static final int[] AV_COLORS = {0xFFF2B227, 0xFF5DCAA5, 0xFF85B7EB, 0xFFF0997B, 0xFFED93B1,
				0xFFAFA9EC, 0xFF97C459, 0xFFFAC775};

		static final class C {
			String name, number, photo;
			boolean starred;
		}

		private static java.util.List<C> contacts;
		private static long contactsAt;
		static FrameLayout host; // Görev çubuğu penceresi (null: tam ekran)
		private static int hostMode;
		private static java.lang.ref.WeakReference<MainActivityDelegate> hostAct;

		static void showIn(MainActivityDelegate a, FrameLayout h) {
			host = h;
			hostAct = new java.lang.ref.WeakReference<>(a);
			ensurePerms(a, () -> build(a, M_HOME));
		}

		static void rebuildIn() {
			MainActivityDelegate a = (hostAct == null) ? null : hostAct.get();
			if ((a != null) && (host != null) && host.isAttachedToWindow()) build(a, hostMode);
		}

		static void show(MainActivityDelegate a) {
			if (taskWinOpen(a, 14)) return;
			ensurePerms(a, () -> build(a, M_HOME));
		}

		static boolean hide(MainActivityDelegate a) {
			FrameLayout fl = content(a);
			View v = (fl == null) ? null : fl.findViewWithTag(TAG);
			if (v == null) return false;
			boolean win = (host != null) && (v.getParent() == host);
			// Kişiler / tuş takımından önce ana telefon ekranına
			if (!Integer.valueOf(M_HOME).equals(v.getTag(R.id.home_fragment))) build(a, M_HOME);
			else if (win) taskWinClose(14);
			else fl.removeView(v);
			return true;
		}

		private static FrameLayout content(MainActivityDelegate a) {
			View c = a.findViewById(android.R.id.content);
			return (c instanceof FrameLayout f) ? f : null;
		}

		static boolean granted(Context ctx) {
			for (String p : PERMS)
				if (ctx.checkSelfPermission(p) != android.content.pm.PackageManager.PERMISSION_GRANTED) return false;
			return true;
		}

		/** İzinler: varsa hemen; Shizuku hazırsa sormadan verir; telefondaysa sorar; araçtaysa yol gösterir. */
		static void ensurePerms(MainActivityDelegate a, Runnable then) {
			Context ctx = a.getContext();
			if (granted(ctx)) {
				then.run();
				return;
			}
			if (seyirShizukuReady()) {
				new Thread(() -> {
					for (String p : PERMS) seyirShell("pm grant " + ctx.getPackageName() + " " + p);
					MAPS_H.post(() -> {
						if (granted(ctx)) then.run();
						else Toast.makeText(ctx, "Telefon izinleri verilemedi. Telefonda Ayarlar > Seyir izinleri",
								Toast.LENGTH_LONG).show();
					});
				}, "SeyirPhonePerm").start();
				return;
			}
			if (!a.isCarActivity()) {
				try {
					Object o = a.getAppActivity();
					if (o instanceof android.app.Activity act) {
						act.requestPermissions(PERMS, 91);
						Toast.makeText(ctx, "İzin verdikten sonra Telefon'u yeniden açın", Toast.LENGTH_LONG).show();
						return;
					}
				} catch (Throwable ignore) {
				}
			}
			Toast.makeText(ctx, "Telefonda Seyir'i açıp Ayarlar > Seyir izinleri'nden \"Telefon ve kişiler\" izni verin",
					Toast.LENGTH_LONG).show();
		}

		// ---------------- Veriler ----------------

		/** Rehberdeki numaralı kişiler (ada göre sıralı). Arka planda çağrılmalı. */
		static java.util.List<C> loadContacts(Context ctx) {
			if ((contacts != null) && (SystemClock.uptimeMillis() - contactsAt < 120000)) return contacts;
			java.util.List<C> l = new java.util.ArrayList<>();
			java.util.Set<String> seen = new java.util.HashSet<>();
			try (android.database.Cursor c = ctx.getContentResolver().query(
					android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
					new String[]{android.provider.ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
							android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER,
							android.provider.ContactsContract.CommonDataKinds.Phone.STARRED,
							android.provider.ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI},
					null, null, null)) {
				while ((c != null) && c.moveToNext()) {
					C x = new C();
					x.name = c.getString(0);
					x.number = c.getString(1);
					x.starred = c.getInt(2) != 0;
					x.photo = c.getString(3);
					if ((x.name == null) || (x.number == null)) continue;
					if (!seen.add(x.name + "|" + digits(x.number))) continue;
					l.add(x);
				}
			} catch (Throwable ex) {
				me.aap.utils.log.Log.e(ex, "Seyir rehber");
			}
			java.text.Collator col = java.text.Collator.getInstance(TR);
			l.sort((p, q) -> col.compare(p.name, q.name));
			contacts = l;
			contactsAt = SystemClock.uptimeMillis();
			return l;
		}

		static String digits(String n) {
			String s = (n == null) ? "" : n.replaceAll("[^0-9+]", "");
			if (s.startsWith("+90")) s = "0" + s.substring(3);
			return s;
		}

		/** Son aramalar: {ad, numara, tür, zaman}. Arka planda çağrılmalı. */
		static java.util.List<String[]> recents(Context ctx, int max) {
			java.util.List<String[]> l = new java.util.ArrayList<>();
			java.util.Set<String> seen = new java.util.HashSet<>();
			try (android.database.Cursor c = ctx.getContentResolver().query(android.provider.CallLog.Calls.CONTENT_URI,
					new String[]{android.provider.CallLog.Calls.CACHED_NAME, android.provider.CallLog.Calls.NUMBER,
							android.provider.CallLog.Calls.TYPE, android.provider.CallLog.Calls.DATE},
					null, null, android.provider.CallLog.Calls.DATE + " DESC")) {
				while ((c != null) && c.moveToNext() && (l.size() < max)) {
					String num = c.getString(1);
					if ((num == null) || num.isEmpty() || !seen.add(digits(num))) continue;
					String name = c.getString(0);
					l.add(new String[]{(name == null || name.isEmpty()) ? num : name, num,
							String.valueOf(c.getInt(2)), String.valueOf(c.getLong(3))});
				}
			} catch (Throwable ex) {
				me.aap.utils.log.Log.e(ex, "Seyir arama kaydı");
			}
			return l;
		}

		/** Seyir favorileri: {ad, numara}. İlk açılışta rehberdeki yıldızlı kişilerle dolar. */
		static java.util.List<String[]> favs(Context ctx) {
			SharedPreferences p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
			java.util.List<String[]> l = new java.util.ArrayList<>();
			if (!p.contains("fav")) {
				for (C c : loadContacts(ctx)) if (c.starred && (l.size() < 7)) l.add(new String[]{c.name, c.number});
				saveFavs(ctx, l);
				return l;
			}
			for (String line : p.getString("fav", "").split("\n")) {
				String[] t = line.split("\t", 2);
				if ((t.length == 2) && !t[1].isEmpty()) l.add(t);
			}
			return l;
		}

		static void saveFavs(Context ctx, java.util.List<String[]> l) {
			StringBuilder b = new StringBuilder();
			for (String[] f : l) {
				if (b.length() > 0) b.append('\n');
				b.append(f[0].replace('\t', ' ').replace('\n', ' ')).append('\t').append(f[1]);
			}
			ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("fav", b.toString()).apply();
		}

		static boolean isFav(Context ctx, String number) {
			String d = digits(number);
			for (String[] f : favs(ctx)) if (digits(f[1]).equals(d)) return true;
			return false;
		}

		static void toggleFav(Context ctx, String name, String number) {
			java.util.List<String[]> l = favs(ctx);
			String d = digits(number);
			boolean removed = l.removeIf(f -> digits(f[1]).equals(d));
			if (!removed) l.add(new String[]{name, number});
			saveFavs(ctx, l);
			Toast.makeText(ctx, removed ? name + " favorilerden çıkarıldı" : name + " favorilere eklendi",
					Toast.LENGTH_SHORT).show();
		}

		/** Arar: görüşme Android Auto'nun / telefonun kendi arama ekranında. */
		static void call(Context ctx, String name, String number) {
			if ((number == null) || number.trim().isEmpty()) return;
			android.net.Uri u = android.net.Uri.fromParts("tel", number.trim(), null);
			try {
				var tm = (android.telecom.TelecomManager) ctx.getSystemService(Context.TELECOM_SERVICE);
				tm.placeCall(u, new android.os.Bundle());
			} catch (Throwable ex) {
				try {
					ctx.startActivity(new Intent(Intent.ACTION_CALL, u).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
				} catch (Throwable ex2) {
					ctx.startActivity(new Intent(Intent.ACTION_DIAL, u).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
				}
			}
			Toast.makeText(ctx, "Aranıyor: " + ((name == null || name.isEmpty()) ? number : name),
					Toast.LENGTH_SHORT).show();
		}

		/** Sesli komuttaki ada en uyan kişi (favoriler önce). Arka planda da çağrılabilir. */
		static String[] find(Context ctx, String q) {
			String nq = norm(q);
			if (nq.isEmpty()) return null;
			// Türkçe ekler: "ahmeti", "annemi", "ayseyi" → kökü de dene
			String[] tries = {nq, nq.replaceAll("(yi|yu|yı|i|u|ı|ü|ye|ya|e|a)$", "")};
			for (String t : tries) {
				if (t.length() < 2) continue;
				for (String[] f : favs(ctx)) if (norm(f[0]).equals(t)) return f;
				for (C c : loadContacts(ctx)) if (norm(c.name).equals(t)) return new String[]{c.name, c.number};
			}
			for (String t : tries) {
				if (t.length() < 2) continue;
				for (String[] f : favs(ctx)) if (norm(f[0]).startsWith(t + " ") || norm(f[0]).startsWith(t))
					return f;
				for (C c : loadContacts(ctx)) {
					String n = norm(c.name);
					if (n.startsWith(t + " ") || n.equals(t) || n.startsWith(t)) return new String[]{c.name, c.number};
				}
			}
			return null;
		}

		// ---------------- Ekran ----------------

		private static void build(MainActivityDelegate a, int mode) {
			if ((host != null) && !host.isAttachedToWindow()) host = null;
			FrameLayout fl = (host != null) ? host : content(a);
			if (fl == null) return;
			hostMode = mode;
			View old = fl.findViewWithTag(TAG);
			if ((old != null) && (old.getParent() instanceof ViewGroup og)) og.removeView(old);
			Context ctx = fl.getContext();
			float d = ctx.getResources().getDisplayMetrics().density;
			boolean win = (fl == host);
			boolean portrait = win ? (fl.getWidth() < 560 * d) : (fl.getHeight() > fl.getWidth());
			int[] tc = THEME_COLORS[themeId];

			LinearLayout root = new LinearLayout(ctx);
			root.setTag(TAG);
			root.setTag(R.id.home_fragment, mode);
			root.setOrientation(portrait ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
			root.setBackgroundColor(tc[0] | 0xFF000000);
			root.setClickable(true);
			root.setElevation(24 * d);

			// Sürücü tarafı şerit: Geri · Ana sayfa ... Mikrofon
			LinearLayout rail = new LinearLayout(ctx);
			rail.setOrientation(portrait ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
			rail.setGravity(Gravity.CENTER);
			int rp = (int) (10 * d);
			rail.setPadding(rp, rp, rp, rp);
			GradientDrawable rb = new GradientDrawable();
			rb.setColor(tc[1]);
			rail.setBackground(rb);
			View bBack = Dock.circle(ctx, d, IC_BACK, 48, 0xFFFF6B6B, tc[1], 0xFFE24B4A, 1, v -> {
				if (!hide(a)) fl.removeView(root);
			});
			View bHome = Dock.circle(ctx, d, IC_HOME, 48, 0xFFFFFFFF, tc[1], tc[2], 1, v -> {
				fl.removeView(root);
				Dock.home(a);
			});
			View bMic = Dock.circle(ctx, d, IC_MIC, 48, 0xFF111214, AMBER, AMBER, 1, v -> SeyirAi.voice(a));
			rail.addView(bBack);
			View sp1 = new View(ctx);
			rail.addView(sp1, portrait ? new LinearLayout.LayoutParams((int) (10 * d), 1)
					: new LinearLayout.LayoutParams(1, (int) (10 * d)));
			rail.addView(bHome);
			rail.addView(new View(ctx), portrait ? new LinearLayout.LayoutParams(0, 1, 1f)
					: new LinearLayout.LayoutParams(1, 0, 1f));
			rail.addView(bMic);

			LinearLayout main = new LinearLayout(ctx);
			main.setOrientation(LinearLayout.VERTICAL);
			int p14 = (int) (14 * d);
			main.setPadding(p14, p14, p14, p14);

			// Başlık + bölüm düğmeleri
			LinearLayout head = new LinearLayout(ctx);
			head.setOrientation(LinearLayout.HORIZONTAL);
			head.setGravity(Gravity.CENTER_VERTICAL);
			TextView title = new TextView(ctx);
			title.setText(mode == M_CONTACTS ? "Kişiler" : (mode == M_KEYPAD) ? "Tuş takımı" : "Telefon");
			title.setTextSize(22);
			title.setTypeface(Typeface.DEFAULT_BOLD);
			title.setTextColor(TEXT);
			title.setSingleLine(true);
			// Telefonda (dar ekran) başlık yok: düğmeler sığsın, seçili düğme bölümü zaten gösteriyor
			if (portrait) title.setVisibility(View.GONE);
			head.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, portrait ? 0f : 1f));
			head.addView(chip(ctx, d, "Favoriler", mode == M_HOME, v -> build(a, M_HOME)));
			head.addView(chip(ctx, d, "Kişiler", mode == M_CONTACTS, v -> build(a, M_CONTACTS)));
			head.addView(chip(ctx, d, "Tuş takımı", mode == M_KEYPAD, v -> build(a, M_KEYPAD)));
			main.addView(head);

			FrameLayout body = new FrameLayout(ctx);
			var blp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
			blp.topMargin = (int) (12 * d);
			main.addView(body, blp);

			if (portrait) {
				root.addView(main, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
				root.addView(rail, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
						ViewGroup.LayoutParams.WRAP_CONTENT));
			} else {
				root.addView(rail, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
						ViewGroup.LayoutParams.MATCH_PARENT));
				root.addView(main, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
			}
			fl.addView(root, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
					ViewGroup.LayoutParams.MATCH_PARENT));
			if (win) {
				// Pencerede: şerit yok (görev çubuğu var), zemin pencerenin kendisi
				rail.setVisibility(View.GONE);
				root.setBackgroundColor(0);
				root.setElevation(0);
				if (root.getChildCount() > 0) for (int ci = 0; ci < root.getChildCount(); ci++) {
					View ch = root.getChildAt(ci);
					if (ch != rail) ch.setPadding(0, 0, 0, 0);
				}
			}
			MsgScreen.imeAware(root, win ? null : rail);

			switch (mode) {
				case M_CONTACTS -> buildContacts(a, ctx, d, body);
				case M_KEYPAD -> buildKeypad(ctx, d, body, portrait);
				default -> buildHome(a, ctx, d, body, portrait);
			}
		}

		private static TextView chip(Context ctx, float d, String t, boolean on, View.OnClickListener l) {
			int[] tc = THEME_COLORS[themeId];
			TextView c = new TextView(ctx);
			c.setText(t);
			c.setTextSize(14);
			c.setTypeface(Typeface.DEFAULT_BOLD);
			c.setGravity(Gravity.CENTER);
			c.setSingleLine(true);
			c.setPadding((int) (14 * d), 0, (int) (14 * d), 0);
			GradientDrawable g = new GradientDrawable();
			g.setCornerRadius(20 * d);
			g.setColor(on ? AMBER : tc[1]);
			if (!on) g.setStroke((int) d, tc[2]);
			c.setBackground(g);
			c.setTextColor(on ? 0xFF111214 : TEXT);
			c.setOnClickListener(l);
			var lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, (int) (40 * d));
			lp.leftMargin = (int) (8 * d);
			c.setLayoutParams(lp);
			return c;
		}

		private static GradientDrawable card(float d) {
			int[] tc = THEME_COLORS[themeId];
			GradientDrawable g = new GradientDrawable();
			g.setCornerRadius(18 * d);
			g.setColor(tc[1]);
			g.setStroke((int) d, tc[2]);
			return g;
		}

		private static View pressable(View v) {
			v.setOnTouchListener((x, e) -> {
				int act = e.getActionMasked();
				if (act == MotionEvent.ACTION_DOWN) x.animate().scaleX(0.96f).scaleY(0.96f).setDuration(70).start();
				else if ((act == MotionEvent.ACTION_UP) || (act == MotionEvent.ACTION_CANCEL))
					x.animate().scaleX(1f).scaleY(1f).setDuration(120).start();
				return false;
			});
			return v;
		}

		/** Ad baş harflerinden renkli yuvarlak (fotoğraf varsa fotoğraf). */
		private static View avatar(Context ctx, float d, String name, String photo, int sizeDp) {
			FrameLayout f = new FrameLayout(ctx);
			int sz = (int) (sizeDp * d);
			GradientDrawable g = new GradientDrawable();
			g.setShape(GradientDrawable.OVAL);
			int col = AV_COLORS[Math.abs((name == null ? "" : name).hashCode()) % AV_COLORS.length];
			g.setColor(col);
			f.setBackground(g);
			TextView t = new TextView(ctx);
			t.setText(initials(name));
			t.setTextSize(sizeDp * 0.36f);
			t.setTypeface(Typeface.DEFAULT_BOLD);
			t.setTextColor(0xFF1B1406);
			t.setGravity(Gravity.CENTER);
			f.addView(t, new FrameLayout.LayoutParams(sz, sz));
			if ((photo != null) && !photo.isEmpty()) {
				ImageView iv = new ImageView(ctx);
				iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
				iv.setClipToOutline(true);
				iv.setOutlineProvider(new android.view.ViewOutlineProvider() {
					@Override
					public void getOutline(View v, android.graphics.Outline o) {
						o.setOval(0, 0, v.getWidth(), v.getHeight());
					}
				});
				f.addView(iv, new FrameLayout.LayoutParams(sz, sz));
				new Thread(() -> {
					try (var in = ctx.getContentResolver().openInputStream(android.net.Uri.parse(photo))) {
						android.graphics.Bitmap b = android.graphics.BitmapFactory.decodeStream(in);
						if (b != null) iv.post(() -> iv.setImageBitmap(b));
					} catch (Throwable ignore) {
					}
				}, "SeyirAvatar").start();
			}
			f.setLayoutParams(new LinearLayout.LayoutParams(sz, sz));
			return f;
		}

		private static String initials(String n) {
			if (n == null) return "?";
			String[] w = n.trim().split("\\s+");
			StringBuilder b = new StringBuilder();
			for (String x : w) {
				if (x.isEmpty()) continue;
				int cp = x.codePointAt(0);
				if (Character.isLetterOrDigit(cp)) b.appendCodePoint(cp);
				if (b.length() >= 2) break;
			}
			return b.length() == 0 ? "?" : b.toString().toUpperCase(TR);
		}

		private static String ago(long t) {
			long m = Math.max(0, (System.currentTimeMillis() - t) / 60000);
			if (m < 1) return "Az önce";
			if (m < 60) return m + " dk önce";
			if (m < 24 * 60) return (m / 60) + " saat önce";
			if (m < 48 * 60) return "Dün";
			return (m / (24 * 60)) + " gün önce";
		}

		// Favoriler: büyük kartlar (ilk kart: sesle ara, son kart: ekle) + altta son aramalar
		private static void buildHome(MainActivityDelegate a, Context ctx, float d, FrameLayout body, boolean portrait) {
			LinearLayout col = new LinearLayout(ctx);
			col.setOrientation(LinearLayout.VERTICAL);
			body.addView(col, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
					ViewGroup.LayoutParams.MATCH_PARENT));
			android.widget.GridLayout grid = new android.widget.GridLayout(ctx);
			int cols0 = portrait ? 3 : 4;
			grid.setColumnCount(cols0);
			col.addView(grid, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
			TextView rt = new TextView(ctx);
			rt.setText("Son aramalar");
			rt.setTextSize(14);
			rt.setTypeface(Typeface.DEFAULT_BOLD);
			rt.setTextColor(TEXT_DIM);
			rt.setPadding((int) (4 * d), (int) (12 * d), 0, (int) (6 * d));
			col.addView(rt);
			android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(ctx);
			hs.setHorizontalScrollBarEnabled(false);
			LinearLayout rec = new LinearLayout(ctx);
			rec.setOrientation(LinearLayout.HORIZONTAL);
			hs.addView(rec);
			col.addView(hs, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (int) (64 * d)));

			new Thread(() -> {
				java.util.List<String[]> fav = favs(ctx);
				java.util.List<String[]> rl = recents(ctx, 12);
				java.util.Map<String, String> photos = new java.util.HashMap<>();
				for (C c : loadContacts(ctx)) if (c.photo != null) photos.put(digits(c.number), c.photo);
				MAPS_H.post(() -> {
					if (!grid.isAttachedToWindow()) return;
					boolean shortWin = (host != null) && (host.getHeight() < 400 * d);
					int rows = shortWin ? 1 : (portrait && (host == null)) ? 3 : 2;
					int cols = shortWin ? Math.max(cols0, 4) : cols0;
					grid.setColumnCount(cols);
					favSmall = shortWin;
					int max = cols * rows - 2; // sesle ara + ekle
					java.util.List<View> tiles = new java.util.ArrayList<>();
					tiles.add(micTile(a, ctx, d));
					for (int i = 0; (i < fav.size()) && (i < max); i++) {
						String[] f = fav.get(i);
						tiles.add(favTile(ctx, d, f[0], f[1], photos.get(digits(f[1]))));
					}
					tiles.add(addTile(a, ctx, d));
					grid.post(() -> {
						int w = grid.getWidth(), h = grid.getHeight();
						int gap = (int) (8 * d);
						int tw = (w - gap * (cols - 1)) / cols, th = Math.max((int) ((shortWin ? 60 : 90) * d), (h - gap * (rows - 1)) / rows);
						for (int i = 0; i < tiles.size(); i++) {
							var lp = new android.widget.GridLayout.LayoutParams();
							lp.width = tw;
							lp.height = th;
							lp.setMargins(((i % cols) == 0) ? 0 : gap, (i < cols) ? 0 : gap, 0, 0);
							grid.addView(tiles.get(i), lp);
						}
					});
					if (rl.isEmpty()) {
						TextView e = new TextView(ctx);
						e.setText("Arama kaydı yok");
						e.setTextColor(TEXT_DIM);
						e.setTextSize(14);
						rec.addView(e);
					}
					for (String[] r : rl) rec.addView(recentChip(ctx, d, r));
				});
			}, "SeyirPhoneHome").start();
		}

		private static View micTile(MainActivityDelegate a, Context ctx, float d) {
			LinearLayout t = new LinearLayout(ctx);
			t.setOrientation(LinearLayout.VERTICAL);
			t.setGravity(Gravity.CENTER);
			GradientDrawable g = new GradientDrawable();
			g.setCornerRadius(18 * d);
			g.setColor((AMBER & 0x00FFFFFF) | 0x26000000);
			g.setStroke((int) (1.5f * d), AMBER);
			t.setBackground(g);
			ImageView m = new ImageView(ctx);
			m.setImageDrawable(new LineIcon(IC_MIC, 0xFF111214, (int) (2.4f * d)));
			int p = (int) ((favSmall ? 9 : 12) * d);
			m.setPadding(p, p, p, p);
			GradientDrawable mg = new GradientDrawable();
			mg.setShape(GradientDrawable.OVAL);
			mg.setColor(AMBER);
			m.setBackground(mg);
			int ms = (int) ((favSmall ? 40 : 54) * d);
			t.addView(m, new LinearLayout.LayoutParams(ms, ms));
			TextView l = new TextView(ctx);
			l.setText("Sesle ara");
			l.setTextSize(14);
			l.setTypeface(Typeface.DEFAULT_BOLD);
			l.setTextColor(TEXT);
			l.setPadding(0, (int) (6 * d), 0, 0);
			t.addView(l);
			t.setContentDescription("Sesle ara: kimi arayayım?");
			t.setOnClickListener(v -> SeyirAi.voice(a));
			return pressable(t);
		}

		private static boolean favSmall;

		private static View favTile(Context ctx, float d, String name, String number, String photo) {
			LinearLayout t = new LinearLayout(ctx);
			t.setOrientation(LinearLayout.VERTICAL);
			t.setGravity(Gravity.CENTER);
			t.setBackground(card(d));
			t.setPadding((int) (6 * d), (int) (4 * d), (int) (6 * d), (int) (4 * d));
			t.addView(avatar(ctx, d, name, photo, favSmall ? 40 : 54));
			TextView l = new TextView(ctx);
			l.setText(name);
			l.setTextSize(15);
			l.setTypeface(Typeface.DEFAULT_BOLD);
			l.setTextColor(TEXT);
			l.setSingleLine(true);
			l.setEllipsize(android.text.TextUtils.TruncateAt.END);
			l.setGravity(Gravity.CENTER);
			l.setPadding(0, (int) (6 * d), 0, 0);
			t.addView(l, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
					ViewGroup.LayoutParams.WRAP_CONTENT));
			t.setContentDescription(name + " ara");
			t.setOnClickListener(v -> call(ctx, name, number));
			t.setOnLongClickListener(v -> {
				toggleFav(ctx, name, number);
				return true;
			});
			return pressable(t);
		}

		private static View addTile(MainActivityDelegate a, Context ctx, float d) {
			LinearLayout t = new LinearLayout(ctx);
			t.setOrientation(LinearLayout.VERTICAL);
			t.setGravity(Gravity.CENTER);
			GradientDrawable g = new GradientDrawable();
			g.setCornerRadius(18 * d);
			g.setStroke((int) (1.5f * d), 0xFF55575F, 8 * d, 6 * d);
			t.setBackground(g);
			ImageView ic = new ImageView(ctx);
			ic.setImageDrawable(new LineIcon(IC_ADD, AMBER, (int) (2.4f * d)));
			t.addView(ic, new LinearLayout.LayoutParams((int) (34 * d), (int) (34 * d)));
			TextView l = new TextView(ctx);
			l.setText("Favori ekle");
			l.setTextSize(13);
			l.setTextColor(TEXT_DIM);
			l.setPadding(0, (int) (6 * d), 0, 0);
			t.addView(l);
			t.setOnClickListener(v -> {
				Toast.makeText(ctx, "Kişinin yanındaki yıldıza dokunarak favorilere ekleyin", Toast.LENGTH_SHORT).show();
				build(a, M_CONTACTS);
			});
			return pressable(t);
		}

		private static View recentChip(Context ctx, float d, String[] r) {
			LinearLayout c = new LinearLayout(ctx);
			c.setOrientation(LinearLayout.HORIZONTAL);
			c.setGravity(Gravity.CENTER_VERTICAL);
			c.setBackground(card(d));
			c.setPadding((int) (12 * d), 0, (int) (16 * d), 0);
			int type = 0;
			try {
				type = Integer.parseInt(r[2]);
			} catch (Exception ignore) {
			}
			boolean missed = (type == android.provider.CallLog.Calls.MISSED_TYPE)
					|| (type == android.provider.CallLog.Calls.REJECTED_TYPE);
			boolean out = type == android.provider.CallLog.Calls.OUTGOING_TYPE;
			TextView ic = new TextView(ctx);
			ic.setText(out ? "↗" : "↙");
			ic.setTextSize(18);
			ic.setTypeface(Typeface.DEFAULT_BOLD);
			ic.setTextColor(missed ? 0xFFF09595 : out ? 0xFF85B7EB : 0xFF5DCAA5);
			ic.setPadding(0, 0, (int) (8 * d), 0);
			c.addView(ic);
			LinearLayout tx = new LinearLayout(ctx);
			tx.setOrientation(LinearLayout.VERTICAL);
			TextView n = new TextView(ctx);
			n.setText(r[0]);
			n.setTextSize(15);
			n.setTypeface(Typeface.DEFAULT_BOLD);
			n.setTextColor(missed ? 0xFFF09595 : TEXT);
			n.setSingleLine(true);
			n.setMaxWidth((int) (150 * d));
			n.setEllipsize(android.text.TextUtils.TruncateAt.END);
			tx.addView(n);
			TextView s = new TextView(ctx);
			long t = 0;
			try {
				t = Long.parseLong(r[3]);
			} catch (Exception ignore) {
			}
			s.setText(missed ? "Cevapsız · " + ago(t) : ago(t));
			s.setTextSize(12);
			s.setTextColor(TEXT_DIM);
			tx.addView(s);
			c.addView(tx);
			var lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT);
			lp.rightMargin = (int) (8 * d);
			c.setLayoutParams(lp);
			c.setContentDescription(r[0] + " ara");
			c.setOnClickListener(v -> call(ctx, r[0], r[1]));
			return pressable(c);
		}

		// Kişiler: arama kutusu + liste (yıldız: favori, satır: ara)
		private static void buildContacts(MainActivityDelegate a, Context ctx, float d, FrameLayout body) {
			LinearLayout col = new LinearLayout(ctx);
			col.setOrientation(LinearLayout.VERTICAL);
			body.addView(col, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
					ViewGroup.LayoutParams.MATCH_PARENT));
			android.widget.EditText q = new android.widget.EditText(ctx);
			q.setHint("Kişi ara");
			micify(q);
			q.setHintTextColor(0xFF8A8B91);
			q.setTextColor(TEXT);
			q.setTextSize(16);
			q.setSingleLine(true);
			q.setPadding((int) (18 * d), 0, (int) (18 * d), 0);
			GradientDrawable qg = new GradientDrawable();
			qg.setCornerRadius(24 * d);
			qg.setColor(THEME_COLORS[themeId][1]);
			qg.setStroke((int) d, THEME_COLORS[themeId][2]);
			q.setBackground(qg);
			col.addView(q, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (int) (48 * d)));
			android.widget.ScrollView sv = new android.widget.ScrollView(ctx);
			sv.setVerticalScrollBarEnabled(false);
			LinearLayout lst = new LinearLayout(ctx);
			lst.setOrientation(LinearLayout.VERTICAL);
			lst.setPadding(0, (int) (6 * d), 0, (int) (24 * d));
			sv.addView(lst);
			col.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
			TextView wait = new TextView(ctx);
			wait.setText("Kişiler yükleniyor…");
			wait.setTextColor(TEXT_DIM);
			wait.setPadding(0, (int) (16 * d), 0, 0);
			lst.addView(wait);
			new Thread(() -> {
				java.util.List<C> all = loadContacts(ctx);
				MAPS_H.post(() -> {
					Runnable fill = () -> {
						lst.removeAllViews();
						String f = norm(q.getText().toString());
						int n = 0;
						for (C c : all) {
							if (!f.isEmpty() && !norm(c.name).contains(f) && !digits(c.number).contains(f)) continue;
							if (n++ >= 150) break; // çok uzun listede ilk 150 (aramayla daraltılır)
							lst.addView(contactRow(ctx, d, c));
						}
						if (n == 0) {
							TextView e = new TextView(ctx);
							e.setText(all.isEmpty() ? "Rehberde numaralı kişi yok" : "Bulunamadı");
							e.setTextColor(TEXT_DIM);
							e.setPadding(0, (int) (16 * d), 0, 0);
							lst.addView(e);
						}
					};
					fill.run();
					q.addTextChangedListener(new android.text.TextWatcher() {
						@Override
						public void beforeTextChanged(CharSequence s, int st, int c, int af) {
						}

						@Override
						public void onTextChanged(CharSequence s, int st, int b, int c) {
						}

						@Override
						public void afterTextChanged(android.text.Editable s) {
							MAPS_H.removeCallbacks(fill);
							MAPS_H.postDelayed(fill, 250);
						}
					});
				});
			}, "SeyirContacts").start();
		}

		private static View contactRow(Context ctx, float d, C c) {
			LinearLayout r = new LinearLayout(ctx);
			r.setOrientation(LinearLayout.HORIZONTAL);
			r.setGravity(Gravity.CENTER_VERTICAL);
			r.setBackground(card(d));
			r.setPadding((int) (10 * d), (int) (8 * d), (int) (8 * d), (int) (8 * d));
			r.addView(avatar(ctx, d, c.name, c.photo, 42));
			LinearLayout tx = new LinearLayout(ctx);
			tx.setOrientation(LinearLayout.VERTICAL);
			tx.setPadding((int) (12 * d), 0, 0, 0);
			TextView n = new TextView(ctx);
			n.setText(c.name);
			n.setTextSize(16);
			n.setTypeface(Typeface.DEFAULT_BOLD);
			n.setTextColor(TEXT);
			n.setSingleLine(true);
			n.setEllipsize(android.text.TextUtils.TruncateAt.END);
			tx.addView(n);
			TextView s = new TextView(ctx);
			s.setText(c.number);
			s.setTextSize(13);
			s.setTextColor(TEXT_DIM);
			tx.addView(s);
			r.addView(tx, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
			ImageView star = new ImageView(ctx);
			boolean[] on = {isFav(ctx, c.number)};
			star.setImageDrawable(new LineIcon(IC_STAR, on[0] ? AMBER : 0xFF6B6D74, (int) (2 * d)));
			int sp = (int) (9 * d);
			star.setPadding(sp, sp, sp, sp);
			star.setContentDescription("Favori");
			star.setOnClickListener(v -> {
				toggleFav(ctx, c.name, c.number);
				on[0] = !on[0];
				star.setImageDrawable(new LineIcon(IC_STAR, on[0] ? AMBER : 0xFF6B6D74, (int) (2 * d)));
			});
			r.addView(star, new LinearLayout.LayoutParams((int) (44 * d), (int) (44 * d)));
			View callB = Dock.circle(ctx, d, IC_PHONE, 44, 0xFFFFFFFF, 0xFF1D9E75, 0xFF1D9E75, 1,
					v -> call(ctx, c.name, c.number));
			var cl = new LinearLayout.LayoutParams((int) (44 * d), (int) (44 * d));
			cl.leftMargin = (int) (6 * d);
			r.addView(callB, cl);
			r.setOnClickListener(v -> call(ctx, c.name, c.number));
			var lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
			lp.topMargin = (int) (8 * d);
			r.setLayoutParams(lp);
			return r;
		}

		// Tuş takımı: numara + 3x4 tuş + sil / ara
		private static void buildKeypad(Context ctx, float d, FrameLayout body, boolean portrait) {
			// Pencerede: numara solda, tuşlar sağda; tuşlar pencerenin yüksekliğine sığar
			int winH = (host != null) ? host.getHeight() : 0;
			if (winH > 0) portrait = false;
			LinearLayout wrap = new LinearLayout(ctx);
			wrap.setOrientation(portrait ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
			wrap.setGravity(Gravity.CENTER);
			body.addView(wrap, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
					ViewGroup.LayoutParams.MATCH_PARENT));
			LinearLayout left = new LinearLayout(ctx);
			left.setOrientation(LinearLayout.VERTICAL);
			left.setGravity(Gravity.CENTER);
			TextView num = new TextView(ctx);
			num.setTextSize(30);
			num.setTypeface(Typeface.DEFAULT_BOLD);
			num.setTextColor(TEXT);
			num.setGravity(Gravity.CENTER);
			num.setSingleLine(true);
			num.setHint("Numara");
			num.setHintTextColor(0xFF55575F);
			left.addView(num, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
					ViewGroup.LayoutParams.WRAP_CONTENT));
			LinearLayout acts = new LinearLayout(ctx);
			acts.setOrientation(LinearLayout.HORIZONTAL);
			acts.setGravity(Gravity.CENTER);
			acts.setPadding(0, (int) (16 * d), 0, 0);
			View del = Dock.circle(ctx, d, IC_BACK, 60, 0xFFFFFFFF, THEME_COLORS[themeId][1],
					THEME_COLORS[themeId][2], 1, v -> {
						CharSequence t = num.getText();
						if (t.length() > 0) num.setText(t.subSequence(0, t.length() - 1));
					});
			del.setOnLongClickListener(v -> {
				num.setText("");
				return true;
			});
			View go = Dock.circle(ctx, d, IC_PHONE, 72, 0xFFFFFFFF, 0xFF1D9E75, 0xFF1D9E75, 1,
					v -> call(ctx, null, num.getText().toString()));
			acts.addView(del);
			var gl = new LinearLayout.LayoutParams((int) (72 * d), (int) (72 * d));
			gl.leftMargin = (int) (24 * d);
			acts.addView(go, gl);
			left.addView(acts);
			android.widget.GridLayout keys = new android.widget.GridLayout(ctx);
			keys.setColumnCount(3);
			String[] k = {"1", "2", "3", "4", "5", "6", "7", "8", "9", "*", "0", "#"};
			int ks = (int) ((portrait ? 64 : 56) * d), kg = (int) (8 * d);
			if (winH > 0) {
				kg = (int) (3 * d);
				ks = Math.max((int) (34 * d), Math.min((int) (56 * d), (winH - (int) (64 * d) - 8 * kg) / 4));
			}
			for (int i = 0; i < k.length; i++) {
				String key = k[i];
				TextView b = new TextView(ctx);
				b.setText(key);
				b.setTextSize((ks < 46 * d) ? 18 : 24);
				b.setTypeface(Typeface.DEFAULT_BOLD);
				b.setTextColor(TEXT);
				b.setGravity(Gravity.CENTER);
				GradientDrawable g = new GradientDrawable();
				g.setShape(GradientDrawable.OVAL);
				g.setColor(THEME_COLORS[themeId][1]);
				g.setStroke((int) d, THEME_COLORS[themeId][2]);
				b.setBackground(g);
				b.setOnClickListener(v -> num.append(key));
				if (key.equals("0")) b.setOnLongClickListener(v -> {
					num.append("+");
					return true;
				});
				var lp = new android.widget.GridLayout.LayoutParams();
				lp.width = ks;
				lp.height = ks;
				lp.setMargins(kg, kg, kg, kg);
				keys.addView(pressable(b), lp);
			}
			if (portrait) {
				wrap.addView(left, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
						ViewGroup.LayoutParams.WRAP_CONTENT));
				wrap.addView(keys);
			} else {
				wrap.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
				wrap.addView(keys);
			}
		}
	}

	// ---- Seyir izinleri: hepsi tek ekranda ----
	static final class Perms {
		private static final String TAG = "seyir_perms";

		static void show(MainActivityDelegate a) {
			ViewGroup c = a.findViewById(android.R.id.content);
			if (!(c instanceof FrameLayout fl)) return;
			View old = fl.findViewWithTag(TAG);
			if (old != null) fl.removeView(old);
			Context ctx = fl.getContext();
			float d = ctx.getResources().getDisplayMetrics().density;
			int p16 = (int) (16 * d);
			LinearLayout panel = new LinearLayout(ctx);
			panel.setTag(TAG);
			panel.setOrientation(LinearLayout.VERTICAL);
			panel.setPadding(p16, p16, p16, 0);
			panel.setBackgroundColor(0xF70B0B0C);
			panel.setClickable(true);
			panel.setElevation(30 * d);
			LinearLayout head = new LinearLayout(ctx);
			head.setOrientation(LinearLayout.HORIZONTAL);
			head.setGravity(Gravity.CENTER_VERTICAL);
			head.addView(Dock.circle(ctx, d, IC_BACK, 48, GOLD, 0xFF2A2418, GOLD, 2, v -> fl.removeView(panel)));
			TextView title = new TextView(ctx);
			title.setText("Seyir izinleri");
			title.setTextSize(22);
			title.setTypeface(Typeface.DEFAULT_BOLD);
			title.setTextColor(0xFFFFFFFF);
			title.setPadding((int) (14 * d), 0, 0, 0);
			head.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
			panel.addView(head);
			android.widget.ScrollView sv = new android.widget.ScrollView(ctx);
			LinearLayout body = new LinearLayout(ctx);
			body.setOrientation(LinearLayout.VERTICAL);
			body.setPadding(0, (int) (8 * d), 0, (int) (100 * d));
			sv.addView(body);
			panel.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
			fl.addView(panel, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
					ViewGroup.LayoutParams.MATCH_PARENT));
			// Ayarlardan dönünce durumlar yenilensin
			Runnable[] tick = new Runnable[1];
			String[] sig = {null};
			tick[0] = () -> {
				if (!panel.isAttachedToWindow()) return;
				String now = sig(ctx);
				if (!now.equals(sig[0])) {
					sig[0] = now;
					fill(a, ctx, d, body);
				}
				panel.postDelayed(tick[0], 1500);
			};
			fill(a, ctx, d, body);
			sig[0] = sig(ctx);
			panel.postDelayed(tick[0], 1500);
		}

		static boolean hide(MainActivityDelegate a) {
			ViewGroup c = a.findViewById(android.R.id.content);
			View v = (c == null) ? null : c.findViewWithTag(TAG);
			if (v == null) return false;
			c.removeView(v);
			return true;
		}

		private static String sig(Context ctx) {
			boolean shz = false;
			try {
				shz = seyirShizukuReady();
			} catch (Throwable ignore) {
			}
			return "" + granted(ctx, android.Manifest.permission.ACCESS_FINE_LOCATION)
					+ granted(ctx, android.Manifest.permission.RECORD_AUDIO)
					+ ((android.os.Build.VERSION.SDK_INT < 33) || granted(ctx, "android.permission.POST_NOTIFICATIONS"))
					+ batteryOk(ctx) + android.provider.Settings.canDrawOverlays(ctx) + Ext.granted(ctx)
					+ accessibilityOn(ctx) + android.provider.Settings.System.canWrite(ctx)
					+ appEnabled(ctx, "com.google.android.apps.maps") + shz + Phone.granted(ctx);
		}

		private static void fill(MainActivityDelegate a, Context ctx, float d, LinearLayout body) {
			body.removeAllViews();
			String pkg = ctx.getPackageName();
			android.net.Uri app = android.net.Uri.parse("package:" + pkg);
			Intent details = new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, app);
			int sdk = android.os.Build.VERSION.SDK_INT;
			header(ctx, d, body, "GEREKLİ");
			row(ctx, d, body, "Konum", "Hız göstergesi, yön, hava durumu ve yolculuk bilgisi için. "
					+ "\"Uygulamayı kullanırken\" ve \"Tam konum\" seçin.",
					granted(ctx, android.Manifest.permission.ACCESS_FINE_LOCATION), details);
			row(ctx, d, body, "Bildirimler", "Oynatma denetimleri ve uyarılar için.",
					(sdk < 33) || granted(ctx, "android.permission.POST_NOTIFICATIONS"), details);
			row(ctx, d, body, "Pil kısıtlaması yok", "Yayın sürerken telefon Seyir'i arka planda durdurmasın. "
					+ "Listede Seyir Auto'yu bulup \"Kısıtlama yok\" / \"Optimize etme\" seçin.",
					batteryOk(ctx), new Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
			row(ctx, d, body, "Diğer uygulamaların üzerinde göster", "Android Auto'dayken Google Haritalar'ı ve "
					+ "ekran paylaşımını açabilmek için.",
					android.provider.Settings.canDrawOverlays(ctx),
					new Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION, app));

			header(ctx, d, body, "TELEFON");
			row(ctx, d, body, "Telefon ve kişiler", "Seyir'den arama yapmak, son aramaları ve rehberi göstermek için "
							+ "(Kişiler, Arama kayıtları, Telefon izinleri).",
					Phone.granted(ctx), details);

			header(ctx, d, body, "SESLİ ASİSTAN");
			row(ctx, d, body, "Mikrofon", "Sesli komutlar ve \"Hey Seyir\" için.",
					granted(ctx, android.Manifest.permission.RECORD_AUDIO), details);

			header(ctx, d, body, "DİĞER UYGULAMALARIN MÜZİĞİ");
			row(ctx, d, body, "Bildirim erişimi", "YouTube, Spotify, YT Music gibi uygulamalarda çalanı "
					+ "oynatıcıda göstermek ve kontrol etmek için.",
					Ext.granted(ctx), new Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));

			header(ctx, d, body, "HARİTA KARTINDA TELEFON EKRANI");
			row(ctx, d, body, "Erişilebilirlik", "Karta dokununca dokunuşu telefona iletmek için. Kilitliyse: "
					+ "aşağıdaki \"Uygulama bilgisi\" > sağ üst ⋮ > \"Kısıtlanmış ayarlara izin ver\", sonra tekrar deneyin.",
					accessibilityOn(ctx), new Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS));
			row(ctx, d, body, "Sistem ayarlarını değiştir", "Yansıtma sırasında telefonu yan çevirmek için (isteğe bağlı).",
					android.provider.Settings.System.canWrite(ctx),
					new Intent(android.provider.Settings.ACTION_MANAGE_WRITE_SETTINGS, app));
			row(ctx, d, body, "Google Haritalar", "Navigasyon ve kartta telefon ekranı için uygulama etkin olmalı.",
					appEnabled(ctx, "com.google.android.apps.maps"),
					new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
							android.net.Uri.parse("package:com.google.android.apps.maps")));
			row(ctx, d, body, "Uygulama bilgisi", "Kısıtlanmış ayarlar, izinler, pil: Seyir Auto'nun ayar sayfası.",
					null, details);

			header(ctx, d, body, "İSTEĞE BAĞLI");
			boolean shz = false;
			try {
				shz = seyirShizukuReady();
			} catch (Throwable ignore) {
			}
			row(ctx, d, body, "Shizuku", "Telefon uygulamalarını araçta açmanın izin sormayan yolu (ayrı uygulama).",
					shz, null, () -> seyirShizukuSetup(a));
			TextView note = new TextView(ctx);
			note.setText("Ekran paylaşımı izni kalıcı verilemez: harita kartında telefon ekranı her açıldığında "
					+ "telefonda \"Başlat\"a dokunun (Android'in kuralı).");
			note.setTextSize(13);
			note.setTextColor(0xFF9A9BA1);
			note.setPadding(0, (int) (18 * d), 0, 0);
			body.addView(note);
		}

		private static boolean granted(Context ctx, String perm) {
			return ctx.checkSelfPermission(perm) == android.content.pm.PackageManager.PERMISSION_GRANTED;
		}

		private static boolean batteryOk(Context ctx) {
			try {
				var pm = (android.os.PowerManager) ctx.getSystemService(Context.POWER_SERVICE);
				return pm.isIgnoringBatteryOptimizations(ctx.getPackageName());
			} catch (Throwable ex) {
				return false;
			}
		}

		private static void header(Context ctx, float d, LinearLayout body, String t) {
			TextView s = new TextView(ctx);
			s.setText(t);
			s.setTextSize(13);
			s.setLetterSpacing(0.06f);
			s.setTypeface(Typeface.DEFAULT_BOLD);
			s.setTextColor(GOLD);
			s.setPadding(0, (int) (18 * d), 0, (int) (6 * d));
			body.addView(s);
		}

		private static void row(Context ctx, float d, LinearLayout body, String name, String desc, Boolean ok,
				Intent open) {
			row(ctx, d, body, name, desc, ok, open, null);
		}

		private static void row(Context ctx, float d, LinearLayout body, String name, String desc, Boolean ok,
				Intent open, Runnable action) {
			LinearLayout r = new LinearLayout(ctx);
			r.setOrientation(LinearLayout.HORIZONTAL);
			r.setGravity(Gravity.CENTER_VERTICAL);
			r.setPadding((int) (14 * d), (int) (12 * d), (int) (12 * d), (int) (12 * d));
			GradientDrawable g = new GradientDrawable();
			g.setCornerRadius(16 * d);
			g.setColor(0xFF17181D);
			g.setStroke((int) d, (ok == null) ? 0xFF23252B : ok ? 0xFF2E5E3E : 0xFF6B2A2A);
			r.setBackground(g);
			LinearLayout tx = new LinearLayout(ctx);
			tx.setOrientation(LinearLayout.VERTICAL);
			TextView n = new TextView(ctx);
			n.setText(name);
			n.setTextSize(16);
			n.setTypeface(Typeface.DEFAULT_BOLD);
			n.setTextColor(0xFFFFFFFF);
			tx.addView(n);
			TextView ds = new TextView(ctx);
			ds.setText(desc);
			ds.setTextSize(12);
			ds.setTextColor(0xFF9A9BA1);
			tx.addView(ds);
			if (ok != null) {
				TextView st = new TextView(ctx);
				st.setText(ok ? "✓ Verildi" : "✗ Verilmedi");
				st.setTextSize(13);
				st.setTypeface(Typeface.DEFAULT_BOLD);
				st.setTextColor(ok ? 0xFF3DDC84 : 0xFFFF6B6B);
				st.setPadding(0, (int) (4 * d), 0, 0);
				tx.addView(st);
			}
			r.addView(tx, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
			TextView b = new TextView(ctx);
			b.setText((ok != null && ok) ? "Ayar" : "Aç");
			b.setTextSize(14);
			b.setTypeface(Typeface.DEFAULT_BOLD);
			b.setGravity(Gravity.CENTER);
			b.setTextColor((ok != null && ok) ? 0xFFE6E6E8 : 0xFF111111);
			GradientDrawable bg = new GradientDrawable();
			bg.setCornerRadius(20 * d);
			bg.setColor((ok != null && ok) ? 0xFF26272C : GOLD);
			b.setBackground(bg);
			b.setOnClickListener(v -> {
				try {
					if (action != null) action.run();
					else if (open != null) ctx.startActivity(open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
				} catch (Throwable ex) {
					try {
						ctx.startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
								android.net.Uri.parse("package:" + ctx.getPackageName())).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
					} catch (Throwable ignore) {
					}
				}
			});
			var blp = new LinearLayout.LayoutParams((int) (76 * d), (int) (40 * d));
			blp.setMargins((int) (10 * d), 0, 0, 0);
			r.addView(b, blp);
			var lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
			lp.setMargins(0, (int) (5 * d), 0, (int) (5 * d));
			body.addView(r, lp);
		}
	}

	public static void addSeyirSettings(MainActivityDelegate a, me.aap.utils.pref.PreferenceSet set) {
		var store = a.getPrefs();
		var seyir = set.subSet(o -> {
			o.ctitle = "Seyir";
			o.csubtitle = "Sürüş, sesli asistan, karşılama, Hey Seyir, Gemini, ana sayfa";
		});

		set.addStringPref(o -> { // Seyir Auto sürümü (her güncellemede artar)
			o.store = store;
			o.pref = VERSION_DUMMY;
			o.ctitle = "Seyir Auto sürümü";
			o.csubtitle = "Sürüm " + me.aap.fermata.BuildConfig.VERSION_NAME;
			o.clickListener = v -> say(a, "Seyir Auto " + me.aap.fermata.BuildConfig.VERSION_NAME);
		});

		set.addStringPref(o -> { // Tüm izinler tek ekranda (durumları ve açma düğmeleri)
			o.store = store;
			o.pref = PERMS_DUMMY;
			o.ctitle = "Seyir izinleri";
			o.csubtitle = "Hangi izin verildi, hangisi eksik: tek dokunuşla aç";
			o.clickListener = v -> Perms.show(a);
		});

		var ai = seyir.subSet(o -> o.ctitle = "Sesli asistan ve Gemini");
		ai.addStringPref(o -> {
			o.store = store;
			o.pref = SeyirAi.AI_NAME;
			o.ctitle = "Asistanın adı";
			o.csubtitle = "Kendini bu adla tanıtır; adını söyleyerek de seslenebilirsiniz (örnek: Jarvis, hava nasıl?)";
			o.trim = true;
		});
		ai.addStringPref(o -> {
			o.store = store;
			o.pref = SeyirAi.AI_TEAM;
			o.ctitle = "Tuttuğunuz takım";
			o.csubtitle = "\"Maç ne oldu\" deyince bu takımın maçına bakar";
			o.trim = true;
		});
		ai.addBooleanPref(o -> {
			o.store = store;
			o.pref = SeyirAi.AI_CHAT;
			o.ctitle = "Sohbet modu";
			o.csubtitle = "Cevaptan sonra sizi dinlemeye devam eder; sustuğunuzda ya da \"teşekkürler\" deyince biter";
		});
		ai.addBooleanPref(o -> {
			o.store = store;
			o.pref = SeyirAi.AI_SUBS;
			o.ctitle = "Alt yazı";
			o.csubtitle = "Söyledikleriniz ve cevap, alttaki ışığın üstünde saydam yazıyla görünür";
		});
		ai.addBooleanPref(o -> {
			o.store = store;
			o.pref = SeyirAi.AI_BEEP;
			o.ctitle = "Dinlerken bip sesi";
			o.csubtitle = "Jarvis sizi dinlemeye başlayınca kısa bir bip çalar";
		});
		ai.addBooleanPref(o -> {
			o.store = store;
			o.pref = SeyirAi.AI_BREAK;
			o.ctitle = "Mola hatırlatması";
			o.csubtitle = "2 saat aralıksız sürünce mola önerir, dinlenme tesisi bulur";
		});
		ai.addIntPref(o -> {
			o.store = store;
			o.pref = SeyirAi.AI_RATE;
			o.ctitle = "Konuşma hızı (%)";
			o.csubtitle = "100 normal; küçük sayı daha yavaş. Sesi değiştirmek için \"Jarvis, sesini değiştir\" deyin";
			o.seekMin = 60;
			o.seekMax = 140;
			o.ems = 3;
		});
		ai.addStringPref(o -> {
			o.store = store;
			o.pref = SeyirAi.AI_MACROS;
			o.ctitle = "Kısayol komutları";
			o.csubtitle = "ad = komut, komut | ad = komut … Örnek: sabah modu = işe git, hava nasıl";
		});
		ai.addBooleanPref(o -> {
			o.store = store;
			o.pref = SeyirAi.AI_CALL_ASK;
			o.ctitle = "Aramayı sesle aç";
			o.csubtitle = "Araçta telefon çalınca \"açayım mı?\" diye sorar; \"aç\", \"reddet\" ya da \"yoldayım\" deyin";
		});
		ai.addBooleanPref(o -> {
			o.store = store;
			o.pref = SeyirAi.AI_BRIEF;
			o.ctitle = "Günaydın özeti";
			o.csubtitle = "Günün ilk açılışında hava, yağmur, takımınızın maçı ve bakım hatırlatmasını söyler";
		});
		ai.addBooleanPref(o -> {
			o.store = store;
			o.pref = SeyirAi.AI_MSG_ASK;
			o.ctitle = "Mesajları sorarak oku";
			o.csubtitle = "Araçta mesaj gelince \"okuyayım mı?\" diye sorar, okur ve sesle cevap yazıp gönderir";
		});
		ai.addBooleanPref(o -> {
			o.store = store;
			o.pref = SeyirAi.AI_MATCH;
			o.ctitle = "Maç takibi";
			o.csubtitle = "Takımınızın maçında gol olunca ve maç bitince sesli haber verir";
		});
		ai.addIntPref(o -> {
			o.store = store;
			o.pref = SeyirAi.AI_ORB;
			o.ctitle = "Asistan görünümü";
			o.csubtitle = "0: alttaki dalga · 1: nefes alan küre · 2: dalgalı halka · 3: plazma topu · 4: ses halkası";
			o.seekMin = 0;
			o.seekMax = 4;
			o.ems = 2;
		});
		ai.addIntPref(o -> {
			o.store = store;
			o.pref = SeyirAi.AI_ORB_POS;
			o.ctitle = "Kürenin yeri";
			o.csubtitle = "0: altta solda · 1: altta ortada · 2: altta sağda";
			o.seekMin = 0;
			o.seekMax = 2;
			o.ems = 2;
		});
		ai.addBooleanPref(o -> {
			o.store = store;
			o.pref = SeyirAi.AI_SEARCH;
			o.ctitle = "Güncel bilgi için internette ara";
			o.csubtitle = "Maç sonuçları, haberler, fiyatlar";
		});
		ai.addStringPref(o -> {
			o.store = store;
			o.pref = SeyirAi.GEMINI_KEY;
			o.ctitle = "Gemini API anahtarı";
			o.csubtitle = "aistudio.google.com/apikey adresinden ücretsiz alınır. Boşsa yalnızca komutlar çalışır.";
			o.trim = true;
		});
		ai.addStringPref(o -> {
			o.store = store;
			o.pref = SeyirAi.GEMINI_MODEL;
			o.ctitle = "Gemini modeli";
			o.csubtitle = "Varsayılan: " + GEMINI_DEF;
			o.trim = true;
		});
		ai.addBooleanPref(o -> {
			o.store = store;
			o.pref = SeyirAi.SPEAK;
			o.ctitle = "Cevapları sesli oku";
		});

		var greet = seyir.subSet(o -> o.ctitle = "Sesli karşılama");
		greet.addBooleanPref(o -> {
			o.store = store;
			o.pref = SeyirAi.GREET_ON;
			o.ctitle = "Açılışta sesli karşılama";
		});
		greet.addStringPref(o -> {
			o.store = store;
			o.pref = SeyirAi.GREET_TEXT;
			o.ctitle = "Karşılama sözü";
			o.csubtitle = "{selam} = Günaydın / İyi günler / İyi akşamlar, {saat} = saat";
			o.maxLines = 3;
		});
		greet.addStringPref(o -> {
			o.store = store;
			o.pref = SeyirAi.WAKE_REPLY;
			o.ctitle = "\"Hey Seyir\" deyince cevabı";
		});

		var wake = seyir.subSet(o -> o.ctitle = "Hey Seyir (uyandırma sözü)");
		wake.addBooleanPref(o -> {
			o.store = store;
			o.pref = SeyirAi.WAKE_ON;
			o.ctitle = "\"Hey Seyir\" ile uyansın";
			o.csubtitle = "Uygulama açıkken mikrofon sürekli dinler; pil biraz daha çabuk biter.";
		});
		wake.addBooleanPref(o -> {
			o.store = store;
			o.pref = SeyirAi.AI_WAKE_OFFLINE;
			o.ctitle = "Müzik çalarken de duysun (internetsiz)";
			o.csubtitle = "Telefona bir kez 35 MB Türkçe model indirilir; dinleme internetsiz olur ve şarkıyı kesmez";
		});
		wake.addBooleanPref(o -> {
			o.store = store;
			o.pref = SeyirAi.AI_WAKE_DEBUG;
			o.ctitle = "Uyandırma deneme yazısı";
			o.csubtitle = "Ekranın üstünde, dinleyicinin ne duyduğu yazar (sorun bulmak için; sonra kapatın)";
		});
		wake.addStringPref(o -> {
			o.store = store;
			o.pref = SeyirAi.WAKE_WORD;
			o.ctitle = "Uyandırma sözü";
			o.csubtitle = "Varsayılan: hey seyir";
			o.trim = true;
		});

		var drive = seyir.subSet(o -> o.ctitle = "Sürüş");
		drive.addIntPref(o -> {
			o.store = store;
			o.pref = Extra.SPEED_LIMIT;
			o.ctitle = "Hız sınırı (km/s)";
			o.csubtitle = "Bu hız aşılınca hız kırmızı olur ve sesli uyarı verilir. 0 = kapalı";
			o.seekMin = 0;
			o.seekMax = 200;
			o.ems = 3;
		});
		drive.addBooleanPref(o -> {
			o.store = store;
			o.pref = Extra.SPEED_WARN;
			o.ctitle = "Sesli hız uyarısı";
		});
		drive.addBooleanPref(o -> {
			o.store = store;
			o.pref = Extra.SPEED_VOL;
			o.ctitle = "Hızlandıkça sesi aç";
			o.csubtitle = "Her 40 km/s'de ses bir kademe açılır, yavaşlayınca geri iner";
		});
		drive.addBooleanPref(o -> {
			o.store = store;
			o.pref = Extra.NIGHT;
			o.ctitle = "Gece modu";
			o.csubtitle = "19:00 ile 07:00 arası ekran kısılır";
		});
		drive.addIntPref(o -> {
			o.store = store;
			o.pref = Extra.NIGHT_BRIGHT;
			o.ctitle = "Gece parlaklığı (%)";
			o.seekMin = 5;
			o.seekMax = 100;
			o.ems = 3;
		});
		drive.addBooleanPref(o -> {
			o.store = store;
			o.pref = Drive.BLANK;
			o.ctitle = "Sürüşte sadece ses";
			o.csubtitle = "Araç aşağıdaki hızı geçince TV ve YouTube görüntüsü kararır, ses devam eder";
		});
		drive.addIntPref(o -> {
			o.store = store;
			o.pref = Drive.BLANK_SPEED;
			o.ctitle = "Görüntüyü karartma hızı (km/s)";
			o.seekMin = 5;
			o.seekMax = 60;
			o.ems = 3;
		});
		drive.addBooleanPref(o -> {
			o.store = store;
			o.pref = Extra.SWIPE;
			o.ctitle = "Kaydırarak kanal değiştir";
			o.csubtitle = "Tam ekran TV / radyoda sola kaydır: sonraki, sağa kaydır: önceki";
		});
		drive.addStringPref(o -> {
			o.store = store;
			o.pref = Extra.HOME_ADDR;
			o.ctitle = "Ev adresi";
			o.csubtitle = "\"Eve git\" deyince buraya yol tarifi açılır";
			o.maxLines = 2;
		});
		drive.addStringPref(o -> {
			o.store = store;
			o.pref = Extra.WORK_ADDR;
			o.ctitle = "İş adresi";
			o.csubtitle = "\"İşe git\" deyince buraya yol tarifi açılır";
			o.maxLines = 2;
		});

		var conn = seyir.subSet(o -> o.ctitle = "Bağlantı ve yayınlar");
		conn.addBooleanPref(o -> {
			o.store = store;
			o.pref = Drive.RECONNECT;
			o.ctitle = "İnternet kopunca yeniden bağlan";
			o.csubtitle = "Tünelde ya da çekmeyen yerde kesilen radyo / TV, internet gelince kendiliğinden devam eder";
		});
		conn.addBooleanPref(o -> {
			o.store = store;
			o.pref = Drive.RESUME;
			o.ctitle = "Kaldığın yerden başla";
			o.csubtitle = "Seyir açılınca en son dinlenen radyo ya da kanal kendiliğinden açılır";
		});
		conn.addBooleanPref(o -> {
			o.store = store;
			o.pref = Drive.YTM_APP;
			o.ctitle = "YouTube Müzik uygulamayla";
			o.csubtitle = "Telefondaki YouTube Müzik uygulaması arkada çalar, Seyir'in müzik ekranından kumanda edilir. "
					+ "Uygulama yoksa ya da kapalıysa web sayfası açılır";
		});
		conn.addBooleanPref(o -> {
			o.store = store;
			o.pref = Drive.YT_PLAIN;
			o.ctitle = "YouTube normal açılsın";
			o.csubtitle = "YouTube kendi sayfası ve oynatıcısıyla (tam ekran dahil) açılır. Kapalıysa Seyir'in "
					+ "YouTube ekranı (hızlı erişim, yan liste, bölme)";
		});
		conn.addBooleanPref(o -> {
			o.store = store;
			o.pref = Drive.MSG_READ;
			o.ctitle = "Araçta gelen mesajları sesli oku";
			o.csubtitle = "WhatsApp, SMS, Telegram... araç ekranında kart olarak çıkar; açıksa sesli de okunur. "
					+ "Bildirim erişimi gerekir";
		});
		conn.addBooleanPref(o -> {
			o.store = store;
			o.pref = Drive.SEYIR_MAP;
			o.ctitle = "Seyir Harita (deneme)";
			o.csubtitle = "Haritalar kartı Seyir'in kendi haritasını açar (arama, rota, sesli yönlendirme). "
					+ "Kapalıysa Google Haritalar";
		});
		conn.addBooleanPref(o -> {
			o.store = store;
			o.pref = Drive.MAPS_WARM;
			o.ctitle = "Haritalar'ı hazır tut";
			o.csubtitle = "Araca bağlanınca Google Haritalar arka planda açılır; navigasyon telefonda açmadan da hemen gelir";
		});
		conn.addBooleanPref(o -> {
			o.store = store;
			o.pref = Drive.DATA_SAVER;
			o.ctitle = "İnternet tasarrufu";
			o.csubtitle = "Mobil veride TV ve YouTube düşük kalitede (480p) açılır; Wi-Fi'da tam kalite";
		});
		conn.addStringPref(o -> {
			o.store = store;
			o.pref = Drive.CHECK_DUMMY;
			o.ctitle = "Çalışmayan radyoları bul";
			o.csubtitle = "Son açtığın radyonun listesindeki tüm yayınları dener; çalışanlarla yeni liste kaydedebilirsin";
			o.clickListener = v -> Drive.checkRadios(a);
		});
		conn.addStringPref(o -> {
			o.store = store;
			o.pref = Drive.MIRROR_DUMMY;
			o.ctitle = "Telefon uygulamaları için izinler";
			o.csubtitle = "Araçta telefon uygulamalarını açmak için gereken izinleri sırayla verir (her basışta eksik olanı açar)";
			o.clickListener = v -> Drive.mirrorPermissions(a);
		});

		var home = seyir.subSet(o -> o.ctitle = "Ana sayfa");
		home.addStringPref(o -> {
			o.store = store;
			o.pref = SeyirAi.EDIT_DUMMY;
			o.ctitle = "Ana sayfayı düzenle";
			o.csubtitle = "Kartları seç, sırala, zemini değiştir";
			o.clickListener = v -> {
				Dock.home(a);
				VOICE_H.postDelayed(() -> {
					if (a.getActiveFragment() instanceof HomeFragment h) HomeEditor.show(a, h);
				}, 400);
			};
		});
	}

	/** Seyir'in sesli asistanı: Gemini, sesli karşılama, sesli cevap, "Hey Seyir". */
	static final class SeyirAi {
		static final me.aap.utils.pref.PreferenceStore.Pref<me.aap.utils.function.Supplier<String>> GEMINI_KEY =
				me.aap.utils.pref.PreferenceStore.Pref.s("SEYIR_GEMINI_KEY", "");
		static final me.aap.utils.pref.PreferenceStore.Pref<me.aap.utils.function.Supplier<String>> GEMINI_MODEL =
				me.aap.utils.pref.PreferenceStore.Pref.s("SEYIR_GEMINI_MODEL", "gemini-3.8-flash");
		static final me.aap.utils.pref.PreferenceStore.Pref<me.aap.utils.function.BooleanSupplier> SPEAK =
				me.aap.utils.pref.PreferenceStore.Pref.b("SEYIR_SPEAK", true);
		static final me.aap.utils.pref.PreferenceStore.Pref<me.aap.utils.function.BooleanSupplier> GREET_ON =
				me.aap.utils.pref.PreferenceStore.Pref.b("SEYIR_GREET_ON", true);
		static final me.aap.utils.pref.PreferenceStore.Pref<me.aap.utils.function.Supplier<String>> GREET_TEXT =
				me.aap.utils.pref.PreferenceStore.Pref.s("SEYIR_GREET_TEXT", "{selam}! Ben {isim}, yolculuk boyunca yanınızdayım.");
		static final me.aap.utils.pref.PreferenceStore.Pref<me.aap.utils.function.Supplier<String>> WAKE_REPLY =
				me.aap.utils.pref.PreferenceStore.Pref.s("SEYIR_WAKE_REPLY", "Efendim?");
		static final me.aap.utils.pref.PreferenceStore.Pref<me.aap.utils.function.BooleanSupplier> WAKE_ON =
				me.aap.utils.pref.PreferenceStore.Pref.b("SEYIR_WAKE_ON", false);
		static final me.aap.utils.pref.PreferenceStore.Pref<me.aap.utils.function.Supplier<String>> WAKE_WORD =
				me.aap.utils.pref.PreferenceStore.Pref.s("SEYIR_WAKE_WORD", "hey seyir");
		static final me.aap.utils.pref.PreferenceStore.Pref<me.aap.utils.function.Supplier<String>> AI_NAME =
				me.aap.utils.pref.PreferenceStore.Pref.s("SEYIR_AI_NAME", "Jarvis");
		static final me.aap.utils.pref.PreferenceStore.Pref<me.aap.utils.function.Supplier<String>> AI_TEAM =
				me.aap.utils.pref.PreferenceStore.Pref.s("SEYIR_AI_TEAM", "Galatasaray");
		static final me.aap.utils.pref.PreferenceStore.Pref<me.aap.utils.function.BooleanSupplier> AI_CHAT =
				me.aap.utils.pref.PreferenceStore.Pref.b("SEYIR_AI_CHAT", true);
		static final me.aap.utils.pref.PreferenceStore.Pref<me.aap.utils.function.BooleanSupplier> AI_SEARCH =
				me.aap.utils.pref.PreferenceStore.Pref.b("SEYIR_AI_SEARCH", true);
		static final me.aap.utils.pref.PreferenceStore.Pref<me.aap.utils.function.Supplier<String>> EDIT_DUMMY =
				me.aap.utils.pref.PreferenceStore.Pref.s("SEYIR_EDIT_DUMMY", "");

		private static android.speech.tts.TextToSpeech tts;
		private static boolean ttsReady;
		private static String pending;
		private static boolean greeted;
		private static volatile boolean speaking;

		// ---- Sesli okuma ----
		static void speak(MainActivityDelegate a, String text) {
			speak(a, text, null);
		}

		static void speak(MainActivityDelegate a, String text, Runnable done) {
			if ((text == null) || text.trim().isEmpty()) {
				if (done != null) done.run();
				return;
			}
			if (tts == null) {
				pending = text;
				pendingDone = done;
				warm(a);
				return;
			}
			if (!ttsReady) {
				pending = text;
				pendingDone = done;
				return;
			}
			say(text, done);
		}

		/** Ses motorunu önceden hazırla (ilk cevap gecikmesin). */
		static void warm(MainActivityDelegate a) {
			if (tts != null) return;
			Context ctx = a.getContext().getApplicationContext();
			{
				// Türkçeyi en iyi Google'ın ses motoru okuyor (Samsung motorunda Türkçe yoksa "ı"ları "i" gibi, İngilizce aksanla okuyordu)
				String eng = null;
				try {
					ctx.getPackageManager().getPackageInfo("com.google.android.tts", 0);
					eng = "com.google.android.tts";
				} catch (Throwable ignore) {
				}
				final String engF = eng;
				tts = new android.speech.tts.TextToSpeech(ctx, st -> {
					ttsReady = (st == android.speech.tts.TextToSpeech.SUCCESS);
					if (!ttsReady) return;
					int lr = tts.setLanguage(TR);
					try { // Araç ekranında (Android Auto) da duyulsun: navigasyon sesi gibi çalsın, müzik kısılsın
						tts.setAudioAttributes(new android.media.AudioAttributes.Builder()
								.setUsage(android.media.AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
								.setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH).build());
					} catch (Throwable ignore) {
					}
					if (lr < 0) {
						// Türkçe ses verisi yok: Türkçe bir ses varsa onu seç, yoksa kullanıcıya söyle (İngilizce sesle bozuk okumasın)
						boolean ok = false;
						try {
							for (android.speech.tts.Voice v : tts.getVoices())
								if ("tr".equals(v.getLocale().getLanguage())) {
									tts.setVoice(v);
									ok = true;
									break;
								}
						} catch (Throwable ignore) {
						}
						if (!ok) MAPS_H.post(() -> {
							try {
								Toast.makeText(ctx, "Telefonda Türkçe ses yüklü değil: Ayarlar → Genel yönetim → Metin okuma → Google ses motoru → Türkçe sesi indirin",
										Toast.LENGTH_LONG).show();
								Intent ii = new Intent(android.speech.tts.TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
								ctx.startActivity(ii);
							} catch (Throwable ignore) {
							}
						});
					}
					tts.setSpeechRate(0.92f); // biraz yavaş: araçta daha anlaşılır
					applyVoice(ctx);
					tts.setOnUtteranceProgressListener(new android.speech.tts.UtteranceProgressListener() {
						@Override
						public void onStart(String id) {
							speaking = true;
							String tx = textFor(id);
							if (tx != null) {
								Glow.mode(Glow.TALK);
								Glow.text(tx);
							}
						}

						@Override
						public void onDone(String id) {
							speaking = false;
							Runnable r = doneFor(id);
							if (r != null) VOICE_H.post(r);
						}

						@Override
						public void onError(String id) {
							onDone(id);
						}
					});
					if (pending != null) {
						String p = pending;
						Runnable d = pendingDone;
						pending = null;
						pendingDone = null;
						say(p, d);
					}
				}, engF);
			}
		}

		private static Runnable pendingDone;
		private static final java.util.Map<String, Runnable> doneMap = new java.util.HashMap<>();
		private static int uttId;

		private static synchronized Runnable doneFor(String id) {
			return doneMap.remove(id);
		}

		private static final java.util.Map<String, String> textMap = new java.util.HashMap<>();

		private static synchronized String textFor(String id) {
			return textMap.remove(id);
		}

		/** Cümle cümle okur: alt yazıda o an okunan cümle görünür. */
		private static synchronized void say(String text, Runnable done) {
			String[] parts = text.trim().split("(?<=[.!?…])\\s+");
			for (int i = 0; i < parts.length; i++) sayPart(parts[i], i == 0, (i == parts.length - 1) ? done : null);
		}

		private static synchronized void sayPart(String part, boolean flush, Runnable done) {
			String id = "seyir" + (++uttId);
			if (done != null) doneMap.put(id, done);
			textMap.put(id, part);
			speaking = true;
			if (flush) try {
				MainActivityDelegate ra = Extra.act;
				if (ra != null) tts.setSpeechRate(Math.max(50, Math.min(160, ra.getPrefs().getIntPref(AI_RATE))) / 100f);
			} catch (Throwable ignore) {
			}
			tts.speak(part, flush ? android.speech.tts.TextToSpeech.QUEUE_FLUSH : android.speech.tts.TextToSpeech.QUEUE_ADD, null, id);
		}

		/** Sıradaki tüm cümleler bitince çalışır. */
		private static synchronized void sayEnd(Runnable done) {
			String id = "seyir" + (++uttId);
			doneMap.put(id, done);
			tts.playSilentUtterance(1, android.speech.tts.TextToSpeech.QUEUE_ADD, id);
		}

		// ---- Karşılama ----
		static void greetOnce(MainActivityDelegate a) {
			Solo.start();
			MatchWatch.start();
			startTicker();
			if (greeted) return;
			greeted = true;
			var p = a.getPrefs();
			if (!p.getBooleanPref(GREET_ON)) return;
			// Günün ilk açılışında kısa özet (hava, yağmur, maç, bakım); sonrakilerde sadece selam
			try {
				SharedPreferences sp = a.getContext().getSharedPreferences("seyir_extra", Context.MODE_PRIVATE);
				String day = new java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.ROOT).format(new java.util.Date());
				if (p.getBooleanPref(AI_BRIEF) && !day.equals(sp.getString("brief_day", ""))) {
					sp.edit().putString("brief_day", day).apply();
					VOICE_H.postDelayed(() -> brief(a), 4000); // konum gelsin
					return;
				}
			} catch (Throwable ignore) {
			}
			VOICE_H.postDelayed(() -> speak(a, fill(p.getStringPref(GREET_TEXT))), 1200);
		}

		static String fill(String t) {
			if (t == null) return "";
			var c = java.util.Calendar.getInstance();
			int h = c.get(java.util.Calendar.HOUR_OF_DAY);
			String selam = (h >= 5 && h < 11) ? "Günaydın" : (h >= 11 && h < 17) ? "İyi günler"
					: (h >= 17 && h < 22) ? "İyi akşamlar" : "İyi geceler";
			String saat = String.format(TR, "%d:%02d", h, c.get(java.util.Calendar.MINUTE));
			String isim = "Jarvis";
			try {
				MainActivityDelegate ad = Extra.act;
				if (ad != null) isim = name(ad);
			} catch (Throwable ignore) {
			}
			return t.replace("{selam}", selam).replace("{saat}", saat).replace("{isim}", isim)
					.replace("Seyir hazır", isim + " hazır");
		}

		// ---- Gemini ----
		private static final String SYSTEM = "Sen 'Seyir' adlı araç içi sesli asistansın. Sürücüyle Türkçe, " +
				"kısa ve net konuş (en fazla 2-3 cümle), madde işareti ya da emoji kullanma. " +
				"Kullanıcı uygulamada bir iş yapmanı isterse (TV kanalı, radyo, YouTube'da bir şey açmak, " +
				"yol tarifi, ses aç/kıs, durdur, müziği kapat, sonraki, ileri/geri sarma, ekranı böl, ana sayfa, haritalar) cevabın yalnızca " +
				"tek satır olsun: 'KOMUT: <kısa Türkçe komut>' (örnek: 'KOMUT: trt 1 aç', " +
				"'KOMUT: youtubeda tarkan şımarık aç', 'KOMUT: izmire yol tarifi', 'KOMUT: sesi aç', " +
				"'KOMUT: 30 saniye ileri sar', 'KOMUT: 10 saniye geri sar', 'KOMUT: müziği durdur'). " +
				"Ses tanıma bazen kelimeleri yanlış yazar: cümleyi anlamlı en yakın isteğe yorumla.";

		static String name(MainActivityDelegate a) {
			String n = a.getPrefs().getStringPref(AI_NAME);
			return ((n == null) || n.trim().isEmpty()) ? "Jarvis" : n.trim();
		}

		/** Asistanın kişiliği ve anlık bilgiler (saat, konum, takım, hava). */
		private static String system(MainActivityDelegate a, String q) {
			String nm = name(a);
			String team = a.getPrefs().getStringPref(AI_TEAM);
			StringBuilder sb = new StringBuilder();
			sb.append("Senin adın ").append(nm).append(". Seyir Auto adlı araç uygulamasının kişisel asistanısın; kullanıcıya ")
					.append("nazik, samimi ve hafif esprili konuş, gerekirse 'efendim' de. Kendini Gemini ya da Google olarak değil ")
					.append(nm).append(" olarak tanıt. Bu karşılıklı bir sohbet: önceki mesajları hatırla, kullanıcı hal hatır sorarsa ")
					.append("sen de ona sor ve cevabını bekle; sohbete doğal ve kısa devam et. ");
			sb.append(SYSTEM.replace("Sen 'Seyir' adlı araç içi sesli asistansın. ", ""));
			java.util.Calendar c = java.util.Calendar.getInstance();
			sb.append(" Şu an: ").append(new java.text.SimpleDateFormat("d MMMM yyyy EEEE, HH:mm", TR).format(c.getTime())).append(".");
			if ((team != null) && !team.trim().isEmpty())
				sb.append(" Kullanıcı ").append(team.trim()).append(" taraftarı; takım belirtmeden 'maç' derse bu takımı kastediyor.");
			if (!Double.isNaN(Extra.lat))
				sb.append(String.format(java.util.Locale.ROOT, " Kullanıcının konumu: %.4f, %.4f.", Extra.lat, Extra.lon));
			if (Extra.speedKmh > 5) sb.append(" Kullanıcı şu an araç kullanıyor (").append(Math.round(Extra.speedKmh)).append(" km/s); çok kısa cevap ver.");
			try {
				java.util.List<String> fs = facts(a.getContext());
				if (!fs.isEmpty()) sb.append(" Kullanıcı hakkında bildiklerin (gerektiğinde kullan): ").append(String.join("; ", fs)).append(".");
			} catch (Throwable ignore) {
			}
			sb.append(" Kullanıcı kendisi hakkında kalıcı bir bilgi söylerse (adı, ailesi, işi, evi, sevdikleri) cevabının en sonuna ayrı bir satırda "
					+ "'HATIRLA: <kısa bilgi>' yaz; bu satır okunmaz, kaydedilir.");
			try {
				String ci = carInfo(a.getContext());
				if (!ci.isEmpty()) sb.append(" Araç bilgileri (araçla ilgili sorularda bunu kullan): ").append(ci);
			} catch (Throwable ignore) {
			}
			sb.append(" Maç sonucu, haber, fiyat, trafik gibi güncel bilgi istenirse internette arayıp güncel ve doğru cevap ver; emin değilsen söyle.");
			String n = norm(q);
			if (has(n, "hava", "yagmur", "kar yag", "sicaklik", "derece", "soguk", "sicak", "ruzgar", "buzlanma", "semsiye")) {
				String w = weather();
				if (!w.isEmpty()) sb.append(" Hava tahmini verisi (bunu kullan): ").append(w);
			}
			return sb.toString();
		}

		/** Open-Meteo: şimdiki hava ve sonraki 24 saat (3 saatte bir). */
		private static String weather() {
			if (Double.isNaN(Extra.lat)) return "";
			try {
				String url = String.format(java.util.Locale.ROOT, "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f"
						+ "&current=temperature_2m,apparent_temperature,weather_code,wind_speed_10m,precipitation"
						+ "&hourly=temperature_2m,precipitation_probability,weather_code&forecast_days=2&timezone=auto", Extra.lat, Extra.lon);
				java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(url).openConnection();
				c.setConnectTimeout(6000);
				c.setReadTimeout(8000);
				StringBuilder b = new StringBuilder();
				try (java.io.BufferedReader r = new java.io.BufferedReader(new java.io.InputStreamReader(c.getInputStream()))) {
					for (String l = r.readLine(); l != null; l = r.readLine()) b.append(l);
				}
				org.json.JSONObject o = new org.json.JSONObject(b.toString());
				org.json.JSONObject cur = o.getJSONObject("current");
				StringBuilder out = new StringBuilder();
				out.append(String.format(java.util.Locale.ROOT, "Şimdi %.0f°C (hissedilen %.0f), hava kodu %d, rüzgar %.0f km/s, yağış %.1f mm. ",
						cur.optDouble("temperature_2m"), cur.optDouble("apparent_temperature"), cur.optInt("weather_code"),
						cur.optDouble("wind_speed_10m"), cur.optDouble("precipitation")));
				org.json.JSONObject hr = o.getJSONObject("hourly");
				org.json.JSONArray tm = hr.getJSONArray("time"), tp = hr.getJSONArray("temperature_2m"),
						pp = hr.getJSONArray("precipitation_probability"), wc = hr.getJSONArray("weather_code");
				String now = cur.optString("time", "");
				int start = 0;
				for (int i = 0; i < tm.length(); i++) if (tm.getString(i).compareTo(now) >= 0) {
					start = i;
					break;
				}
				out.append("Sonraki saatler: ");
				for (int i = start; (i < tm.length()) && (i < start + 27); i += 3)
					out.append(tm.getString(i).substring(5).replace('T', ' ')).append(" ").append(Math.round(tp.optDouble(i))).append("°C yağış %")
							.append(pp.optInt(i)).append(" kod ").append(wc.optInt(i)).append("; ");
				out.append("(Hava kodları WMO: 0 açık, 1-3 parçalı/bulutlu, 45-48 sis, 51-67 yağmur/çisenti, 71-77 kar, 80-82 sağanak, 95+ fırtına.)");
				return out.toString();
			} catch (Throwable ex) {
				return "";
			}
		}

		/** Anahtar varsa Gemini'ye sorar; yoksa false. */
		static boolean ask(MainActivityDelegate a, String q) {
			String key = a.getPrefs().getStringPref(GEMINI_KEY);
			if ((key == null) || key.trim().isEmpty() || (q == null) || q.trim().isEmpty()) return false;
			String model = a.getPrefs().getStringPref(GEMINI_MODEL);
			// Eski varsayılan (2.5) yeni projelere açık değil: güncel modele geç
			if ((model == null) || model.trim().isEmpty() || model.trim().equals("gemini-2.5-flash")) model = GEMINI_DEF;
			String m = model.trim();
			boolean search = a.getPrefs().getBooleanPref(AI_SEARCH);
			Glow.show(a, Glow.THINK);
			Glow.text("“" + q.trim() + "”");
			warm(a);
			Ear.stop();
			final boolean talk = a.getPrefs().getBooleanPref(SPEAK);
			new Thread(() -> {
				String ans;
				streamed = false;
				try {
					String sys = system(a, q);
					sysNow = sys;
					// İnternet araması yalnız güncel bilgi isteyen sorularda (arama cevabı çok yavaşlatıyordu)
					String nq = norm(q);
					boolean need = search && has(nq, "mac", "skor", "kac kac", "gol", "lig", "puan durumu", "galatasaray", "fenerbahce",
							"besiktas", "trabzon", "haber", "son dakika", "gundem", "fiyat", "zam", "kur", "dolar", "euro", "altin", "borsa",
							"benzin", "mazot", "trafik", "bugun", "dun", "yarin", "kim kazandi", "secim", "deprem", "nobetci");
					ans = null;
					// 1) hızlı deneme (az düşünme, gerekirse arama) 2) olmazsa en sade istek
					// 1) seçili model (gerekirse arama) 2) aynı model sade 3) en hızlı model (flash-lite) sade
					String[] models = {m, m, "gemini-flash-lite-latest"};
					for (int t = 0; t < 3; t++) {
						searchNow = need && (t == 0);
						lowThink = (t == 0);
						try {
							// İlk deneme akışlı: cevabın ilk cümlesi gelir gelmez okumaya başlar
							ans = (t == 0) ? geminiStream(key.trim(), models[t], q, talk) : gemini(key.trim(), models[t], q);
						} catch (Exception ex) {
							ans = "Gemini hatası: İnternete ya da Gemini'ye ulaşılamadı. (" + ex.getClass().getSimpleName() + ": "
									+ ex.getMessage() + ")";
						}
						lastErr = ans.startsWith("Gemini hatası") ? ans : lastErr;
						if (!ans.startsWith("Gemini hatası") || ans.contains("[anahtar]") || ans.contains("[kredi]")) break;
					}
					// Model bu anahtara açık değilse güncel modellerle bir kez daha dene
					if (ans.startsWith("Gemini hatası") && ans.contains("[model]")) {
						for (String fb : new String[]{GEMINI_DEF, "gemini-flash-latest"}) {
							if (fb.equals(m)) continue;
							ans = gemini(key.trim(), fb, q);
							if (!ans.startsWith("Gemini hatası")) break;
						}
					}
				} catch (Exception ex) {
					ans = "Gemini hatası: İnternete ya da Gemini'ye ulaşılamadı.";
				}
				if (ans.startsWith("Gemini hatası")) {
					String detail = ans;
					infoCard(a, "Gemini hatası (ayrıntı)", detail.replace("[model]", "").replace("[kota]", "").replace("[anahtar]", "").replace("[kredi]", "").replace("Gemini hatası: ", ""));
					ans = detail.contains("[anahtar]") ? "Gemini anahtarı kabul edilmedi. Ayarlardaki anahtarı kontrol edin."
							: detail.contains("[kota]") ? "Gemini kullanım sınırı doldu, biraz sonra tekrar deneyin."
							: detail.contains("[kredi]") ? "Gemini hesabınızda ön ödemeli kredi kalmamış. Ücretsiz kullanmak için faturalandırması olmayan bir projeden yeni anahtar alın."
							: "Gemini şu an cevap veremedi.";
				}
				if (!ans.startsWith("Gemini") && !ans.toUpperCase(TR).contains("KOMUT:")) remember(q, ans);
				String fa = ans;
				boolean sp = streamed && !ans.startsWith("Gemini");
				VOICE_H.post(() -> answer(a, fa, sp));
			}, "seyir-gemini").start();
			return true;
		}

		// ---- Sohbet: önceki konuşmayı hatırla, cevaptan sonra yeniden dinle ----
		private static final java.util.List<org.json.JSONObject> history = new java.util.ArrayList<>();
		private static long lastTalk;
		private static int quiet;

		static void remember(String q, String a2) {
			synchronized (history) {
				if (System.currentTimeMillis() - lastTalk > 180000) history.clear(); // 3 dk sessizlik: yeni sohbet
				lastTalk = System.currentTimeMillis();
				try {
					history.add(new org.json.JSONObject().put("role", "user").put("parts",
							new org.json.JSONArray().put(new org.json.JSONObject().put("text", q))));
					history.add(new org.json.JSONObject().put("role", "model").put("parts",
							new org.json.JSONArray().put(new org.json.JSONObject().put("text", a2))));
				} catch (Throwable ignore) {
				}
				while (history.size() > 16) history.remove(0);
			}
		}

		private static void followUp(MainActivityDelegate a) {
			VOICE_H.postDelayed(() -> {
				try {
					if (!chatting) return; // ışığa dokunup kapattıysa
					Glow.show(a, Glow.LISTEN);
					beep(a);
					Ear.listen(a, res -> VOICE_H.post(() -> {
						if (!chatting) return;
						String q = ((res == null) || res.isEmpty()) ? "" : res.get(0).trim();
						if (q.isEmpty()) {
							// Bir kez daha dinle; yine sessizse sohbet biter
							if (++quiet < 2) followUp(a);
							else {
								quiet = 0;
								Glow.hide();
							}
							return;
						}
						quiet = 0;
						String n = norm(q);
						String[] endW = {"tesekkurler", "tesekkur ederim", "tesekkur", "sagol", "sag ol", "tamam bu kadar", "gorusuruz",
								"sus", "yeter", "bu kadar", "iyi gunler", "iyi aksamlar", "hosca kal"};
						String left = strip(strip(n, endW), "tamam", "cok", "jarvis", norm(name(a)), "efendim", "peki", "simdilik",
								"ederim", "sana", "size", "da", "de", "hadi", "o", "zaman", "sey", "yok", "baska", "bir");
						// "YouTube müziği kapat" gibi komutlar sohbeti bitirmesin, komut olarak yapılsın
						if (has(n, endW) && left.isEmpty()) {
							Glow.mode(Glow.TALK);
							speak(a, "Rica ederim, ihtiyacınız olursa buradayım.", Glow::hide);
							synchronized (history) {
								history.clear();
							}
							return;
						}
						int g0 = Glow.showGen;
						if (seyirVoice(a, res)) { // komutsa (radyo aç, eve gidelim…) yap
							if (Glow.showGen == g0) Glow.hide(); // komut kendi sorusunu sormuyorsa kapat
							return;
						}
						if (!ask(a, q)) {
							Glow.hide();
							HomeFragment.say(a, "Anlamadım: " + q);
						}
					}));
				} catch (Throwable ex) {
					Guard.log("sohbet", ex);
				}
			}, 500);
		}

		private static void answer(MainActivityDelegate a, String ans, boolean spoken) {
			if (ans == null) return;
			String t = ans.trim();
			{
				java.util.regex.Matcher hm = java.util.regex.Pattern.compile("(?m)^\\s*HATIRLA:\\s*(.+)$").matcher(t);
				while (hm.find()) addFact(a.getContext(), hm.group(1));
				t = t.replaceAll("(?m)^\\s*HATIRLA:.*$", "").trim();
			}
			int k = t.toUpperCase(TR).indexOf("KOMUT:");
			if (k >= 0) {
				String cmd = t.substring(k + 6).trim();
				int nl = cmd.indexOf('\n');
				if (nl > 0) cmd = cmd.substring(0, nl);
				int g0 = Glow.showGen;
				if (seyirVoice(a, java.util.Collections.singletonList(cmd))) {
					if (Glow.showGen == g0) Glow.hide();
					return;
				}
				t = cmd;
				spoken = false;
			}
			if (!chatting && !Glow.visible()) Glow.show(a, Glow.TALK);
			Glow.mode(Glow.TALK);
			boolean chat = a.getPrefs().getBooleanPref(AI_CHAT) && !t.startsWith("Gemini");
			Runnable after = chat ? () -> followUp(a) : Glow::hide;
			if (a.getPrefs().getBooleanPref(SPEAK)) {
				if (spoken && ttsReady) sayEnd(after); // cümleler zaten okunuyor; bitince devam
				else speak(a, t, after);
			} else {
				// Sesli okuma kapalı: alt yazıda göster, okuma süresi kadar bekle
				Glow.text(t);
				VOICE_H.postDelayed(after, Math.max(4000, Math.min(20000, t.length() * 70L)));
			}
		}

		private static volatile boolean streamed;

		/** Akışlı cevap: gelen her tam cümle hemen okunur (KOMUT cevapları okunmaz). */
		private static String geminiStream(String key, String model, String q, boolean talk) throws Exception {
			java.net.URL u = new java.net.URL("https://generativelanguage.googleapis.com/v1beta/models/" +
					model + ":streamGenerateContent?alt=sse");
			java.net.HttpURLConnection c = (java.net.HttpURLConnection) u.openConnection();
			c.setRequestMethod("POST");
			c.setRequestProperty("x-goog-api-key", key);
			c.setConnectTimeout(15000);
			c.setReadTimeout(45000);
			c.setDoOutput(true);
			c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
			try (java.io.OutputStream os = c.getOutputStream()) {
				os.write(body(q).toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
			}
			int code = c.getResponseCode();
			if (code < 200 || code >= 300) {
				StringBuilder eb = new StringBuilder();
				try (java.io.BufferedReader r = new java.io.BufferedReader(
						new java.io.InputStreamReader(c.getErrorStream(), java.nio.charset.StandardCharsets.UTF_8))) {
					for (String l = r.readLine(); l != null; l = r.readLine()) eb.append(l).append('\n');
				}
				String msg = "" + code;
				try {
					Object j = new org.json.JSONTokener(eb.toString()).nextValue();
					if (j instanceof org.json.JSONArray arr) j = arr.optJSONObject(0);
					if ((j instanceof org.json.JSONObject jo) && (jo.optJSONObject("error") != null))
						msg = jo.getJSONObject("error").optString("message");
				} catch (Throwable ignore) {
				}
				return errText(code, msg);
			}
			StringBuilder all = new StringBuilder(), pend = new StringBuilder();
			boolean first = true;
			String finish = "";
			try (java.io.BufferedReader r = new java.io.BufferedReader(
					new java.io.InputStreamReader(c.getInputStream(), java.nio.charset.StandardCharsets.UTF_8))) {
				for (String l = r.readLine(); l != null; l = r.readLine()) {
					if (!l.startsWith("data:")) continue;
					org.json.JSONObject o;
					try {
						o = new org.json.JSONObject(l.substring(5).trim());
					} catch (Throwable ex) {
						continue;
					}
					var cands = o.optJSONArray("candidates");
					if ((cands == null) || (cands.length() == 0)) continue;
					finish = cands.getJSONObject(0).optString("finishReason", finish);
					org.json.JSONObject cc = cands.getJSONObject(0).optJSONObject("content");
					var parts = (cc == null) ? null : cc.optJSONArray("parts");
					if (parts == null) continue;
					for (int i = 0; i < parts.length(); i++) {
						org.json.JSONObject pt = parts.getJSONObject(i);
						if (pt.optBoolean("thought")) continue;
						String tx = pt.optString("text").replace("*", "");
						all.append(tx);
						pend.append(tx);
					}
					if (!talk || !ttsReady) continue;
					String head = all.toString().trim().toUpperCase(TR);
					if (head.startsWith("KOMUT") || ("KOMUT:".startsWith(head) && head.length() < 6)) continue;
					// Tamamlanan cümleleri hemen sıraya koy
					java.util.regex.Matcher mm = java.util.regex.Pattern.compile("^(.*?[.!?…])(\\s+|$)", java.util.regex.Pattern.DOTALL).matcher(pend);
					while (mm.find() && (mm.end() < pend.length() || pend.toString().endsWith("\n"))) {
						String sent0 = mm.group(1).trim();
						pend.delete(0, mm.end());
						final String sent = sent0.toUpperCase(TR).startsWith("HATIRLA") ? "" : sent0;
						if (!sent.isEmpty()) {
							boolean f = first;
							first = false;
							streamed = true;
							VOICE_H.post(() -> sayPart(sent, f, null));
						}
						mm = java.util.regex.Pattern.compile("^(.*?[.!?…])(\\s+|$)", java.util.regex.Pattern.DOTALL).matcher(pend);
					}
				}
			}
			String out = all.toString().trim();
			if (out.isEmpty()) return "Gemini hatası: Boş cevap geldi (" + finish + ")";
			if (streamed) {
				String rest = pend.toString().replaceAll("(?s)HATIRLA:.*$", "").trim();
				if (!rest.isEmpty()) VOICE_H.post(() -> sayPart(rest, false, null));
			}
			return out;
		}

		private static String errText(int code, String msg) {
			String lm = msg.toLowerCase(java.util.Locale.ROOT);
			String tag = ((code == 401) || (code == 403) && lm.contains("key")) ? "[anahtar]"
					: (code == 429) ? "[kota]" : ((code == 404) || (code == 400) || (code == 403)) ? "[model]" : "";
			if (msg.contains("limit: 0")) tag = "[model]";
			if ((code == 402) || lm.contains("prepayment")) tag = "[kredi]";
			return "Gemini hatası" + tag + ": " + msg;
		}

		private static org.json.JSONObject body(String q) throws Exception {
			org.json.JSONObject body = new org.json.JSONObject();
			body.put("systemInstruction", new org.json.JSONObject().put("parts",
					new org.json.JSONArray().put(new org.json.JSONObject().put("text", (sysNow != null) ? sysNow : SYSTEM))));
			if (searchNow) body.put("tools", new org.json.JSONArray().put(new org.json.JSONObject().put("google_search", new org.json.JSONObject())));
			org.json.JSONObject gc = new org.json.JSONObject().put("maxOutputTokens", 2048);
			// Arama gerekmiyorsa neredeyse hiç düşünmesin (en hızlı cevap)
			if (lowThink) gc.put("thinkingConfig", new org.json.JSONObject().put("thinkingLevel", searchNow ? "low" : "minimal"));
			body.put("generationConfig", gc);
			org.json.JSONArray contents = new org.json.JSONArray();
			synchronized (history) {
				if (System.currentTimeMillis() - lastTalk <= 180000) for (org.json.JSONObject h : history) contents.put(h);
			}
			contents.put(new org.json.JSONObject().put("role", "user")
					.put("parts", new org.json.JSONArray().put(new org.json.JSONObject().put("text", q))));
			body.put("contents", contents);
			return body;
		}

		private static volatile String sysNow;
		private static volatile boolean searchNow, lowThink;
		static volatile String lastErr = "";

		private static String gemini(String key, String model, String q) throws Exception {
			// Anahtar başlıkta gönderilir (yeni "AQ." anahtarlar da böyle çalışır)
			java.net.URL u = new java.net.URL("https://generativelanguage.googleapis.com/v1beta/models/" +
					model + ":generateContent");
			java.net.HttpURLConnection c = (java.net.HttpURLConnection) u.openConnection();
			c.setRequestMethod("POST");
			c.setRequestProperty("x-goog-api-key", key);
			c.setConnectTimeout(15000);
			// Düşünen modeller bazen 20-30 sn sürüyor: erken kesmeyelim
			c.setReadTimeout(45000);
			c.setDoOutput(true);
			c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
			org.json.JSONObject body = new org.json.JSONObject();
			body.put("systemInstruction", new org.json.JSONObject().put("parts",
					new org.json.JSONArray().put(new org.json.JSONObject().put("text", (sysNow != null) ? sysNow : SYSTEM))));
			if (searchNow) body.put("tools", new org.json.JSONArray().put(new org.json.JSONObject().put("google_search", new org.json.JSONObject())));
			// Hızlı cevap için az düşünsün; kısa cevap
			org.json.JSONObject gc = new org.json.JSONObject().put("maxOutputTokens", 2048);
			if (lowThink) gc.put("thinkingConfig", new org.json.JSONObject().put("thinkingLevel", "low"));
			body.put("generationConfig", gc);
			org.json.JSONArray contents = new org.json.JSONArray();
			synchronized (history) {
				if (System.currentTimeMillis() - lastTalk <= 180000) for (org.json.JSONObject h : history) contents.put(h);
			}
			contents.put(new org.json.JSONObject().put("role", "user")
					.put("parts", new org.json.JSONArray().put(new org.json.JSONObject().put("text", q))));
			body.put("contents", contents);
			try (java.io.OutputStream os = c.getOutputStream()) {
				os.write(body.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
			}
			int code = c.getResponseCode();
			java.io.InputStream is = (code >= 200 && code < 300) ? c.getInputStream() : c.getErrorStream();
			StringBuilder sb = new StringBuilder();
			try (java.io.BufferedReader r = new java.io.BufferedReader(
					new java.io.InputStreamReader(is, java.nio.charset.StandardCharsets.UTF_8))) {
				for (String l = r.readLine(); l != null; l = r.readLine()) sb.append(l).append('\n');
			}
			org.json.JSONObject res = new org.json.JSONObject(sb.toString());
			if (code < 200 || code >= 300) {
				String msg = res.optJSONObject("error") != null ? res.getJSONObject("error").optString("message") : ("" + code);
				String tag = ((code == 401) || (code == 403) && msg.toLowerCase(java.util.Locale.ROOT).contains("key")) ? "[anahtar]"
						: (code == 429) ? "[kota]" : ((code == 404) || (code == 400) || (code == 403)) ? "[model]" : "";
				if (msg.contains("limit: 0")) tag = "[model]";
				if ((code == 402) || msg.toLowerCase(java.util.Locale.ROOT).contains("prepayment")) tag = "[kredi]";
				return "Gemini hatası" + tag + ": " + msg;
			}
			var cands = res.optJSONArray("candidates");
			if ((cands == null) || (cands.length() == 0)) return "Cevap gelmedi.";
			org.json.JSONObject cc = cands.getJSONObject(0).optJSONObject("content");
			var parts = (cc == null) ? null : cc.optJSONArray("parts");
			if (parts == null) return "Gemini hatası: Boş cevap geldi (" + cands.getJSONObject(0).optString("finishReason") + ")";
			StringBuilder out = new StringBuilder();
			for (int i = 0; i < parts.length(); i++) out.append(parts.getJSONObject(i).optString("text"));
			return out.toString().replace("*", "").trim();
		}

		// ---- Alttaki dalgalı ışık + saydam alt yazı (büyük kart yerine) ----
		static volatile boolean chatting;
		static volatile boolean resumeMusic = true;
		static final me.aap.utils.pref.PreferenceStore.Pref<me.aap.utils.function.IntSupplier> AI_ORB =
				me.aap.utils.pref.PreferenceStore.Pref.i("SEYIR_AI_ORB", 1);
		static final me.aap.utils.pref.PreferenceStore.Pref<me.aap.utils.function.IntSupplier> AI_ORB_POS =
				me.aap.utils.pref.PreferenceStore.Pref.i("SEYIR_AI_ORB_POS", 1);
		static final me.aap.utils.pref.PreferenceStore.Pref<me.aap.utils.function.BooleanSupplier> AI_SUBS =
				me.aap.utils.pref.PreferenceStore.Pref.b("SEYIR_AI_SUBS", true);

		static final class Glow {
			static final int LISTEN = 0, THINK = 1, TALK = 2;
			private static android.widget.FrameLayout box;
			private static TextView sub;
			private static GlowView gv;
			private static MainActivityDelegate act;

			private static Object focusReq;
			private static boolean wasPlaying;

			/** Asistan açıkken çalan müziğin sesini kıs (bitince geri gelir). */
			private static void duck(MainActivityDelegate a) {
				if (focusReq != null) return;
				try {
					var cb = a.getMediaSessionCallback();
					wasPlaying = (cb != null) && cb.isPlaying();
					resumeMusic = true;
					android.media.AudioManager am = (android.media.AudioManager) a.getContext().getSystemService(Context.AUDIO_SERVICE);
					android.media.AudioFocusRequest r = new android.media.AudioFocusRequest.Builder(android.media.AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
							.setAudioAttributes(new android.media.AudioAttributes.Builder()
									.setUsage(android.media.AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
									.setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH).build())
							.setWillPauseWhenDucked(false)
							.setOnAudioFocusChangeListener(f -> {})
							.build();
					am.requestAudioFocus(r);
					focusReq = r;
				} catch (Throwable ignore) {
				}
			}

			private static void unduck() {
				Object r = focusReq;
				focusReq = null;
				MainActivityDelegate a = act;
				if ((r == null) || (a == null)) return;
				try {
					android.media.AudioManager am = (android.media.AudioManager) a.getContext().getSystemService(Context.AUDIO_SERVICE);
					am.abandonAudioFocusRequest((android.media.AudioFocusRequest) r);
				} catch (Throwable ignore) {
				}
				// Mikrofon açılınca durduysa kaldığı yerden devam etsin (kullanıcı "durdur/kapat" demediyse)
				if (wasPlaying && resumeMusic) VOICE_H.postDelayed(() -> {
					try {
						var cb = a.getMediaSessionCallback();
						if ((cb != null) && !cb.isPlaying() && resumeMusic) cb.onPlay();
					} catch (Throwable ignore) {
					}
				}, 800);
				wasPlaying = false;
			}

			static volatile int showGen;

			static void show(MainActivityDelegate a, int mode) {
				showGen++;
				chatting = true;
				act = a;
				duck(a);
				try {
					if (Wake.running) Wake.pauseFor(1500);
				} catch (Throwable ignore) {
				}
				VOICE_H.post(() -> {
					try {
						View cv = a.findViewById(android.R.id.content);
						if (!(cv instanceof android.widget.FrameLayout fl)) return;
						if ((box == null) || (box.getParent() != fl)) {
							if ((box != null) && (box.getParent() instanceof ViewGroup p)) p.removeView(box);
							Context ctx = fl.getContext();
							float d = ctx.getResources().getDisplayMetrics().density;
							box = new android.widget.FrameLayout(ctx);
							box.setTag("seyir_glow");
							box.setElevation(96 * d);
							int orb = Math.max(0, Math.min(4, a.getPrefs().getIntPref(AI_ORB)));
							int op = Math.max(0, Math.min(2, a.getPrefs().getIntPref(AI_ORB_POS)));
							if (orb == 0) {
								gv = new GlowView(ctx);
								gv.setOnClickListener(v -> end());
								box.addView(gv, new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (int) (110 * d), Gravity.BOTTOM));
							} else {
								// Yuvarlak mavi küre: altta solda / ortada / sağda
								OrbView ov = new OrbView(ctx, orb);
								gv = ov;
								ov.setOnClickListener(v -> end());
								int sz = (int) (92 * d);
								var olp = new android.widget.FrameLayout.LayoutParams(sz, sz, Gravity.BOTTOM
										| ((op == 0) ? Gravity.START : (op == 2) ? Gravity.END : Gravity.CENTER_HORIZONTAL));
								olp.setMargins((int) (14 * d), 0, (int) (14 * d), (int) (10 * d));
								box.addView(ov, olp);
							}
							// Yazının okunması için alttan hafif kararan saydam geçiş (kart değil)
							View scrim = new View(ctx);
							scrim.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,
									new int[]{0xCC000000, 0x88000000, 0x00000000}));
							box.addView(scrim, 0, new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (int) (190 * d), Gravity.BOTTOM));
							sub = new TextView(ctx);
							sub.setTextColor(0xF2FFFFFF);
							sub.setTextSize(18);
							sub.setGravity(Gravity.CENTER);
							sub.setMaxLines(3);
							sub.setEllipsize(android.text.TextUtils.TruncateAt.END);
							sub.setShadowLayer(6 * d, 0, 2 * d, 0xFF000000);
							sub.setTypeface(Typeface.DEFAULT_BOLD);
							sub.setPadding((int) (28 * d), 0, (int) (28 * d), 0);
							var slp = new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
							slp.bottomMargin = (int) (((a.getPrefs().getIntPref(AI_ORB) > 0) ? 108 : 46) * d);
							box.addView(sub, slp);
							fl.addView(box, new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));
							box.setAlpha(0f);
							box.animate().alpha(1f).setDuration(250).start();
						}
						gv.mode = mode;
						if (mode == LISTEN) sub.setText("");
					} catch (Throwable ignore) {
					}
				});
			}

			static void mode(int m) {
				GlowView g = gv;
				if (g != null) g.mode = m;
			}

			static void level(float rmsDb) {
				GlowView g = gv;
				if (g != null) g.target = Math.max(0f, Math.min(1f, (rmsDb + 1f) / 10f));
			}

			static void text(String t) {
				VOICE_H.post(() -> {
					if ((sub == null) || (act == null)) return;
					boolean on = act.getPrefs().getBooleanPref(AI_SUBS);
					sub.setText(on && (t != null) ? t : "");
				});
			}

			static boolean visible() {
				return (box != null) && (box.getParent() != null);
			}

			/** Kullanıcı ışığa dokununca ya da sohbet bitince. */
			static void end() {
				Ear.stop();
				try {
					if (speaking && (tts != null)) tts.stop();
				} catch (Throwable ignore) {
				}
				quiet = 0;
				hide();
			}

			static void hide() {
				chatting = false;
				unduck();
				Wake.hush(10000); // komutla açılan müzik başlarken uyandırma dinlemesi sesi kesmesin
				VOICE_H.post(() -> {
					View b = box;
					box = null;
					gv = null;
					sub = null;
					if ((b != null) && (b.getParent() instanceof ViewGroup p))
						b.animate().alpha(0f).setDuration(300).withEndAction(() -> p.removeView(b)).start();
				});
			}
		}

		/** Ekranın altında akan renkli dalgalar: dinlerken sesinizle, düşünürken yavaş, konuşurken canlı. */
		static class GlowView extends View {
			int mode;
			float target, lvl;
			private float ph;
			private final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
			private final android.graphics.Path path = new android.graphics.Path();
			private static final int[] COL = {0xFF3D8BFF, 0xFFB44CFF, 0xFFFF4F8B, 0xFFFFB020};

			GlowView(Context c) {
				super(c);
			}

			@Override
			protected void onDraw(android.graphics.Canvas c) {
				int w = getWidth(), h = getHeight();
				if (w == 0) return;
				ph += (mode == THINK_M) ? 0.035f : 0.07f;
				float want = (mode == 0) ? 0.18f + 0.82f * target
						: (mode == THINK_M) ? 0.30f + 0.12f * (float) Math.sin(ph * 2)
						: 0.45f + 0.25f * (float) Math.abs(Math.sin(ph * 3.1));
				lvl += (want - lvl) * 0.18f;
				// Alt kenarda ince parlak çizgi
				p.setShader(new android.graphics.LinearGradient(0, 0, w, 0, COL, null, android.graphics.Shader.TileMode.CLAMP));
				p.setAlpha(230);
				c.drawRect(0, h - 4 * getResources().getDisplayMetrics().density, w, h, p);
				for (int k = 0; k < COL.length; k++) {
					float amp = h * (0.25f + 0.55f * lvl) * (1f - k * 0.13f);
					float fr = 1.6f + k * 0.55f, off = k * 1.7f;
					path.reset();
					path.moveTo(0, h);
					for (int x = 0; x <= w; x += 8) {
						float s = (float) Math.sin(x * fr * Math.PI / w + ph * (1 + k * 0.3f) + off);
						float env = (float) Math.sin(Math.PI * x / w); // kenarlarda alçalsın
						float y = h - amp * (0.35f + 0.65f * Math.abs(s)) * (0.4f + 0.6f * env);
						path.lineTo(x, y);
					}
					path.lineTo(w, h);
					path.close();
					int col = COL[k];
					p.setShader(new android.graphics.LinearGradient(0, h - amp, 0, h,
							(col & 0x00FFFFFF) | 0x10000000, (col & 0x00FFFFFF) | 0x9A000000, android.graphics.Shader.TileMode.CLAMP));
					p.setAlpha(255);
					c.drawPath(path, p);
				}
				postInvalidateOnAnimation();
			}

			private static final int THINK_M = 1;
		}

		// ---- İnternetsiz "Hey Jarvis" (Vosk): müzik çalarken de dinler, ses odağı almadığı için şarkıyı kesmez ----
		static final me.aap.utils.pref.PreferenceStore.Pref<me.aap.utils.function.BooleanSupplier> AI_WAKE_OFFLINE =
				me.aap.utils.pref.PreferenceStore.Pref.b("SEYIR_AI_WAKE_OFFLINE", true);
		static final me.aap.utils.pref.PreferenceStore.Pref<me.aap.utils.function.BooleanSupplier> AI_WAKE_DEBUG =
				me.aap.utils.pref.PreferenceStore.Pref.b("SEYIR_AI_WAKE_DEBUG", true);

		static final class VWake {
			private static final String URL = "https://alphacephei.com/vosk/models/vosk-model-small-tr-0.3.zip";
			private static volatile org.vosk.Model model;
			private static org.vosk.Recognizer rec;
			private static org.vosk.android.SpeechService svc;
			private static volatile boolean busy, ticking, broken;
			private static String lastShown = "";
			private static Runnable hideR;

			/** Deneme yazısı: ekranın üstünde küçük, saydam satır ("Uyandırma: duyulan …"). */
			static void status(String t) {
				MainActivityDelegate a = act;
				if (a == null) return;
				try {
					if (!a.getPrefs().getBooleanPref(AI_WAKE_DEBUG)) return;
				} catch (Throwable ex) {
					return;
				}
				if (t.equals(lastShown)) return;
				lastShown = t;
				MAPS_H.post(() -> {
					try {
						View cv = a.findViewById(android.R.id.content);
						if (!(cv instanceof FrameLayout fl)) return;
						float d = fl.getResources().getDisplayMetrics().density;
						TextView tv = fl.findViewWithTag("seyir_vdbg");
						if (tv == null) {
							tv = new TextView(fl.getContext());
							tv.setTag("seyir_vdbg");
							tv.setTextSize(12);
							tv.setTextColor(0xFFFFFFFF);
							tv.setPadding((int) (10 * d), (int) (4 * d), (int) (10 * d), (int) (4 * d));
							GradientDrawable g = new GradientDrawable();
							g.setCornerRadius(10 * d);
							g.setColor(0x99000000);
							tv.setBackground(g);
							tv.setElevation(99 * d);
							var lp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
									Gravity.TOP | Gravity.CENTER_HORIZONTAL);
							lp.topMargin = (int) (4 * d);
							fl.addView(tv, lp);
						}
						tv.setText("🎙 " + t);
						tv.setVisibility(View.VISIBLE);
						TextView ft = tv;
						if (hideR != null) MAPS_H.removeCallbacks(hideR);
						hideR = () -> ft.setVisibility(View.GONE);
						MAPS_H.postDelayed(hideR, 4000);
					} catch (Throwable ignore) {
					}
				});
			}
			static volatile MainActivityDelegate act;
			private static long cool, failAt;

			static java.io.File dir(Context c) {
				return new java.io.File(c.getApplicationContext().getFilesDir(), "vosk-tr");
			}

			static boolean ready(Context c) {
				return new java.io.File(dir(c), "seyir.ok").exists();
			}

			static boolean wanted(MainActivityDelegate a) {
				try {
					return a.getPrefs().getBooleanPref(WAKE_ON) && a.getPrefs().getBooleanPref(AI_WAKE_OFFLINE);
				} catch (Throwable ex) {
					return false;
				}
			}

			private static boolean reported;

			/** true: Vosk devrede (Google ile sürekli dinleme gerekmez). */
			static boolean ensure(MainActivityDelegate a) {
				act = a;
				if (!reported) {
					reported = true;
					Context c0 = a.getContext();
					String st = !wanted(a) ? "kapalı (ayar)" : broken ? "bu telefonda çalışmadı" : ready(c0) ? ((model != null) ? "hazır" : "model açılıyor…")
							: busy ? "model iniyor…" : "model indirilecek";
					try {
						if (a.getPrefs().getBooleanPref(AI_WAKE_DEBUG))
							Toast.makeText(c0.getApplicationContext(), "Jarvis internetsiz uyandırma: " + st, Toast.LENGTH_LONG).show();
					} catch (Throwable ignore) {
					}
				}
				if (!wanted(a)) {
					stop();
					return false;
				}
				Context ctx = a.getContext();
				if (broken) return false; // telefonda çalışmadı: Google dinlemesi devam etsin
				if (!ready(ctx)) {
					download(ctx);
					return false;
				}
				if ((model == null) && !busy) load(ctx);
				if (!ticking) {
					ticking = true;
					VOICE_H.postDelayed(VWake::tick, 1000);
				}
				return model != null; // model yüklenene kadar Google dinlemesi sürsün
			}

			private static void download(Context ctx) {
				if (busy || (SystemClock.uptimeMillis() - failAt < 10 * 60000L && failAt > 0)) return;
				busy = true;
				Context app = ctx.getApplicationContext();
				MAPS_H.post(() -> Toast.makeText(app, "Jarvis: internetsiz uyandırma modeli indiriliyor (35 MB)…", Toast.LENGTH_LONG).show());
				status("Uyandırma modeli indiriliyor…");
				new Thread(() -> {
					java.io.File d = dir(app), tmp = new java.io.File(app.getCacheDir(), "vosk-tr.zip");
					try {
						java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(URL).openConnection();
						c.setConnectTimeout(15000);
						c.setReadTimeout(30000);
						long total = c.getContentLengthLong(), got = 0;
						int lastPct = -1;
						try (java.io.InputStream in = c.getInputStream(); java.io.OutputStream out = new java.io.FileOutputStream(tmp)) {
							byte[] b = new byte[65536];
							for (int n; (n = in.read(b)) > 0; ) {
								out.write(b, 0, n);
								got += n;
								int pct = (total > 0) ? (int) (got * 100 / total) : (int) (got / 1000000);
								if (pct / 5 != lastPct / 5) {
									lastPct = pct;
									String msg = (total > 0) ? "Uyandırma modeli indiriliyor: %" + pct : "Uyandırma modeli indiriliyor: " + pct + " MB";
									status(msg);
									if (pct % 25 == 0 && pct > 0 && pct < 100) {
										String m2 = msg;
										MAPS_H.post(() -> Toast.makeText(app, m2, Toast.LENGTH_SHORT).show());
									}
								}
							}
						}
						status("Model açılıyor…");
						deleteAll(d);
						d.mkdirs();
						try (java.util.zip.ZipInputStream z = new java.util.zip.ZipInputStream(new java.io.FileInputStream(tmp))) {
							byte[] b = new byte[65536];
							for (java.util.zip.ZipEntry e; (e = z.getNextEntry()) != null; ) {
								String name = e.getName();
								int sl = name.indexOf('/');
								if (sl >= 0) name = name.substring(sl + 1); // üst klasörü at
								if (name.isEmpty() || name.contains("..")) continue;
								java.io.File f = new java.io.File(d, name);
								if (e.isDirectory()) {
									f.mkdirs();
									continue;
								}
								f.getParentFile().mkdirs();
								try (java.io.OutputStream out = new java.io.FileOutputStream(f)) {
									for (int n; (n = z.read(b)) > 0; ) out.write(b, 0, n);
								}
							}
						}
						new java.io.File(d, "seyir.ok").createNewFile();
						MAPS_H.post(() -> Toast.makeText(app, "Jarvis artık müzik çalarken de \"Hey Jarvis\"i duyar", Toast.LENGTH_LONG).show());
						busy = false;
						MainActivityDelegate a = act;
						if (a != null) VOICE_H.post(() -> Wake.ensure(a));
					} catch (Throwable ex) {
						failAt = SystemClock.uptimeMillis();
						busy = false;
						Guard.log("vosk-indir", ex);
						status("Model indirilemedi: " + ex.getClass().getSimpleName());
						String em = "Jarvis: model indirilemedi (" + ex.getClass().getSimpleName() + "). İnterneti kontrol edip Seyir'i yeniden açın.";
						MAPS_H.post(() -> Toast.makeText(app, em, Toast.LENGTH_LONG).show());
					} finally {
						tmp.delete();
					}
				}, "seyir-vosk-dl").start();
			}

			private static void deleteAll(java.io.File f) {
				java.io.File[] l = f.listFiles();
				if (l != null) for (java.io.File x : l) deleteAll(x);
				f.delete();
			}

			private static void load(Context ctx) {
				busy = true;
				new Thread(() -> {
					try {
						org.vosk.LibVosk.setLogLevel(org.vosk.LogLevel.WARNINGS);
						org.vosk.Model m = new org.vosk.Model(dir(ctx).getAbsolutePath());
						rec = new org.vosk.Recognizer(m, 16000.0f);
						model = m;
						status("Uyandırma hazır, dinliyor");
						MAPS_H.post(() -> Toast.makeText(ctx.getApplicationContext(), "Jarvis: internetsiz uyandırma hazır. \"Hey Jarvis\" deyin.", Toast.LENGTH_LONG).show());
						MainActivityDelegate a = act;
						if (a != null) VOICE_H.post(() -> Wake.ensure(a)); // Google dinlemesini bırak
					} catch (LinkageError ex) { // kütüphane bu telefonda çalışmıyor
						broken = true;
						Guard.log("vosk-yukle", ex);
						status("Uyandırma çalışmadı (kütüphane): " + ex.getClass().getSimpleName());
						String em = "Jarvis: internetsiz dinleme bu telefonda açılamadı (" + ex.getClass().getSimpleName() + ")";
						MAPS_H.post(() -> Toast.makeText(ctx.getApplicationContext(), em, Toast.LENGTH_LONG).show());
						MainActivityDelegate a = act;
						if (a != null) VOICE_H.post(() -> Wake.ensure(a));
					} catch (Throwable ex) {
						Guard.log("vosk-yukle", ex);
						status("Model yüklenemedi, yeniden indirilecek: " + ex.getClass().getSimpleName());
						String em = "Jarvis: model açılamadı (" + ex.getClass().getSimpleName() + "), yeniden indirilecek";
						MAPS_H.post(() -> Toast.makeText(ctx.getApplicationContext(), em, Toast.LENGTH_LONG).show());
						// Bozuk indirme olabilir: bir dahaki sefere yeniden indirilsin
						new java.io.File(dir(ctx), "seyir.ok").delete();
						model = null;
						MainActivityDelegate a = act;
						if (a != null) VOICE_H.post(() -> Wake.ensure(a));
					}
					busy = false;
				}, "seyir-vosk-load").start();
			}

			/** Saniyede bir: dinlemenin açık olması gerekiyor mu? (Jarvis konuşurken, sohbet, arama sırasında kapalı) */
			private static void tick() {
				MainActivityDelegate a = act;
				if ((a == null) || !wanted(a)) {
					stop();
					ticking = false;
					return;
				}
				VOICE_H.postDelayed(VWake::tick, 1000);
				boolean want = (model != null) && (rec != null) && !chatting && !speaking && !callAsking && (Call.state == 0)
						&& (Ear.rec == null) && (SystemClock.uptimeMillis() > cool);
				try {
					if (want && (svc == null)) start();
					else if (!want && (svc != null)) stop();
				} catch (Throwable ex) {
					Guard.log("vosk", ex);
					status("Mikrofon açılamadı: " + ex.getClass().getSimpleName());
					broken = true;
					stop();
					VOICE_H.post(() -> Wake.ensure(a));
				}
			}

			private static void start() throws java.io.IOException {
				if (androidx.core.content.ContextCompat.checkSelfPermission(act.getContext(), android.Manifest.permission.RECORD_AUDIO)
						!= android.content.pm.PackageManager.PERMISSION_GRANTED) return;
				rec.reset();
				svc = new org.vosk.android.SpeechService(rec, 16000.0f);
				svc.startListening(new org.vosk.android.RecognitionListener() {
					@Override public void onPartialResult(String h) { check(h, "partial"); }
					@Override public void onResult(String h) { check(h, "text"); }
					@Override public void onFinalResult(String h) {}
					@Override public void onError(Exception e) {
						stop();
						cool = SystemClock.uptimeMillis() + 5000;
						status("Dinleme hatası: " + e.getClass().getSimpleName());
					}
					@Override public void onTimeout() { stop(); }
				});
			}

			static void stop() {
				org.vosk.android.SpeechService s = svc;
				svc = null;
				if (s != null) try {
					s.stop();
					s.shutdown();
				} catch (Throwable ignore) {
				}
			}

			// ---- Öğrenme: kullanıcı 5 kez "Hey Jarvis" der, modelin bunu hangi kelimelerle duyduğu kaydedilir ----
			private static volatile int learnLeft;
			private static final java.util.Map<String, Integer> learnCounts = new java.util.HashMap<>();
			private static final java.util.Set<String> STOP = new java.util.HashSet<>(java.util.Arrays.asList(
					"hey", "ey", "hay", "he", "bir", "ve", "bu", "su", "o", "ne", "da", "de", "mi", "ben", "sen", "biz", "var", "yok",
					"evet", "hayir", "tamam", "ama", "ile", "icin", "gibi", "cok", "en", "ki", "ya", "ah", "oh", "hi", "a", "e", "i"));

			static void startLearn(MainActivityDelegate a) {
				act = a;
				if (!ready(a.getContext()) || (model == null)) {
					speak(a, "İnternetsiz dinleyici henüz hazır değil. Model indikten sonra tekrar deneyin.");
					return;
				}
				synchronized (learnCounts) {
					learnCounts.clear();
				}
				infoCard(a, "Jarvis öğreniyor", "Bip sesinden sonra değil, konuşmam bitince 5 kez \"Hey " + name(a)
						+ "\" deyin. Her seferinde 2 saniye bekleyin. Üstte kaçıncısı olduğunu göreceksiniz.");
				speak(a, "Tamam. Konuşmam bitince beş kez, aralarında biraz bekleyerek, hey " + name(a) + " deyin.", () -> {
					learnLeft = 5;
					cool = 0;
					status("Öğreniliyor: 0/5 — şimdi \"Hey " + name(a) + "\" deyin");
				});
			}

			private static void learnAdd(String t) {
				String n = norm(t);
				if (n.isEmpty()) return;
				synchronized (learnCounts) {
					for (String w : new java.util.HashSet<>(java.util.Arrays.asList(n.split(" "))))
						if ((w.length() >= 3) && !STOP.contains(w)) learnCounts.merge(w, 1, Integer::sum);
				}
				learnLeft--;
				status("Öğreniliyor: " + (5 - learnLeft) + "/5 — duyulan: " + t);
				if (learnLeft > 0) return;
				java.util.List<String> keep = new java.util.ArrayList<>();
				synchronized (learnCounts) {
					for (var e : learnCounts.entrySet()) if (e.getValue() >= 2) keep.add(e.getKey());
					if (keep.isEmpty()) keep.addAll(learnCounts.keySet()); // hep farklı duyduysa hepsini al
				}
				MainActivityDelegate a = act;
				if (a == null) return;
				java.util.Set<String> all = new java.util.LinkedHashSet<>(learned(a.getContext()));
				all.addAll(keep);
				java.util.List<String> l = new java.util.ArrayList<>(all);
				while (l.size() > 30) l.remove(0);
				xp(a.getContext()).edit().putString("wake_words", new org.json.JSONArray(l).toString()).apply();
				cool = SystemClock.uptimeMillis() + 6000;
				String said = String.join(", ", keep);
				VOICE_H.post(() -> {
					infoCard(a, "Öğrendim", "Sizi şöyle duyuyorum: " + said + ". Artık \"Hey " + name(a) + "\" deyince uyanacağım.");
					speak(a, "Tamam, öğrendim. Artık hey " + name(a) + " deyince uyanacağım.");
				});
			}

			static java.util.List<String> learned(Context ctx) {
				java.util.List<String> l = new java.util.ArrayList<>();
				try {
					org.json.JSONArray ja = new org.json.JSONArray(xp(ctx).getString("wake_words", "[]"));
					for (int i = 0; i < ja.length(); i++) l.add(ja.getString(i));
				} catch (Throwable ignore) {
				}
				return l;
			}

			private static void check(String json, String key) {
				try {
					String t = new org.json.JSONObject(json).optString(key, "");
					if (t.isEmpty()) return;
					if (learnLeft > 0) { // öğrenirken uyanma, yalnız kaydet
						if ("text".equals(key)) {
							learnAdd(t); // (rec.reset burada yok: dinleme iş parçacığıyla aynı anda çağrılınca uygulama çöküyordu)
						} else status("Öğreniliyor: " + (5 - learnLeft) + "/5 — duyulan: " + t);
						return;
					}
					status("duyulan: " + t);
					String n = norm(t);
					MainActivityDelegate a = act;
					if ((a == null) || !hit(a, n)) {
						return;
					}
					cool = SystemClock.uptimeMillis() + 4000;
					stop();
					VOICE_H.post(() -> voice(a)); // müziğin sesi kısılır, dinlemeye başlar
				} catch (Throwable ignore) {
				}
			}

			/** "jarvis" ve Türkçe modelin onu yazdığı biçimler; "servis" gibi gerçek kelimeler yalnız "hey" ile. */
			private static boolean hit(MainActivityDelegate a, String n) {
				String an = norm(name(a));
				String t = " " + n + " ";
				if (t.contains(" " + an + " ")) return true;
				String w = norm(a.getPrefs().getStringPref(WAKE_WORD));
				if (!w.isEmpty() && t.contains(" " + w + " ")) return true;
				for (String v : learned(a.getContext())) if (t.contains(" " + v + " ")) return true;
				if (an.equals("jarvis")) {
					for (String v : new String[]{"carvis", "cervis", "jervis", "jarvis", "carviz", "cerviz", "harvis", "garvis", "oscar"})
						if (t.contains(" " + v)) return true;
					return n.matches(".*\\b(hey|ey|hay|he) (servis|cervis|carvis|jarvis|sevgi|serbest|berbat|carsi)\\b.*");
				}
				return false;
			}
		}

		// ---- Mola, hatırlatıcı, hafıza, ses seçimi, kısayollar ----
		static final me.aap.utils.pref.PreferenceStore.Pref<me.aap.utils.function.BooleanSupplier> AI_BREAK =
				me.aap.utils.pref.PreferenceStore.Pref.b("SEYIR_AI_BREAK", true);
		static final me.aap.utils.pref.PreferenceStore.Pref<me.aap.utils.function.IntSupplier> AI_RATE =
				me.aap.utils.pref.PreferenceStore.Pref.i("SEYIR_AI_RATE", 92);
		static final me.aap.utils.pref.PreferenceStore.Pref<me.aap.utils.function.Supplier<String>> AI_MACROS =
				me.aap.utils.pref.PreferenceStore.Pref.s("SEYIR_AI_MACROS",
						"sabah modu = işe git, hava nasıl | akşam modu = eve git, en sevdiğim radyoyu aç | mola modu = en yakın kafe");

		private static SharedPreferences xp(Context ctx) {
			return ctx.getApplicationContext().getSharedPreferences("seyir_ai_extra", Context.MODE_PRIVATE);
		}

		// Mola: 2 saat aralıksız sürünce, sonra her 30 dakikada bir
		private static boolean ticking;
		private static long driveMs, stopMs, nextBreak = 120 * 60000L;

		static void startTicker() {
			if (ticking) return;
			ticking = true;
			VOICE_H.postDelayed(SeyirAi::tick, 60000);
		}

		private static void tick() {
			VOICE_H.postDelayed(SeyirAi::tick, 60000);
			try {
				MainActivityDelegate a = Extra.act;
				if (a == null) return;
				try {
					Wake.ensure(a); // açılışta kaçtıysa uyandırma dinlemesi yine kurulsun
				} catch (Throwable ex) {
					Guard.log("uyandirma", ex);
				}
				if (Extra.speedKmh > 15) {
					driveMs += 60000;
					stopMs = 0;
				} else {
					stopMs += 60000;
					if (stopMs >= 15 * 60000L) { // 15 dk durduysa mola verilmiş sayılır
						driveMs = 0;
						nextBreak = 120 * 60000L;
					}
				}
				if ((driveMs >= nextBreak) && a.getPrefs().getBooleanPref(AI_BREAK) && !chatting && !callAsking) {
					nextBreak += 30 * 60000L;
					long h = driveMs / 3600000L, m = (driveMs / 60000L) % 60;
					String sure = (h > 0 ? h + " saat " : "") + (m > 0 ? m + " dakika" : "").trim();
					Glow.show(a, Glow.TALK);
					speak(a, sure.trim() + " süredir aralıksız yoldasınız. Kısa bir mola vermenizi öneririm. En yakın dinlenme tesisini bulayım mı?",
							() -> askYes(a, 0, y -> {
								if (y) findNearest(a, "[highway~\"services|rest_area\"]", "dinlenme tesisi");
								else speak(a, "Peki, dikkatli sürün.", Glow::hide);
							}, null));
				}
			} catch (Throwable ex) {
				Guard.log("mola", ex);
			}
		}

		// Hatırlatıcı: "yarın 9'da faturayı ödemeyi hatırlat", "1 saat sonra beni uyar ilacımı içeyim"
		private static final java.util.regex.Pattern REL = java.util.regex.Pattern.compile(
				"(?iu)(\\d+|bir|iki|üç|dört|beş|on|on beş|yirmi|otuz|kırk|elli|yarım)\\s*(dakika|dk|saat)\\s*(sonra|içinde)");
		private static final java.util.regex.Pattern ABS = java.util.regex.Pattern.compile(
				"(?iu)(yarın\\s+)?(sabah\\s+|öğlen\\s+|öğleden sonra\\s+|akşam\\s+|gece\\s+)?(saat\\s+)?(\\d{1,2})(?:[:.](\\d{2}))?(?:['’]?\\s*(?:de|da|te|ta|'de|'da))?(?=\\s|$)");

		private static int wnum(String w) {
			String[][] t = {{"bir", "1"}, {"iki", "2"}, {"üç", "3"}, {"dört", "4"}, {"beş", "5"}, {"on beş", "15"}, {"on", "10"},
					{"yirmi", "20"}, {"otuz", "30"}, {"kırk", "40"}, {"elli", "50"}};
			for (String[] x : t) if (w.equalsIgnoreCase(x[0])) return Integer.parseInt(x[1]);
			try {
				return Integer.parseInt(w);
			} catch (Throwable ex) {
				return -1;
			}
		}

		static boolean reminderVoice(MainActivityDelegate a, String raw) {
			String r = raw.trim();
			String lr = r.toLowerCase(TR);
			if (!lr.matches("(?s).*(hatırlat|hatirlat|beni uyar|bana uyar|haber ver).*") || lr.contains("hız uyar")) return false;
			// "eve gelince / varınca" → eve varınca okunan notlara
			if (lr.matches("(?s).*\\b(eve|evime)\\s+(gelince|varınca|varinca|gidince|dönünce|vardığımda|geldiğimde).*")) {
				String t = clean(lr.replaceAll("\\b(eve|evime)\\s+\\S+", ""));
				Notes.add(a.getContext(), t.isEmpty() ? "Hatırlatma" : t);
				speak(a, "Tamam, eve varınca hatırlatırım: " + t);
				return true;
			}
			long at = 0;
			String rest = lr;
			java.util.regex.Matcher m = REL.matcher(lr);
			if (m.find()) {
				int n = m.group(1).equalsIgnoreCase("yarım") ? 30 : wnum(m.group(1));
				if (n <= 0) return false;
				boolean hr = m.group(2).startsWith("saat") && !m.group(1).equalsIgnoreCase("yarım");
				at = System.currentTimeMillis() + n * (hr ? 3600000L : 60000L);
				rest = lr.substring(0, m.start()) + " " + lr.substring(m.end());
			} else {
				m = ABS.matcher(lr);
				boolean found = false;
				while (m.find()) {
					// "saat" ya da ek ('de) ya da sabah/akşam olmalı: düz sayı (ör. "2 ekmek") saat sayılmasın
					String all = m.group(0);
					if ((m.group(3) == null) && (m.group(2) == null) && (m.group(1) == null) && !all.matches("(?s).*(de|da|te|ta)\\s*$")) continue;
					int h = Integer.parseInt(m.group(4)), mi = (m.group(5) != null) ? Integer.parseInt(m.group(5)) : 0;
					if ((h > 23) || (mi > 59)) continue;
					String part = (m.group(2) == null) ? "" : m.group(2).trim();
					if ((part.startsWith("akşam") || part.startsWith("gece") || part.startsWith("öğleden")) && (h < 12)) h += 12;
					java.util.Calendar c = java.util.Calendar.getInstance();
					c.set(java.util.Calendar.HOUR_OF_DAY, h);
					c.set(java.util.Calendar.MINUTE, mi);
					c.set(java.util.Calendar.SECOND, 0);
					if (m.group(1) != null) c.add(java.util.Calendar.DAY_OF_YEAR, 1);
					else if (c.getTimeInMillis() <= System.currentTimeMillis()) {
						// Saat geçtiyse: 1-11 arası ve öğleden sonraysa akşamı kastetmiştir, yoksa yarın
						if ((part.isEmpty()) && (h < 12) && (java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY) < h + 12))
							c.add(java.util.Calendar.HOUR_OF_DAY, 12);
						else c.add(java.util.Calendar.DAY_OF_YEAR, 1);
					}
					at = c.getTimeInMillis();
					rest = lr.substring(0, m.start()) + " " + lr.substring(m.end());
					found = true;
					break;
				}
				if (!found) {
					if (lr.matches("(?s).*\\byarın\\b.*")) { // "yarın hatırlat": sabah 9
						java.util.Calendar c = java.util.Calendar.getInstance();
						c.add(java.util.Calendar.DAY_OF_YEAR, 1);
						c.set(java.util.Calendar.HOUR_OF_DAY, 9);
						c.set(java.util.Calendar.MINUTE, 0);
						at = c.getTimeInMillis();
						rest = lr.replace("yarın", " ");
					} else return false; // zamansız "hatırlat X": not olarak kalsın (mevcut komut)
				}
			}
			String text = clean(rest);
			if (text.isEmpty()) text = "Hatırlatma zamanı";
			schedule(a.getContext(), at, text);
			java.util.Calendar c = java.util.Calendar.getInstance();
			c.setTimeInMillis(at);
			boolean tomorrow = c.get(java.util.Calendar.DAY_OF_YEAR) != java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_YEAR);
			speak(a, String.format(TR, "Tamam, %ssaat %d:%02d'de hatırlatırım: %s", tomorrow ? "yarın " : "",
					c.get(java.util.Calendar.HOUR_OF_DAY), c.get(java.util.Calendar.MINUTE), text));
			return true;
		}

		private static String clean(String s) {
			String t = " " + s + " ";
			for (String w : new String[]{"hatırlatır mısın", "hatırlatırmısın", "hatırlatsana", "hatırlat", "hatirlat", "beni uyar", "bana uyar",
					"haber ver", "bana", "beni", "lütfen", "jarvis", "diye", "saat", "bugün", "yarın", "sabah", "akşam", "gece", "öğlen", "ki", "şunu", "bunu"})
				t = t.replace(" " + w + " ", " ");
			t = t.replaceAll("[\\s,.:;!?]+", " ").trim();
			return t;
		}

		private static void schedule(Context ctx, long at, String text) {
			Context app = ctx.getApplicationContext();
			try {
				SharedPreferences p = xp(app);
				int id = p.getInt("rem_id", 0) + 1;
				p.edit().putInt("rem_id", id).apply();
				android.app.AlarmManager am = (android.app.AlarmManager) app.getSystemService(Context.ALARM_SERVICE);
				var pi = android.app.PendingIntent.getBroadcast(app, 7400 + (id % 500), new Intent(app, ParkAlarm.class).putExtra("rem", text),
						android.app.PendingIntent.FLAG_IMMUTABLE | android.app.PendingIntent.FLAG_UPDATE_CURRENT);
				try {
					am.setExactAndAllowWhileIdle(android.app.AlarmManager.RTC_WAKEUP, at, pi);
				} catch (Throwable ex) {
					am.setAndAllowWhileIdle(android.app.AlarmManager.RTC_WAKEUP, at, pi);
				}
			} catch (Throwable ex) {
				Guard.log("hatirlatici", ex);
			}
		}

		// Hafıza: Jarvis'in kullanıcı hakkında bildikleri
		static java.util.List<String> facts(Context ctx) {
			java.util.List<String> l = new java.util.ArrayList<>();
			try {
				org.json.JSONArray ja = new org.json.JSONArray(xp(ctx).getString("facts", "[]"));
				for (int i = 0; i < ja.length(); i++) l.add(ja.getString(i));
			} catch (Throwable ignore) {
			}
			return l;
		}

		static void addFact(Context ctx, String f) {
			f = f.trim().replaceAll("[.\\s]+$", "");
			if (f.isEmpty()) return;
			java.util.List<String> l = facts(ctx);
			if (l.contains(f)) return;
			l.add(f);
			while (l.size() > 40) l.remove(0);
			xp(ctx).edit().putString("facts", new org.json.JSONArray(l).toString()).apply();
		}

		static boolean memoryVoice(MainActivityDelegate a, String raw) {
			String r = raw.trim();
			java.util.regex.Matcher m = java.util.regex.Pattern.compile(
					"(?iu)^(?:aklında tut|aklında bulunsun|bunu hatırla|şunu hatırla|şunu bil|bunu bil|bilmen gereken|unutma ki|bil ki|kaydet ki|şunu kaydet)[:,]?\\s+(.+)$").matcher(r);
			if (m.find()) {
				addFact(a.getContext(), m.group(1));
				speak(a, "Tamam, aklımda tutuyorum.");
				return true;
			}
			m = java.util.regex.Pattern.compile("(?iu)^(?:benim adım|adım)\\s+(\\p{L}+)").matcher(r);
			if (m.find()) {
				addFact(a.getContext(), "Kullanıcının adı " + m.group(1));
				speak(a, "Memnun oldum " + m.group(1) + " Bey.");
				return true;
			}
			String n = norm(r);
			if (has(n, "hafizani sil", "her seyi unut", "hepsini unut", "bildiklerini unut", "hafizani temizle")) {
				xp(a.getContext()).edit().remove("facts").apply();
				speak(a, "Tamam, hakkınızda bildiklerimi sildim.");
				return true;
			}
			return false;
		}

		// Ses seçimi: "sesini değiştir" Türkçe sesler arasında sırayla geçer
		static void applyVoice(Context ctx) {
			try {
				if (tts == null) return;
				int rate = 92;
				MainActivityDelegate a = Extra.act;
				if (a != null) rate = a.getPrefs().getIntPref(AI_RATE);
				tts.setSpeechRate(Math.max(50, Math.min(160, rate)) / 100f);
				String vn = xp(ctx).getString("voice", "");
				if (vn.isEmpty()) return;
				for (android.speech.tts.Voice v : tts.getVoices())
					if (v.getName().equals(vn)) {
						tts.setVoice(v);
						break;
					}
			} catch (Throwable ignore) {
			}
		}

		static boolean voiceChange(MainActivityDelegate a, String s) {
			if (has(s, "varsayilan sese don", "eski sesine don", "eski sesin")) {
				xp(a.getContext()).edit().remove("voice").apply();
				try {
					tts.setLanguage(TR);
				} catch (Throwable ignore) {
				}
				speak(a, "Varsayılan sesime döndüm.");
				return true;
			}
			if (!has(s, "sesini degistir", "baska ses", "baska bir ses", "sesin degissin", "farkli ses", "sesini degistirir misin")) return false;
			if ((tts == null) || !ttsReady) {
				warm(a);
				speak(a, "Bir saniye, tekrar deneyin.");
				return true;
			}
			try {
				java.util.List<android.speech.tts.Voice> vs = new java.util.ArrayList<>();
				for (android.speech.tts.Voice v : tts.getVoices())
					if ("tr".equals(v.getLocale().getLanguage()) && !v.getFeatures().contains("notInstalled")) vs.add(v);
				vs.sort((x, y) -> x.getName().compareTo(y.getName()));
				if (vs.size() < 2) {
					speak(a, "Telefonda başka Türkçe ses yüklü değil. Google sesli okuma ayarlarından Türkçe sesleri indirebilirsiniz.");
					return true;
				}
				String cur = (tts.getVoice() == null) ? "" : tts.getVoice().getName();
				int i = 0;
				for (int k = 0; k < vs.size(); k++) if (vs.get(k).getName().equals(cur)) i = k + 1;
				android.speech.tts.Voice nv = vs.get(i % vs.size());
				tts.setVoice(nv);
				xp(a.getContext()).edit().putString("voice", nv.getName()).apply();
				speak(a, "Bu sesim nasıl? Beğenmezseniz yine sesini değiştir deyin. " + ((i % vs.size()) + 1) + ". ses, toplam " + vs.size() + " ses var.");
			} catch (Throwable ex) {
				speak(a, "Sesi değiştiremedim.");
			}
			return true;
		}

		// Kısayollar: "sabah modu" → birden fazla komut sırayla
		static boolean macroVoice(MainActivityDelegate a, String s) {
			String all = a.getPrefs().getStringPref(AI_MACROS);
			if ((all == null) || all.trim().isEmpty()) return false;
			for (String part : all.split("\\|")) {
				int eq = part.indexOf('=');
				if (eq <= 0) continue;
				String name = norm(part.substring(0, eq));
				if (name.isEmpty() || !(s.equals(name) || s.startsWith(name + " ") || s.equals(name + " ac") || s.equals(name + " baslat"))) continue;
				String[] cmds = part.substring(eq + 1).split(",");
				speak(a, part.substring(0, eq).trim() + " başlıyor.");
				long delay = 1500;
				for (String c : cmds) {
					String cmd = c.trim();
					if (cmd.isEmpty()) continue;
					VOICE_H.postDelayed(() -> {
						java.util.List<String> l = java.util.Collections.singletonList(cmd);
						if (!seyirVoice(a, l)) ask(a, cmd);
					}, delay);
					delay += 3500;
				}
				return true;
			}
			return false;
		}

		// ---- Sesle mesaj: "Ahmet'e WhatsApp'tan yaz, geliyorum" / "annemize mesaj at" (Mesajlar ekranı açılmaz) ----
		private static final String CH_WA = "(?:whats ?app|whatsap|vatsap|vatsapp|watsap|watsapp|wp|wap)";
		private static final String CH_SMS = "(?:sms|kısa mesaj|kisa mesaj|normal mesaj|mesajlar|mesajlardan)";

		/** Cümle mesaj göndermek mi? Öyleyse akışı başlatır. */
		static boolean sendVoice(MainActivityDelegate a, String raw) {
			String r = raw.trim();
			java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?iu)^(.+?)\\s+(?:(" + CH_WA + "|" + CH_SMS + ")\\p{L}*['’]?\\p{L}*\\s+)?"
					+ "(?:bir\\s+)?(mesaj\\s+|sms\\s+)?(at|atar m[ıi]s[ıi]n|atsana|g[öo]nder|g[öo]nderir misin|yaz|yazar m[ıi]s[ıi]n|yazsana|yolla)\\b[\\s,:]*(.*)$").matcher(r);
			if (!m.find()) return false;
			String chWord = (m.group(2) == null) ? "" : m.group(2).toLowerCase(TR);
			boolean hasMsgWord = (m.group(3) != null) || !chWord.isEmpty();
			String who = m.group(1).trim();
			// "whatsapp'tan Ahmet'e yaz" gibi sıralar: kanal kelimesi kişinin içinde kalmış olabilir
			java.util.regex.Matcher cm = java.util.regex.Pattern.compile("(?iu)\\b(" + CH_WA + "|" + CH_SMS + ")\\p{L}*['’]?\\p{L}*").matcher(who);
			if (cm.find()) {
				chWord = cm.group(1).toLowerCase(TR);
				who = (who.substring(0, cm.start()) + " " + who.substring(cm.end())).trim();
				hasMsgWord = true;
			}
			if (!hasMsgWord) return false; // "yaz" tek başına: başka komut olabilir
			who = who.replaceAll("(?iu)^(jarvis|hey|lütfen)\\s+", "").replaceAll("['’`´]\\p{L}*$", "").trim();
			String n = norm(who);
			if (n.isEmpty() || n.equals("bir") || n.equals("yeni") || n.equals("ona") || n.equals("not")) return false;
			int ch = chWord.matches("(?iu)" + CH_WA) ? 1 : chWord.isEmpty() ? 0 : 2;
			String text = m.group(5).trim().replaceAll("(?iu)^(ki|diye|şunu|sunu)\\s+", "").trim();
			sendFlow(a, who, ch, text);
			return true;
		}

		static void sendFlow(MainActivityDelegate a, String who, int ch, String text) {
			Context ctx = a.getContext();
			if (!Phone.granted(ctx)) {
				Phone.ensurePerms(a, () -> sendFlow(a, who, ch, text));
				return;
			}
			String[] c0 = Phone.find(ctx, who);
			// Türkçe ekler: "annemize", "babama", "Ahmet'e" → "annem", "baba", "Ahmet"
			for (int k = 1; (c0 == null) && (k <= 4) && (who.length() - k >= 3); k++) c0 = Phone.find(ctx, who.substring(0, who.length() - k));
			final String[] c = c0;
			Glow.show(a, Glow.TALK);
			if (c == null) {
				speak(a, "Rehberde " + who + " adında birini bulamadım.", Glow::hide);
				return;
			}
			if (ch == 0) {
				speak(a, c[0] + " kişisine WhatsApp'tan mı, SMS ile mi göndereyim?", () -> askChannel(a, c, text, 0));
				return;
			}
			withText(a, c, ch, text);
		}

		private static void askChannel(MainActivityDelegate a, String[] c, String text, int tryNo) {
			if (!chatting) return;
			Glow.show(a, Glow.LISTEN);
			beep(a);
			Ear.listen(a, res -> VOICE_H.post(() -> {
				if (!chatting) return;
				String q = ((res == null) || res.isEmpty()) ? "" : res.get(0);
				String n = norm(q);
				Glow.mode(Glow.TALK);
				if (n.matches(".*\\b(whatsapp|whats app|vatsap|watsap|wp|whatsap|vatsapp)\\b.*") || n.contains("whats")) withText(a, c, 1, text);
				else if (has(n, "sms", "mesaj", "mesajla", "mesajdan", "kisa mesaj", "normal", "mesajlardan")) withText(a, c, 2, text);
				else if (isNo(n)) speak(a, "Peki, göndermedim.", Glow::hide);
				else if (tryNo < 1) speak(a, "WhatsApp mı, SMS mi?", () -> askChannel(a, c, text, tryNo + 1));
				else speak(a, "Anlayamadım, göndermedim.", Glow::hide);
			}));
		}

		private static void withText(MainActivityDelegate a, String[] c, int ch, String text) {
			if ((text != null) && !text.isEmpty()) {
				confirmSend(a, c, ch, text);
				return;
			}
			speak(a, "Ne yazayım?", () -> {
				if (!chatting) return;
				Glow.show(a, Glow.LISTEN);
				beep(a);
				Ear.listen(a, res -> VOICE_H.post(() -> {
					if (!chatting) return;
					String q = ((res == null) || res.isEmpty()) ? "" : res.get(0).trim();
					if (q.isEmpty()) {
						speak(a, "Duyamadım, göndermedim.", Glow::hide);
						return;
					}
					confirmSend(a, c, ch, q);
				}));
			});
		}

		private static void confirmSend(MainActivityDelegate a, String[] c, int ch, String text) {
			Glow.mode(Glow.TALK);
			Glow.text("“" + text + "”");
			speak(a, c[0] + " kişisine " + ((ch == 1) ? "WhatsApp'tan" : "SMS ile") + " şunu gönderiyorum: " + text + ". Onaylıyor musunuz?",
					() -> askYes(a, 0, ok -> {
						if (!ok) {
							speak(a, "Göndermedim.", Glow::hide);
							return;
						}
						boolean sent = doSend(a, c, ch, text);
						speak(a, sent ? "Gönderildi." : "Gönderemedim.", Glow::hide);
					}, null));
		}

		/** SMS doğrudan; WhatsApp: o kişiden gelmiş bir bildirimin "cevapla"sı varsa sessizce, yoksa WhatsApp açılıp gönderilir. */
		private static boolean doSend(MainActivityDelegate a, String[] c, int ch, String text) {
			Msgs.M m = new Msgs.M();
			m.who = c[0];
			m.text = "";
			m.at = System.currentTimeMillis();
			m.seen = true;
			if (ch == 2) {
				m.pkg = "seyir.sms";
				m.app = "SMS";
				m.smsTo = c[1];
				boolean ok = MsgScreen.sendSms(c[1], text);
				if (ok) Msgs.addMine(m, text);
				return ok;
			}
			Msgs.M rep = null;
			synchronized (Msgs.list) {
				for (Msgs.M x : Msgs.list)
					if (x.pkg.startsWith("com.whatsapp") && (x.reply != null) && norm(x.who).equals(norm(c[0]))) {
						rep = x;
						break;
					}
			}
			boolean ok;
			if (rep != null) {
				ok = Msgs.send(rep, text);
				if (ok) Msgs.addMine(rep, text);
			} else {
				m.pkg = "com.whatsapp";
				m.app = "WhatsApp";
				m.waNum = c[1];
				ok = MsgScreen.waSend(a.getContext(), c[1], text);
				if (ok) Msgs.addMine(m, text);
			}
			MAPS_H.post(MsgScreen::refresh);
			return ok;
		}

		// ---- Gelen arama: "Ahmet arıyor, açayım mı?" ----
		static final me.aap.utils.pref.PreferenceStore.Pref<me.aap.utils.function.BooleanSupplier> AI_CALL_ASK =
				me.aap.utils.pref.PreferenceStore.Pref.b("SEYIR_AI_CALL_ASK", true);
		static final me.aap.utils.pref.PreferenceStore.Pref<me.aap.utils.function.BooleanSupplier> AI_BRIEF =
				me.aap.utils.pref.PreferenceStore.Pref.b("SEYIR_AI_BRIEF", true);
		static volatile boolean callAsking;

		static void callFlow(MainActivityDelegate a, String who, String number) {
			try {
				if ((a == null) || !a.getPrefs().getBooleanPref(AI_CALL_ASK)) return;
			} catch (Throwable ex) {
				return;
			}
			if (chatting) Glow.end();
			callAsking = true;
			Glow.show(a, Glow.TALK);
			speak(a, who + " arıyor. Açayım mı?", () -> askCall(a, number, 0));
		}

		private static void askCall(MainActivityDelegate a, String number, int tryNo) {
			if (!callAsking || (Call.state != 1)) {
				callDone();
				return;
			}
			Glow.show(a, Glow.LISTEN);
			Ear.listen(a, res -> VOICE_H.post(() -> {
				if (!callAsking || (Call.state != 1)) {
					callDone();
					return;
				}
				String n = norm(((res == null) || res.isEmpty()) ? "" : res.get(0));
				Context ctx = a.getContext();
				if (n.isEmpty()) {
					if (tryNo < 1) askCall(a, number, tryNo + 1);
					else callDone();
					return;
				}
				if (has(n, "yoldayim", "yolda", "mesaj at", "mesaj gonder", "yoldayim de", "sms")) {
					Call.end(ctx);
					boolean ok = (number != null) && !number.isEmpty() && MsgScreen.sendSms(number, Msgs.yoldayim());
					Glow.mode(Glow.TALK);
					speak(a, ok ? "Reddettim, yoldayım mesajı gönderildi." : "Reddettim.", SeyirAi::callDone);
				} else if (has(n, "acma", "hayir", "reddet", "kapat", "mesgul", "istemiyorum", "sonra", "mesgulum", "kapa")) {
					Call.end(ctx);
					Glow.mode(Glow.TALK);
					speak(a, "Reddettim.", SeyirAi::callDone);
				} else if (has(n, "ac", "evet", "cevapla", "bagla", "tamam", "olur", "ac lutfen", "konusayim", "aciver", "acar misin")) {
					callDone();
					Call.answer(ctx);
				} else if (tryNo < 1) {
					Glow.mode(Glow.TALK);
					speak(a, "Açayım mı, reddedeyim mi?", () -> askCall(a, number, tryNo + 1));
				} else callDone();
			}));
		}

		static void callDone() {
			if (!callAsking) return;
			callAsking = false;
			Ear.stop();
			Glow.hide();
		}

		// ---- Yakındaki yerler: "en yakın eczane", "yakında benzinlik var mı" ----
		private static final String[][] PLACES = {
				{"benzinlik", "benzin", "akaryakit", "[amenity=fuel]", "benzinlik"},
				{"eczane", "eczane", "eczane", "[amenity=pharmacy]", "eczane"},
				{"market", "market", "bakkal", "[shop~\"supermarket|convenience\"]", "market"},
				{"atm", "atm", "bankamatik", "[amenity=atm]", "ATM"},
				{"hastane", "hastane", "acil", "[amenity=hospital]", "hastane"},
				{"cami", "cami", "mescit", "[amenity=place_of_worship][religion=muslim]", "cami"},
				{"otopark", "otopark", "park yeri", "[amenity=parking]", "otopark"},
				{"kafe", "kafe", "kahve", "[amenity=cafe]", "kafe"},
				{"restoran", "restoran", "lokanta", "[amenity=restaurant]", "restoran"},
				{"sarj", "sarj istasyonu", "sarj", "[amenity=charging_station]", "şarj istasyonu"},
				{"tuvalet", "tuvalet", "wc", "[amenity=toilets]", "tuvalet"}};

		/** Cümle yakındaki bir yeri soruyorsa bulur ve sorar. */
		static boolean placeVoice(MainActivityDelegate a, String s) {
			if (!has(s, "en yakin", "yakinda", "yakinlarda", "yakin", "nerede", "var mi", "bul", "bulur musun", "nereye")) return false;
			if (has(s, "nobetci")) return false; // nöbetçi eczane: internetten (Gemini) bakılır
			for (String[] p : PLACES) {
				String sp = " " + s;
				if (!sp.contains(" " + p[1]) && !sp.contains(" " + p[2]) && !sp.contains(" " + p[0])) continue;
				findNearest(a, p[3], p[4]);
				return true;
			}
			return false;
		}

		private static void findNearest(MainActivityDelegate a, String tag, String label) {
			if (Double.isNaN(Extra.lat)) {
				speak(a, "Konumunuzu henüz bulamadım, biraz sonra tekrar deneyin.");
				return;
			}
			Glow.show(a, Glow.THINK);
			Glow.text("En yakın " + label + " aranıyor…");
			double la = Extra.lat, lo = Extra.lon;
			new Thread(() -> {
				String name = null;
				double bl = 0, bo = 0, bd = 1e9;
				for (String srv : new String[]{"https://overpass-api.de/api/interpreter", "https://overpass.private.coffee/api/interpreter"}) {
					try {
						String q = "[out:json][timeout:15];nwr" + tag + "(around:6000," + la + "," + lo + ");out center 30;";
						java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(srv + "?data="
								+ java.net.URLEncoder.encode(q, "UTF-8")).openConnection();
						c.setConnectTimeout(8000);
						c.setReadTimeout(15000);
						StringBuilder sb = new StringBuilder();
						try (java.io.BufferedReader r = new java.io.BufferedReader(new java.io.InputStreamReader(c.getInputStream(),
								java.nio.charset.StandardCharsets.UTF_8))) {
							for (String l = r.readLine(); l != null; l = r.readLine()) sb.append(l);
						}
						org.json.JSONArray el = new org.json.JSONObject(sb.toString()).optJSONArray("elements");
						for (int i = 0; (el != null) && (i < el.length()); i++) {
							org.json.JSONObject e = el.getJSONObject(i);
							double ela = e.has("lat") ? e.optDouble("lat") : (e.optJSONObject("center") != null ? e.getJSONObject("center").optDouble("lat") : Double.NaN);
							double elo = e.has("lon") ? e.optDouble("lon") : (e.optJSONObject("center") != null ? e.getJSONObject("center").optDouble("lon") : Double.NaN);
							if (Double.isNaN(ela)) continue;
							float[] dd = new float[1];
							android.location.Location.distanceBetween(la, lo, ela, elo, dd);
							if (dd[0] < bd) {
								bd = dd[0];
								bl = ela;
								bo = elo;
								org.json.JSONObject t = e.optJSONObject("tags");
								name = (t == null) ? "" : t.optString("name", t.optString("brand", t.optString("operator", "")));
							}
						}
						break;
					} catch (Throwable ignore) {
					}
				}
				final String nm = (name == null) ? null : (name.isEmpty() ? label : name);
				final double fl = bl, fo = bo, fd = bd;
				VOICE_H.post(() -> {
					if (nm == null) {
						Glow.mode(Glow.TALK);
						speak(a, "Yakınlarda " + label + " bulamadım.", Glow::hide);
						return;
					}
					String dist = (fd < 1000) ? (Math.round(fd / 50.0) * 50) + " metre" : String.format(TR, "%.1f kilometre", fd / 1000);
					Glow.mode(Glow.TALK);
					speak(a, "En yakın " + label + ": " + nm + ", " + dist + " uzakta. Yol tarifi başlatayım mı?",
							() -> askYes(a, 0, yes -> {
								if (!yes) {
									speak(a, "Peki.", Glow::hide);
									return;
								}
								Glow.hide();
								navTo(a, fl, fo, nm);
							}, null));
				});
			}, "seyir-yakin").start();
		}

		static void navTo(MainActivityDelegate a, double lat, double lon, String name) {
			String js = String.format(java.util.Locale.ROOT, "window.seyirGoTo&&seyirGoTo(%.6f,%.6f,%s)", lat, lon,
					org.json.JSONObject.quote(name));
			if (SeyirMap.enabled(a)) {
				SeyirMap.show(a, null);
				SeyirMap.whenReady(js);
			} else {
				openWebStatic(a, String.format(java.util.Locale.ROOT,
						"https://www.google.com/maps/dir/?api=1&travelmode=driving&destination=%.6f,%.6f", lat, lon));
			}
		}

		// ---- Günaydın özeti: günün ilk açılışında hava, yağmur, maç, bakım ----
		static String wmo(int c) {
			if (c == 0) return "açık";
			if (c <= 2) return "parçalı bulutlu";
			if (c == 3) return "kapalı";
			if (c <= 48) return "sisli";
			if (c <= 57) return "çiseliyor";
			if (c <= 67) return "yağmurlu";
			if (c <= 77) return "karlı";
			if (c <= 82) return "sağanak yağışlı";
			return "fırtınalı";
		}

		private static String briefWeather() {
			if (Double.isNaN(Extra.lat)) return "";
			try {
				String url = String.format(java.util.Locale.ROOT, "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f"
						+ "&current=temperature_2m,weather_code&hourly=precipitation_probability,weather_code&forecast_days=1&timezone=auto", Extra.lat, Extra.lon);
				java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(url).openConnection();
				c.setConnectTimeout(6000);
				c.setReadTimeout(8000);
				StringBuilder b = new StringBuilder();
				try (java.io.BufferedReader r = new java.io.BufferedReader(new java.io.InputStreamReader(c.getInputStream()))) {
					for (String l = r.readLine(); l != null; l = r.readLine()) b.append(l);
				}
				org.json.JSONObject o = new org.json.JSONObject(b.toString());
				org.json.JSONObject cur = o.getJSONObject("current");
				String out = String.format(TR, "Hava %d derece, %s.", Math.round(cur.optDouble("temperature_2m")), wmo(cur.optInt("weather_code")));
				org.json.JSONObject hr = o.getJSONObject("hourly");
				org.json.JSONArray pp = hr.getJSONArray("precipitation_probability"), wc = hr.getJSONArray("weather_code");
				int h = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
				for (int i = h + 1; (i < pp.length()) && (i <= h + 10); i++) {
					if (pp.optInt(i) >= 60) {
						boolean snow = (wc.optInt(i) >= 71) && (wc.optInt(i) <= 77);
						out += " Saat " + i + " civarında " + (snow ? "kar" : "yağmur") + " bekleniyor" + (snow ? ", dikkatli sürün." : ", şemsiyenizi unutmayın.");
						break;
					}
				}
				return out;
			} catch (Throwable ex) {
				return "";
			}
		}

		static void brief(MainActivityDelegate a) {
			new Thread(() -> {
				StringBuilder sb = new StringBuilder(fill("{selam}! Ben {isim}."));
				String w = briefWeather();
				if (!w.isEmpty()) sb.append(' ').append(w);
				try {
					String m = MatchWatch.todayText(a);
					if (!m.isEmpty()) sb.append(' ').append(m);
				} catch (Throwable ignore) {
				}
				try {
					String bk = Fuel.bakimWarn(a.getContext());
					if (!bk.isEmpty()) sb.append(" Hatırlatma: ").append(bk).append('.');
				} catch (Throwable ignore) {
				}
				sb.append(" İyi yolculuklar.");
				String t = sb.toString();
				VOICE_H.post(() -> {
					Glow.show(a, Glow.TALK);
					speak(a, t, Glow::hide);
				});
			}, "seyir-ozet").start();
		}

		// ---- Mesajı sorarak okuma ve sesle cevap ----
		static final me.aap.utils.pref.PreferenceStore.Pref<me.aap.utils.function.BooleanSupplier> AI_MSG_ASK =
				me.aap.utils.pref.PreferenceStore.Pref.b("SEYIR_AI_MSG_ASK", true);
		static final me.aap.utils.pref.PreferenceStore.Pref<me.aap.utils.function.BooleanSupplier> AI_MATCH =
				me.aap.utils.pref.PreferenceStore.Pref.b("SEYIR_AI_MATCH", true);

		private static boolean isNo(String n) {
			return has(n, "hayir", "yok", "gerek yok", "istemem", "istemiyorum", "sonra", "bos ver", "bosver", "okuma", "kalsin",
					"hayir sagol", "simdi degil", "verme", "yazma");
		}

		private static boolean isYes(String n) {
			return has(n, "evet", "oku", "okuyabilirsin", "okur musun", "tamam", "olur", "tabi", "tabii", "he", "aynen", "lutfen",
					"cevap ver", "ver", "yaz", "yazalim", "cevapla", "hadi");
		}

		/** Yeni mesaj: "Ahmet'ten mesaj var, okuyayım mı?" → okur → "Cevap vereyim mi?" → sesle yazıp gönderir. */
		static boolean msgFlow(MainActivityDelegate a, Msgs.M m) {
			try {
				if ((a == null) || chatting || !a.getPrefs().getBooleanPref(AI_MSG_ASK)) return false;
				if (!a.getPrefs().getBooleanPref(SPEAK)) return false;
			} catch (Throwable ex) {
				return false;
			}
			Glow.show(a, Glow.TALK);
			speak(a, m.who + " kişisinden " + m.app + " mesajı var. Okuyayım mı?", () -> askYes(a, 0, yes -> {
				if (!yes) {
					speak(a, "Tamam efendim.", Glow::hide);
					return;
				}
				speak(a, m.who + " diyor ki: " + m.text + ". Cevap vermek ister misiniz?", () -> askYes(a, 0, rep -> {
					if (!rep) {
						speak(a, "Peki.", Glow::hide);
						return;
					}
					dictateReply(a, m, 0);
				}, txt -> sendReply(a, m, txt)));
			}, null));
			return true;
		}

		interface Yes {
			void yes(boolean y);
		}

		interface Txt {
			void txt(String t);
		}

		/** Evet / hayır dinler; cevap yerine doğrudan mesaj söylendiyse (uzun cümle) onu verir. */
		private static void askYes(MainActivityDelegate a, int tryNo, Yes cb, Txt direct) {
			if (!chatting) return;
			Glow.show(a, Glow.LISTEN);
			Ear.listen(a, res -> VOICE_H.post(() -> {
				if (!chatting) return;
				String q = ((res == null) || res.isEmpty()) ? "" : res.get(0).trim();
				String n = norm(q);
				if (n.isEmpty()) {
					if (tryNo == 0) askYes(a, 1, cb, direct);
					else Glow.hide();
					return;
				}
				Glow.mode(Glow.TALK);
				if (isNo(n) && (n.split(" ").length <= 4)) cb.yes(false);
				else if ((direct != null) && (n.split(" ").length >= 4) && !n.startsWith("evet") && !n.startsWith("tamam"))
					direct.txt(q); // "evet" demeden doğrudan cevabı söyledi
				else if (isYes(n)) cb.yes(true);
				else if (direct != null) direct.txt(q);
				else cb.yes(false);
			}));
		}

		private static void dictateReply(MainActivityDelegate a, Msgs.M m, int tryNo) {
			Glow.mode(Glow.TALK);
			speak(a, "Ne yazayım?", () -> {
				if (!chatting) return;
				Glow.show(a, Glow.LISTEN);
				Ear.listen(a, res -> VOICE_H.post(() -> {
					if (!chatting) return;
					String q = ((res == null) || res.isEmpty()) ? "" : res.get(0).trim();
					if (q.isEmpty()) {
						if (tryNo == 0) dictateReply(a, m, 1);
						else speak(a, "Duyamadım, cevap göndermedim.", Glow::hide);
						return;
					}
					sendReply(a, m, q);
				}));
			});
		}

		/** Okuyup onay ister; "evet" ya da "gönder" derse gönderir. */
		private static void sendReply(MainActivityDelegate a, Msgs.M m, String text) {
			Glow.mode(Glow.TALK);
			Glow.text("“" + text + "”");
			speak(a, "Şunu gönderiyorum: " + text + ". Onaylıyor musunuz?", () -> askYes(a, 0, ok -> {
				if (!ok) {
					speak(a, "Göndermedim.", Glow::hide);
					return;
				}
				boolean sent = Msgs.send(m, text);
				if (sent) Msgs.addMine(m, text);
				MAPS_H.post(MsgScreen::refresh);
				speak(a, sent ? "Gönderildi." : "Gönderemedim, mesajı telefondan açmanız gerekiyor.", Glow::hide);
			}, null));
		}

		// ---- Araç bilgisi: Gemini sorulara bu verilerle cevap versin ----
		static String carInfo(Context ctx) {
			StringBuilder b = new StringBuilder();
			try {
				if (Extra.tripKm >= 0.1f) b.append(String.format(TR, "Bugün %.1f km yol yapıldı. ", Extra.tripKm));
				if (Extra.odoKm > 0) b.append(String.format(TR, "GPS ile sayılan toplam yol: %,.0f km. ", Extra.odoKm));
				if ((Msgs.navMin >= 0) && (System.currentTimeMillis() - Msgs.navAt < 120000))
					b.append("Navigasyona göre varışa ").append(Math.max(1, Msgs.navMin)).append(" dakika var. ");
				var es = Fuel.load(ctx);
				if (!es.isEmpty()) {
					double[] per = new double[es.size()];
					double[] c = Fuel.cons(es, per);
					Fuel.E last = es.get(es.size() - 1);
					b.append(String.format(TR, "Son yakıt alımı %s: %.1f litre, %.0f TL. ",
							new java.text.SimpleDateFormat("d MMMM", TR).format(new java.util.Date(last.at)), last.l, last.tl));
					if (!Double.isNaN(c[0])) b.append(String.format(TR, "Son depo ortalaması %.1f L/100 km. ", c[0]));
					if (!Double.isNaN(c[1])) b.append(String.format(TR, "Genel yakıt ortalaması %.1f L/100 km. ", c[1]));
				} else b.append("Yakıt defterinde kayıt yok. ");
				for (String[] k : Fuel.BAKIM) b.append(k[1]).append(": ").append(Fuel.bakimState(ctx, k[0])[0]).append(". ");
			} catch (Throwable ignore) {
			}
			return b.toString();
		}

		// ---- Maç takibi: tutulan takımın maçında gol ve sonuç sesli haber ----
		static final class MatchWatch {
			private static boolean started;
			private static final String[] LEAGUES = {"tur.1", "tur.cup", "uefa.champions", "uefa.europa", "uefa.europa.conf"};
			private static final java.util.Map<String, int[]> seen = new java.util.HashMap<>(); // id → {ev, dep, durum}
			private static final java.util.Set<String> hot = new java.util.HashSet<>();

			static void start() {
				if (started) return;
				started = true;
				Msgs.BG.postDelayed(MatchWatch::tick, 8000);
			}

			private static void tick() {
				long next = 20 * 60000L;
				try {
					MainActivityDelegate a = Extra.act;
					String team = (a == null) ? "" : norm(a.getPrefs().getStringPref(AI_TEAM));
					if ((a != null) && !team.isEmpty() && a.getPrefs().getBooleanPref(AI_MATCH)) {
						boolean live = false, soon = false;
						java.util.Set<String> ls = hot.isEmpty() ? new java.util.HashSet<>(java.util.Arrays.asList(LEAGUES)) : new java.util.HashSet<>(hot);
						boolean full = hot.isEmpty();
						java.util.Set<String> newHot = new java.util.HashSet<>();
						for (String lg : ls) {
							int st = scan(a, lg, team);
							if (st > 0) newHot.add(lg);
							if (st == 2) live = true;
							if (st == 3) soon = true;
						}
						hot.clear();
						if (live || soon) hot.addAll(newHot);
						next = live ? 40000 : soon ? 120000 : (full ? 20 * 60000L : 60000);
					}
				} catch (Throwable ex) {
					Guard.log("mac-takip", ex);
				}
				Msgs.BG.postDelayed(MatchWatch::tick, next);
			}

			/** 0 maç yok, 1 var ama uzak, 2 oynanıyor, 3 yarım saat içinde başlıyor. */
			private static int scan(MainActivityDelegate a, String lg, String team) throws Exception {
				java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(
						"https://site.api.espn.com/apis/site/v2/sports/soccer/" + lg + "/scoreboard").openConnection();
				c.setConnectTimeout(8000);
				c.setReadTimeout(10000);
				StringBuilder sb = new StringBuilder();
				try (java.io.BufferedReader r = new java.io.BufferedReader(new java.io.InputStreamReader(c.getInputStream(),
						java.nio.charset.StandardCharsets.UTF_8))) {
					for (String l = r.readLine(); l != null; l = r.readLine()) sb.append(l);
				}
				org.json.JSONArray evs = new org.json.JSONObject(sb.toString()).optJSONArray("events");
				if (evs == null) return 0;
				int res = 0;
				for (int i = 0; i < evs.length(); i++) {
					org.json.JSONObject ev = evs.getJSONObject(i);
					org.json.JSONObject cp = ev.getJSONArray("competitions").getJSONObject(0);
					org.json.JSONArray cs = cp.getJSONArray("competitors");
					if (cs.length() < 2) continue;
					String hn = "", an = "";
					int hs = 0, as = 0;
					for (int k = 0; k < 2; k++) {
						org.json.JSONObject t = cs.getJSONObject(k);
						String nm = t.getJSONObject("team").optString("displayName");
						int sc = parse(t.optString("score", "0"));
						if ("home".equals(t.optString("homeAway"))) {
							hn = nm;
							hs = sc;
						} else {
							an = nm;
							as = sc;
						}
					}
					boolean mineH = norm(hn).contains(team), mineA = norm(an).contains(team);
					if (!mineH && !mineA) continue;
					String state = ev.getJSONObject("status").getJSONObject("type").optString("state");
					int stc = "in".equals(state) ? 1 : "post".equals(state) ? 2 : 0;
					long kick = 0;
					try {
						java.text.SimpleDateFormat df = new java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm'Z'", java.util.Locale.ROOT);
						df.setTimeZone(java.util.TimeZone.getTimeZone("UTC"));
						kick = df.parse(ev.optString("date")).getTime();
					} catch (Throwable ignore) {
					}
					long now = System.currentTimeMillis();
					boolean isSoon = (stc == 0) && (kick > 0) && (kick - now < 30 * 60000L) && (kick - now > -3 * 3600000L);
					if ((stc == 0) && (kick > now)) {
						java.util.Calendar kc = java.util.Calendar.getInstance(), nc = java.util.Calendar.getInstance();
						kc.setTimeInMillis(kick);
						if (kc.get(java.util.Calendar.DAY_OF_YEAR) == nc.get(java.util.Calendar.DAY_OF_YEAR))
							today = String.format(TR, "Bugün saat %d:%02d'de %s - %s maçı var.", kc.get(java.util.Calendar.HOUR_OF_DAY),
									kc.get(java.util.Calendar.MINUTE), hn, an);
					}
					if (stc == 1) res = 2;
					else if (isSoon && (res != 2)) res = 3;
					else if (res == 0) res = 1;
					String id = ev.optString("id");
					int[] old = seen.get(id);
					seen.put(id, new int[]{hs, as, stc});
					if (old == null) continue; // ilk bakış: sessiz
					int my = mineH ? hs : as, their = mineH ? as : hs, myOld = mineH ? old[0] : old[1], thOld = mineH ? old[1] : old[0];
					String score = hn + " " + hs + ", " + an + " " + as;
					String myName = mineH ? hn : an;
					String say = null;
					if ((old[2] == 0) && (stc == 1)) say = "Maç başladı: " + hn + " - " + an + ".";
					else if ((stc >= 1) && (my > myOld)) say = "Gol! " + myName + " gol attı! Skor: " + score + ".";
					else if ((stc >= 1) && (their > thOld)) say = "Rakip gol attı. Skor: " + score + ".";
					if ((old[2] == 1) && (stc == 2))
						say = ((say == null) ? "" : say + " ") + "Maç bitti. " + score + ". "
								+ ((my > their) ? "Kazandık, tebrikler!" : (my == their) ? "Berabere bitti." : "Maalesef kaybettik.");
					if (say != null) {
						String s2 = say;
						MainActivityDelegate act = a;
						VOICE_H.post(() -> {
							if (chatting) return;
							HomeFragment.infoCard(act, "⚽ " + myName, s2);
							speak(act, s2);
						});
					}
				}
				return res;
			}

			static volatile String today = "";

			/** Bugün takımın maçı varsa: "Bugün saat 20:00'de Galatasaray - Fenerbahçe maçı var." */
			static String todayText(MainActivityDelegate a) {
				String team = norm(a.getPrefs().getStringPref(AI_TEAM));
				if (team.isEmpty() || !a.getPrefs().getBooleanPref(AI_MATCH)) return "";
				today = "";
				for (String lg : LEAGUES) {
					try {
						scan(a, lg, team);
					} catch (Throwable ignore) {
					}
					if (!today.isEmpty()) break;
				}
				return today;
			}

			private static int parse(String s) {
				try {
					return Integer.parseInt(s.trim());
				} catch (Throwable ex) {
					return 0;
				}
			}
		}

		/** Yuvarlak mavi asistan küresi: 1 nefes alan küre, 2 dalgalı halka, 3 plazma topu, 4 ses halkası. */
		static final class OrbView extends GlowView {
			private final int style;
			private float tt;
			private final android.graphics.Paint q = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
			private final android.graphics.Path pth = new android.graphics.Path();
			private final android.graphics.PorterDuffXfermode add = new android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.ADD);

			OrbView(Context c, int style) {
				super(c);
				this.style = style;
			}

			private float level() {
				float want = (mode == 0) ? 0.25f + 0.75f * target
						: (mode == 1) ? 0.3f + 0.1f * (float) Math.sin(tt * 2)
						: 0.5f + 0.4f * (float) Math.abs(Math.sin(tt * 6));
				lvl += (want - lvl) * 0.2f;
				return lvl;
			}

			private android.graphics.RadialGradient rg(float cx, float cy, float r, int[] c, float[] st) {
				return new android.graphics.RadialGradient(cx, cy, Math.max(1, r), c, st, android.graphics.Shader.TileMode.CLAMP);
			}

			@Override
			protected void onDraw(android.graphics.Canvas c) {
				int w = getWidth();
				if (w == 0) return;
				tt += 0.016f;
				float R = w / 2f, L = level();
				c.save();
				c.translate(R, R);
				q.setXfermode(null);
				q.setStyle(android.graphics.Paint.Style.FILL);
				q.setShader(null);
				switch (style) {
					case 1 -> { // nefes alan küre
						for (int k = 3; k > 0; k--) {
							float r = R * (0.42f + 0.12f * k * L + 0.03f * (float) Math.sin(tt * 2 + k));
							q.setColor(android.graphics.Color.argb((int) (255 * (0.12f + 0.06f * (3 - k))), 61, 139, 255));
							c.drawCircle(0, 0, Math.min(R, r), q);
						}
						q.setShader(rg(-R * .15f, -R * .18f, R * .45f, new int[]{0xFFCFE6FF, 0xFF4FA2FF, 0xFF123D9C}, new float[]{0, .35f, 1}));
						c.drawCircle(0, 0, R * (.4f + .04f * L), q);
					}
					case 2 -> { // dalgalı halka
						q.setShader(rg(0, 0, R * .42f, new int[]{0x9950A0FF, 0x0050A0FF}, null));
						c.drawCircle(0, 0, R * .45f, q);
						q.setShader(null);
						q.setStyle(android.graphics.Paint.Style.STROKE);
						q.setStrokeWidth(R * .06f);
						int[] cols = {0xD93D8BFF, 0xD97A5CFF, 0xD925C4FF};
						for (int k = 0; k < 3; k++) {
							pth.reset();
							for (float a = 0; a <= 6.3f; a += .06f) {
								float r = R * (.6f + .14f * L * (float) Math.sin(a * (4 + k) + tt * (2 + k) + k)) * .9f;
								float x = (float) Math.cos(a) * r, y = (float) Math.sin(a) * r;
								if (a == 0) pth.moveTo(x, y);
								else pth.lineTo(x, y);
							}
							pth.close();
							q.setColor(cols[k]);
							c.drawPath(pth, q);
						}
					}
					case 3 -> { // plazma topu
						pth.reset();
						pth.addCircle(0, 0, R * .78f, android.graphics.Path.Direction.CW);
						c.save();
						c.clipPath(pth);
						q.setColor(0xFF081A3D);
						c.drawCircle(0, 0, R, q);
						q.setXfermode(add);
						int[] cols = {0xFF2F7BFF, 0xFF8A4DFF, 0xFF19D0FF, 0xFF3D5BFF};
						for (int k = 0; k < 4; k++) {
							float a = tt * (.7f + k * .3f) + k * 1.6f, dd = R * .3f * (0.6f + L);
							float x = (float) Math.cos(a) * dd, y = (float) Math.sin(a) * dd;
							q.setShader(rg(x, y, R * .6f, new int[]{cols[k], cols[k] & 0x00FFFFFF}, null));
							c.drawCircle(x, y, R * .6f, q);
						}
						q.setXfermode(null);
						q.setShader(null);
						c.restore();
						q.setStyle(android.graphics.Paint.Style.STROKE);
						q.setStrokeWidth(R * .03f);
						q.setColor(0x9996C8FF);
						c.drawCircle(0, 0, R * .78f, q);
					}
					default -> { // ses halkası
						q.setStyle(android.graphics.Paint.Style.STROKE);
						q.setStrokeCap(android.graphics.Paint.Cap.ROUND);
						q.setStrokeWidth(R * .045f);
						int n = 36;
						for (int i = 0; i < n; i++) {
							double a = i * 2 * Math.PI / n;
							float h = R * (.08f + .28f * L * (float) Math.abs(Math.sin(i * 1.3 + tt * 5)));
							q.setColor(android.graphics.Color.HSVToColor(new float[]{205 + i * 2, .75f, 1f}));
							float r0 = R * .5f, r1 = Math.min(R * .98f, r0 + h);
							c.drawLine((float) Math.cos(a) * r0, (float) Math.sin(a) * r0, (float) Math.cos(a) * r1, (float) Math.sin(a) * r1, q);
						}
						q.setStyle(android.graphics.Paint.Style.FILL);
						q.setShader(rg(-R * .1f, -R * .1f, R * .4f, new int[]{0xFFBFE0FF, 0xFF1D5FD6}, null));
						c.drawCircle(0, 0, R * .38f, q);
					}
				}
				q.setShader(null);
				c.restore();
				postInvalidateOnAnimation();
			}
		}

		/** Sohbet için kendi dinleyicimiz: pencere açmaz, sözünüzü erken kesmez. */
		static final class Ear {
			private static android.speech.SpeechRecognizer rec;
			private static int gen;
			private static String partial = "";

			interface Got {
				void got(java.util.List<String> res);
			}

			static void listen(MainActivityDelegate a, Got cb) {
				stop();
				int my = ++gen;
				try {
					Context ctx = a.getContext();
					if (!android.speech.SpeechRecognizer.isRecognitionAvailable(ctx)) {
						cb.got(null);
						return;
					}
					rec = android.speech.SpeechRecognizer.createSpeechRecognizer(ctx);
					partial = "";
					final boolean[] done = {false};
					java.util.function.Consumer<java.util.List<String>> fin = r -> {
						if (done[0] || (my != gen)) return;
						done[0] = true;
						stop();
						// Sonuç boş geldiyse ama söylerken duyduğumuz bir şey varsa onu kullan
						if (((r == null) || r.isEmpty() || r.get(0).trim().isEmpty()) && !partial.trim().isEmpty())
							r = java.util.Collections.singletonList(partial.trim());
						cb.got(r);
					};
					rec.setRecognitionListener(new android.speech.RecognitionListener() {
						@Override public void onReadyForSpeech(android.os.Bundle b) {}
						@Override public void onBeginningOfSpeech() {}
						@Override public void onRmsChanged(float v) { Glow.level(v); }
						@Override public void onBufferReceived(byte[] b) {}
						@Override public void onEndOfSpeech() { Glow.level(-2); }
						@Override public void onEvent(int t, android.os.Bundle b) {}

						@Override
						public void onError(int err) {
							fin.accept(null);
						}

						@Override
						public void onPartialResults(android.os.Bundle b) {
							var l = b.getStringArrayList(android.speech.SpeechRecognizer.RESULTS_RECOGNITION);
							if ((l != null) && !l.isEmpty() && !l.get(0).isEmpty()) {
								partial = l.get(0);
								Glow.text(l.get(0));
							}
						}

						@Override
						public void onResults(android.os.Bundle b) {
							fin.accept(b.getStringArrayList(android.speech.SpeechRecognizer.RESULTS_RECOGNITION));
						}
					});
					Intent i = new Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
					i.putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
					i.putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, "tr-TR");
					i.putExtra(android.speech.RecognizerIntent.EXTRA_MAX_RESULTS, 3);
					i.putExtra(android.speech.RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
					// Cümle arasında kısa duraklayınca hemen kesmesin
					i.putExtra(android.speech.RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1800L);
					i.putExtra(android.speech.RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L);
					i.putExtra(android.speech.RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 2500L);
					rec.startListening(i);
				} catch (Throwable ex) {
					stop();
					cb.got(null);
				}
			}

			static void stop() {
				if (rec != null) {
					try {
						rec.cancel();
						rec.destroy();
					} catch (Throwable ignore) {
					}
					rec = null;
				}
			}
		}

		/** Mikrofon düğmesi: pencere açmadan dinler, alttaki ışık sesinizle dalgalanır. */
		static void voice(MainActivityDelegate a) {
			Context ctx = a.getContext();
			if ((androidx.core.content.ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.RECORD_AUDIO)
					!= android.content.pm.PackageManager.PERMISSION_GRANTED) || !android.speech.SpeechRecognizer.isRecognitionAvailable(ctx)) {
				a.startVoiceAssistant();
				return;
			}
			try {
				if (speaking && (tts != null)) tts.stop();
			} catch (Throwable ignore) {
			}
			quiet = 0;
			Glow.show(a, Glow.LISTEN);
			beep(a);
			listenFirst(a, 0);
		}

		static final me.aap.utils.pref.PreferenceStore.Pref<me.aap.utils.function.BooleanSupplier> AI_BEEP =
				me.aap.utils.pref.PreferenceStore.Pref.b("SEYIR_AI_BEEP", true);
		private static android.media.ToneGenerator tone;

		/** Dinlemeye başlarken kısa "bip": küreye bakmadan konuşma sırasının geldiği anlaşılsın. */
		static void beep(MainActivityDelegate a) {
			try {
				if (!a.getPrefs().getBooleanPref(AI_BEEP)) return;
				if (tone == null) tone = new android.media.ToneGenerator(android.media.AudioManager.STREAM_MUSIC, 70);
				tone.startTone(android.media.ToneGenerator.TONE_PROP_BEEP, 140);
			} catch (Throwable ignore) {
			}
		}

		private static void listenFirst(MainActivityDelegate a, int tryNo) {
			// Müziğin sesi kısılsın, bip bitsin, sonra dinlemeye başla (ilk söyleyişte anlamama buydu)
			VOICE_H.postDelayed(() -> Ear.listen(a, res -> VOICE_H.post(() -> {
				String q = ((res == null) || res.isEmpty()) ? "" : res.get(0).trim();
				if (q.isEmpty()) {
					if ((tryNo == 0) && chatting) listenFirst(a, 1); // bir kez daha dinle
					else Glow.hide();
					return;
				}
				int g0 = Glow.showGen;
				if (seyirVoice(a, res)) {
					if (Glow.showGen == g0) Glow.hide(); // mesaj gönderme gibi soru soran komutlar sürsün
					return;
				}
				if (!ask(a, q)) {
					Glow.hide();
					HomeFragment.say(a, "Anlamadım: " + q);
				}
			})), (tryNo == 0) ? 350 : 200);
		}

		// ---- "Hey Seyir": uygulama açıkken sürekli dinleme ----
		static boolean ignoreFocusLoss() {
			return Wake.running && !Wake.paused && !speaking;
		}

		static final class Wake {
			private static android.speech.SpeechRecognizer rec;
			private static MainActivityDelegate act;
			private static boolean running;
			private static boolean paused;
			private static long nextStart;

			static void ensure(MainActivityDelegate a) {
				boolean on = a.getPrefs().getBooleanPref(WAKE_ON);
				if (!on) {
					if (running) stop();
					VWake.stop();
					VWake.act = a;
					VWake.status("\"Hey Seyir ile uyansın\" ayarı kapalı: Ayarlar → Hey Seyir");
					return;
				}
				// İnternetsiz dinleyici hazırsa Google'ın sürekli dinlemesine gerek yok (o, müziği kesiyordu)
				if (VWake.ensure(a)) {
					if (running) stop();
					return;
				}
				act = a;
				if (running) {
					// YouTube / web videosu çalarken dinleme sürmesin: mikrofon her açıldığında Android sesi
					// kısa süre YouTube'dan alıyor, video "dur-devam" diye takılıyordu
					if (webMediaPlaying() && (rec != null)) {
						try {
							rec.cancel();
						} catch (Exception ignore) {
						}
						listen(2000);
					}
					return;
				}
				Context ctx = a.getContext();
				if (androidx.core.content.ContextCompat.checkSelfPermission(ctx,
						android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
					return;
				}
				if (!android.speech.SpeechRecognizer.isRecognitionAvailable(ctx)) return;
				running = true;
				paused = false;
				listen(0);
			}

			static void stop() {
				running = false;
				VOICE_H.removeCallbacksAndMessages(WAKE_TOKEN);
				if (rec != null) {
					try {
						rec.cancel();
						rec.destroy();
					} catch (Exception ignore) {
					}
					rec = null;
				}
			}

			private static final Object WAKE_TOKEN = new Object();

			private static void listen(long delay) {
				VOICE_H.removeCallbacksAndMessages(WAKE_TOKEN);
				VOICE_H.postAtTime(Wake::startNow, WAKE_TOKEN, SystemClock.uptimeMillis() + delay);
			}

			/** YouTube, YouTube Müzik ya da web sayfasındaki bir video / müzik şu an çalıyor mu? */
			static boolean webMediaPlaying() {
				try {
					var cb = act.getMediaSessionCallback();
					if ((cb == null) || !cb.isPlaying()) return false;
					Object eng = cb.getEngine();
					boolean w = (eng != null) && eng.getClass().getName().contains(".addon.web.");
					if (w) webSeen = SystemClock.uptimeMillis();
					return w;
				} catch (Exception ex) {
					return false;
				}
			}

			private static long webSeen, hushUntil;

			/** Bir süre dinleme: komuttan sonra şarkı/video açılırken mikrofon sesi kesmesin. */
			static void hush(long ms) {
				hushUntil = Math.max(hushUntil, SystemClock.uptimeMillis() + ms);
			}

			/** Az önce YouTube / YT Müzik çalıyordu ve hâlâ o açık (arabellek, şarkı geçişi): mikrofonu açma. */
			private static boolean webRecent() {
				if (SystemClock.uptimeMillis() - webSeen > 30000) return false;
				try {
					var cb = act.getMediaSessionCallback();
					Object eng = (cb == null) ? null : cb.getEngine();
					return (eng != null) && eng.getClass().getName().contains(".addon.web.");
				} catch (Exception ex) {
					return false;
				}
			}

			private static void startNow() {
				if (!running || paused || (act == null)) return;
				if (speaking || chatting) { // sohbet sürerken mikrofonu Jarvis'e bırak
					listen(1000);
					return;
				}
				if (webMediaPlaying() || webRecent() || (SystemClock.uptimeMillis() < hushUntil)) {
					// Video bitince / duraklayınca dinleme kendiliğinden yeniden başlar
					listen(2000);
					return;
				}
				try {
					if (rec == null) {
						rec = android.speech.SpeechRecognizer.createSpeechRecognizer(act.getContext());
						rec.setRecognitionListener(new Listener());
					}
					Intent i = new Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
					i.putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL,
							android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
					i.putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, "tr-TR");
					i.putExtra(android.speech.RecognizerIntent.EXTRA_MAX_RESULTS, 3);
					i.putExtra(android.speech.RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
					rec.startListening(i);
				} catch (Exception ex) {
					listen(3000);
				}
			}

			/** "hey seyir" ve benzer duyulanlar ("hey seyit", "heyy sayir"...) */
			private static int wakeEnd(String n) {
				String w = norm(act.getPrefs().getStringPref(WAKE_WORD));
				if (w.isEmpty()) w = "hey seyir";
				int i = n.indexOf(w);
				if (i >= 0) return i + w.length();
				// Asistanın adı da uyandırır ("Jarvis", "hey Jarvis"); Türkçe duyuluşları da
				String an = norm(name(act));
				java.util.List<String> names = new java.util.ArrayList<>(java.util.Arrays.asList(an));
				if (an.equals("jarvis")) names.addAll(java.util.Arrays.asList("cervis", "carvis", "jarviz", "carviz", "servis jarvis", "javis",
						"jervis", "harvis", "jarvisi", "carvisi", "cervisi", "cerviz", "jarbis", "carbis", "garvis", "jarves", "carves", "jarvis e"));
				// "Hey Jarvis" bazen "hey servis" diye yazılıyor: yalnız başta "hey/ey" ile birlikteyse say
				if (an.equals("jarvis") && n.matches("^(hey|ey|hay|he|hi) ?(servis|serviz|service|cervis|jarvis|carvis)( .*)?$")) {
					int k = n.indexOf(' ', 2);
					int k2 = (k < 0) ? -1 : n.indexOf(' ', k + 1);
					return (k2 < 0) ? n.length() : k2;
				}
				for (String v : names) {
					int j = (" " + n + " ").indexOf(" " + v + " ");
					if (j >= 0) return Math.min(n.length(), j + v.length());
				}
				String last = w.substring(w.lastIndexOf(' ') + 1);
				for (String v : new String[]{last, "seyir", "seyit", "seyr", "sayir", "seyyir", "sefir",
						"seyri", "sevir", "seyid", "siyir", "seir"}) {
					int j = n.indexOf(v);
					if (j >= 0 && (j == 0 || n.startsWith("hey") || n.startsWith("hay") || n.startsWith("ey")
							|| n.startsWith("hi"))) return j + v.length();
				}
				return -1;
			}

			private static void heard(java.util.List<String> res) {
				if (res == null) return;
				for (String r : res) {
					String n = norm(r);
					int e = wakeEnd(n);
					if (e < 0) continue;
					// Uyandırma sözünden sonra söylenen kısım (aynı cümlede komut olabilir)
					String rest = n.substring(Math.min(e, n.length())).trim();
					paused = true;
					if (rest.length() > 1) {
						java.util.List<String> l = java.util.Collections.singletonList(rest);
						hush(10000); // açılan şarkı / video başlarken mikrofon araya girmesin
						if (!seyirVoice(act, l)) seyirVoiceUnknown(act, l);
						resumeLater(2500);
					} else {
						String reply = act.getPrefs().getStringPref(WAKE_REPLY);
						speak(act, fill(reply), () -> {
							try {
								voice(act);
							} catch (Exception ignore) {
							}
							resumeLater(9000);
						});
					}
					return;
				}
			}

			static void pauseFor(long ms) {
				if (!running) return;
				paused = true;
				VOICE_H.removeCallbacksAndMessages(WAKE_TOKEN);
				if (rec != null) {
					try {
						rec.cancel();
					} catch (Exception ignore) {
					}
				}
				resumeLater(ms);
			}

			private static void resumeLater(long ms) {
				VOICE_H.postDelayed(() -> {
					paused = false;
					listen(0);
				}, ms);
			}

			private static final class Listener implements android.speech.RecognitionListener {
				@Override public void onReadyForSpeech(android.os.Bundle b) {}
				@Override public void onBeginningOfSpeech() {}
				@Override public void onRmsChanged(float v) {}
				@Override public void onBufferReceived(byte[] b) {}
				@Override public void onEndOfSpeech() {}
				@Override public void onEvent(int t, android.os.Bundle b) {}

				@Override
				public void onError(int err) {
					if (!running || paused) return;
					long d = (err == android.speech.SpeechRecognizer.ERROR_RECOGNIZER_BUSY) ? 1500
							: (err == android.speech.SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) ? 60000 : 300;
					if (err == android.speech.SpeechRecognizer.ERROR_CLIENT && rec != null) {
						try {
							rec.destroy();
						} catch (Exception ignore) {
						}
						rec = null;
					}
					listen(d);
				}

				@Override
				public void onPartialResults(android.os.Bundle b) {
					if (!running || paused) return;
					var l = b.getStringArrayList(android.speech.SpeechRecognizer.RESULTS_RECOGNITION);
					if (l == null) return;
					// Sadece "hey seyir" denip susulursa beklemeden cevap ver
					for (String r : l) {
						String n = norm(r);
						int e = wakeEnd(n);
						if (e >= 0 && n.substring(Math.min(e, n.length())).trim().isEmpty() && n.length() <= e + 1) {
							// tam sonucu bekle; komut aynı cümlede gelebilir
							return;
						}
					}
				}

				@Override
				public void onResults(android.os.Bundle b) {
					if (!running) return;
					heard(b.getStringArrayList(android.speech.SpeechRecognizer.RESULTS_RECOGNITION));
					if (!paused) listen(200);
				}
			}
		}
	}

	static final class HomeEditor {
		private static final String TAG = "seyir_home_edit";
		private static java.lang.ref.WeakReference<HomeFragment> home;

		@Nullable
		private static FrameLayout content(MainActivityDelegate a) {
			View c = a.findViewById(android.R.id.content);
			return (c instanceof FrameLayout f) ? f : null;
		}

		static boolean hide(MainActivityDelegate a) {
			FrameLayout fl = content(a);
			View v = (fl == null) ? null : fl.findViewWithTag(TAG);
			if (v == null) return false;
			fl.removeView(v);
			HomeFragment h = (home == null) ? null : home.get();
			if (h != null) h.rebuild();
			return true;
		}

		static void show(MainActivityDelegate a, HomeFragment h) {
			home = new java.lang.ref.WeakReference<>(h);
			FrameLayout fl = content(a);
			if (fl == null) return;
			View old = fl.findViewWithTag(TAG);
			if (old != null) fl.removeView(old);
			Context ctx = fl.getContext();
			float d = ctx.getResources().getDisplayMetrics().density;
			int p16 = (int) (16 * d);

			LinearLayout panel = new LinearLayout(ctx);
			panel.setTag(TAG);
			panel.setOrientation(LinearLayout.VERTICAL);
			panel.setPadding(p16, p16, p16, 0);
			panel.setBackgroundColor(0xF70B0B0C);
			panel.setClickable(true);
			panel.setElevation(24 * d);

			LinearLayout head = new LinearLayout(ctx);
			head.setOrientation(LinearLayout.HORIZONTAL);
			head.setGravity(Gravity.CENTER_VERTICAL);
			head.addView(Dock.circle(ctx, d, IC_BACK, 48, GOLD, 0xFF2A2418, GOLD, 2, v -> hide(a)));
			TextView title = new TextView(ctx);
			title.setText("Ana ekranı düzenle");
			title.setTextSize(22);
			title.setTypeface(Typeface.DEFAULT_BOLD);
			title.setTextColor(0xFFFFFFFF);
			title.setPadding((int) (14 * d), 0, 0, 0);
			head.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
			View done = Dock.circle(ctx, d, IC_CHECK, 48, 0xFF111111, GOLD, GOLD, 1, v -> hide(a));
			head.addView(done);
			panel.addView(head);

			android.widget.ScrollView sv = new android.widget.ScrollView(ctx);
			LinearLayout body = new LinearLayout(ctx);
			body.setOrientation(LinearLayout.VERTICAL);
			body.setPadding(0, (int) (8 * d), 0, (int) (100 * d));
			sv.addView(body);
			panel.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
			fillBody(ctx, d, body);

			fl.addView(panel, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
					ViewGroup.LayoutParams.MATCH_PARENT));
		}

		/** Yuvarlak renk örnekleri: ilki "Tema" (temanın kendi rengi). */
		private static void colorPicker(Context ctx, float d, LinearLayout body, String title, String key) {
			body.addView(section(ctx, d, title));
			int cur = homePrefs(ctx).getInt(key, 0);
			android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(ctx);
			hs.setHorizontalScrollBarEnabled(false);
			LinearLayout r = new LinearLayout(ctx);
			r.setOrientation(LinearLayout.HORIZONTAL);
			int themeAccent = THEME_COLORS[prefTheme(ctx)][3];
			for (int k = 0; k < PICK_COLORS.length; k++) {
				final int col = PICK_COLORS[k];
				LinearLayout it = new LinearLayout(ctx);
				it.setOrientation(LinearLayout.VERTICAL);
				it.setGravity(Gravity.CENTER_HORIZONTAL);
				View sw = new View(ctx);
				GradientDrawable g = new GradientDrawable();
				g.setShape(GradientDrawable.OVAL);
				g.setColor(col == 0 ? themeAccent : col);
				boolean on = (col == cur);
				g.setStroke((int) ((on ? 4 : 1) * d), on ? 0xFFFFFFFF : 0xFF3A3B40);
				sw.setBackground(g);
				it.addView(sw, new LinearLayout.LayoutParams((int) (46 * d), (int) (46 * d)));
				TextView n = new TextView(ctx);
				n.setText(PICK_NAMES[k]);
				n.setTextSize(11);
				n.setTextColor(on ? 0xFFFFFFFF : 0xFF9A9BA1);
				n.setPadding(0, (int) (4 * d), 0, 0);
				it.addView(n);
				it.setContentDescription(title + ": " + PICK_NAMES[k]);
				it.setOnClickListener(v -> {
					homePrefs(ctx).edit().putInt(key, col).apply();
					applyTheme(ctx);
					fillBody(ctx, d, body);
				});
				var lp = new LinearLayout.LayoutParams((int) (62 * d), ViewGroup.LayoutParams.WRAP_CONTENT);
				lp.setMargins(0, (int) (6 * d), (int) (4 * d), 0);
				r.addView(it, lp);
			}
			hs.addView(r);
			body.addView(hs);
		}

		/** Arka planın canlılığı: göz yormasın diye Canlı / Orta / Sade / Koyu. */
		private static void levelPicker(Context ctx, float d, LinearLayout body) {
			body.addView(section(ctx, d, "ARKA PLAN CANLILIĞI"));
			String[] names = {"Canlı", "Orta", "Sade", "Koyu"};
			int cur = homePrefs(ctx).getInt("bg_level", 0);
			LinearLayout r = new LinearLayout(ctx);
			r.setOrientation(LinearLayout.HORIZONTAL);
			for (int k = 0; k < names.length; k++) {
				final int lv = k;
				TextView b = new TextView(ctx);
				b.setText(names[k]);
				b.setTextSize(15);
				b.setGravity(Gravity.CENTER);
				boolean on = (k == cur);
				b.setTextColor(on ? 0xFF111111 : 0xFFE6E6E8);
				GradientDrawable g = new GradientDrawable();
				g.setCornerRadius(22 * d);
				g.setColor(on ? THEME_COLORS[prefTheme(ctx)][3] : 0xFF1F2024);
				g.setStroke((int) d, 0xFF3A3B40);
				b.setBackground(g);
				b.setContentDescription("Arka plan canlılığı: " + names[k]);
				b.setOnClickListener(v -> {
					homePrefs(ctx).edit().putInt("bg_level", lv).apply();
					applyTheme(ctx);
					fillBody(ctx, d, body);
				});
				var lp = new LinearLayout.LayoutParams(0, (int) (44 * d), 1f);
				lp.setMargins(0, (int) (6 * d), (k == names.length - 1) ? 0 : (int) (6 * d), 0);
				r.addView(b, lp);
			}
			body.addView(r);
		}

		private static TextView section(Context ctx, float d, String t) {
			TextView s = new TextView(ctx);
			s.setText(t);
			s.setTextSize(13);
			s.setLetterSpacing(0.06f);
			s.setTypeface(Typeface.DEFAULT_BOLD);
			s.setTextColor(GOLD);
			s.setPadding(0, (int) (18 * d), 0, (int) (8 * d));
			return s;
		}

		private static GradientDrawable rowBg(float d, boolean on) {
			GradientDrawable g = new GradientDrawable();
			g.setCornerRadius(16 * d);
			g.setColor(0xFF17181D);
			g.setStroke((int) ((on ? 2 : 1) * d), on ? GOLD : 0xFF23252B);
			return g;
		}

		/** Seçilebilen temalar: kullanıcının kullandığı tema (ilk görüldüğünde saklanır) + Görev çubuğu. */
		static int[] shownThemes(Context ctx) {
			SharedPreferences p = homePrefs(ctx);
			int cur = prefTheme(ctx);
			int kept = p.getInt("kept_theme", -1);
			if (kept < 0) {
				kept = (cur == 10) ? 2 : cur;
				p.edit().putInt("kept_theme", kept).apply();
			}
			return new int[]{kept, 10};
		}

		private static void fillBody(Context ctx, float d, LinearLayout body) {
			body.removeAllViews();

			// Tema seçimi (renkler + ana sayfa düzeni)
			body.addView(section(ctx, d, "TEMA"));
			int th = prefTheme(ctx);
			// İstek üzerine yalnız iki tema: şu an kullanılan + Görev çubuğu (diğerleri kaldırıldı)
			int[] shownT = shownThemes(ctx);
			for (int r0 = 0; r0 < shownT.length; r0 += 3) {
				LinearLayout trow = new LinearLayout(ctx);
				trow.setOrientation(LinearLayout.HORIZONTAL);
				for (int k0 = r0; k0 < r0 + 3; k0++) {
					if (k0 >= shownT.length) {
						// Son sırada boşluk: kutular aynı genişlikte kalsın
						var fl0 = new LinearLayout.LayoutParams(0, 1, 1f);
						fl0.setMargins((int) (6 * d), 0, 0, 0);
						trow.addView(new View(ctx), fl0);
						continue;
					}
					int t0 = shownT[k0];
					final int ti = t0;
					int[] tc = THEME_COLORS[t0];
					LinearLayout sw = new LinearLayout(ctx);
					sw.setOrientation(LinearLayout.VERTICAL);
					sw.setPadding((int) (8 * d), (int) (8 * d), (int) (8 * d), (int) (8 * d));
					sw.setBackground(rowBg(d, t0 == th));
					LinearLayout prev = new LinearLayout(ctx);
					prev.setOrientation(LinearLayout.HORIZONTAL);
					prev.setGravity(Gravity.CENTER_VERTICAL);
					prev.setPadding((int) (10 * d), 0, (int) (10 * d), 0);
					GradientDrawable pg = new GradientDrawable();
					pg.setCornerRadius(12 * d);
					pg.setColor(tc[0]);
					pg.setStroke((int) d, tc[2]);
					prev.setBackground(pg);
					for (int q = 0; q < 3; q++) {
						View chip = new View(ctx);
						GradientDrawable cg = new GradientDrawable();
						cg.setCornerRadius(6 * d);
						cg.setColor(q == 0 ? tc[3] : tc[1]);
						cg.setStroke((int) d, tc[2]);
						chip.setBackground(cg);
						var cl = new LinearLayout.LayoutParams(0, (int) (30 * d), 1f);
						cl.setMargins(q == 0 ? 0 : (int) (5 * d), 0, 0, 0);
						prev.addView(chip, cl);
					}
					sw.addView(prev, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (int) (56 * d)));
					TextView n = new TextView(ctx);
					n.setText(THEME_NAMES[t0]);
					n.setTextSize(14);
					n.setTypeface(Typeface.DEFAULT_BOLD);
					n.setTextColor(t0 == th ? GOLD : 0xFFFFFFFF);
					n.setPadding(0, (int) (6 * d), 0, 0);
					sw.addView(n);
					TextView sb = new TextView(ctx);
					sb.setText(THEME_SUBS[t0]);
					sb.setTextSize(11);
					sb.setTextColor(0xFF9A9BA1);
					sb.setSingleLine(true);
					sw.addView(sb);
					sw.setContentDescription("Tema: " + THEME_NAMES[t0]);
					sw.setOnClickListener(v -> {
						homePrefs(ctx).edit().putInt("theme", ti).apply();
						applyTheme(ctx);
						fillBody(ctx, d, body);
					});
					var lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
					lp.setMargins(k0 % 3 == 0 ? 0 : (int) (6 * d), (int) (6 * d), 0, 0);
					trow.addView(sw, lp);
				}
				body.addView(trow);
			}

			// Kenarlık ve oynatıcı rengi
			colorPicker(ctx, d, body, "VURGU RENGİ (düğmeler, simgeler, ayarlar · bütün Seyir)", "accent_color");
			colorPicker(ctx, d, body, "KART VE PANEL RENGİ", "card_color");
			colorPicker(ctx, d, body, "KART KENARLIĞI RENGİ", "border_color");
			colorPicker(ctx, d, body, "OYNATICI RENGİ", "player_color");
			colorPicker(ctx, d, body, "ARKA PLAN RENGİ", "bg_tint");
			levelPicker(ctx, d, body);

			// Arka plan seçimi: her temada geçerli. "Tema" = seçili temanın kendi zemini
			// (renk / canlılık ayarları buna uygulanır). Karbon temasının kendi zemini zaten bu seçim.
			body.addView(section(ctx, d, "ARKA PLAN"));
			LinearLayout bgRow = new LinearLayout(ctx);
			bgRow.setOrientation(LinearLayout.HORIZONTAL);
			boolean karbon = prefTheme(ctx) == 0;
			int cur = (!karbon && !homePrefs(ctx).getBoolean("bg_all", false)) ? -1 : prefBg(ctx);
			for (int b = karbon ? 0 : -1; b < BG_NAMES.length; b++) {
				final int bi = b;
				LinearLayout sw = new LinearLayout(ctx);
				sw.setOrientation(LinearLayout.VERTICAL);
				sw.setGravity(Gravity.CENTER);
				sw.setPadding((int) (8 * d), (int) (8 * d), (int) (8 * d), (int) (8 * d));
				sw.setBackground(rowBg(d, b == cur));
				View swatch = new View(ctx);
				int[] sc = (b < 0) ? new int[]{THEME_COLORS[prefTheme(ctx)][0], mix(THEME_COLORS[prefTheme(ctx)][0],
						THEME_COLORS[prefTheme(ctx)][3], 0.45f), 0xFF3730A3} : BG_COLORS[b];
				GradientDrawable sg = new GradientDrawable(GradientDrawable.Orientation.TL_BR, sc);
				sg.setCornerRadius(12 * d);
				swatch.setBackground(sg);
				sw.addView(swatch, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (int) (56 * d)));
				TextView n = new TextView(ctx);
				n.setText((b < 0) ? "Tema" : BG_NAMES[b]);
				n.setTextSize(13);
				n.setGravity(Gravity.CENTER);
				n.setTextColor(b == cur ? GOLD : 0xFFFFFFFF);
				n.setPadding(0, (int) (6 * d), 0, 0);
				sw.addView(n);
				sw.setOnClickListener(v -> {
					if (bi < 0) homePrefs(ctx).edit().putBoolean("bg_all", false).apply();
					else homePrefs(ctx).edit().putInt("bg", bi).putBoolean("bg_all", true).apply();
					fillBody(ctx, d, body);
				});
				var lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
				lp.setMargins(b == (karbon ? 0 : -1) ? 0 : (int) (6 * d), 0, b == BG_NAMES.length - 1 ? 0 : (int) (6 * d), 0);
				bgRow.addView(sw, lp);
			}
			body.addView(bgRow);

			// Şimdi çalıyor kartı
			body.addView(section(ctx, d, "ŞİMDİ ÇALIYOR KARTI"));
			boolean np = prefNowPlaying(ctx);
			body.addView(toggleRow(ctx, d, np ? "Ana ekranda göster" : "Gizli", np, v -> {
				homePrefs(ctx).edit().putBoolean("np", !np).apply();
				fillBody(ctx, d, body);
			}));

			// Kartlar
			body.addView(section(ctx, d, "KARTLAR  ·  dokun: göster/gizle  ·  oklar: sırala"));
			java.util.List<Integer> order = new java.util.ArrayList<>();
			for (int i : prefOrder(ctx)) order.add(i);
			java.util.Set<Integer> hidden = prefHidden(ctx);
			for (int pos = 0; pos < order.size(); pos++) {
				final int idx = order.get(pos);
				final int p = pos;
				boolean on = !hidden.contains(idx);
				LinearLayout r = new LinearLayout(ctx);
				r.setOrientation(LinearLayout.HORIZONTAL);
				r.setGravity(Gravity.CENTER_VERTICAL);
				r.setPadding((int) (10 * d), (int) (8 * d), (int) (8 * d), (int) (8 * d));
				r.setBackground(rowBg(d, on));
				r.setAlpha(on ? 1f : 0.55f);

				ImageView ic = new ImageView(ctx);
				ic.setImageDrawable(new LineIcon(CARD_ICONS[idx], 0xFFFFFFFF, (int) (2 * d)));
				int ip = (int) (9 * d);
				ic.setPadding(ip, ip, ip, ip);
				GradientDrawable cg = new GradientDrawable(GradientDrawable.Orientation.TL_BR, COLORS[idx]);
				cg.setShape(GradientDrawable.OVAL);
				ic.setBackground(cg);
				r.addView(ic, new LinearLayout.LayoutParams((int) (42 * d), (int) (42 * d)));

				TextView n = new TextView(ctx);
				n.setText(NAMES[idx] + (on ? "" : "  (gizli)"));
				n.setTextSize(16);
				n.setTypeface(Typeface.DEFAULT_BOLD);
				n.setTextColor(0xFFFFFFFF);
				n.setPadding((int) (12 * d), 0, 0, 0);
				r.addView(n, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

				View up = Dock.circle(ctx, d, IC_UP, 40, 0xFFFFFFFF, 0xFF1F2025, 0xFF34353B, 1, v -> {
					if (p > 0) {
						java.util.Collections.swap(order, p, p - 1);
						saveOrder(ctx, order, hidden);
						fillBody(ctx, d, body);
					}
				});
				View down = Dock.circle(ctx, d, IC_DOWN, 40, 0xFFFFFFFF, 0xFF1F2025, 0xFF34353B, 1, v -> {
					if (p < order.size() - 1) {
						java.util.Collections.swap(order, p, p + 1);
						saveOrder(ctx, order, hidden);
						fillBody(ctx, d, body);
					}
				});
				up.setAlpha(p > 0 ? 1f : 0.3f);
				down.setAlpha(p < order.size() - 1 ? 1f : 0.3f);
				var ulp = new LinearLayout.LayoutParams((int) (40 * d), (int) (40 * d));
				r.addView(up, ulp);
				var dlp = new LinearLayout.LayoutParams((int) (40 * d), (int) (40 * d));
				dlp.setMargins((int) (6 * d), 0, 0, 0);
				r.addView(down, dlp);

				r.setOnClickListener(v -> {
					if (!hidden.remove(idx)) hidden.add(idx);
					saveOrder(ctx, order, hidden);
					fillBody(ctx, d, body);
				});
				var rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
						ViewGroup.LayoutParams.WRAP_CONTENT);
				rlp.setMargins(0, 0, 0, (int) (8 * d));
				body.addView(r, rlp);
			}

			// Varsayılana dön
			TextView reset = new TextView(ctx);
			reset.setText("Varsayılan düzene dön");
			reset.setTextColor(GOLD);
			reset.setTextSize(15);
			reset.setGravity(Gravity.CENTER);
			reset.setPadding(0, (int) (16 * d), 0, (int) (16 * d));
			reset.setOnClickListener(v -> {
				homePrefs(ctx).edit().clear().apply();
				fillBody(ctx, d, body);
			});
			body.addView(reset);
		}

		private static View toggleRow(Context ctx, float d, String text, boolean on, View.OnClickListener c) {
			LinearLayout r = new LinearLayout(ctx);
			r.setOrientation(LinearLayout.HORIZONTAL);
			r.setGravity(Gravity.CENTER_VERTICAL);
			r.setPadding((int) (14 * d), (int) (12 * d), (int) (14 * d), (int) (12 * d));
			r.setBackground(rowBg(d, on));
			TextView t = new TextView(ctx);
			t.setText(text);
			t.setTextSize(16);
			t.setTextColor(0xFFFFFFFF);
			r.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
			// Açma-kapama anahtarı
			FrameLayout sw = new FrameLayout(ctx);
			GradientDrawable track = new GradientDrawable();
			track.setCornerRadius(14 * d);
			track.setColor(on ? GOLD : 0xFF3A3B42);
			sw.setBackground(track);
			View knob = new View(ctx);
			GradientDrawable kg = new GradientDrawable();
			kg.setShape(GradientDrawable.OVAL);
			kg.setColor(on ? 0xFF111111 : 0xFFCFCFCF);
			knob.setBackground(kg);
			var klp = new FrameLayout.LayoutParams((int) (22 * d), (int) (22 * d),
					Gravity.CENTER_VERTICAL | (on ? Gravity.END : Gravity.START));
			klp.setMargins((int) (3 * d), 0, (int) (3 * d), 0);
			sw.addView(knob, klp);
			r.addView(sw, new LinearLayout.LayoutParams((int) (50 * d), (int) (28 * d)));
			r.setOnClickListener(c);
			return r;
		}
	}

	static final class AppsPanel {
		private static final String TAG = "seyir_apps";
		private static final String PREFS = "seyir_apps";
		private static final String KEY = "pinned";

		private static final class App {
			final String pkg, cls, label;
			final Drawable icon;

			App(String pkg, String cls, String label, Drawable icon) {
				this.pkg = pkg;
				this.cls = cls;
				this.label = label;
				this.icon = icon;
			}
		}

		@Nullable
		private static FrameLayout content(MainActivityDelegate a) {
			View c = a.findViewById(android.R.id.content);
			return (c instanceof FrameLayout f) ? f : null;
		}

		/** Geri tuşu: ekle/kaldır ekranından listeye, listeden ana sayfaya. */
		static boolean back(MainActivityDelegate a) {
			FrameLayout fl = content(a);
			if (fl == null) return false;
			View v = fl.findViewWithTag(TAG);
			if (v == null) return false;
			if (Boolean.TRUE.equals(v.getTag(R.id.home_fragment))) build(a, false);
			else fl.removeView(v);
			return true;
		}

		static void show(MainActivityDelegate a) {
			build(a, false);
		}

		private static java.util.List<String> pinned(Context ctx) {
			String s = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "");
			java.util.List<String> l = new java.util.ArrayList<>();
			for (String p : s.split("\n")) if (!p.isEmpty()) l.add(p);
			return l;
		}

		private static void savePinned(Context ctx, java.util.List<String> l) {
			ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
					.putString(KEY, android.text.TextUtils.join("\n", l)).apply();
		}

		private static void build(MainActivityDelegate a, boolean picker) {
			FrameLayout fl = content(a);
			if (fl == null) return;
			View old = fl.findViewWithTag(TAG);
			if (old != null) fl.removeView(old);
			Context ctx = fl.getContext();
			float d = ctx.getResources().getDisplayMetrics().density;
			int p16 = (int) (16 * d);

			LinearLayout panel = new LinearLayout(ctx);
			panel.setTag(TAG);
			panel.setTag(R.id.home_fragment, picker);
			panel.setOrientation(LinearLayout.VERTICAL);
			panel.setPadding(p16, p16, p16, p16);
			panel.setBackgroundColor(0xF70B0B0C);
			panel.setClickable(true);
			panel.setElevation(24 * d);

			LinearLayout head = new LinearLayout(ctx);
			head.setOrientation(LinearLayout.HORIZONTAL);
			head.setGravity(Gravity.CENTER_VERTICAL);
			head.addView(Dock.circle(ctx, d, IC_BACK, 48, GOLD, 0xFF2A2418, GOLD, 2, v -> back(a)));
			TextView title = new TextView(ctx);
			title.setText(picker ? "Uygulama ekle / kaldır" : "Uygulamalarım");
			title.setTextSize(22);
			title.setTypeface(Typeface.DEFAULT_BOLD);
			title.setTextColor(0xFFFFFFFF);
			title.setSingleLine(true);
			title.setEllipsize(android.text.TextUtils.TruncateAt.END);
			title.setPadding((int) (14 * d), 0, (int) (8 * d), 0);
			head.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
			if (!picker) {
				View add = Dock.circle(ctx, d, IC_ADD, 48, 0xFF111111, GOLD, GOLD, 1, v -> build(a, true));
				head.addView(add);
			}
			panel.addView(head);

			TextView hint = new TextView(ctx);
			hint.setTextSize(13);
			hint.setTextColor(TEXT_DIM);
			hint.setPadding(0, (int) (10 * d), 0, (int) (12 * d));
			hint.setText(picker ? "Eklemek ya da kaldırmak için uygulamaya dokunun. Altın çerçeveliler listenizde."
					: "Yükleniyor…");
			panel.addView(hint);

			GridView grid = new GridView(ctx);
			grid.setNumColumns(GridView.AUTO_FIT);
			grid.setColumnWidth((int) (100 * d));
			grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
			grid.setVerticalSpacing((int) (12 * d));
			grid.setHorizontalSpacing((int) (12 * d));
			grid.setSelector(new ColorDrawable(0));
			grid.setPadding(0, 0, 0, (int) (90 * d));
			grid.setClipToPadding(false);
			panel.addView(grid, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

			var aplp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
			SidePanel.margins(fl, aplp); // yan panel açıksa liste panelin altında kalmasın
			fl.addView(panel, aplp);
			View spx = fl.findViewWithTag(SidePanel.TAG);
			if (spx != null) spx.bringToFront();

			new Thread(() -> {
				PackageManager pm = ctx.getPackageManager();
				Intent q = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
				java.util.Map<String, App> all = new java.util.HashMap<>();
				java.util.List<String> pin = pinned(ctx);
				try {
					for (ResolveInfo ri : pm.queryIntentActivities(q, 0)) {
						String pkg = ri.activityInfo.packageName;
						if (pkg.equals(ctx.getPackageName()) || all.containsKey(pkg)) continue;
						// Hız: listede sadece eklenen uygulamaların ikon/adını yükle
						if (!picker && !pin.contains(pkg)) continue;
						all.put(pkg, new App(pkg, ri.activityInfo.name, String.valueOf(ri.loadLabel(pm)),
								ri.loadIcon(pm)));
					}
				} catch (Exception ignore) {
				}
				java.util.List<App> items = new java.util.ArrayList<>();
				if (picker) {
					items.addAll(all.values());
					java.text.Collator col = java.text.Collator.getInstance(new java.util.Locale("tr"));
					items.sort((x, y) -> col.compare(x.label, y.label));
				} else {
					for (String p : pin) {
						App ap = all.get(p);
						if (ap != null) items.add(ap);
					}
				}
				grid.post(() -> {
					if (!picker) {
						hint.setText(items.isEmpty()
								? "Henüz uygulama eklemediniz. Sağ üstteki + düğmesiyle istediğiniz uygulamaları ekleyin."
								: "Açmak için dokunun. Listeden kaldırmak için basılı tutun.");
					}
					AppsAdapter ad = new AppsAdapter(items, picker ? pin : null, d);
					grid.setAdapter(ad);
					grid.setOnItemClickListener((parent, v, pos, id) -> {
						App ap = items.get(pos);
						if (picker) {
							if (!pin.remove(ap.pkg)) pin.add(ap.pkg);
							savePinned(ctx, pin);
							ad.notifyDataSetChanged();
						} else if (a.isCarActivity() && !me.aap.fermata.FermataApplication.get().isMirroringMode()
								&& VdScreen.available()) {
							// Shizuku: uygulama görünmez arka ekranda çalışır, araç ekranında gösterilir
							// Son açılan başa gelsin (bir dahaki sefere ilk sırada)
							if (pin.remove(ap.pkg)) {
								pin.add(0, ap.pkg);
								savePinned(ctx, pin);
							}
							VdScreen.open(a, ap.pkg, ap.cls, ap.label);
						} else if (a.isCarActivity() && !me.aap.fermata.FermataApplication.get().isMirroringMode()) {
							// Android Auto, telefon uygulamalarını Seyir'in araç ekranında açmaya izin vermez.
							Toast.makeText(ctx, "Araç ekranında açmak için Android Auto menüsünden "
									+ "\"Seyir Uygulamalar\" simgesini kullanın.", Toast.LENGTH_LONG).show();
						} else {
							launchPhoneApp(ctx, ap.pkg, ap.cls, ap.label);
						}
					});
					if (!picker) {
						grid.setOnItemLongClickListener((parent, v, pos, id) -> {
							App ap = items.get(pos);
							pin.remove(ap.pkg);
							savePinned(ctx, pin);
							Toast.makeText(ctx, ap.label + " listeden kaldırıldı", Toast.LENGTH_SHORT).show();
							build(a, false);
							return true;
						});
					}
				});
			}).start();
		}

		private static final class AppsAdapter extends BaseAdapter {
			private final java.util.List<App> items;
			@Nullable
			private final java.util.List<String> pinned;
			private final float d;

			AppsAdapter(java.util.List<App> items, @Nullable java.util.List<String> pinned, float d) {
				this.items = items;
				this.pinned = pinned;
				this.d = d;
			}

			@Override
			public int getCount() {
				return items.size();
			}

			@Override
			public Object getItem(int position) {
				return items.get(position);
			}

			@Override
			public long getItemId(int position) {
				return position;
			}

			@Override
			public View getView(int position, View convertView, ViewGroup parent) {
				Context ctx = parent.getContext();
				LinearLayout cell;
				ImageView icon;
				TextView label;
				if (convertView instanceof LinearLayout l && l.getChildCount() == 2) {
					cell = l;
					icon = (ImageView) l.getChildAt(0);
					label = (TextView) l.getChildAt(1);
				} else {
					cell = new LinearLayout(ctx);
					cell.setOrientation(LinearLayout.VERTICAL);
					cell.setGravity(Gravity.CENTER_HORIZONTAL);
					int p = (int) (10 * d);
					cell.setPadding(p, p, p, p);
					icon = new ImageView(ctx);
					cell.addView(icon, new LinearLayout.LayoutParams((int) (52 * d), (int) (52 * d)));
					label = new TextView(ctx);
					label.setTextSize(12);
					label.setGravity(Gravity.CENTER);
					label.setMaxLines(2);
					label.setEllipsize(android.text.TextUtils.TruncateAt.END);
					label.setPadding(0, (int) (6 * d), 0, 0);
					cell.addView(label, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
							ViewGroup.LayoutParams.WRAP_CONTENT));
				}
				App ap = items.get(position);
				icon.setImageDrawable(ap.icon);
				label.setText(ap.label);
				boolean on = (pinned != null) && pinned.contains(ap.pkg);
				label.setTextColor(on ? GOLD : 0xFFFFFFFF);
				GradientDrawable bg = new GradientDrawable();
				bg.setCornerRadius(16 * d);
				bg.setColor(0xFF17181D);
				bg.setStroke((int) ((on ? 2 : 1) * d), on ? GOLD : 0xFF23252B);
				cell.setBackground(bg);
				return cell;
			}
		}
	}

	static final class RadioVisual extends View {
		static final String TAG = "seyir_radio";
		private static final int[][] SKY = {
				{0xFF2B1055, 0xFF7A2479}, {0xFF1B0B3A, 0xFFB0306F}, {0xFF0B1A3A, 0xFF5B2A86}};
		private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
		private final Paint txt = new Paint(Paint.ANTI_ALIAS_FLAG);
		private final RectF r = new RectF();
		private final long t0 = SystemClock.uptimeMillis();
		private String station = "", label = "CANLI RADYO";
		private android.graphics.Bitmap art;
		private boolean plate;
		private final Paint ip = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
		private final android.graphics.Path clip = new android.graphics.Path();
		private final android.graphics.Rect src = new android.graphics.Rect();
		Object artKey;

		RadioVisual(Context ctx) {
			super(ctx);
			setTag(TAG);
			setClickable(false);
			setFocusable(false);
			txt.setTextAlign(Paint.Align.CENTER);
		}

		void setStation(String s) {
			if (s == null) s = "";
			if (!s.equals(station)) {
				station = s;
				invalidate();
			}
		}

		/** Ortadaki güneşin yerine resim: şarkı kapağı ya da radyo logosu (plate: logonun arkasına beyaz zemin). */
		void setArt(android.graphics.Bitmap b, boolean plate) {
			if ((b == art) && (this.plate == plate)) return;
			art = b;
			this.plate = plate;
			invalidate();
		}

		void setLabel(String l) {
			if ((l != null) && !l.equals(label)) {
				label = l;
				invalidate();
			}
		}

		private static int mix(int a, int b, float f) {
			return Color.argb(
					Math.round(Color.alpha(a) + (Color.alpha(b) - Color.alpha(a)) * f),
					Math.round(Color.red(a) + (Color.red(b) - Color.red(a)) * f),
					Math.round(Color.green(a) + (Color.green(b) - Color.green(a)) * f),
					Math.round(Color.blue(a) + (Color.blue(b) - Color.blue(a)) * f));
		}

		@Override
		protected void onDraw(@NonNull Canvas c) {
			int w = getWidth(), h = getHeight();
			if (w == 0 || h == 0) return;
			float t = (SystemClock.uptimeMillis() - t0) / 1000f;
			float m = Math.min(w, h);

			// Zemin: 3 renk paleti arasında 8 saniyede bir yumuşak geçiş
			float ph = (t / 8f) % SKY.length;
			int i0 = (int) ph, i1 = (i0 + 1) % SKY.length;
			float f = ph - i0;
			f = f * f * (3 - 2 * f);
			int top = mix(SKY[i0][0], SKY[i1][0], f), bottom = mix(SKY[i0][1], SKY[i1][1], f);
			p.setShader(new LinearGradient(0, 0, 0, h, top, bottom, Shader.TileMode.CLAMP));
			c.drawRect(0, 0, w, h, p);

			float cx = w / 2f, cy = (art != null) ? h * 0.33f : h * 0.36f,
					sr = (art != null) ? Math.min(m * 0.21f, h * 0.2f) * 1.05f : m * 0.12f;

			// Güneşin arkasındaki parıltı
			p.setShader(new RadialGradient(cx, cy, sr * 3.2f, 0x66FF7AC6, 0x00FF7AC6, Shader.TileMode.CLAMP));
			c.drawCircle(cx, cy, sr * 3.2f, p);
			p.setShader(null);

			// Nabız halkaları
			p.setStyle(Paint.Style.STROKE);
			p.setStrokeWidth(m * 0.006f);
			for (int k = 0; k < 3; k++) {
				float q = ((t / 2.4f) + k / 3f) % 1f;
				p.setColor(Color.argb(Math.round(150 * (1 - q)), 255, 200, 120));
				c.drawCircle(cx, cy, sr * (1.15f + q * 1.5f), p);
			}
			p.setStyle(Paint.Style.FILL);

			float pulse = 1f + 0.03f * (float) Math.sin(t * 2.2f);
			if (art != null) {
				// Kapak / logo: yuvarlak köşeli kare, hafifçe nefes alır
				float half = Math.min(m * 0.21f, h * 0.2f) * (1f + 0.015f * (float) Math.sin(t * 2.2f));
				float ac = h * 0.33f;
				r.set(cx - half, ac - half, cx + half, ac + half);
				float rad = half * 0.18f;
				p.setColor(0x55000000);
				c.drawRoundRect(r.left + half * 0.04f, r.top + half * 0.08f, r.right + half * 0.04f, r.bottom + half * 0.08f, rad, rad, p);
				if (plate) {
					p.setColor(0xFFF4F4F6);
					c.drawRoundRect(r, rad, rad, p);
				}
				c.save();
				clip.reset();
				clip.addRoundRect(r, rad, rad, android.graphics.Path.Direction.CW);
				c.clipPath(clip);
				int bw = art.getWidth(), bh = art.getHeight();
				if (plate) {
					// Logo bütün görünsün (kırpılmasın), kenarda biraz boşluk
					float sc = Math.min((r.width() * 0.84f) / bw, (r.height() * 0.84f) / bh);
					float dw = bw * sc, dh = bh * sc;
					c.drawBitmap(art, null, new RectF(cx - dw / 2, ac - dh / 2, cx + dw / 2, ac + dh / 2), ip);
				} else {
					int sz = Math.min(bw, bh);
					src.set((bw - sz) / 2, (bh - sz) / 2, (bw + sz) / 2, (bh + sz) / 2);
					c.drawBitmap(art, src, r, ip);
				}
				c.restore();
			} else {
				// Güneş (logodaki gibi sarıdan pembeye)
				float rr = sr * pulse;
				p.setShader(new LinearGradient(0, cy - rr, 0, cy + rr, 0xFFFFE259, 0xFFFF4E8A, Shader.TileMode.CLAMP));
				c.drawCircle(cx, cy, rr, p);
				p.setShader(null);
				p.setColor(bottom);
				for (int k = 0; k < 3; k++) {
					float y = cy + rr * (0.18f + k * 0.26f);
					float hh = rr * (0.07f + k * 0.03f);
					c.drawRect(cx - rr * 1.05f, y, cx + rr * 1.05f, y + hh, p);
				}
			}

			// İstasyon adı ve "CANLI RADYO"
			txt.setColor(0xFFFFFFFF);
			txt.setTypeface(Typeface.DEFAULT_BOLD);
			txt.setTextSize(m * 0.065f);
			String name = station;
			float maxW = w * 0.86f;
			if (txt.measureText(name) > maxW) {
				while (name.length() > 1 && txt.measureText(name + "…") > maxW)
					name = name.substring(0, name.length() - 1);
				name = name + "…";
			}
			c.drawText(name, cx, h * 0.63f, txt);
			txt.setTypeface(Typeface.DEFAULT);
			txt.setTextSize(m * 0.032f);
			txt.setColor(GOLD);
			String live = label;
			float lw = txt.measureText(live);
			c.drawText(live, cx + m * 0.012f, h * 0.69f, txt);
			boolean on = ((int) (t * 1.6f)) % 2 == 0;
			p.setColor(on ? 0xFFFF4B4B : 0x55FF4B4B);
			c.drawCircle(cx - lw / 2f - m * 0.012f, h * 0.69f - m * 0.011f, m * 0.009f, p);

			// Ses çubukları
			int n = 28;
			float bw = Math.min(w * 0.56f, m * 1.1f), gap = bw / n, barW = gap * 0.55f;
			float base = h * 0.80f, maxH = h * 0.08f, left = cx - bw / 2f;
			for (int k = 0; k < n; k++) {
				double v = 0.5 * Math.sin(t * 3.1 + k * 0.55) + 0.3 * Math.sin(t * 5.3 + k * 1.7)
						+ 0.2 * Math.sin(t * 1.7 + k * 0.23);
				float bh = maxH * (0.18f + 0.82f * (float) Math.abs(v));
				float x = left + k * gap + (gap - barW) / 2f;
				p.setShader(new LinearGradient(0, base - bh, 0, base, 0xFFFFE259, 0xFFFF4E8A,
						Shader.TileMode.CLAMP));
				r.set(x, base - bh, x + barW, base);
				c.drawRoundRect(r, barW / 2f, barW / 2f, p);
			}
			p.setShader(null);

			if (getVisibility() == VISIBLE && isAttachedToWindow()) postInvalidateDelayed(33);
		}

		@Override
		protected void onVisibilityChanged(@NonNull View changed, int visibility) {
			super.onVisibilityChanged(changed, visibility);
			if (visibility == VISIBLE) invalidate();
		}
	}

	/** Düğmenin ortasında sabit boyutlu altın hap (düğme ne kadar geniş olursa olsun). */
	static final class CenterPill extends Drawable {
		private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
		private final int w, h;
		private final RectF r = new RectF();

		CenterPill(int color, int w, int h) {
			paint.setColor(color);
			this.w = w;
			this.h = h;
		}

		@Override
		public void draw(@NonNull Canvas c) {
			Rect b = getBounds();
			float pw = Math.min(w, b.width()), ph = Math.min(h, b.height());
			r.set(b.exactCenterX() - pw / 2, b.exactCenterY() - ph / 2,
					b.exactCenterX() + pw / 2, b.exactCenterY() + ph / 2);
			c.drawRoundRect(r, ph / 2, ph / 2, paint);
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
	}

	// Basit çizgi ikonlar (resim dosyası gerektirmez)
	// =====================================================================================
	// Seyir sürüş ekleri: hız uyarısı, gece modu, hıza göre ses, kaydırarak kanal değiştirme,
	// son açılanlar, uyku zamanlayıcı, radyo kaydı, hava durumu, pusula / rakım, yolculuk bilgisi.
	// =====================================================================================
	// =====================================================================================
	// Sürüş yardımcıları: yeniden bağlanma, kaldığın yerden başlama, sürüşte sadece ses,
	// çalışmayan radyoları bulma, internet tasarrufu, tuş kısayolları
	// =====================================================================================
	static final class Drive {
		static final me.aap.utils.pref.PreferenceStore.Pref<me.aap.utils.function.BooleanSupplier> YTM_APP =
				me.aap.utils.pref.PreferenceStore.Pref.b("SEYIR_YTM_APP", true);
		static final me.aap.utils.pref.PreferenceStore.Pref<me.aap.utils.function.BooleanSupplier> YT_PLAIN =
				me.aap.utils.pref.PreferenceStore.Pref.b("SEYIR_YT_PLAIN", true);
		static final me.aap.utils.pref.PreferenceStore.Pref<me.aap.utils.function.BooleanSupplier> MSG_READ =
				me.aap.utils.pref.PreferenceStore.Pref.b("SEYIR_MSG_READ", true);
		static final me.aap.utils.pref.PreferenceStore.Pref<me.aap.utils.function.BooleanSupplier> SEYIR_MAP =
				me.aap.utils.pref.PreferenceStore.Pref.b("SEYIR_OWN_MAP", true);
		static final me.aap.utils.pref.PreferenceStore.Pref<me.aap.utils.function.BooleanSupplier> MAPS_WARM =
				me.aap.utils.pref.PreferenceStore.Pref.b("SEYIR_MAPS_WARM", true);
		static final me.aap.utils.pref.PreferenceStore.Pref<me.aap.utils.function.BooleanSupplier> RECONNECT =
				me.aap.utils.pref.PreferenceStore.Pref.b("SEYIR_RECONNECT", true);
		static final me.aap.utils.pref.PreferenceStore.Pref<me.aap.utils.function.BooleanSupplier> RESUME =
				me.aap.utils.pref.PreferenceStore.Pref.b("SEYIR_RESUME_LAST", true);
		static final me.aap.utils.pref.PreferenceStore.Pref<me.aap.utils.function.BooleanSupplier> BLANK =
				me.aap.utils.pref.PreferenceStore.Pref.b("SEYIR_DRIVE_BLANK", false);
		static final me.aap.utils.pref.PreferenceStore.Pref<me.aap.utils.function.IntSupplier> BLANK_SPEED =
				me.aap.utils.pref.PreferenceStore.Pref.i("SEYIR_DRIVE_BLANK_SPEED", 10);
		static final me.aap.utils.pref.PreferenceStore.Pref<me.aap.utils.function.BooleanSupplier> DATA_SAVER =
				me.aap.utils.pref.PreferenceStore.Pref.b("SEYIR_DATA_SAVER", true);
		static final me.aap.utils.pref.PreferenceStore.Pref<me.aap.utils.function.Supplier<String>> CHECK_DUMMY =
				me.aap.utils.pref.PreferenceStore.Pref.s("SEYIR_CHECK_RADIOS_DUMMY", "");

		static final me.aap.utils.pref.PreferenceStore.Pref<me.aap.utils.function.Supplier<String>> MIRROR_DUMMY =
				me.aap.utils.pref.PreferenceStore.Pref.s("SEYIR_MIRROR_PERMS_DUMMY", "");

		static MainActivityDelegate act;
		private static boolean ticking, resumed, netReg;

		/**
		 * Telefon uygulamalarını araçta açmak (yansıtma) için izinler. Araçtayken Android bu izin
		 * ekranlarını telefonda açamayabiliyor; telefonda buradan sırayla verilir.
		 */
		static void mirrorPermissions(MainActivityDelegate a) {
			Context ctx = a.getContext();
			String pkg = ctx.getPackageName();
			try {
				if (!android.provider.Settings.canDrawOverlays(ctx)) {
					say(a, "1/4: Seyir Auto'ya \"diğer uygulamaların üzerinde göster\" izni verin, sonra geri dönüp tekrar basın");
					ctx.startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
							android.net.Uri.parse("package:" + pkg)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
					return;
				}
				if (!android.provider.Settings.System.canWrite(ctx)) {
					say(a, "2/4: Seyir Auto'ya \"sistem ayarlarını değiştirme\" izni verin, sonra geri dönüp tekrar basın");
					ctx.startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_WRITE_SETTINGS,
							android.net.Uri.parse("package:" + pkg)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
					return;
				}
				String en = android.provider.Settings.Secure.getString(ctx.getContentResolver(),
						android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
				if ((en == null) || !en.contains(pkg + "/")) {
					say(a, "3/4: Erişilebilirlik > Yüklü uygulamalar > Seyir Auto'yu açın. Gri ve açılmıyorsa "
							+ "önce Uygulama bilgisi > ⋮ > \"Kısıtlanmış ayarlara izin ver\"");
					ctx.startActivity(new Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)
							.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
					return;
				}
				seyirShizukuSetup(a);
			} catch (Throwable ex) {
				say(a, "İzin ekranı açılamadı: " + ex.getMessage());
			}
		}
		private static final String BLANK_TAG = "seyir_drive_blank";

		static void start(MainActivityDelegate a) {
			act = a;
			registerNet(a.getContext());
			if (!ticking) {
				ticking = true;
				VOICE_H.postDelayed(Drive::tick, 2000);
			}
			if (!resumed) {
				resumed = true;
				VOICE_H.postDelayed(Drive::resumeLast, 2500);
			}
		}

		private static boolean bool(me.aap.utils.pref.PreferenceStore.Pref<me.aap.utils.function.BooleanSupplier> p) {
			MainActivityDelegate a = act;
			try {
				return (a == null) ? p.getDefaultValue().getAsBoolean() : a.getPrefs().getBooleanPref(p);
			} catch (Throwable ex) {
				return false;
			}
		}

		private static int num(me.aap.utils.pref.PreferenceStore.Pref<me.aap.utils.function.IntSupplier> p) {
			MainActivityDelegate a = act;
			try {
				return (a == null) ? p.getDefaultValue().getAsInt() : a.getPrefs().getIntPref(p);
			} catch (Throwable ex) {
				return 0;
			}
		}

		private static void tick() {
			try {
				reconnectTick();
				blankTick();
				dataSaverTick();
				Park.tick();
			} catch (Throwable ignore) {
			}
			VOICE_H.postDelayed(Drive::tick, 2000);
		}

		private static boolean isWeb(Object eng) {
			return (eng != null) && eng.getClass().getName().contains(".addon.web.");
		}

		// ---------------- 1) İnternet kopunca yeniden bağlanma ----------------

		static volatile PlayableItem want;
		private static PlayableItem lastRadio;
		private static int tries;
		private static long nextTry, bufferingSince, lostAt;
		private static boolean offlineTold;

		/** Kullanıcı duraklattı / durdurdu: yeniden bağlanmaya çalışma. */
		static void userStopped() {
			want = null;
			tries = 0;
		}

		/** Fermata yayını hata yüzünden kapattı (kullanıcı değil). */
		public static void engineFailed(PlayableItem i) {
			if ((i == null) || !i.isStream()) return;
			// Yalnızca daha önce çalmış (bağlantısı kopan) yayın yeniden denenir; hiç açılmayan bozuk
			// yayın için uğraşılmaz
			if (!i.equals(want)) want = null;
		}

		private static void reconnectTick() {
			MainActivityDelegate a = act;
			if (a == null) return;
			var cb = a.getMediaSessionCallback();
			if (cb == null) return;
			PlayableItem cur = cb.getCurrentItem();
			int st = cb.getPlaybackState().getState();
			long now = SystemClock.uptimeMillis();
			if ((cur != null) && cur.isStream() && !isWeb(cb.getEngine())) {
				if (isRadioItem(cur)) lastRadio = cur;
				if (st == android.support.v4.media.session.PlaybackStateCompat.STATE_PLAYING) {
					want = cur;
					tries = 0;
					offlineTold = false;
					bufferingSince = 0;
					return;
				}
			}
			PlayableItem w = want;
			if ((w == null) || !bool(RECONNECT)) return;
			if (st == android.support.v4.media.session.PlaybackStateCompat.STATE_PAUSED) return;
			if ((st == android.support.v4.media.session.PlaybackStateCompat.STATE_BUFFERING)
					|| (st == android.support.v4.media.session.PlaybackStateCompat.STATE_CONNECTING)) {
				if (bufferingSince == 0) bufferingSince = now;
				if (now - bufferingSince < 20000) return; // 20 sn'den uzun bekliyorsa yeniden dene
			} else {
				bufferingSince = 0;
			}
			if (!online(a.getContext())) {
				if (!offlineTold) {
					offlineTold = true;
					say(a, "İnternet yok: bağlantı gelince yayın kendiliğinden devam edecek");
				}
				return;
			}
			if (now < nextTry) return;
			if (++tries > 10) {
				want = null;
				say(a, "Yayın açılamadı: " + Extra.cleanName(w.getName()));
				return;
			}
			nextTry = now + Math.min(30000, 3000L * tries);
			bufferingSince = 0;
			if ((tries == 1) || (tries % 3 == 0)) say(a, "Yeniden bağlanıyor: " + Extra.cleanName(w.getName()));
			try {
				a.getMediaServiceBinder().playItem(w);
			} catch (Throwable ignore) {
			}
		}

		static boolean online(Context ctx) {
			try {
				var cm = (android.net.ConnectivityManager) ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
				var n = cm.getActiveNetwork();
				var c = (n == null) ? null : cm.getNetworkCapabilities(n);
				return (c != null) && c.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET);
			} catch (Throwable ex) {
				return true;
			}
		}

		static boolean metered(Context ctx) {
			try {
				var cm = (android.net.ConnectivityManager) ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
				return cm.isActiveNetworkMetered();
			} catch (Throwable ex) {
				return false;
			}
		}

		private static void registerNet(Context ctx) {
			if (netReg) return;
			try {
				var cm = (android.net.ConnectivityManager) ctx.getApplicationContext()
						.getSystemService(Context.CONNECTIVITY_SERVICE);
				cm.registerDefaultNetworkCallback(new android.net.ConnectivityManager.NetworkCallback() {
					@Override
					public void onLost(@NonNull android.net.Network network) {
						lostAt = SystemClock.uptimeMillis();
					}

					@Override
					public void onAvailable(@NonNull android.net.Network network) {
						long lost = lostAt;
						lostAt = 0;
						if ((lost == 0) || !bool(RECONNECT)) return;
						// İnternet geri geldi (ör. tünel çıkışı): yayın takıldıysa yeniden başlat
						VOICE_H.postDelayed(() -> {
							MainActivityDelegate a = act;
							PlayableItem w = want;
							if ((a == null) || (w == null)) return;
							var cb = a.getMediaSessionCallback();
							if ((cb == null) || (cb.getPlaybackState().getState()
									== android.support.v4.media.session.PlaybackStateCompat.STATE_PAUSED)) return;
							if (!w.equals(cb.getCurrentItem()) && (cb.getCurrentItem() != null)) return;
							tries = 0;
							nextTry = 0;
							say(a, "İnternet geldi: " + Extra.cleanName(w.getName()) + " yeniden bağlanıyor");
							try {
								a.getMediaServiceBinder().playItem(w);
							} catch (Throwable ignore) {
							}
						}, 1500);
					}
				});
				netReg = true;
			} catch (Throwable ignore) {
			}
		}

		// ---------------- 2) Kaldığın yerden başla ----------------

		private static void resumeLast() {
			MainActivityDelegate a = act;
			if ((a == null) || !bool(RESUME)) return;
			try {
				var cb = a.getMediaSessionCallback();
				if ((cb == null) || cb.isPlaying() || (cb.getCurrentItem() != null)) return;
				var sp = a.getContext().getSharedPreferences("seyir_extra", Context.MODE_PRIVATE);
				if ("ytm".equals(sp.getString("last_src", "")) && !sp.getString("ytm_v", "").isEmpty()
						&& a.isCarActivity()) {
					// En son YouTube Müzik dinleniyordu: o şarkıdan devam
					String t = sp.getString("ytm_t", "");
					say(a, "Kaldığın yerden: " + (t.isEmpty() ? "YouTube Müzik" : t));
					YtmDrive.resume(a, sp.getString("ytm_v", ""), sp.getString("ytm_l", ""));
					VOICE_H.postDelayed(() -> {
						if (YtmDrive.sPlaying) Dock.home(a);
					}, 8000);
					return;
				}
				var l = Extra.recents(a.getContext());
				if (l.isEmpty()) return;
				say(a, "Kaldığın yerden: " + l.get(0)[1]);
				Extra.playRecent(a, l.get(0));
				// Ana sayfaya geri dön: yayın küçük ekranda devam etsin
				VOICE_H.postDelayed(() -> {
					if (a.getActiveFragment() != null && !(a.getActiveFragment() instanceof HomeFragment)
							&& a.getMediaSessionCallback().isPlaying()) Dock.home(a);
				}, 4000);
			} catch (Throwable ignore) {
			}
		}

		// ---------------- 3) Sürüşte sadece ses ----------------

		private static boolean blankOn;
		private static long slowSince;

		private static void blankTick() {
			MainActivityDelegate a = act;
			if (a == null) return;
			boolean want = false;
			if (bool(BLANK)) {
				int lim = Math.max(1, num(BLANK_SPEED));
				float sp = Extra.speedKmh;
				long now = SystemClock.uptimeMillis();
				if (sp >= lim) {
					slowSince = 0;
					want = videoPlaying(a);
				} else if (blankOn) {
					// Durunca hemen değil, 3 saniye yavaş kalınca görüntü geri gelsin (ışıkta titremesin)
					if (slowSince == 0) slowSince = now;
					want = (now - slowSince < 3000) && videoPlaying(a);
				}
			}
			if (want != blankOn) {
				blankOn = want;
				if (want) say(a, "Sürüşte görüntü kapalı, ses devam ediyor");
			}
			applyBlank(a, blankOn);
		}

		private static boolean videoPlaying(MainActivityDelegate a) {
			var cb = a.getMediaSessionCallback();
			if (cb == null) return false;
			if (isWeb(cb.getEngine())) return cb.getEngine().getClass().getSimpleName().contains("Youtube");
			PlayableItem p = cb.getCurrentItem();
			return (p != null) && p.isVideo() && !isRadioItem(p);
		}

		private static void applyBlank(MainActivityDelegate a, boolean on) {
			try {
				var b = a.getBody();
				VideoView vv = (b == null) ? null : b.getVideoView();
				if (vv != null) {
					View sv = vv.getVideoSurface();
					blankIn(vv, (sv == null) ? 0 : vv.indexOfChild(sv) + 1, on);
				}
				View yw = findYoutubeWeb(a);
				if ((yw != null) && (yw.getParent() instanceof ViewGroup g)) blankIn(g, g.indexOfChild(yw) + 1, on);
				if ((a.getActiveFragment() instanceof HomeFragment h) && (h.videoSlot != null)) {
					blankIn(h.videoSlot, Math.min(1, h.videoSlot.getChildCount()), on && (h.videoSlot.getChildCount() > 0));
				}
			} catch (Throwable ignore) {
			}
		}

		private static void blankIn(ViewGroup g, int index, boolean on) {
			View ov = g.findViewWithTag(BLANK_TAG);
			if (!on) {
				if (ov != null) g.removeView(ov);
				return;
			}
			if ((ov != null) && (ov.getParent() == g)) return;
			Context ctx = g.getContext();
			TextView t = new TextView(ctx);
			t.setTag(BLANK_TAG);
			t.setBackgroundColor(0xFF050506);
			t.setTextColor(0xFFB8B8BE);
			t.setGravity(Gravity.CENTER);
			t.setTextSize(15);
			t.setText("Sürüş sırasında görüntü kapalı\nSes devam ediyor");
			t.setClickable(false);
			t.setFocusable(false);
			g.addView(t, Math.max(0, Math.min(index, g.getChildCount())),
					new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
							ViewGroup.LayoutParams.MATCH_PARENT));
		}

		// ---------------- 5) İnternet tasarrufu ----------------

		/** Mobil veride (kotalı bağlantı) ve ayar açıksa true. ExoPlayer ve YouTube çağırır. */
		static boolean dataSaver() {
			MainActivityDelegate a = act;
			Context ctx = (a != null) ? a.getContext() : null;
			if (ctx == null) {
				try {
					ctx = me.aap.utils.app.App.get();
				} catch (Throwable ignore) {
				}
			}
			return (ctx != null) && bool(DATA_SAVER) && metered(ctx);
		}

		private static long ytQualityAt;

		private static void dataSaverTick() {
			MainActivityDelegate a = act;
			boolean ds = dataSaver();
			// ExoPlayer (ayrı modül) buradan okur
			System.setProperty("seyir.datasaver", ds ? "1" : "0");
			if ((a == null) || !ds) return;
			long now = SystemClock.uptimeMillis();
			if (now - ytQualityAt < 8000) return;
			ytQualityAt = now;
			View w = findYoutubeWeb(a);
			if (w instanceof android.webkit.WebView wv) {
				wv.evaluateJavascript("(function(){var p=document.getElementById('movie_player');" +
						"try{if(p&&p.setPlaybackQualityRange)p.setPlaybackQualityRange('medium','medium');" +
						"if(p&&p.setPlaybackQuality)p.setPlaybackQuality('medium');}catch(e){}})();", null);
			}
		}

		// ---------------- 4) Çalışmayan radyoları bul ----------------

		private static volatile boolean checking;

		static void checkRadios(MainActivityDelegate a) {
			if (checking) {
				say(a, "Kontrol zaten sürüyor");
				return;
			}
			PlayableItem base = lastRadio;
			var cb = a.getMediaSessionCallback();
			if ((cb != null) && isRadioItem(cb.getCurrentItem())) base = cb.getCurrentItem();
			if ((base == null) || (base.getParent() == null)) {
				say(a, "Önce radyo listesinden bir radyo açın, sonra tekrar deneyin");
				return;
			}
			var parent = base.getParent();
			checking = true;
			say(a, "Radyolar kontrol ediliyor: " + Extra.cleanName(parent.getName()) + " (birkaç dakika sürebilir)");
			parent.getPlayableChildren(false).main().onCompletion((list, err) -> {
				if ((list == null) || list.isEmpty()) {
					checking = false;
					say(a, "Listede radyo bulunamadı");
					return;
				}
				java.util.List<PlayableItem> items = new java.util.ArrayList<>(list);
				new Thread(() -> runCheck(a, parent.getName(), items), "SeyirRadioCheck").start();
			});
		}

		private static void runCheck(MainActivityDelegate a, String listName, java.util.List<PlayableItem> items) {
			int n = items.size();
			boolean[] ok = new boolean[n];
			String[] urls = new String[n];
			for (int i = 0; i < n; i++) {
				try {
					android.net.Uri u = items.get(i).getLocation();
					urls[i] = (u == null) ? null : u.toString();
				} catch (Throwable ignore) {
				}
			}
			var pool = java.util.concurrent.Executors.newFixedThreadPool(12);
			var done = new java.util.concurrent.atomic.AtomicInteger();
			for (int i = 0; i < n; i++) {
				final int k = i;
				pool.execute(() -> {
					ok[k] = (urls[k] != null) && streamAlive(urls[k]);
					int d = done.incrementAndGet();
					if (d % 100 == 0) VOICE_H.post(() -> say(a, "Radyo kontrolü: " + d + " / " + n));
				});
			}
			pool.shutdown();
			try {
				pool.awaitTermination(15, java.util.concurrent.TimeUnit.MINUTES);
			} catch (InterruptedException ignore) {
			}
			VOICE_H.post(() -> {
				checking = false;
				showCheckResult(a, listName, items, urls, ok);
			});
		}

		static boolean streamAlive(String url) {
			if (!url.startsWith("http")) return true; // yerel dosya vb.
			java.net.HttpURLConnection c = null;
			try {
				c = (java.net.HttpURLConnection) new java.net.URL(url).openConnection();
				c.setConnectTimeout(6000);
				c.setReadTimeout(7000);
				c.setInstanceFollowRedirects(true);
				c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) Seyir");
				c.setRequestProperty("Icy-MetaData", "0");
				int code = c.getResponseCode();
				if ((code < 200) || (code >= 400)) return false;
				String ct = String.valueOf(c.getContentType()).toLowerCase(java.util.Locale.ROOT);
				// Kapanmış yayınlar çoğu zaman ses yerine bir web sayfası / hata metni döndürür
				if (ct.contains("text/html") || ct.contains("application/json") || ct.contains("text/xml"))
					return false;
				String lu = url.toLowerCase(java.util.Locale.ROOT);
				boolean list = lu.contains(".m3u") || lu.contains(".pls") || ct.contains("mpegurl")
						|| ct.contains("scpls") || ct.contains("text/plain");
				try (var in = c.getInputStream()) {
					byte[] buf = new byte[8192];
					int total = 0;
					long until = SystemClock.uptimeMillis() + 7000;
					// Ses akışı: gerçekten veri gelmeli (en az 8 KB). Liste: içinde yayın satırı olmalı.
					while ((total < buf.length) && (SystemClock.uptimeMillis() < until)) {
						int r = in.read(buf, total, buf.length - total);
						if (r < 0) break;
						total += r;
						if (list && (total > 0)) {
							String head = new String(buf, 0, total, java.nio.charset.StandardCharsets.ISO_8859_1);
							if (head.contains("#EXT") || head.contains("http") || head.contains("File1=")) return true;
							if (total > 2048) return false;
						}
					}
					if (list) return false;
					if (total < 4096) return false;
					String head = new String(buf, 0, Math.min(total, 256), java.nio.charset.StandardCharsets.ISO_8859_1)
							.toLowerCase(java.util.Locale.ROOT);
					return !(head.contains("<html") || head.contains("<!doctype"));
				}
			} catch (Throwable ex) {
				String m = String.valueOf(ex.getMessage());
				return m.contains("ICY"); // eski Shoutcast sunucuları "ICY 200 OK" der: çalışıyor
			} finally {
				if (c != null) c.disconnect();
			}
		}

		private static void showCheckResult(MainActivityDelegate a, String listName, java.util.List<PlayableItem> items,
																				String[] urls, boolean[] ok) {
			StringBuilder dead = new StringBuilder();
			int bad = 0;
			for (int i = 0; i < ok.length; i++) {
				if (ok[i]) continue;
				bad++;
				if (bad <= 300) dead.append("• ").append(Extra.cleanName(items.get(i).getName())).append('\n');
			}
			if (bad == 0) {
				say(a, "Hepsi çalışıyor: " + ok.length + " radyo");
				return;
			}
			int good = ok.length - bad;
			final int badF = bad;
			try {
				new android.app.AlertDialog.Builder(a.getContext())
						.setTitle(bad + " radyo çalışmıyor (" + good + " çalışıyor)")
						.setMessage(dead.toString())
						.setPositiveButton("Çalışanlarla yeni liste kaydet", (d, w) ->
								saveM3u(a, listName, items, urls, ok, badF))
						.setNegativeButton("Kapat", null)
						.show();
			} catch (Throwable ex) {
				say(a, bad + " radyo çalışmıyor, " + good + " çalışıyor");
			}
		}

		private static void saveM3u(MainActivityDelegate a, String listName, java.util.List<PlayableItem> items,
																String[] urls, boolean[] ok, int bad) {
			StringBuilder b = new StringBuilder("#EXTM3U\n");
			for (int i = 0; i < ok.length; i++) {
				if (!ok[i] || (urls[i] == null)) continue;
				b.append("#EXTINF:-1,").append(Extra.cleanName(items.get(i).getName())).append('\n')
						.append(urls[i]).append('\n');
			}
			String file = "Seyir-" + Extra.cleanName(listName).replaceAll("[^A-Za-z0-9ÇĞİÖŞÜçğıöşü _-]", "")
					+ "-calisanlar.m3u";
			try {
				var cr = a.getContext().getContentResolver();
				var v = new android.content.ContentValues();
				v.put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, file);
				v.put(android.provider.MediaStore.MediaColumns.MIME_TYPE, "audio/x-mpegurl");
				v.put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, "Download/Seyir");
				android.net.Uri u = cr.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
				if (u == null) throw new java.io.IOException("kaydedilemedi");
				try (var out = cr.openOutputStream(u)) {
					if (out == null) throw new java.io.IOException("kaydedilemedi");
					out.write(b.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
				}
				say(a, "Kaydedildi: İndirilenler/Seyir/" + file + " — Klasörlere ekleyip kullanabilirsiniz");
			} catch (Throwable ex) {
				say(a, "Liste kaydedilemedi: " + ex.getMessage());
			}
		}
	}

	/** Tuş atamaları listesinde tuşların Türkçe adı. */
	public static String seyirKeyName(String k) {
		switch (k) {
			case "MEDIA_STOP": return "Durdur tuşu";
			case "MEDIA_PLAY": return "Oynat tuşu";
			case "MEDIA_PAUSE": return "Duraklat tuşu";
			case "MEDIA_PLAY_PAUSE": return "Oynat / Duraklat tuşu";
			case "MEDIA_PREVIOUS": return "Önceki tuşu";
			case "MEDIA_NEXT": return "Sonraki tuşu";
			case "MEDIA_REWIND": return "Geri sar tuşu";
			case "MEDIA_FAST_FORWARD": return "İleri sar tuşu";
			case "VOLUME_UP": return "Ses açma tuşu";
			case "VOLUME_DOWN": return "Ses kısma tuşu";
			case "HEADSETHOOK": return "Kulaklık / direksiyon tuşu";
			case "SEARCH": return "Arama tuşu";
			case "BACK": return "Geri tuşu";
			case "ESCAPE": return "Esc tuşu";
			case "DEL": return "Sil tuşu";
			case "MENU": return "Menü tuşu";
			default: return (k.length() == 1) ? "Klavye " + k + " tuşu" : k.replace('_', ' ');
		}
	}

	// ---------------- Benzinlik ve park yeri ----------------

	private void openFuel(MainActivityDelegate a) {
		openFuelStatic(a);
	}

	/** En yakın benzin istasyonları: Haritalar'da bulunduğun yerin çevresi. */
	static void openFuelStatic(MainActivityDelegate a) {
		if (SeyirMap.enabled(a)) { // Seyir Harita: yakındaki benzinlikler listesi
			SeyirMap.show(a, null);
			SeyirMap.whenReady("window.seyirNearby&&seyirNearby('Benzinlik')");
			say(a, "En yakın benzin istasyonları");
			return;
		}
		double[] l = Park.here(a.getContext());
		String u = "https://www.google.com/maps/search/benzin+istasyonu";
		if (l != null) u += "/@" + l[0] + "," + l[1] + ",14z";
		openWebStatic(a, u);
		say(a, "En yakın benzin istasyonları");
	}

	/** Park yeri: araçtan inince son durduğun yer kendiliğinden kaydedilir; elle de kaydedilir. */
	static final class Park {
		private static long lastSave;
		private static int still;

		static double[] here(Context ctx) {
			if (!Double.isNaN(Extra.lat)) return new double[]{Extra.lat, Extra.lon};
			try {
				LocationManager lm = (LocationManager) ctx.getApplicationContext()
						.getSystemService(Context.LOCATION_SERVICE);
				Location best = null;
				for (String p : new String[]{LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER,
						LocationManager.PASSIVE_PROVIDER}) {
					try {
						Location k = lm.getLastKnownLocation(p);
						if ((k != null) && ((best == null) || (k.getTime() > best.getTime()))) best = k;
					} catch (Exception ignore) {
					}
				}
				if (best != null) return new double[]{best.getLatitude(), best.getLongitude()};
			} catch (Throwable ignore) {
			}
			return null;
		}

		/** Araç bağlıyken durunca (hız 3 km/s altı, 6 sn) konumu park yeri olarak sakla. */
		static void tick() {
			MainActivityDelegate a = Drive.act;
			if ((a == null) || !a.isCarActivity() || Double.isNaN(Extra.lat)) return;
			if (Extra.speedKmh >= 3) {
				still = 0;
				return;
			}
			if (++still < 3) return;
			long now = System.currentTimeMillis();
			if (now - lastSave < 20000) return;
			lastSave = now;
			save(a.getContext(), false);
		}

		static void save(Context ctx, boolean manual) {
			double[] l = here(ctx);
			if (l == null) {
				if (manual) toast(ctx, "Konum bulunamadı, GPS açık mı?");
				return;
			}
			homePrefs(ctx).edit().putString("park_lat", String.valueOf(l[0]))
					.putString("park_lon", String.valueOf(l[1]))
					.putLong("park_time", System.currentTimeMillis()).apply();
			if (manual) toast(ctx, "Park yeri kaydedildi");
		}

		static double[] saved(Context ctx) {
			SharedPreferences p = homePrefs(ctx);
			try {
				String la = p.getString("park_lat", null), lo = p.getString("park_lon", null);
				if ((la == null) || (lo == null)) return null;
				return new double[]{Double.parseDouble(la), Double.parseDouble(lo)};
			} catch (Exception ex) {
				return null;
			}
		}

		private static String when(Context ctx) {
			long t = homePrefs(ctx).getLong("park_time", 0);
			if (t == 0) return "";
			long m = (System.currentTimeMillis() - t) / 60000;
			if (m < 1) return "az önce";
			if (m < 60) return m + " dk önce";
			if (m < 1440) return (m / 60) + " saat önce";
			return (m / 1440) + " gün önce";
		}

		/** Kayıtlı park yerine yürüyerek yol tarifi. */
		static void go(MainActivityDelegate a) {
			Context ctx = a.getContext();
			double[] l = saved(ctx);
			if (l == null) {
				say(a, "Kayıtlı park yeri yok. Araçtan inince kendiliğinden kaydedilir");
				return;
			}
			String ll = l[0] + "," + l[1];
			if (!a.isCarActivity()) {
				try {
					Intent i = new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("google.navigation:q=" + ll + "&mode=w"))
							.setPackage("com.google.android.apps.maps").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
					ctx.startActivity(i);
					say(a, "Arabana yol tarifi (" + when(ctx) + " park edildi)");
					return;
				} catch (Throwable ignore) {
				}
			}
			openWebStatic(a, "https://www.google.com/maps/dir/?api=1&travelmode="
					+ (a.isCarActivity() ? "driving" : "walking") + "&destination=" + ll);
			say(a, "Arabana yol tarifi (" + when(ctx) + " park edildi)");
		}

		static void show(MainActivityDelegate a) {
			Context ctx = a.getContext();
			double[] l = saved(ctx);
			String msg = (l == null) ? "Henüz park yeri kayıtlı değil. Araç bağlıyken durduğunuz yer "
					+ "kendiliğinden kaydedilir." : "Park yeri " + when(ctx) + " kaydedildi.";
			try {
				android.app.AlertDialog.Builder b = new android.app.AlertDialog.Builder(ctx)
						.setTitle("Arabam nerede").setMessage(msg)
						.setNeutralButton("Burayı kaydet", (d, w) -> save(ctx, true))
						.setNegativeButton("Kapat", null);
				if (l != null) b.setPositiveButton("Yol tarifi", (d, w) -> go(a));
				b.show();
			} catch (Throwable ex) {
				if (l != null) go(a);
				else save(ctx, true);
			}
		}

		private static void toast(Context ctx, String m) {
			try {
				Toast.makeText(ctx.getApplicationContext(), m, Toast.LENGTH_SHORT).show();
			} catch (Throwable ignore) {
			}
		}
	}

	// ---------------- Shizuku: telefon uygulamaları için kalıcı izin ----------------

	/** Shizuku çalışıyor ve Seyir'e izin verilmiş mi. */
	public static boolean seyirShizukuReady() {
		try {
			return rikka.shizuku.Shizuku.pingBinder() && (rikka.shizuku.Shizuku.checkSelfPermission()
					== android.content.pm.PackageManager.PERMISSION_GRANTED);
		} catch (Throwable ex) {
			return false;
		}
	}

	/** Shizuku üzerinden kabuk komutu (ADB yetkisiyle). Arka planda çağrılmalı. */
	public static boolean seyirShell(String cmd) {
		try {
			java.lang.reflect.Method m = rikka.shizuku.Shizuku.class.getDeclaredMethod("newProcess",
					String[].class, String[].class, String.class);
			m.setAccessible(true);
			Process pr = (Process) m.invoke(null, new String[]{"sh", "-c", cmd}, null, null);
			return pr.waitFor() == 0;
		} catch (Throwable ex) {
			android.util.Log.e("Seyir", "Shizuku komutu başarısız: " + cmd, ex);
			return false;
		}
	}

	static String ytTime(double sec) {
		long t = Math.max(0, Math.round(sec));
		long h = t / 3600, m = (t % 3600) / 60, ss = t % 60;
		return h > 0 ? String.format(java.util.Locale.US, "%d:%02d:%02d", h, m, ss)
				: String.format(java.util.Locale.US, "%d:%02d", m, ss);
	}

	/** Shizuku komutunun çıktısı (arka planda çağrılmalı). */
	static String seyirShellOut(String cmd) {
		try {
			java.lang.reflect.Method m = rikka.shizuku.Shizuku.class.getDeclaredMethod("newProcess",
					String[].class, String[].class, String.class);
			m.setAccessible(true);
			Process pr = (Process) m.invoke(null, new String[]{"sh", "-c", cmd}, null, null);
			var out = new java.io.ByteArrayOutputStream();
			byte[] buf = new byte[4096];
			try (var in = pr.getInputStream()) {
				for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
			}
			pr.waitFor();
			return out.toString();
		} catch (Throwable ex) {
			return "";
		}
	}

	/** Telefonda şu an önde olan uygulamanın paketi (Shizuku ile). */
	static String seyirTopPkg() {
		String o = seyirShellOut("dumpsys activity activities | grep -m1 -E 'topResumedActivity|mResumedActivity'");
		var mt = java.util.regex.Pattern.compile(" u\\d+ ([\\w.]+)/").matcher(o);
		return mt.find() ? mt.group(1) : null;
	}

	/** Ekran paylaşımı sorusu bir daha sorulmasın (adb appops ile aynı). */
	public static void seyirShizukuGrant(Context ctx, Runnable done) {
		String pkg = ctx.getPackageName();
		new Thread(() -> {
			boolean ok = seyirShell("appops set " + pkg + " PROJECT_MEDIA allow");
			seyirShell("appops set " + pkg + " SYSTEM_ALERT_WINDOW allow");
			seyirShell("appops set " + pkg + " WRITE_SETTINGS allow");
			seyirShell("cmd deviceidle whitelist +" + pkg);
			shizukuOk = ok;
			if (done != null) VOICE_H.post(done);
		}, "SeyirShizuku").start();
	}

	static boolean shizukuOk;
	private static boolean shizukuListen;

	/** Ayarlardaki izin yardımcısının son adımı. */
	static void seyirShizukuSetup(MainActivityDelegate a) {
		Context ctx = a.getContext();
		try {
			if (!rikka.shizuku.Shizuku.pingBinder()) {
				say(a, "Her seferinde soru sormaması için: Shizuku uygulamasını kurup "
						+ "\"Kablosuz hata ayıklama ile başlat\" deyin, sonra buraya tekrar basın");
				try {
					Intent i = ctx.getPackageManager().getLaunchIntentForPackage("moe.shizuku.privileged.api");
					if (i == null) i = new Intent(Intent.ACTION_VIEW,
							android.net.Uri.parse("https://play.google.com/store/apps/details?id=moe.shizuku.privileged.api"));
					ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
				} catch (Throwable ignore) {
				}
				return;
			}
			Runnable grant = () -> seyirShizukuGrant(ctx, () -> say(a, shizukuOk
					? "Tamam: kalıcı izin verildi. Araçta Uygulamalar artık soru sormadan açılır"
					: "Shizuku izni verilemedi, Shizuku'yu yeniden başlatıp tekrar deneyin"));
			if (rikka.shizuku.Shizuku.checkSelfPermission()
					== android.content.pm.PackageManager.PERMISSION_GRANTED) {
				grant.run();
				return;
			}
			if (!shizukuListen) {
				shizukuListen = true;
				rikka.shizuku.Shizuku.addRequestPermissionResultListener((code, res) -> {
					if ((code == 7302) && (res == android.content.pm.PackageManager.PERMISSION_GRANTED))
						seyirShizukuGrant(ctx, () -> say(a, shizukuOk
								? "Tamam: kalıcı izin verildi. Araçta Uygulamalar artık soru sormadan açılır"
								: "Shizuku izni verilemedi"));
				});
			}
			say(a, "Shizuku soracak: \"Her zaman izin ver\" deyin");
			rikka.shizuku.Shizuku.requestPermission(7302);
		} catch (Throwable ex) {
			say(a, "Shizuku kullanılamadı: " + ex.getMessage());
		}
	}

	// ---------------- 6) Tuş kısayolları (Fermata "Tuş atamaları" listesinden seçilir) ----------------

	public static void seyirKeyHome(MainActivityDelegate a) {
		Dock.home(a);
	}

	public static void seyirKeyTv(MainActivityDelegate a) {
		Dock.home(a);
		VOICE_H.postDelayed(() -> openAddonStatic(a, "tv"), 150);
	}

	public static void seyirKeyRadio(MainActivityDelegate a) {
		Dock.home(a);
		VOICE_H.postDelayed(() -> a.showFragment(R.id.folders_fragment), 150);
	}

	public static void seyirKeyLast(MainActivityDelegate a) {
		var l = Extra.recents(a.getContext());
		if (l.size() < 2) {
			say(a, "Önceki kanal yok");
			return;
		}
		say(a, "Önceki: " + l.get(1)[1]);
		Extra.playRecent(a, l.get(1));
	}

	public static void seyirKeyClose(MainActivityDelegate a) {
		try {
			View w = findYoutubeWeb(a);
			ytKeep(w, 0);
			if (w instanceof android.webkit.WebView wv) wv.evaluateJavascript(PAUSE_ALL_JS, null);
			a.getMediaSessionCallback().onStop();
		} catch (Throwable ignore) {
		}
		say(a, "Kapatıldı");
	}

	/** ExoPlayer ve YouTube'un sorduğu: internet tasarrufu açık mı (mobil veride)? */
	public static boolean seyirDataSaver() {
		try {
			return Drive.dataSaver();
		} catch (Throwable ex) {
			return false;
		}
	}

	/** Fermata yayını hata yüzünden kapatırken çağırır: yeniden bağlanma için. */
	public static void seyirEngineFailed(PlayableItem i) {
		try {
			Drive.engineFailed(i);
		} catch (Throwable ignore) {
		}
	}

	static final class Extra {
		static final me.aap.utils.pref.PreferenceStore.Pref<me.aap.utils.function.IntSupplier> SPEED_LIMIT =
				me.aap.utils.pref.PreferenceStore.Pref.i("SEYIR_SPEED_LIMIT", 120);
		static final me.aap.utils.pref.PreferenceStore.Pref<me.aap.utils.function.BooleanSupplier> SPEED_WARN =
				me.aap.utils.pref.PreferenceStore.Pref.b("SEYIR_SPEED_WARN", true);
		static final me.aap.utils.pref.PreferenceStore.Pref<me.aap.utils.function.BooleanSupplier> SPEED_VOL =
				me.aap.utils.pref.PreferenceStore.Pref.b("SEYIR_SPEED_VOL", true);
		static final me.aap.utils.pref.PreferenceStore.Pref<me.aap.utils.function.BooleanSupplier> NIGHT =
				me.aap.utils.pref.PreferenceStore.Pref.b("SEYIR_NIGHT", true);
		static final me.aap.utils.pref.PreferenceStore.Pref<me.aap.utils.function.IntSupplier> NIGHT_BRIGHT =
				me.aap.utils.pref.PreferenceStore.Pref.i("SEYIR_NIGHT_BRIGHT", 25);
		static final me.aap.utils.pref.PreferenceStore.Pref<me.aap.utils.function.BooleanSupplier> SWIPE =
				me.aap.utils.pref.PreferenceStore.Pref.b("SEYIR_SWIPE", true);
		static final me.aap.utils.pref.PreferenceStore.Pref<me.aap.utils.function.Supplier<String>> HOME_ADDR =
				me.aap.utils.pref.PreferenceStore.Pref.s("SEYIR_HOME_ADDR", "");
		static final me.aap.utils.pref.PreferenceStore.Pref<me.aap.utils.function.Supplier<String>> WORK_ADDR =
				me.aap.utils.pref.PreferenceStore.Pref.s("SEYIR_WORK_ADDR", "");

		static MainActivityDelegate act;
		static volatile boolean tvFull;
		static float speedKmh;
		static float altitude = Float.NaN;
		static float bearing = Float.NaN;
		static double lat = Double.NaN, lon = Double.NaN;
		private static Location last;
		static float tripKm;
		/** Toplam GPS sayacı (km): yakıt tüketimi için. */
		static double odoKm;
		static long tripMovingMs;
		private static String tripDay;
		private static long tripSavedAt;
		static String weather = "";
		static String weatherSpeech = "";
		private static long weatherAt;
		private static boolean weatherLoading;
		private static boolean gpsOn;
		private static boolean ticking;
		private static long lastWarn;
		private static int volBase = -1, volStep, volSet = -1;
		private static java.lang.ref.WeakReference<TextView[]> infoViews;

		static void start(MainActivityDelegate a) {
			act = a;
			try {
				Drive.start(a);
			} catch (Throwable ignore) {
			}
			try {
				loadTrip(a.getContext());
				startGps(a.getContext());
				installSwipe(a);
				if (!ticking) {
					ticking = true;
					VOICE_H.post(Extra::tick);
				}
			} catch (Throwable ex) {
				me.aap.utils.log.Log.e(ex, "Seyir extra");
			}
		}

		private static void tick() {
			try {
				applyNight();
				if (act != null) startGps(act.getContext());
				refreshWeather(null);
				updateUi();
			} catch (Throwable ignore) {
			}
			VOICE_H.postDelayed(Extra::tick, 60000);
		}

		private static me.aap.utils.pref.PreferenceStore prefs() {
			MainActivityDelegate a = act;
			return (a == null) ? null : a.getPrefs();
		}

		private static boolean bool(me.aap.utils.pref.PreferenceStore.Pref<me.aap.utils.function.BooleanSupplier> p) {
			var s = prefs();
			return (s != null) && s.getBooleanPref(p);
		}

		private static int num(me.aap.utils.pref.PreferenceStore.Pref<me.aap.utils.function.IntSupplier> p) {
			var s = prefs();
			return (s == null) ? 0 : s.getIntPref(p);
		}

		private static String str(me.aap.utils.pref.PreferenceStore.Pref<me.aap.utils.function.Supplier<String>> p) {
			var s = prefs();
			String v = (s == null) ? null : s.getStringPref(p);
			return (v == null) ? "" : v.trim();
		}

		private static void toast(String msg) {
			MainActivityDelegate a = act;
			if (a != null) say(a, msg);
		}

		private static void speak(String msg) {
			MainActivityDelegate a = act;
			if (a == null) return;
			say(a, msg);
			try {
				SeyirAi.speak(a, msg);
			} catch (Throwable ignore) {
			}
		}

		// ---------------- GPS: hız, pusula, rakım, yolculuk ----------------

		private static final LocationListener GPS = new LocationListener() {
			@Override
			public void onLocationChanged(@NonNull Location l) {
				onLoc(l);
			}

			@Override
			public void onStatusChanged(String provider, int status, Bundle extras) {
			}

			@Override
			public void onProviderEnabled(@NonNull String provider) {
			}

			@Override
			public void onProviderDisabled(@NonNull String provider) {
			}
		};

		static void startGps(Context ctx) {
			if (gpsOn || (ctx == null)) return;
			if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION)
					!= PackageManager.PERMISSION_GRANTED) return;
			try {
				LocationManager lm = (LocationManager) ctx.getApplicationContext()
						.getSystemService(Context.LOCATION_SERVICE);
				if (lm == null) return;
				lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000, 0, GPS,
						android.os.Looper.getMainLooper());
				gpsOn = true;
				for (String p : new String[]{LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER,
						LocationManager.PASSIVE_PROVIDER}) {
					try {
						Location k = lm.getLastKnownLocation(p);
						if ((k != null) && Double.isNaN(lat)) {
							lat = k.getLatitude();
							lon = k.getLongitude();
						}
					} catch (Exception ignore) {
					}
				}
				refreshWeather(null);
			} catch (SecurityException | IllegalArgumentException ignore) {
			}
		}

		private static void onLoc(Location l) {
			float sp = l.hasSpeed() ? l.getSpeed() * 3.6f : 0f;
			speedKmh = sp;
			if (l.hasAltitude()) altitude = (float) l.getAltitude();
			if (l.hasBearing() && (sp > 5)) bearing = l.getBearing();
			boolean firstFix = Double.isNaN(lat);
			lat = l.getLatitude();
			lon = l.getLongitude();

			String day = today();
			if (!day.equals(tripDay)) {
				tripDay = day;
				tripKm = 0;
				tripMovingMs = 0;
			}
			if (last != null) {
				float dist = last.distanceTo(l);
				long dt = l.getTime() - last.getTime();
				if ((sp > 3) && (dist < 500) && (dt > 0) && (dt < 10000)) {
					tripKm += dist / 1000f;
					odoKm += dist / 1000.0;
					tripMovingMs += dt;
				}
			}
			last = l;
			long now = System.currentTimeMillis();
			if (now - tripSavedAt > 30000) saveTrip();

			checkSpeed(sp);
			speedVolume(sp);
			try {
				RoadLimit.onLoc(l, sp);
				Trips.onLoc(sp);
				Notes.onLoc(l, sp);
			} catch (Throwable ignore) {
			}
			if (firstFix) refreshWeather(null);
			updateUi();
		}

		static String today() {
			return new java.text.SimpleDateFormat("yyyyMMdd", TR).format(new java.util.Date());
		}

		private static void loadTrip(Context ctx) {
			if (tripDay != null) return;
			SharedPreferences p = ctx.getSharedPreferences("seyir_extra", Context.MODE_PRIVATE);
			odoKm = Double.longBitsToDouble(p.getLong("odo_km", Double.doubleToRawLongBits(0)));
			tripDay = p.getString("trip_day", today());
			if (!tripDay.equals(today())) {
				tripDay = today();
				return;
			}
			tripKm = p.getFloat("trip_km", 0);
			tripMovingMs = p.getLong("trip_ms", 0);
		}

		private static void saveTrip() {
			MainActivityDelegate a = act;
			if (a == null) return;
			tripSavedAt = System.currentTimeMillis();
			a.getContext().getSharedPreferences("seyir_extra", Context.MODE_PRIVATE).edit()
					.putString("trip_day", tripDay).putFloat("trip_km", tripKm).putLong("trip_ms", tripMovingMs)
					.putLong("odo_km", Double.doubleToRawLongBits(odoKm)).apply();
		}

		static int avgSpeed() {
			return (tripMovingMs < 60000) ? 0 : Math.round(tripKm / (tripMovingMs / 3600000f));
		}

		static String direction() {
			if (Float.isNaN(bearing)) return "";
			String[] d = {"Kuzey", "Kuzeydoğu", "Doğu", "Güneydoğu", "Güney", "Güneybatı", "Batı", "Kuzeybatı"};
			return d[Math.round(((bearing % 360) + 360) % 360 / 45f) % 8];
		}

		static String dirShort() {
			if (Float.isNaN(bearing)) return "";
			String[] d = {"K", "KD", "D", "GD", "G", "GB", "B", "KB"};
			return d[Math.round(((bearing % 360) + 360) % 360 / 45f) % 8];
		}

		static boolean overLimit(float sp) {
			int lim = num(SPEED_LIMIT);
			return (lim > 0) && (sp > lim + 2);
		}

		private static void checkSpeed(float sp) {
			if (!bool(SPEED_WARN) || !overLimit(sp)) return;
			long now = System.currentTimeMillis();
			if (now - lastWarn < 30000) return;
			lastWarn = now;
			speak("Dikkat, hız sınırı " + num(SPEED_LIMIT));
		}

		/** Hızlandıkça ses biraz açılır (40 km/s'de bir kademe), yavaşlayınca eski haline döner. */
		private static void speedVolume(float sp) {
			MainActivityDelegate a = act;
			if ((a == null) || !bool(SPEED_VOL)) {
				volBase = -1;
				volSet = -1;
				volStep = 0;
				return;
			}
			android.media.AudioManager am = (android.media.AudioManager)
					a.getContext().getSystemService(Context.AUDIO_SERVICE);
			if (am == null) return;
			int s = android.media.AudioManager.STREAM_MUSIC;
			int cur = am.getStreamVolume(s);
			if ((volSet >= 0) && (cur != volSet)) volBase = cur - volStep; // sürücü sesi elle değiştirdi
			if (volBase < 0) volBase = cur - volStep;
			if (cur == 0) return; // sessizdeyse dokunma
			int step = Math.min(3, (int) (sp / 40));
			if ((step > volStep) && (sp < step * 40 + 5)) return;     // sınırda gidip gelmesin
			if ((step < volStep) && (sp > (step + 1) * 40 - 5)) return;
			if (step == volStep) return;
			int target = Math.max(1, Math.min(am.getStreamMaxVolume(s), volBase + step));
			volStep = step;
			if (target != cur) am.setStreamVolume(s, target, 0);
			volSet = target;
		}

		// ---------------- Gece modu ----------------

		static boolean isNight() {
			int h = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
			return (h >= 19) || (h < 7);
		}

		static void applyNight() {
			MainActivityDelegate a = act;
			if ((a == null) || !(a.getAppActivity() instanceof android.app.Activity ac)) return;
			boolean on = bool(NIGHT) && isNight();
			float want = on ? Math.max(0.03f, Math.min(1f, num(NIGHT_BRIGHT) / 100f))
					: android.view.WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE;
			var lp = ac.getWindow().getAttributes();
			if (lp.screenBrightness != want) {
				lp.screenBrightness = want;
				ac.getWindow().setAttributes(lp);
			}
		}

		// ---------------- Kaydırarak kanal değiştirme ----------------

		private static float downX, downY;
		private static long downT;
		private static boolean multi;

		private static void installSwipe(MainActivityDelegate a) {
			if (!(a.getAppActivity() instanceof android.app.Activity ac)) return;
			android.view.Window w = ac.getWindow();
			android.view.Window.Callback orig = w.getCallback();
			if ((orig == null) || java.lang.reflect.Proxy.isProxyClass(orig.getClass())) return;
			Object p = java.lang.reflect.Proxy.newProxyInstance(android.view.Window.Callback.class.getClassLoader(),
					new Class<?>[]{android.view.Window.Callback.class}, (o, m, args) -> {
						if ("dispatchTouchEvent".equals(m.getName()) && (args != null) && (args.length == 1)
								&& (args[0] instanceof MotionEvent e)) {
							try {
								onTouch(e);
							} catch (Throwable ignore) {
							}
						}
						try {
							return m.invoke(orig, args);
						} catch (java.lang.reflect.InvocationTargetException ex) {
							throw ex.getCause();
						}
					});
			w.setCallback((android.view.Window.Callback) p);
		}

		private static void onTouch(MotionEvent e) {
			switch (e.getActionMasked()) {
				case MotionEvent.ACTION_DOWN -> {
					downX = e.getRawX();
					downY = e.getRawY();
					downT = SystemClock.uptimeMillis();
					multi = false;
				}
				case MotionEvent.ACTION_POINTER_DOWN -> multi = true;
				case MotionEvent.ACTION_UP -> {
					MainActivityDelegate a = act;
					if (multi || !tvFull || (a == null) || !bool(SWIPE)) return;
					float d = a.getContext().getResources().getDisplayMetrics().density;
					float dx = e.getRawX() - downX, dy = e.getRawY() - downY;
					long dt = SystemClock.uptimeMillis() - downT;
					if ((Math.abs(dx) < 110 * d) || (Math.abs(dx) < 2 * Math.abs(dy)) || (dt > 800)) return;
					var cb = a.getMediaSessionCallback();
					if (cb == null) return;
					if (dx < 0) cb.onSkipToNext();
					else cb.onSkipToPrevious();
				}
				default -> {
				}
			}
		}

		// ---------------- Son açılanlar ----------------

		private static PlayableItem lastTracked;

		static void track(MainActivityDelegate a) {
			PlayableItem cur = a.getCurrentPlayable();
			if ((cur == null) || (cur == lastTracked)) return;
			lastTracked = cur;
			if (!cur.isStream()) return;
			String name = cleanName(cur.getName());
			if (name.isEmpty()) return;
			String type = isRadioItem(cur) ? "radio" : "tv";
			SharedPreferences p = a.getContext().getSharedPreferences("seyir_extra", Context.MODE_PRIVATE);
			seyirFermataPlayAt = SystemClock.uptimeMillis();
			p.edit().putString("last_src", "fermata").apply();
			java.util.List<String[]> l = recents(a.getContext());
			java.util.Iterator<String[]> it = l.iterator();
			while (it.hasNext()) if (it.next()[1].equalsIgnoreCase(name)) it.remove();
			l.add(0, new String[]{type, name});
			if ("radio".equals(type)) {
				try {
					RadioFav.played(a, cur, name);
				} catch (Throwable ignore) {
				}
			}
			StringBuilder b = new StringBuilder();
			for (int i = 0; (i < l.size()) && (i < 3); i++) {
				if (b.length() > 0) b.append('\n');
				b.append(l.get(i)[0]).append('\t').append(l.get(i)[1]);
			}
			p.edit().putString("recent", b.toString()).apply();
		}

		static String cleanName(String n) {
			return (n == null) ? "" : n.replaceFirst("^\\d+\\.\\s*", "").trim();
		}

		static java.util.List<String[]> recents(Context ctx) {
			java.util.List<String[]> l = new java.util.ArrayList<>();
			String s = ctx.getSharedPreferences("seyir_extra", Context.MODE_PRIVATE).getString("recent", "");
			for (String line : s.split("\n")) {
				String[] t = line.split("\t", 2);
				if ((t.length == 2) && !t[1].isEmpty()) l.add(t);
			}
			return l;
		}

		static void playRecent(MainActivityDelegate a, String[] r) {
			playIn(a, "tv".equals(r[0]) ? tvFragmentId() : R.id.folders_fragment, r[1]);
		}

		// ---------------- Uyku zamanlayıcı ----------------

		private static Runnable sleepR;
		static long sleepAt;

		static void sleep(MainActivityDelegate a, int min) {
			if (sleepR != null) VOICE_H.removeCallbacks(sleepR);
			sleepR = null;
			sleepAt = 0;
			if (min <= 0) {
				speak("Uyku zamanlayıcı kapatıldı");
				return;
			}
			sleepAt = System.currentTimeMillis() + min * 60000L;
			sleepR = () -> {
				sleepR = null;
				sleepAt = 0;
				var cb = a.getMediaSessionCallback();
				ytKeep(findYoutubeWeb(a), 0);
				if (cb != null) cb.onPause();
				// YouTube Müzik de dursun
				try {
					YtmDrive.extPauseAt = SystemClock.uptimeMillis();
					android.webkit.WebView w = webBrowserView(a);
					if (w != null) w.evaluateJavascript(PAUSE_ALL_JS, null);
				} catch (Throwable ignore) {
				}
				toast("Uyku zamanlayıcı: yayın durduruldu");
			};
			VOICE_H.postDelayed(sleepR, min * 60000L);
			speak(min + " dakika sonra yayın kapanacak");
		}

		static void sleepMenu(MainActivityDelegate a) {
			a.getContextMenu().show(b -> {
				long left = (sleepAt == 0) ? 0 : Math.max(1, (sleepAt - System.currentTimeMillis()) / 60000);
				b.setTitle((sleepAt == 0) ? "Uyku zamanlayıcı" : "Uyku zamanlayıcı (" + left + " dk kaldı)");
				int id = 1;
				for (int m : new int[]{15, 30, 45, 60, 90, 120}) {
					b.addItem(id++, R.drawable.timer, m + " dakika").setHandler(i -> {
						sleep(a, m);
						return true;
					});
				}
				if (sleepAt != 0) b.addItem(id, R.drawable.timer, "Kapat").setHandler(i -> {
					sleep(a, 0);
					return true;
				});
			});
		}

		// ---------------- Radyo kaydı ----------------

		static volatile boolean recOn;

		static boolean canRecord(PlayableItem cur) {
			return (cur != null) && cur.isStream() && isRadioItem(cur);
		}

		static void toggleRecord(MainActivityDelegate a) {
			if (recOn) {
				recOn = false;
				speak("Kayıt durduruldu. Müzik, Seyir klasörüne kaydedildi.");
				return;
			}
			PlayableItem cur = a.getCurrentPlayable();
			if (!canRecord(cur)) {
				speak("Kayıt için önce bir radyo açın");
				return;
			}
			String url = String.valueOf(cur.getLocation());
			if (!url.startsWith("http")) {
				speak("Bu yayın kaydedilemiyor");
				return;
			}
			String name = cleanName(cur.getName()).replaceAll("[^\\p{L}\\p{N} _-]", "").trim();
			if (name.isEmpty()) name = "Radyo";
			String file = name + " " + new java.text.SimpleDateFormat("yyyy-MM-dd HH.mm", TR).format(new java.util.Date());
			Context ctx = a.getContext().getApplicationContext();
			recOn = true;
			speak("Kayıt başladı");
			new Thread(() -> record(ctx, url, file), "SeyirRec").start();
		}

		private static void record(Context ctx, String url, String file) {
			java.net.HttpURLConnection c = null;
			java.io.OutputStream os = null;
			android.net.Uri out = null;
			long start = System.currentTimeMillis(), total = 0;
			try {
				c = (java.net.HttpURLConnection) new java.net.URL(url).openConnection();
				c.setConnectTimeout(15000);
				c.setReadTimeout(30000);
				c.setRequestProperty("Icy-MetaData", "0");
				c.setRequestProperty("User-Agent", "Seyir");
				String ct = String.valueOf(c.getContentType()).toLowerCase(TR);
				if (ct.contains("mpegurl") || ct.contains("x-scpls") || url.toLowerCase(TR).contains(".m3u8")) {
					recOn = false;
					VOICE_H.post(() -> speak("Bu radyo kaydedilemiyor"));
					return;
				}
				boolean aac = ct.contains("aac") || ct.contains("mp4");
				String mime = aac ? "audio/aac" : "audio/mpeg";
				String ext = aac ? ".aac" : ".mp3";
				var cr = ctx.getContentResolver();
				if (android.os.Build.VERSION.SDK_INT >= 29) {
					android.content.ContentValues cv = new android.content.ContentValues();
					cv.put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, file + ext);
					cv.put(android.provider.MediaStore.MediaColumns.MIME_TYPE, mime);
					cv.put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, "Music/Seyir");
					out = cr.insert(android.provider.MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, cv);
					if (out != null) os = cr.openOutputStream(out);
				} else {
					java.io.File dir = new java.io.File(ctx.getExternalFilesDir(android.os.Environment.DIRECTORY_MUSIC), "Seyir");
					//noinspection ResultOfMethodCallIgnored
					dir.mkdirs();
					os = new java.io.FileOutputStream(new java.io.File(dir, file + ext));
				}
				if (os == null) throw new java.io.IOException("no output");
				try (java.io.InputStream in = c.getInputStream()) {
					byte[] buf = new byte[16384];
					int n;
					while (recOn && ((n = in.read(buf)) > 0)) {
						os.write(buf, 0, n);
						total += n;
						if (System.currentTimeMillis() - start > 3 * 3600000L) break; // en fazla 3 saat
					}
				}
			} catch (Throwable ex) {
				me.aap.utils.log.Log.e(ex, "Seyir record");
				if (recOn) VOICE_H.post(() -> speak("Kayıt kesildi"));
			} finally {
				recOn = false;
				try {
					if (os != null) os.close();
				} catch (Exception ignore) {
				}
				if (c != null) c.disconnect();
				if ((out != null) && (total == 0)) {
					try {
						ctx.getContentResolver().delete(out, null, null);
					} catch (Exception ignore) {
					}
				}
			}
		}

		// ---------------- Hava durumu (Open-Meteo, anahtar gerekmez) ----------------

		static void refreshWeather(Runnable done) {
			if (Double.isNaN(lat) || weatherLoading) {
				if (done != null) done.run();
				return;
			}
			long now = System.currentTimeMillis();
			if ((done == null) && (now - weatherAt < 20 * 60000L)) return;
			weatherLoading = true;
			double la = lat, lo = lon;
			new Thread(() -> {
				String w = null, ws = null;
				try {
					var c = (java.net.HttpURLConnection) new java.net.URL(String.format(java.util.Locale.US,
							"https://api.open-meteo.com/v1/forecast?latitude=%.3f&longitude=%.3f"
									+ "&current=temperature_2m,weather_code&timezone=auto", la, lo)).openConnection();
					c.setConnectTimeout(10000);
					c.setReadTimeout(10000);
					StringBuilder b = new StringBuilder();
					try (var r = new java.io.BufferedReader(new java.io.InputStreamReader(c.getInputStream()))) {
						String line;
						while ((line = r.readLine()) != null) b.append(line);
					}
					var cur = new org.json.JSONObject(b.toString()).getJSONObject("current");
					int t = (int) Math.round(cur.getDouble("temperature_2m"));
					String cond = weatherName(cur.getInt("weather_code"));
					w = t + "° " + cond;
					ws = "Hava " + t + " derece, " + cond.toLowerCase(TR);
				} catch (Throwable ignore) {
				}
				String fw = w, fws = ws;
				VOICE_H.post(() -> {
					weatherLoading = false;
					if (fw != null) {
						weather = fw;
						weatherSpeech = fws;
						weatherAt = System.currentTimeMillis();
					} else {
						weatherAt = System.currentTimeMillis() - 15 * 60000L; // 5 dk sonra tekrar dene
					}
					updateUi();
					if (done != null) done.run();
				});
			}, "SeyirWeather").start();
		}

		static String weatherName(int c) {
			if (c == 0) return "Açık";
			if (c <= 2) return "Az bulutlu";
			if (c == 3) return "Bulutlu";
			if (c <= 48) return "Sisli";
			if (c <= 57) return "Çisenti";
			if (c <= 67) return "Yağmurlu";
			if (c <= 77) return "Karlı";
			if (c <= 82) return "Sağanak";
			if (c <= 86) return "Kar sağanağı";
			return "Fırtına";
		}

		// ---------------- Ana ekran bilgi satırları ----------------

		static void bindInfo(TextView weatherTv, TextView compassTv, TextView tripTv) {
			infoViews = new java.lang.ref.WeakReference<>(new TextView[]{weatherTv, compassTv, tripTv});
			updateUi();
		}

		static void updateUi() {
			TextView[] v = (infoViews == null) ? null : infoViews.get();
			if (v == null) return;
			setText(v[0], weather.isEmpty() ? "Hava durumu bekleniyor" : weather);
			StringBuilder c = new StringBuilder();
			String dir = dirShort();
			if (!dir.isEmpty()) c.append("Yön ").append(dir);
			if (!Float.isNaN(altitude)) {
				if (c.length() > 0) c.append(" · ");
				c.append(Math.round(altitude)).append(" m rakım");
			}
			setText(v[1], (c.length() == 0) ? "Pusula: GPS bekleniyor" : c.toString());
			int avg = avgSpeed();
			setText(v[2], String.format(TR, "Bugün %.1f km", tripKm) + ((avg > 0) ? " · ort. " + avg + " km/s" : ""));
		}

		private static void setText(TextView t, String s) {
			if ((t != null) && !s.contentEquals(t.getText())) t.setText(s);
		}

		// ---------------- Sesli komutlar ----------------

		private static final String[][] NUMS = {{"yarim", "30"}, {"bir", "1"}, {"iki", "2"}, {"uc", "3"},
				{"dort", "4"}, {"bes", "5"}, {"alti", "6"}, {"yedi", "7"}, {"sekiz", "8"}, {"dokuz", "9"},
				{"on", "10"}, {"yirmi", "20"}, {"otuz", "30"}, {"kirk", "40"}, {"elli", "50"},
				{"altmis", "60"}, {"yetmis", "70"}, {"seksen", "80"}, {"doksan", "90"}, {"yuz", "100"}};

		/** "otuz beş" → 35, "45" → 45, "yarım" → 30. */
		private static int number(String[] w, int from, int to) {
			int sum = 0;
			for (int i = from; i < to; i++) {
				String x = w[i];
				if (x.matches("\\d+")) {
					sum += Integer.parseInt(x);
					continue;
				}
				for (String[] n : NUMS) if (x.equals(n[0])) sum += Integer.parseInt(n[1]);
			}
			return sum;
		}

		static boolean voice(MainActivityDelegate a, String s) {
			act = a;
			// Eve / işe yol tarifi
			if (has(s, "eve git", "eve gidelim", "eve gotur", "evime git", "evime gotur", "eve yol tarifi",
					"evime yol tarifi", "eve navigasyon")) {
				return navTo(a, str(HOME_ADDR), "Ev");
			}
			if (has(s, "ise git", "ise gidelim", "ise gotur", "isyerine git", "is yerine git", "isyerime git",
					"ise yol tarifi", "is yerine gotur")) {
				return navTo(a, str(WORK_ADDR), "İş");
			}
			// Hava durumu, saat
			if (has(s, "hava durumu", "hava nasil", "kac derece", "hava kac", "sicaklik")) {
				if (Double.isNaN(lat)) {
					speak("Hava durumu için konum bekleniyor");
					return true;
				}
				refreshWeather(() -> speak(weatherSpeech.isEmpty() ? "Hava durumu alınamadı" : weatherSpeech));
				return true;
			}
			if (has(s, "saat kac", "saati soyle")) {
				speak("Saat " + new java.text.SimpleDateFormat("HH:mm", TR).format(new java.util.Date()));
				return true;
			}
			// Yolculuk, yön
			if (has(s, "yolculuk", "kac km yaptim", "kac kilometre", "bugun kac km", "ne kadar yol")) {
				int avg = avgSpeed();
				speak(String.format(TR, "Bugün %.1f kilometre gittiniz", tripKm)
						+ ((avg > 0) ? ", ortalama hız " + avg : ""));
				return true;
			}
			if (has(s, "pusula", "hangi yon", "yonum", "rakim", "yukseklik")) {
				String d = direction();
				String m = d.isEmpty() ? "Yön için hareket etmek gerekiyor" : "Yönünüz " + d;
				if (!Float.isNaN(altitude)) m += ", rakım " + Math.round(altitude) + " metre";
				speak(m);
				return true;
			}
			// Uyku zamanlayıcı
			if (has(s, "zamanlayiciyi iptal", "zamanlayici iptal", "uyku iptal", "zamanlayiciyi kapat")) {
				sleep(a, 0);
				return true;
			}
			String[] w = s.split(" ");
			for (int i = 0; i < w.length; i++) {
				boolean dk = w[i].equals("dakika") || w[i].equals("dk");
				boolean sa = w[i].equals("saat");
				if ((dk || sa) && has(s, "sonra", "kapat", "durdur")) {
					int n = number(w, Math.max(0, i - 2), i);
					if (n <= 0 && sa) n = 1;
					if (n > 0) {
						sleep(a, sa ? n * 60 : n);
						return true;
					}
				}
			}
			if (has(s, "uyku", "zamanlayici", "uyku modu")) {
				sleepMenu(a);
				return true;
			}
			// Radyo kaydı
			if (has(s, "kaydi durdur", "kaydi bitir", "kaydi kapat", "kayit durdur")) {
				if (recOn) toggleRecord(a);
				return true;
			}
			if (has(s, "kaydet", "kayda al", "kaydi baslat", "kayit baslat", "kayit yap")) {
				if (!recOn) toggleRecord(a);
				else speak("Zaten kaydediliyor");
				return true;
			}
			// Son açılan kanal
			if (has(s, "son kanal", "son acilan", "son dinledigim", "son izledigim", "en son")) {
				var l = recents(a.getContext());
				if (l.isEmpty()) speak("Henüz açılan kanal yok");
				else {
					playRecent(a, l.get(0));
					say(a, "Açılıyor: " + l.get(0)[1]);
				}
				return true;
			}
			return false;
		}

		private static boolean navTo(MainActivityDelegate a, String addr, String what) {
			if (addr.isEmpty()) {
				speak(what + " adresi kayıtlı değil. Ayarlar, Seyir, Sürüş bölümünden yazabilirsiniz.");
				return true;
			}
			if (SeyirMap.enabled(a)) SeyirMap.show(a, addr); // Seyir Harita: navigasyonu kendisi başlatır
			else openWebStatic(a, "https://www.google.com/maps/dir/?api=1&travelmode=driving&destination="
					+ android.net.Uri.encode(addr));
			say(a, "Yol tarifi: " + what);
			return true;
		}
	}

	// ---- Sesli asistan dinlerken: yuvarlak, sese göre atan animasyon ----
	private static java.lang.ref.WeakReference<VoiceOrb> voiceOrb;

	/** Fermata'nın dinleme penceresi kurulunca çağrılır: kare resim yerine yuvarlak animasyon. */
	public static void seyirVoiceRound(ViewGroup layout, View img, int size) {
		try {
			VoiceOrb o = new VoiceOrb(layout.getContext());
			int i = Math.max(0, layout.indexOfChild(img));
			layout.removeView(img);
			layout.addView(o, i, new ViewGroup.MarginLayoutParams(size, size));
			voiceOrb = new java.lang.ref.WeakReference<>(o);
			for (int k = 0; k < layout.getChildCount(); k++) {
				if (layout.getChildAt(k) instanceof TextView t) {
					t.setTextColor(0xFFF2F2F3);
					t.setTextSize(17);
					t.setShadowLayer(10, 0, 0, 0xE6000000);
				}
			}
			// Pencerenin kare zemini görünmesin: yalnızca yuvarlak kalsın
			layout.post(() -> {
				View v = layout;
				while (v != null) {
					if (v.getClass().getSimpleName().equals("OverlayMenuView")) {
						v.setBackground(null);
						v.setElevation(0);
						break;
					}
					v = (v.getParent() instanceof View pv) ? pv : null;
				}
			});
		} catch (Throwable ignore) {
		}
	}

	public static void seyirVoiceRms(float db) {
		VoiceOrb o = (voiceOrb == null) ? null : voiceOrb.get();
		if (o != null) o.level(db);
	}

	static final class VoiceOrb extends View {
		private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
		private final long t0 = SystemClock.uptimeMillis();
		private final LineIcon mic;
		private float lvl, tgt;

		VoiceOrb(Context ctx) {
			super(ctx);
			float den = ctx.getResources().getDisplayMetrics().density;
			mic = new LineIcon(IC_MIC, 0xFF111214, Math.max(2, (int) (2.6f * den)));
		}

		void level(float db) {
			tgt = Math.max(tgt, Math.max(0f, Math.min(1f, (db + 2f) / 12f)));
		}

		@Override
		protected void onDraw(android.graphics.Canvas c) {
			float w = getWidth(), h = getHeight();
			if ((w <= 0) || (h <= 0)) return;
			float cx = w / 2f, cy = h / 2f, R = Math.min(w, h) / 2f;
			lvl += (tgt - lvl) * 0.25f;
			tgt *= 0.9f;
			float t = (SystemClock.uptimeMillis() - t0) / 1000f;
			float r0 = R * 0.40f * (1f + 0.18f * lvl);
			// Dışa yayılan halkalar
			p.setShader(null);
			p.setStyle(Paint.Style.STROKE);
			p.setStrokeWidth(R * 0.035f);
			for (int k = 0; k < 3; k++) {
				float ph = ((t * 0.55f) + (k / 3f)) % 1f;
				float rr = r0 + (R * 0.98f - r0) * ph;
				int al = (int) ((1f - ph) * (110 + 120 * lvl));
				p.setColor((Math.min(255, al) << 24) | (AMBER & 0xFFFFFF));
				c.drawCircle(cx, cy, rr, p);
			}
			// Yumuşak parıltı
			p.setStyle(Paint.Style.FILL);
			float gr = r0 * (1.55f + 0.35f * lvl);
			p.setShader(new android.graphics.RadialGradient(cx, cy, gr, 0x77E0A34A, 0x00E0A34A,
					android.graphics.Shader.TileMode.CLAMP));
			c.drawCircle(cx, cy, gr, p);
			// Ortadaki yuvarlak
			p.setShader(new android.graphics.RadialGradient(cx, cy - r0 * 0.35f, r0 * 1.35f, 0xFFFFD58A,
					0xFFD18F2E, android.graphics.Shader.TileMode.CLAMP));
			c.drawCircle(cx, cy, r0, p);
			p.setShader(null);
			int s = (int) (r0 * 1.05f);
			mic.setBounds((int) (cx - s / 2f), (int) (cy - s / 2f), (int) (cx + s / 2f), (int) (cy + s / 2f));
			mic.draw(c);
			postInvalidateOnAnimation();
		}
	}

	/**
	 * Kart deseni: kartın sağ yarısında, adına göre renkli çizim (TV'de renk çubukları, radyoda
	 * dalgalar, YouTube'da oynat üçgenleri...). Sol taraf yazı okunsun diye kart rengine doğru solar.
	 */
	static final class CardPattern extends Drawable {
		private final int type, base;
		private final float radius, d;
		private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
		private final Path clip = new Path();

		CardPattern(int type, float radius, int base, float density) {
			this.type = type;
			this.radius = radius;
			this.base = base;
			this.d = density;
		}

		@Override
		public void draw(@NonNull Canvas c) {
			Rect b = getBounds();
			if (b.isEmpty()) return;
			float w = b.width(), h = b.height(), x0 = b.left + w * 0.42f, L = b.left, T = b.top;
			clip.reset();
			clip.addRoundRect(new RectF(b), radius, radius, Path.Direction.CW);
			int sc = c.save();
			c.clipPath(clip);
			c.clipRect(x0, b.top, b.right, b.bottom);
			p.setShader(null);
			p.setStyle(Paint.Style.FILL);
			float cx = b.right - h * 0.55f, cy = T + h / 2f;
			switch (type) {
				case 0 -> { // TV: renk çubukları + ekran çerçevesi
					int[] bars = {0xFFE5E5E5, 0xFFFACC15, 0xFF22D3EE, 0xFF22C55E, 0xFFD946EF, 0xFFEF4444, 0xFF3B82F6};
					float bw = (b.right - x0) / bars.length;
					for (int k = 0; k < bars.length; k++) {
						p.setColor((bars[k] & 0x00FFFFFF) | 0x8C000000);
						c.drawRect(x0 + k * bw, T, x0 + (k + 1) * bw, T + h * 0.72f, p);
					}
					int[] low = {0xFF3B82F6, 0xFF111111, 0xFFD946EF, 0xFF111111, 0xFF22D3EE, 0xFF111111, 0xFFE5E5E5};
					for (int k = 0; k < low.length; k++) {
						p.setColor((low[k] & 0x00FFFFFF) | 0x8C000000);
						c.drawRect(x0 + k * bw, T + h * 0.72f, x0 + (k + 1) * bw, b.bottom, p);
					}
				}
				case 1 -> { // Radyo: yayılan dalgalar
					p.setStyle(Paint.Style.STROKE);
					p.setStrokeWidth(3 * d);
					for (int k = 1; k <= 6; k++) {
						p.setColor(((k % 2 == 0) ? 0xA98BE0 : 0xD946EF) | ((200 - k * 25) << 24));
						c.drawCircle(cx + h * 0.3f, cy, k * h * 0.17f, p);
					}
					p.setStyle(Paint.Style.FILL);
					p.setColor(0xCCA98BE0);
					c.drawCircle(cx + h * 0.3f, cy, h * 0.08f, p);
				}
				case 2 -> { // YouTube: oynat üçgenleri
					for (int k = 0; k < 3; k++) {
						float s = h * (0.55f - k * 0.13f), ox = cx - k * h * 0.55f + h * 0.2f;
						RectF r = new RectF(ox - s * 0.8f, cy - s * 0.55f, ox + s * 0.8f, cy + s * 0.55f);
						p.setColor((0xEF4444) | ((150 - k * 40) << 24));
						c.drawRoundRect(r, s * 0.25f, s * 0.25f, p);
						Path tri = new Path();
						tri.moveTo(ox - s * 0.22f, cy - s * 0.3f);
						tri.lineTo(ox + s * 0.34f, cy);
						tri.lineTo(ox - s * 0.22f, cy + s * 0.3f);
						tri.close();
						p.setColor(0xCCFFFFFF);
						c.drawPath(tri, p);
					}
				}
				case 3 -> { // Web: küre çizgileri
					p.setStyle(Paint.Style.STROKE);
					p.setStrokeWidth(2.5f * d);
					p.setColor(0x9934D399);
					float r = h * 0.62f, gx = cx + h * 0.1f;
					c.drawCircle(gx, cy, r, p);
					for (float f : new float[]{0.35f, 0.7f}) c.drawOval(gx - r * f, cy - r, gx + r * f, cy + r, p);
					for (float f : new float[]{-0.5f, 0f, 0.5f}) {
						float yy = cy + r * f, half = (float) Math.sqrt(Math.max(0, r * r - (r * f) * (r * f)));
						c.drawLine(gx - half, yy, gx + half, yy, p);
					}
				}
				case 4 -> { // Favoriler: yıldızlar
					float[][] st = {{0.7f, 0.35f, 0.22f}, {0.88f, 0.7f, 0.14f}, {0.55f, 0.75f, 0.1f}, {0.93f, 0.22f, 0.09f}};
					for (float[] q : st) {
						p.setColor(0xB3FACC15);
						c.drawPath(star(L + w * q[0], T + h * q[1], h * q[2]), p);
					}
				}
				case 7 -> { // Ayarlar: sürgüler
					p.setStrokeCap(Paint.Cap.ROUND);
					for (int k = 0; k < 3; k++) {
						float yy = T + h * (0.28f + k * 0.22f);
						p.setStyle(Paint.Style.STROKE);
						p.setStrokeWidth(4 * d);
						p.setColor(0x8C94A3B8);
						c.drawLine(x0 + w * 0.06f, yy, b.right - w * 0.05f, yy, p);
						p.setStyle(Paint.Style.FILL);
						p.setColor(new int[]{0xD93B82F6, 0xD922D3EE, 0xD9A78BFA}[k]);
						c.drawCircle(x0 + w * (0.15f + 0.14f * ((k * 2) % 3)), yy, 7 * d, p);
					}
				}
				case 8 -> { // Uygulamalar: renkli uygulama kareleri
					int[] cols = {0xFFEF4444, 0xFFF97316, 0xFFFACC15, 0xFF22C55E, 0xFF22D3EE, 0xFF3B82F6, 0xFFA78BFA, 0xFFF472B6, 0xFFE5E7EB};
					float sz = h * 0.2f, gp = h * 0.08f;
					float sx = b.right - 3 * sz - 2 * gp - w * 0.06f, sy = cy - 1.5f * sz - gp;
					for (int k = 0; k < 9; k++) {
						p.setColor((cols[k] & 0x00FFFFFF) | 0xA6000000);
						float xx = sx + (k % 3) * (sz + gp), yy = sy + (k / 3) * (sz + gp);
						c.drawRoundRect(xx, yy, xx + sz, yy + sz, sz * 0.28f, sz * 0.28f, p);
					}
				}
				case 9, 10 -> { // Müzik / YT Müzik: ekolayzer çubukları
					float[] hs = {0.35f, 0.7f, 0.5f, 0.9f, 0.6f, 0.4f, 0.75f, 0.3f};
					float bw = (b.right - x0) / (hs.length * 1.6f);
					for (int k = 0; k < hs.length; k++) {
						float xx = x0 + bw * 0.6f + k * bw * 1.6f, hh = h * hs[k] * 0.8f;
						p.setColor(((k % 2 == 0) ? 0xF472B6 : 0xEF4444) | 0xA6000000);
						c.drawRoundRect(xx, cy + h * 0.38f - hh, xx + bw, cy + h * 0.38f, bw / 2, bw / 2, p);
					}
				}
				case 11 -> { // Haritalar: yollar ve konum iğnesi
					p.setStyle(Paint.Style.STROKE);
					p.setStrokeWidth(5 * d);
					p.setColor(0x8C34D399);
					Path road = new Path();
					road.moveTo(x0, b.bottom - h * 0.15f);
					road.cubicTo(x0 + w * 0.2f, T + h * 0.2f, x0 + w * 0.35f, b.bottom, b.right, T + h * 0.25f);
					c.drawPath(road, p);
					p.setStrokeWidth(3 * d);
					p.setColor(0x733B82F6);
					c.drawLine(x0 + w * 0.12f, T, x0 + w * 0.3f, b.bottom, p);
					c.drawLine(x0, cy, b.right, cy + h * 0.15f, p);
					p.setStyle(Paint.Style.FILL);
					p.setColor(0xE6EF4444);
					float px = b.right - w * 0.16f, py = T + h * 0.38f, pr = h * 0.13f;
					c.drawCircle(px, py, pr, p);
					Path pin = new Path();
					pin.moveTo(px - pr * 0.85f, py + pr * 0.5f);
					pin.lineTo(px, py + pr * 2.1f);
					pin.lineTo(px + pr * 0.85f, py + pr * 0.5f);
					pin.close();
					c.drawPath(pin, p);
					p.setColor(0xFF151515);
					c.drawCircle(px, py, pr * 0.4f, p);
				}
				default -> { // Diğerleri: noktalı desen
					p.setColor(0x4DFFFFFF);
					for (float yy = T + h * 0.15f; yy < b.bottom; yy += h * 0.18f)
						for (float xx = x0 + w * 0.05f; xx < b.right; xx += h * 0.18f) c.drawCircle(xx, yy, 2.2f * d, p);
				}
			}
			// Yazı tarafına doğru kart rengine sol: yazılar okunaklı kalsın
			p.setStyle(Paint.Style.FILL);
			p.setShader(new LinearGradient(x0, 0, x0 + w * 0.3f, 0, base, base & 0x00FFFFFF, Shader.TileMode.CLAMP));
			c.drawRect(x0, b.top, x0 + w * 0.3f, b.bottom, p);
			p.setShader(null);
			c.restoreToCount(sc);
		}

		private Path star(float x, float y, float r) {
			Path s = new Path();
			for (int k = 0; k < 10; k++) {
				double a = Math.PI / 2 + k * Math.PI / 5;
				float rr = (k % 2 == 0) ? r : r * 0.45f;
				float px = x + (float) (rr * Math.cos(a)), py = y - (float) (rr * Math.sin(a));
				if (k == 0) s.moveTo(px, py);
				else s.lineTo(px, py);
			}
			s.close();
			return s;
		}

		@Override
		public void setAlpha(int alpha) {
		}

		@Override
		public void setColorFilter(@Nullable ColorFilter cf) {
		}

		@Override
		public int getOpacity() {
			return PixelFormat.TRANSLUCENT;
		}
	}

	static final class LineIcon extends Drawable {
		private int type;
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

		void setType(int type) {
			if (this.type == type) return;
			this.type = type;
			invalidateSelf();
		}

		void setColor(int color) {
			if (paint.getColor() == color) return;
			paint.setColor(color);
			invalidateSelf();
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
				case IC_TV -> {
					path.addRoundRect(new RectF(3, 6.5f, 21, 18.5f), 2.5f, 2.5f, Path.Direction.CW);
					path.moveTo(8.5f, 3); path.lineTo(12, 6.5f); path.lineTo(15.5f, 3);
					path.moveTo(9, 21.5f); path.lineTo(15, 21.5f);
				}
				case IC_RADIO -> {
					path.addRoundRect(new RectF(3, 8.5f, 21, 20.5f), 2.5f, 2.5f, Path.Direction.CW);
					path.moveTo(6.5f, 8.5f); path.lineTo(17, 3.5f);
					path.addCircle(15.5f, 14.5f, 3, Path.Direction.CW);
					path.moveTo(6.5f, 12.8f); path.lineTo(10, 12.8f);
					path.moveTo(6.5f, 16.2f); path.lineTo(10, 16.2f);
				}
				case IC_PLAY -> {
					path.addRoundRect(new RectF(2.5f, 5.5f, 21.5f, 18.5f), 4, 4, Path.Direction.CW);
					path.moveTo(10, 9); path.lineTo(15, 12); path.lineTo(10, 15); path.close();
				}
				case IC_WEB -> {
					path.addCircle(12, 12, 9, Path.Direction.CW);
					path.addOval(new RectF(8, 3, 16, 21), Path.Direction.CW);
					path.moveTo(3, 12); path.lineTo(21, 12);
				}
				case IC_STAR -> {
					path.moveTo(12, 3.5f); path.lineTo(14.6f, 8.8f); path.lineTo(20.4f, 9.6f);
					path.lineTo(16.2f, 13.7f); path.lineTo(17.2f, 19.5f); path.lineTo(12, 16.8f);
					path.lineTo(6.8f, 19.5f); path.lineTo(7.8f, 13.7f); path.lineTo(3.6f, 9.6f);
					path.lineTo(9.4f, 8.8f); path.close();
				}
				case IC_LIST -> {
					path.moveTo(9, 7); path.lineTo(20, 7);
					path.moveTo(9, 12); path.lineTo(20, 12);
					path.moveTo(9, 17); path.lineTo(20, 17);
					path.addCircle(4.8f, 7, 0.6f, Path.Direction.CW);
					path.addCircle(4.8f, 12, 0.6f, Path.Direction.CW);
					path.addCircle(4.8f, 17, 0.6f, Path.Direction.CW);
				}
				case IC_GRID -> {
					path.addRoundRect(new RectF(4, 4, 10.5f, 10.5f), 1.5f, 1.5f, Path.Direction.CW);
					path.addRoundRect(new RectF(13.5f, 4, 20, 10.5f), 1.5f, 1.5f, Path.Direction.CW);
					path.addRoundRect(new RectF(4, 13.5f, 10.5f, 20), 1.5f, 1.5f, Path.Direction.CW);
					path.addRoundRect(new RectF(13.5f, 13.5f, 20, 20), 1.5f, 1.5f, Path.Direction.CW);
				}
				case IC_SPLIT -> {
					path.addRoundRect(new RectF(3, 5, 21, 19), 2.5f, 2.5f, Path.Direction.CW);
					path.moveTo(13, 5); path.lineTo(13, 19);
				}
				case IC_ROWS -> {
					path.addRoundRect(new RectF(4, 4.5f, 20, 9.5f), 1.5f, 1.5f, Path.Direction.CW);
					path.addRoundRect(new RectF(4, 14.5f, 20, 19.5f), 1.5f, 1.5f, Path.Direction.CW);
				}
				case IC_PREV -> {
					path.moveTo(6, 5); path.lineTo(6, 19);
					path.moveTo(19, 5); path.lineTo(9, 12); path.lineTo(19, 19); path.close();
				}
				case IC_NEXT -> {
					path.moveTo(18, 5); path.lineTo(18, 19);
					path.moveTo(5, 5); path.lineTo(15, 12); path.lineTo(5, 19); path.close();
				}
				case IC_PAUSE -> {
					path.moveTo(9, 6); path.lineTo(9, 18);
					path.moveTo(15, 6); path.lineTo(15, 18);
				}
				case IC_PLAY2 -> {
					path.moveTo(8, 5); path.lineTo(19, 12); path.lineTo(8, 19); path.close();
				}
				case IC_EDIT -> {
					path.moveTo(4, 20); path.lineTo(4, 16); path.lineTo(15.5f, 4.5f); path.lineTo(19.5f, 8.5f);
					path.lineTo(8, 20); path.close();
					path.moveTo(13, 7); path.lineTo(17, 11);
				}
				case IC_UP -> {
					path.moveTo(6, 15); path.lineTo(12, 9); path.lineTo(18, 15);
				}
				case IC_DOWN -> {
					path.moveTo(6, 9); path.lineTo(12, 15); path.lineTo(18, 9);
				}
				case IC_CHECK -> {
					path.moveTo(5, 12.5f); path.lineTo(10, 17.5f); path.lineTo(19, 7);
				}
				case IC_MUSIC -> {
					path.addCircle(7, 17.5f, 2.5f, Path.Direction.CW);
					path.addCircle(17, 15.5f, 2.5f, Path.Direction.CW);
					path.moveTo(9.5f, 17.5f); path.lineTo(9.5f, 5.5f); path.lineTo(19.5f, 3.5f);
					path.lineTo(19.5f, 15.5f);
					path.moveTo(9.5f, 9); path.lineTo(19.5f, 7);
				}
				case IC_YTMUSIC -> {
					path.addCircle(12, 12, 9, Path.Direction.CW);
					path.addCircle(12, 12, 5, Path.Direction.CW);
					path.moveTo(10.6f, 9.8f); path.lineTo(14.2f, 12); path.lineTo(10.6f, 14.2f); path.close();
				}
				case IC_MAP -> {
					path.moveTo(3, 6); path.lineTo(9, 4); path.lineTo(15, 6); path.lineTo(21, 4);
					path.lineTo(21, 18); path.lineTo(15, 20); path.lineTo(9, 18); path.lineTo(3, 20); path.close();
					path.moveTo(9, 4); path.lineTo(9, 18);
					path.moveTo(15, 6); path.lineTo(15, 20);
				}
				case IC_APPS -> {
					for (int r = 0; r < 3; r++)
						for (int c2 = 0; c2 < 3; c2++)
							path.addRoundRect(new RectF(4 + c2 * 6.2f, 4 + r * 6.2f, 7.6f + c2 * 6.2f,
									7.6f + r * 6.2f), 1.2f, 1.2f, Path.Direction.CW);
				}
				case IC_TIMER -> {
					path.addCircle(12, 13.5f, 7.5f, Path.Direction.CW);
					path.moveTo(12, 13.5f); path.lineTo(12, 9.5f);
					path.moveTo(12, 13.5f); path.lineTo(15, 15);
					path.moveTo(9.5f, 3); path.lineTo(14.5f, 3);
				}
				case IC_FUEL -> { // benzin pompası
					path.addRoundRect(new RectF(4, 4, 13, 20), 1.5f, 1.5f, Path.Direction.CW);
					path.moveTo(6, 8); path.lineTo(11, 8); path.lineTo(11, 11); path.lineTo(6, 11); path.close();
					path.moveTo(13, 10); path.lineTo(16, 10); path.lineTo(16, 17);
					path.cubicTo(16, 19, 19, 19, 19, 17); path.lineTo(19, 8); path.lineTo(16.5f, 5.5f);
				}
				case IC_CAR -> { // araba ve konum iğnesi
					path.moveTo(3, 17); path.lineTo(3, 13); path.lineTo(5, 9); path.lineTo(13, 9);
					path.lineTo(15, 13); path.lineTo(15, 17); path.close();
					path.moveTo(3, 13); path.lineTo(15, 13);
					path.addCircle(6, 17, 1.6f, Path.Direction.CW);
					path.addCircle(12, 17, 1.6f, Path.Direction.CW);
					path.moveTo(19, 11); path.cubicTo(16, 7.5f, 16.5f, 3, 19, 3);
					path.cubicTo(21.5f, 3, 22, 7.5f, 19, 11);
					path.addCircle(19, 5.8f, 0.9f, Path.Direction.CW);
				}
				case IC_HEART -> {
					path.moveTo(12, 19.5f);
					path.cubicTo(5, 14.5f, 3.5f, 11, 4.5f, 8);
					path.cubicTo(5.5f, 5, 9.5f, 4, 12, 7.5f);
					path.cubicTo(14.5f, 4, 18.5f, 5, 19.5f, 8);
					path.cubicTo(20.5f, 11, 19, 14.5f, 12, 19.5f);
					path.close();
				}
				case IC_REPEAT -> {
					path.moveTo(5, 11); path.lineTo(5, 9.5f); path.quadTo(5, 7, 7.5f, 7); path.lineTo(19, 7);
					path.moveTo(16, 4); path.lineTo(19, 7); path.lineTo(16, 10);
					path.moveTo(19, 13); path.lineTo(19, 14.5f); path.quadTo(19, 17, 16.5f, 17); path.lineTo(5, 17);
					path.moveTo(8, 14); path.lineTo(5, 17); path.lineTo(8, 20);
				}
				case IC_SHUFFLE -> {
					path.moveTo(4, 7); path.lineTo(8, 7); path.lineTo(16, 17); path.lineTo(20, 17);
					path.moveTo(4, 17); path.lineTo(8, 17); path.lineTo(16, 7); path.lineTo(20, 7);
					path.moveTo(17.5f, 4.5f); path.lineTo(20, 7); path.lineTo(17.5f, 9.5f);
					path.moveTo(17.5f, 14.5f); path.lineTo(20, 17); path.lineTo(17.5f, 19.5f);
				}
				case IC_REFRESH -> {
					path.addArc(new RectF(5, 5, 19, 19), -60, 300);
					path.moveTo(18.5f, 4); path.lineTo(18.5f, 8.5f); path.lineTo(14, 8.5f);
				}
				case IC_MSG -> { // konuşma balonu
					path.addRoundRect(new RectF(3.5f, 4.5f, 20.5f, 16.5f), 3.5f, 3.5f, Path.Direction.CW);
					path.moveTo(8, 16.5f); path.lineTo(7, 20.5f); path.lineTo(12, 16.5f);
					path.moveTo(8, 9.5f); path.lineTo(16, 9.5f);
					path.moveTo(8, 12.5f); path.lineTo(13.5f, 12.5f);
				}
				case IC_PHONE -> { // telefon ahizesi
					path.moveTo(6.5f, 3.5f); path.lineTo(9.5f, 3.5f); path.lineTo(11, 8); path.lineTo(9, 9.5f);
					path.cubicTo(10, 12, 12, 14, 14.5f, 15); path.lineTo(16, 13); path.lineTo(20.5f, 14.5f);
					path.lineTo(20.5f, 17.5f); path.cubicTo(20.5f, 19, 19.5f, 20.5f, 18, 20.5f);
					path.cubicTo(10, 20, 4, 14, 3.5f, 6); path.cubicTo(3.5f, 4.5f, 5, 3.5f, 6.5f, 3.5f); path.close();
				}
				case IC_LOCK -> {
					path.addRoundRect(new RectF(5.5f, 11, 18.5f, 20), 2, 2, Path.Direction.CW);
					path.moveTo(8.5f, 11); path.lineTo(8.5f, 8);
					path.addArc(new RectF(8.5f, 4.5f, 15.5f, 11.5f), 180, 180);
					path.moveTo(15.5f, 8); path.lineTo(15.5f, 11);
				}
				case IC_CLOSE -> {
					path.moveTo(6.5f, 6.5f); path.lineTo(17.5f, 17.5f);
					path.moveTo(17.5f, 6.5f); path.lineTo(6.5f, 17.5f);
				}
				case IC_REC -> {
					path.addCircle(12, 12, 8, Path.Direction.CW);
					path.addCircle(12, 12, 3.5f, Path.Direction.CW);
					path.addCircle(12, 12, 1.5f, Path.Direction.CW);
				}
				case IC_SETTINGS -> {
					path.moveTo(4, 7); path.lineTo(6.8f, 7); path.moveTo(11.2f, 7); path.lineTo(20, 7);
					path.moveTo(4, 12); path.lineTo(12.8f, 12); path.moveTo(17.2f, 12); path.lineTo(20, 12);
					path.moveTo(4, 17); path.lineTo(5.8f, 17); path.moveTo(10.2f, 17); path.lineTo(20, 17);
					path.addCircle(9, 7, 2.2f, Path.Direction.CW);
					path.addCircle(15, 12, 2.2f, Path.Direction.CW);
					path.addCircle(8, 17, 2.2f, Path.Direction.CW);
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
