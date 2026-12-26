"""Seyir: Fermata kaynagina kucuk, hedefli duzeltmeler. Bulamazsa derleme durur (sessiz kalmasin)."""
import sys

root = sys.argv[1]


def patch(rel, old, new, marker):
    p = f"{root}/{rel}"
    s = open(p, encoding="utf-8").read()
    if marker in s:
        print("Zaten uygulanmis:", marker)
        return
    if s.count(old) != 1:
        sys.exit(f"HATA: {rel} icinde beklenen kod bulunamadi ({marker})")
    open(p, "w", encoding="utf-8").write(s.replace(old, new))
    print("Uygulandi:", marker)


# 1) Fermata'nin "Yeni guncelleme var" penceresi hic cikmasin (Seyir, Fermata'nin surumlerini almaz)
patch("fermata/src/main/java/me/aap/fermata/ui/activity/MainActivity.java",
      "\tpublic void checkUpdates() {\n\t\tif (!BuildConfig.AUTO) return;\n",
      "\tpublic void checkUpdates() {\n\t\tif (true) return; // seyirNoUpdate\n",
      "seyirNoUpdate")

MSC = "fermata/src/main/java/me/aap/fermata/media/service/MediaSessionCallback.java"

# 2) Canli TV / radyo duraklatilinca oynatici kapanip listeye atmasin:
#    Fermata ileri-geri sarilamayan yayinda "duraklat" yerine "durdur" yapiyordu.
#    Simdi yayin susar, oynatici ekranda kalir; oynat'a basinca yayin canli noktadan yeniden baslar.
patch(MSC,
      "\t\tif (!eng.canPause()) {\n\t\t\tonStop();\n\t\t\treturn;\n\t\t}\n",
      "\t\tif (!eng.canPause()) {\n"
      "\t\t\t// seyirLivePause\n"
      "\t\t\tif (eng instanceof me.aap.fermata.media.engine.StreamEngine se) se.seyirHalt();\n"
      "\t\t\telse eng.pause();\n"
      "\t\t\tsetPlaybackState(createPlayingState(i, true, currentState.getActiveQueueItemId(), 0, 1f));\n"
      "\t\t\treturn;\n"
      "\t\t}\n",
      "seyirLivePause")

patch(MSC,
      "\t\t\tcase STATE_PAUSED -> {\n\t\t\t\tMediaEngine eng = getEngine();\n",
      "\t\t\tcase STATE_PAUSED -> {\n\t\t\t\tMediaEngine eng = getEngine();\n"
      "\t\t\t\t// seyirLiveResume: canli yayin duraklatildiysa bastan (canli noktadan) ac\n"
      "\t\t\t\tif ((eng != null) && (eng.getSource() != null) && !eng.canPause()) {\n"
      "\t\t\t\t\tplayItem(eng.getSource(), 0);\n"
      "\t\t\t\t\treturn completedVoid();\n"
      "\t\t\t\t}\n",
      "seyirLiveResume")

patch("fermata/src/main/java/me/aap/fermata/media/engine/StreamEngine.java",
      "\t@Override\n\tpublic void close() {\n",
      "\t/** Seyir: sarilamayan canli yayini sustur, kaynagi birakma (seyirHalt). */\n"
      "\tpublic void seyirHalt() {\n"
      "\t\tstopTimer();\n"
      "\t\tstate = STATE_PAUSED;\n"
      "\t\teng.stop();\n"
      "\t}\n\n"
      "\t@Override\n\tpublic void close() {\n",
      "seyirHalt")

# 3) Duraklatilmis (ya da calan) canli radyo / TV varken baska bir kanal secilince eski yayin tam
#    kapansin. Yoksa Fermata eski canli motoru "duraklatilmis" sanip yeni kanali acmiyor, radyo
#    calmaya devam ediyordu (seyirLivePause ile gelen durum).
patch(MSC,
      "\tpublic void playItem(PlayableItem i, long pos) {\n\t\tplayerTask.cancel();\n",
      "\tpublic void playItem(PlayableItem i, long pos) {\n\t\tplayerTask.cancel();\n"
      "\t\t// seyirStopLive\n"
      "\t\tMediaEngine seyirEng = getEngine();\n"
      "\t\tif ((seyirEng != null) && (seyirEng.getSource() != null) && !seyirEng.canPause()\n"
      "\t\t\t\t&& !i.equals(seyirEng.getSource())) {\n"
      "\t\t\ttry {\n"
      "\t\t\t\tseyirEng.stop();\n"
      "\t\t\t} catch (Throwable ignore) {\n"
      "\t\t\t}\n"
      "\t\t}\n",
      "seyirStopLive")

MAD = "fermata/src/main/java/me/aap/fermata/ui/activity/MainActivityDelegate.java"

# 4) Sesli asistan dinlerken cikan pencere: kare resim yerine yuvarlak, sese gore atan animasyon
patch(MAD,
      "\t\t\t\tlayout.addView(img);\n\t\t\t\tlayout.addView(text);\n",
      "\t\t\t\tlayout.addView(img);\n\t\t\t\tlayout.addView(text);\n"
      "\t\t\t\tme.aap.fermata.ui.fragment.HomeFragment.seyirVoiceRound(layout, img, size); // seyirVoiceRound\n",
      "seyirVoiceRound")
patch(MAD,
      "\t\tpublic void onRmsChanged(float rmsdB) {\n\t\t}\n",
      "\t\tpublic void onRmsChanged(float rmsdB) {\n"
      "\t\t\tme.aap.fermata.ui.fragment.HomeFragment.seyirVoiceRms(rmsdB); // seyirVoiceRms\n"
      "\t\t}\n",
      "seyirVoiceRms")

# 5) Sesli komut: canli radyo / TV duraklatilamadigi icin dinlerken calmaya devam ediyordu.
#    Tanima, arkadaki yayini konusma sanip hic bitmiyordu (yanit gelmiyordu). Dinlerken sesi kis.
patch(MAD,
      "\t\t\t\tif ((eng != null) && eng.canPause()) {\n"
      "\t\t\t\t\tcb.onPause();\n"
      "\t\t\t\t\tplaybackState = cb.getPlaybackState();\n"
      "\t\t\t\t} else {\n"
      "\t\t\t\t\tplaybackState = null;\n"
      "\t\t\t\t}\n",
      "\t\t\t\tif ((eng != null) && eng.canPause()) {\n"
      "\t\t\t\t\tcb.onPause();\n"
      "\t\t\t\t\tplaybackState = cb.getPlaybackState();\n"
      "\t\t\t\t} else {\n"
      "\t\t\t\t\tplaybackState = null;\n"
      "\t\t\t\t\tif (eng != null) {\n"
      "\t\t\t\t\t\ttry {\n"
      "\t\t\t\t\t\t\teng.mute(getContext());\n"
      "\t\t\t\t\t\t\tseyirMuted = eng; // seyirMuteLive\n"
      "\t\t\t\t\t\t} catch (Throwable ignore) {\n"
      "\t\t\t\t\t\t}\n"
      "\t\t\t\t\t}\n"
      "\t\t\t\t}\n",
      "seyirMuteLive")
patch(MAD,
      "\t\tprivate PlaybackStateCompat playbackState;\n",
      "\t\tprivate PlaybackStateCompat playbackState;\n"
      "\t\tprivate me.aap.fermata.media.engine.MediaEngine seyirMuted; // seyirMutedField\n",
      "seyirMutedField")
patch(MAD,
      "\t\t\tplaybackState = null;\n\t\t\trecognizer.destroy();\n",
      "\t\t\tplaybackState = null;\n"
      "\t\t\tif (seyirMuted != null) { // seyirUnmuteLive\n"
      "\t\t\t\ttry {\n"
      "\t\t\t\t\tseyirMuted.unmute(getContext());\n"
      "\t\t\t\t} catch (Throwable ignore) {\n"
      "\t\t\t\t}\n"
      "\t\t\t\tseyirMuted = null;\n"
      "\t\t\t}\n"
      "\t\t\trecognizer.destroy();\n",
      "seyirUnmuteLive")

# 6) YouTube / web sayfasi kendi ses odagini (audio focus) kendisi yonetir. Fermata ayrica odak
#    kaybinda "duraklat" deyince kucuk ekranda video dur-devam ediyor ya da duruyordu.
patch(MSC,
      "\t\tLog.i(\"Audio focus event received: \", focusChange);\n",
      "\t\tLog.i(\"Audio focus event received: \", focusChange);\n"
      "\t\t{ // seyirWebFocus\n"
      "\t\t\tMediaEngine seyirFe = getEngine();\n"
      "\t\t\tif ((seyirFe != null) && seyirFe.getClass().getName().contains(\".addon.web.\")) return;\n"
      "\t\t}\n",
      "seyirWebFocus")
# 7) Kullanicinin "duraklat / oynat" istegi Seyir'e bildirilsin (kucuk ekranda kendiliginden
#    duran YouTube'u yeniden baslatirken kullanicinin duraklatmasini bozmamak icin)
patch(MSC,
      "\tpublic void onPause() {\n",
      "\tpublic void onPause() {\n"
      "\t\tme.aap.fermata.ui.fragment.HomeFragment.seyirPauseRequested(); // seyirPauseReq\n",
      "seyirPauseReq")
patch(MSC,
      "\tpublic void onPlay() {\n",
      "\tpublic void onPlay() {\n"
      "\t\tme.aap.fermata.ui.fragment.HomeFragment.seyirPlayRequested(); // seyirPlayReq\n",
      "seyirPlayReq")
patch(MSC,
      "\tpublic void onStop() {\n",
      "\tpublic void onStop() {\n"
      "\t\tme.aap.fermata.ui.fragment.HomeFragment.seyirPauseRequested(); // seyirStopReq\n",
      "seyirStopReq")

# 8) Izgara (grid) gorunumu: sutun sayisi telefonun ekranina gore hesaplaniyordu. Arac ekraninda
#    ve bolunmus ekranda simgeler dev gibi gorunuyordu. Listenin gercek genisligine gore hesapla.
MILV = "fermata/src/main/java/me/aap/fermata/ui/view/MediaItemListView.java"
patch(MILV,
      "\t\t\t\tsetLayoutManager(new GridLayoutManager(ctx, span));\n",
      "\t\t\t\tsetLayoutManager(new GridLayoutManager(ctx, span));\n"
      "\t\t\t\tseyirFixSpan(getWidth()); // seyirGridSpanCfg\n",
      "seyirGridSpanCfg")
patch(MILV,
      "\t@NonNull\n\t@Override\n\tpublic MediaItemListViewAdapter getAdapter() {\n",
      "\t@Override\n"
      "\tprotected void onSizeChanged(int w, int h, int ow, int oh) { // seyirGridSize\n"
      "\t\tsuper.onSizeChanged(w, h, ow, oh);\n"
      "\t\tseyirFixSpan(w);\n"
      "\t}\n\n"
      "\tprivate void seyirFixSpan(int w) {\n"
      "\t\tif ((w <= 0) || !(getLayoutManager() instanceof GridLayoutManager glm)) return;\n"
      "\t\tMainActivityDelegate.getActivityDelegate(getContext()).onSuccess(a -> {\n"
      "\t\t\tfloat scale = a.getPrefs().getTextIconSizePref(a);\n"
      "\t\t\tfloat wdp = w / getResources().getDisplayMetrics().density;\n"
      "\t\t\tint span = (int) Math.max(wdp / (128 * scale), 2);\n"
      "\t\t\tif (glm.getSpanCount() != span) glm.setSpanCount(span);\n"
      "\t\t});\n"
      "\t}\n\n"
      "\t@NonNull\n\t@Override\n\tpublic MediaItemListViewAdapter getAdapter() {\n",
      "seyirGridSize")

# 9) Radyo listesindeki yayin acilinca once tam ekran (VIDEO) yerine dogrudan bolunmus gorunum
BL = "fermata/src/main/java/me/aap/fermata/ui/view/BodyLayout.java"
HF = "me.aap.fermata.ui.fragment.HomeFragment"
patch(BL,
      "\t\t\tsetMode(BodyLayout.Mode.VIDEO);\n\t\t\tgetVideoView().onSurfaceCreated(() -> playItem(i));\n",
      "\t\t\tsetMode(" + HF + ".isRadioItem(i) ? BodyLayout.Mode.BOTH : BodyLayout.Mode.VIDEO); // seyirRadioSplit1\n"
      "\t\t\tgetVideoView().onSurfaceCreated(() -> playItem(i));\n",
      "seyirRadioSplit1")
patch(BL,
      "\t\tif (i.equals(cur) && (eng != null) && eng.isVideoModeRequired())\n\t\t\tsetMode(BodyLayout.Mode.VIDEO);\n",
      "\t\tif (i.equals(cur) && (eng != null) && eng.isVideoModeRequired())\n"
      "\t\t\tsetMode(" + HF + ".isRadioItem(i) ? BodyLayout.Mode.BOTH : BodyLayout.Mode.VIDEO); // seyirRadioSplit2\n",
      "seyirRadioSplit2")
patch(BL,
      "\t\t\telse if (isFrameMode()) setMode(Mode.VIDEO);\n",
      "\t\t\telse if (isFrameMode()) setMode(" + HF + ".isRadioItem(newItem) ? Mode.BOTH : Mode.VIDEO); // seyirRadioSplit3\n",
      "seyirRadioSplit3")

# 10) Listeden kanal secince: Fermata "su an calan" diye eski (onbellekteki) ogeye bakiyordu. Radyo
#     acilamayip duraklatilmis kalinca, TRT 1'e basmak eski radyoyu yeniden baslatiyordu.
FSB = "fermata/src/main/java/me/aap/fermata/media/service/FermataServiceUiBinder.java"
patch(FSB,
      "\t\tif (i.equals(getCurrentItem()) && (pos <= 0)) {\n",
      "\t\tif (i.equals(getCurrentItem()) && i.equals(sessionCallback.getCurrentItem()) && (pos <= 0)) { // seyirSameItem\n",
      "seyirSameItem")

# 11) Radyodan TV kanalina gecince: radyo calarken Seyir video yuzeyini gizliyordu; Fermata TV
#     kanalini baslatmak icin bu yuzeyi bekleyip duruyordu (TV bolumunde radyo devam ediyordu).
patch(BL,
      "\tpublic void playItem(MediaLib.PlayableItem i) {\n\t\tstartingPlayback.cancel();\n",
      "\tpublic void playItem(MediaLib.PlayableItem i) {\n\t\tstartingPlayback.cancel();\n"
      "\t\t" + HF + ".seyirVideoPending(i, getVideoView()); // seyirVideoPending\n",
      "seyirVideoPending")

# 12) YouTube sayfasi kendi kendine durunca Fermata "duraklat" diyordu; Seyir bunu kullanicinin
#     duraklatmasi saniyordu ve kucuk ekranda videoyu yeniden baslatmiyordu.
YME = "modules/web/src/main/java/me/aap/fermata/addon/web/yt/YoutubeMediaEngine.java"
patch(YME,
      "\t\tignorePause = true;\n\t\tcb.onPause();\n\t\tignorePause = false;\n",
      "\t\tignorePause = true;\n"
      "\t\t" + HF + ".seyirEnginePause = true; // seyirEnginePause\n"
      "\t\ttry {\n\t\t\tcb.onPause();\n\t\t} finally {\n"
      "\t\t\t" + HF + ".seyirEnginePause = false;\n\t\t}\n"
      "\t\tignorePause = false;\n",
      "seyirEnginePause")

# 13) Seyir'e ozel tus atamalari: Ana sayfa, TV, Radyo, Onceki kanal, Kapat
ACT = "fermata/src/main/java/me/aap/fermata/action/Action.java"
patch(ACT,
      "\tNONE(R.string.action_none, m(cb -> {})),\n\t;\n",
      "\tNONE(R.string.action_none, m(cb -> {})),\n"
      "\tSEYIR_HOME(R.string.seyir_action_home, a(" + HF + "::seyirKeyHome)), // seyirKeys\n"
      "\tSEYIR_TV(R.string.seyir_action_tv, a(" + HF + "::seyirKeyTv)),\n"
      "\tSEYIR_RADIO(R.string.seyir_action_radio, a(" + HF + "::seyirKeyRadio)),\n"
      "\tSEYIR_LAST(R.string.seyir_action_last, a(" + HF + "::seyirKeyLast)),\n"
      "\tSEYIR_CLOSE(R.string.seyir_action_close, a(" + HF + "::seyirKeyClose)),\n"
      "\t;\n",
      "seyirKeys")
KEY_STRINGS = (
    '    <string name="seyir_action_home">Seyir: Ana sayfa</string>\n'
    '    <string name="seyir_action_tv">Seyir: TV’yi aç</string>\n'
    '    <string name="seyir_action_radio">Seyir: Radyoyu aç</string>\n'
    '    <string name="seyir_action_last">Seyir: Önceki kanala dön</string>\n'
    '    <string name="seyir_action_close">Seyir: Çalanı kapat</string>\n'
)
for res in ("values", "values-tr"):
    patch("fermata/src/main/res/" + res + "/strings.xml",
          "</resources>",
          "    <!-- seyirKeyStrings -->\n" + KEY_STRINGS + "</resources>",
          "seyirKeyStrings")
# Tus atama ekranindaki bozuk Turkce
TRS = "fermata/src/main/res/values-tr/strings.xml"
patch(TRS,
      '    <string name="key_bindings">Anahtar bağlamalar</string>\n'
      '    <string name="key_on_click">Tıklamada</string>\n'
      '    <string name="key_on_long_click">Uzun tıklamada</string>\n'
      '    <string name="key_on_dbl_click">Çift tıklamada</string>\n'
      '    <string name="action_stop">Durmak</string>\n'
      '    <string name="action_play">Oynamak</string>\n',
      '    <string name="key_bindings">Tuş atamaları</string> <!-- seyirTrKeys -->\n'
      '    <string name="key_on_click">Tek basınca</string>\n'
      '    <string name="key_on_long_click">Uzun basınca</string>\n'
      '    <string name="key_on_dbl_click">Çift basınca</string>\n'
      '    <string name="action_stop">Durdur</string>\n'
      '    <string name="action_play">Oynat</string>\n',
      "seyirTrKeys")

# 14) Internet tasarrufu: mobil veride ExoPlayer en fazla 480p, YouTube'da "en yuksek kalite" atlanir
EXO = "modules/exoplayer/src/main/java/me/aap/fermata/engine/exoplayer/ExoPlayerEngine.java"
patch(EXO,
      "\t\tplayer.setMediaItem(m);\n\t\tplayer.prepare();\n",
      "\t\ttry { // seyirDataSaver\n"
      "\t\t\tvar seyirTp = player.getTrackSelectionParameters().buildUpon();\n"
      "\t\t\tif (\"1\".equals(System.getProperty(\"seyir.datasaver\"))) seyirTp.setMaxVideoSize(854, 480).setMaxVideoBitrate(1500000);\n"
      "\t\t\telse seyirTp.setMaxVideoSize(Integer.MAX_VALUE, Integer.MAX_VALUE).setMaxVideoBitrate(Integer.MAX_VALUE);\n"
      "\t\t\tplayer.setTrackSelectionParameters(seyirTp.build());\n"
      "\t\t} catch (Throwable ignore) {\n\t\t}\n"
      "\t\tplayer.setMediaItem(m);\n\t\tplayer.prepare();\n",
      "seyirDataSaver")
patch(YME,
      "\t\tif (!web.getAddon().autoHighestQuality()) {\n",
      "\t\tif (!web.getAddon().autoHighestQuality() || " + HF + ".seyirDataSaver()) { // seyirYtSaver\n",
      "seyirYtSaver")

# 15) Yayin hata ile kapaninca: bu kullanicinin durdurmasi degil; Seyir internet gelince yeniden baglansin
patch(MSC,
      "\t\t\t\t.setErrorMessage(PlaybackStateCompat.ERROR_CODE_UNKNOWN_ERROR, msg).build();\n"
      "\t\tsetPlaybackState(state);\n\t\tonStop();\n\t}\n",
      "\t\t\t\t.setErrorMessage(PlaybackStateCompat.ERROR_CODE_UNKNOWN_ERROR, msg).build();\n"
      "\t\tsetPlaybackState(state);\n"
      "\t\t" + HF + ".seyirEngineFailed(i); // seyirEngineFailed\n"
      "\t\t" + HF + ".seyirEnginePause = true;\n"
      "\t\ttry {\n\t\t\tonStop();\n\t\t} finally {\n"
      "\t\t\t" + HF + ".seyirEnginePause = false;\n\t\t}\n\t}\n",
      "seyirEngineFailed")

# 16) Seyir Uygulamalar: telefon arkadayken Android "ekran paylasimi" sorusunu acmaya izin vermiyor,
#     arac mavi ekranda bekliyor. Soru ekrani 1,5 sn icinde acilmazsa telefona bildirim gelsin;
#     bildirime dokununca soru ekrani acilir.
PA = "fermata/src/auto/java/me/aap/fermata/auto/ProjectionActivity.java"
patch(PA,
      "\t\t\tapp.startActivity(intent);\n\t\t} catch (Exception err) {\n"
      "\t\t\tLog.e(err, \"Failed to start ProjectionActivity\");\n",
      "\t\t\ttry {\n\t\t\t\tapp.startActivity(intent);\n\t\t\t} catch (Exception blocked) {\n"
      "\t\t\t\tLog.e(blocked, \"ProjectionActivity blocked\");\n\t\t\t}\n"
      "\t\t\tapp.getHandler().schedule(() -> { // seyirProjNotify\n"
      "\t\t\t\tif ((promise != p) || starting || p.isDone()) return;\n"
      "\t\t\t\tif (me.aap.fermata.ui.fragment.HomeFragment.seyirShizukuReady()) {\n"
      "\t\t\t\t\tnew Thread(() -> me.aap.fermata.ui.fragment.HomeFragment.seyirShell(\"am start -n \"\n"
      "\t\t\t\t\t\t\t+ app.getPackageName() + \"/me.aap.fermata.auto.ProjectionActivity\")).start();\n"
      "\t\t\t\t\tapp.getHandler().schedule(() -> {\n"
      "\t\t\t\t\t\tif ((promise == p) && !starting && !p.isDone()) seyirNotify(app);\n"
      "\t\t\t\t\t}, 2500);\n"
      "\t\t\t\t} else seyirNotify(app);\n"
      "\t\t\t}, 1500);\n"
      "\t\t} catch (Exception err) {\n"
      "\t\t\tLog.e(err, \"Failed to start ProjectionActivity\");\n",
      "seyirProjNotify")
patch(PA,
      "\t@Override\n\tprotected void onStart() {\n\t\tsuper.onStart();\n",
      "\tprivate static final int SEYIR_NID = 7301;\n\n"
      "\tstatic void seyirNotify(android.content.Context app) {\n"
      "\t\ttry {\n"
      "\t\t\tvar nm = (android.app.NotificationManager) app.getSystemService(NOTIFICATION_SERVICE);\n"
      "\t\t\tif (nm == null) return;\n"
      "\t\t\tif (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) nm.createNotificationChannel(\n"
      "\t\t\t\t\tnew android.app.NotificationChannel(\"SeyirMirrorAsk\", \"Seyir Uygulamalar\",\n"
      "\t\t\t\t\t\t\tandroid.app.NotificationManager.IMPORTANCE_HIGH));\n"
      "\t\t\tvar i = new Intent(app, ProjectionActivity.class);\n"
      "\t\t\ti.setFlags(FLAG_ACTIVITY_NEW_TASK);\n"
      "\t\t\tvar pi = android.app.PendingIntent.getActivity(app, SEYIR_NID, i,\n"
      "\t\t\t\t\tandroid.app.PendingIntent.FLAG_IMMUTABLE | android.app.PendingIntent.FLAG_UPDATE_CURRENT);\n"
      "\t\t\tvar n = new androidx.core.app.NotificationCompat.Builder(app, \"SeyirMirrorAsk\")\n"
      "\t\t\t\t\t.setSmallIcon(R.drawable.notification).setContentTitle(\"Seyir Uygulamalar\")\n"
      "\t\t\t\t\t.setContentText(\"Araç ekranı için dokunun: Tüm ekran → Şimdi başlat\")\n"
      "\t\t\t\t\t.setPriority(androidx.core.app.NotificationCompat.PRIORITY_MAX)\n"
      "\t\t\t\t\t.setCategory(androidx.core.app.NotificationCompat.CATEGORY_CALL)\n"
      "\t\t\t\t\t.setContentIntent(pi).setFullScreenIntent(pi, true).setAutoCancel(true)\n"
      "\t\t\t\t\t.setTimeoutAfter(120000).build();\n"
      "\t\t\tnm.notify(SEYIR_NID, n);\n"
      "\t\t} catch (Throwable err) {\n\t\t\tLog.e(err, \"Seyir notify failed\");\n\t\t}\n\t}\n\n"
      "\t@Override\n\tprotected void onStart() {\n\t\tsuper.onStart();\n"
      "\t\ttry { // seyirProjCancel\n"
      "\t\t\tvar nm = (android.app.NotificationManager) getSystemService(NOTIFICATION_SERVICE);\n"
      "\t\t\tif (nm != null) nm.cancel(SEYIR_NID);\n"
      "\t\t} catch (Throwable ignore) {\n\t\t}\n",
      "seyirProjCancel")

# 17) Shizuku: ADB yetkisiyle kalici "ekran paylasimi" izni ve arka plandan soru ekranini acma
patch("fermata/build.gradle",
      "    implementation project(':utils')\n",
      "    implementation project(':utils')\n"
      "    implementation 'dev.rikka.shizuku:api:13.1.5' // seyirShizukuDep\n"
      "    implementation 'dev.rikka.shizuku:provider:13.1.5'\n",
      "seyirShizukuDep")
patch("fermata/src/main/AndroidManifest.xml",
      "    </application>",
      "        <!-- seyirShizukuProvider -->\n"
      "        <provider\n"
      "            android:name=\"rikka.shizuku.ShizukuProvider\"\n"
      "            android:authorities=\"${applicationId}.shizuku\"\n"
      "            android:enabled=\"true\"\n"
      "            android:exported=\"true\"\n"
      "            android:multiprocess=\"false\"\n"
      "            android:permission=\"android.permission.INTERACT_ACROSS_USERS_FULL\" />\n"
      "    </application>",
      "seyirShizukuProvider")

# 18) Tus atamalari: tus adlari Turkce (MEDIA_PLAY -> Oynat tuşu ...) ve kalan eylem adlari
patch("fermata/src/main/java/me/aap/fermata/ui/fragment/SettingsFragment.java",
      "sub2 = sub1.subSet(o -> o.ctitle = k.name());",
      "sub2 = sub1.subSet(o -> o.ctitle = HomeFragment.seyirKeyName(k.name())); // seyirKeyNames",
      "seyirKeyNames")
# Ayar listesi Seyir gorunumunde (levha satirlar, ac/kapa dugmeleri)
patch("fermata/src/main/java/me/aap/fermata/ui/fragment/SettingsFragment.java",
      "\t\t\tlistView.setAdapter(adapter);\n",
      "\t\t\tHomeFragment.seyirPrefs(this, listView); // seyirPrefsHook\n\t\t\tlistView.setAdapter(adapter);\n",
      "seyirPrefsHook")
for name, old, new in (("action_prev", "Öncekini oynat", "Önceki"), ("action_next", "Sonrakini çal", "Sonraki"),
                       ("action_play_pause", "Oynat durdur", "Oynat / Duraklat"), ("action_rw", "Geri sarma", "Geri sar"),
                       ("action_vol_mute_unmute", "Sesi Kapat/Sesi Aç", "Sesi kapat / aç"),
                       ("action_activate_voice_ctrl", "Ses kontrolünü etkinleştir", "Sesli asistan"),
                       ("action_exit", "çıkış", "Çıkış")):
    patch(TRS, f'name="{name}">{old}<', f'name="{name}">{new}<', f'name="{name}">{new}<')
patch(TRS, "</resources>",
      '    <string name="action_prev_folder">Önceki klasör</string> <!-- seyirTrFolder -->\n'
      '    <string name="action_next_folder">Sonraki klasör</string>\n</resources>',
      "seyirTrFolder")

# 19) Liste ana sayfadayken olusunca "liste" duzeni aliyor, simgeler ise "izgara" geliyor:
#     her satirda tek dev simge. Duzen, aktif sayfanin izgara ayariyla uyusmuyorsa hemen duzelt.
patch(MILV,
      "\tprivate void seyirFixSpan(int w) {\n",
      "\t@Override\n"
      "\tprotected void onLayout(boolean changed, int l, int t, int r, int b) { // seyirGridSync\n"
      "\t\tsuper.onLayout(changed, l, t, r, b);\n"
      "\t\tMainActivityDelegate.getActivityDelegate(getContext()).onSuccess(a -> {\n"
      "\t\t\tif (a.isGridView() == (getLayoutManager() instanceof GridLayoutManager)) return;\n"
      "\t\t\tpost(() -> {\n"
      "\t\t\t\tboolean g = a.isGridView();\n"
      "\t\t\t\tif (g == (getLayoutManager() instanceof GridLayoutManager)) return;\n"
      "\t\t\t\tContext c = getContext();\n"
      "\t\t\t\tconfigure(c.getResources().getConfiguration());\n"
      "\t\t\t\tgetRecycledViewPool().clear(); // eski dev simgeler yeniden kullanilmasin\n"
      "\t\t\t});\n"
      "\t\t});\n"
      "\t}\n\n"
      "\tprivate void seyirFixSpan(int w) {\n",
      "seyirGridSync")

# 20) Boncuk gorunum: TV / radyo kanal listeleri, Ayarlar satirlari ve acilan menuler
#     kabarik, parlak kartlar olsun (ana sayfadaki gibi). Uygulamanin kendi kaynaklari
#     kutuphanedeki ayni adli cizimlerin yerine gecer.
def bubble_xml(c0, c1, c2, edge):
    return f'''<?xml version="1.0" encoding="UTF-8"?>
<!-- seyirBubble -->
<ripple xmlns:android="http://schemas.android.com/apk/res/android"
    android:color="?attr/rippleColor">
    <item android:id="@android:id/mask">
        <shape android:shape="rectangle">
            <solid android:color="?attr/rippleColor" />
            <corners android:radius="?attr/cornerRadius" />
        </shape>
    </item>
    <item android:id="@android:id/background">
        <layer-list>
            <item>
                <shape>
                    <gradient android:angle="315" android:startColor="{c0}"
                        android:centerColor="{c1}" android:endColor="{c2}" />
                    <corners android:radius="?attr/cornerRadius" />
                </shape>
            </item>
            <item>
                <shape>
                    <gradient android:angle="270" android:centerY="0.45"
                        android:startColor="#73FFFFFF" android:centerColor="#14FFFFFF"
                        android:endColor="#00FFFFFF" />
                    <corners android:radius="?attr/cornerRadius" />
                </shape>
            </item>
            <item>
                <shape>
                    <gradient android:angle="270" android:centerY="0.6"
                        android:startColor="#00000000" android:centerColor="#00000000"
                        android:endColor="#73000000" />
                    <corners android:radius="?attr/cornerRadius" />
                </shape>
            </item>
            <item>
                <shape>
                    <solid android:color="#00000000" />
                    <stroke android:width="1.5dp" android:color="{edge}" />
                    <corners android:radius="?attr/cornerRadius" />
                </shape>
            </item>
        </layer-list>
    </item>
</ripple>
'''

DR = f"{root}/fermata/src/main/res/drawable"
# Kanal listeleri (TV, radyo, klasorler): mor-mavi
# Tasarim A: kartlar soldan (logo) saga (oynatici) dogru seffaflasir (seyirFadeCards)
open(f"{DR}/media_item_bg.xml", "w", encoding="utf-8").write('''<?xml version="1.0" encoding="UTF-8"?>
<!-- seyirBubble seyirFadeCards -->
<ripple xmlns:android="http://schemas.android.com/apk/res/android"
    android:color="?attr/rippleColor">
    <item android:id="@android:id/mask">
        <shape android:shape="rectangle">
            <solid android:color="?attr/rippleColor" />
            <corners android:radius="?attr/cornerRadius" />
        </shape>
    </item>
    <item android:id="@android:id/background">
        <layer-list>
            <item>
                <shape>
                    <gradient android:angle="0" android:startColor="#99505563"
                        android:centerColor="#4D32353F" android:endColor="#0024262D" />
                    <corners android:radius="?attr/cornerRadius" />
                </shape>
            </item>
            <item>
                <shape>
                    <gradient android:angle="0" android:startColor="#26FFFFFF"
                        android:centerColor="#08FFFFFF" android:endColor="#00FFFFFF" />
                    <corners android:radius="?attr/cornerRadius" />
                </shape>
            </item>
            <item>
                <shape>
                    <solid android:color="#00000000" />
                    <stroke android:width="1dp" android:color="#4D8E95A3" />
                    <corners android:radius="?attr/cornerRadius" />
                </shape>
            </item>
        </layer-list>
    </item>
</ripple>
''')
# Ayarlar satirlari ve menuler: mavi-turkuaz, altin kenar
open(f"{DR}/box_secondary.xml", "w", encoding="utf-8").write(
    bubble_xml("#FF33363F", "#FF24262D", "#FF17181C", "#805C616D"))
print("Uygulandi: seyirBubble")
patch("depends/utils/src/main/java/me/aap/utils/ui/menu/OverlayMenuItemView.java",
      "setBackgroundResource(R.drawable.focusable_shape_transparent);",
      "setBackgroundResource(R.drawable.box_secondary); // seyirBubbleMenu\n"
      "\t\tpost(() -> { // boncuklar birbirine yapismasin\n"
      "\t\t\tif (getLayoutParams() instanceof android.view.ViewGroup.MarginLayoutParams m) {\n"
      "\t\t\t\tint g = (int) (4 * getResources().getDisplayMetrics().density);\n"
      "\t\t\t\tm.setMargins(g, g, g, g);\n"
      "\t\t\t\tsetLayoutParams(m);\n"
      "\t\t\t}\n"
      "\t\t});",
      "seyirBubbleMenu")

# 21) Hazir ayarlar: radyo listesi (TV listesi YOK: herkes kendi listesini ekler), favoriler ve ana sayfa duzeni uygulamayla gelsin.
#     Yalnizca ILK kurulumda (hic ayar yokken) bir kez yuklenir; kullanici silerse geri gelmez.
import os, shutil
SEED_SRC = os.path.join(os.path.dirname(os.path.abspath(__file__)), "seed")
SEED_DST = f"{root}/fermata/src/main/assets/seyir_seed"
os.makedirs(SEED_DST, exist_ok=True)
for f in os.listdir(SEED_SRC):
    if f.endswith(".xml"):
        shutil.copy(os.path.join(SEED_SRC, f), os.path.join(SEED_DST, f))
open(f"{root}/fermata/src/main/java/me/aap/fermata/SeyirSeed.java", "w", encoding="utf-8").write('''package me.aap.fermata;

import android.content.Context;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;

/** Seyir: ilk kurulumda hazir radyo listesini ve ayarlari yukler (TV listesi yok) (bir kez). */
public final class SeyirSeed {
	public static void apply(Context ctx) {
		try {
			File dir = new File(ctx.getApplicationInfo().dataDir, "shared_prefs");
			File marker = new File(dir, "seyir_seed_done.xml");
			if (marker.exists()) return;
			// Daha once kullanilmis (ayarlari olan) uygulamaya dokunma
			boolean fresh = !new File(dir, "fermata.xml").exists() && !new File(dir, "tvm3u.xml").exists()
					&& !new File(dir, "m3u.xml").exists();
			if (!dir.exists()) dir.mkdirs();
			if (fresh) {
				String[] names = ctx.getAssets().list("seyir_seed");
				if (names != null) {
					for (String n : names) {
						File out = new File(dir, n);
						if (out.exists()) continue;
						try (InputStream in = ctx.getAssets().open("seyir_seed/" + n);
								 OutputStream os = new FileOutputStream(out)) {
							byte[] b = new byte[8192];
							for (int r; (r = in.read(b)) > 0; ) os.write(b, 0, r);
						}
					}
				}
			}
			try (OutputStream os = new FileOutputStream(marker)) {
				os.write("<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\\n<map />\\n".getBytes("UTF-8"));
			}
		} catch (Throwable ignore) {
		}
	}
}
''')
print("Uygulandi: seyirSeedFiles")
patch("fermata/src/main/java/me/aap/fermata/FermataApplication.java",
      "\tpublic void onCreate() {\n\t\tsuper.onCreate();\n",
      "\tpublic void onCreate() {\n\t\tSeyirSeed.apply(this); // seyirSeed\n\t\tsuper.onCreate();\n",
      "seyirSeed")

# 22) Dokununca kucul (ana sayfadaki gibi): kanal / klasor ogeleri, Ayarlar satirlari, menuler
PRESS = ("\t\tsetOnTouchListener((pv, pe) -> { // seyirPress\n"
         "\t\t\tint pa = pe.getActionMasked();\n"
         "\t\t\tif (pa == android.view.MotionEvent.ACTION_DOWN) pv.animate().scaleX(0.9f).scaleY(0.9f).setDuration(80).start();\n"
         "\t\t\telse if ((pa == android.view.MotionEvent.ACTION_UP) || (pa == android.view.MotionEvent.ACTION_CANCEL))\n"
         "\t\t\t\tpv.animate().scaleX(1f).scaleY(1f).setDuration(140).start();\n"
         "\t\t\treturn false;\n"
         "\t\t});\n")
MIV = "fermata/src/main/java/me/aap/fermata/ui/view/MediaItemView.java"
patch(MIV,
      "\t\tsetBackgroundResource(R.drawable.media_item_bg);\n\t\tsetFocusable(true);\n\t}\n",
      "\t\tsetBackgroundResource(R.drawable.media_item_bg);\n\t\tsetFocusable(true);\n" + PRESS + "\t}\n",
      "seyirPress")
patch("depends/utils/src/main/java/me/aap/utils/pref/PreferenceViewAdapter.java",
      "\t\tv.setBackgroundResource(R.drawable.box_secondary);\n",
      "\t\tv.setBackgroundResource(R.drawable.box_secondary);\n" + PRESS.replace("\t\tsetOnTouchListener", "\t\tv.setOnTouchListener"),
      "seyirPress")
patch("depends/utils/src/main/java/me/aap/utils/ui/menu/OverlayMenuItemView.java",
      "setBackgroundResource(R.drawable.box_secondary); // seyirBubbleMenu\n",
      "setBackgroundResource(R.drawable.box_secondary); // seyirBubbleMenu\n" + PRESS,
      "seyirPress")

# 23) Radyo kanallarinda yayin adresi (http://...) yazmasin: sadece ad ve logo
patch(MIV,
      "\t\t\t\t\t\tgetSubtitle().setText(md.getSubtitle());\n",
      "\t\t\t\t\t\tCharSequence seyirSub = md.getSubtitle(); // seyirNoUrl\n"
      "\t\t\t\t\t\tif ((seyirSub != null) && (seyirSub.toString().contains(\"://\")\n"
      "\t\t\t\t\t\t\t\t|| seyirSub.toString().startsWith(\"www.\"))) seyirSub = \"\";\n"
      "\t\t\t\t\t\tgetSubtitle().setText(seyirSub);\n"
      "\t\t\t\t\t\tgetSubtitle().setVisibility((seyirSub == null) || (seyirSub.length() == 0) ? GONE : VISIBLE);\n",
      "seyirNoUrl")

# 24) Liste gorunumunde bazi kanallar dev (izgara) kutu gibi gorunuyordu: izgara <-> liste
#     degisince yalniz ekrandaki ogeler yenileniyor, geri donusum havuzundaki eski ogeler
#     izgara duzeninde kalip listede tekrar kullaniliyordu. Oge baglanirken duzeni kontrol et.
patch(MIV,
      "\tpublic void applyLayout(Context ctx, boolean grid, float size) {\n\t\tremoveAllViews();\n",
      "\tpublic boolean seyirGrid; // seyirLayoutFix\n\n"
      "\tpublic void applyLayout(Context ctx, boolean grid, float size) {\n\t\tseyirGrid = grid;\n\t\tremoveAllViews();\n",
      "seyirLayoutFix")
patch(MILV,
      "\tpublic boolean isSelectionActive() {\n",
      "\tpublic boolean seyirIsGrid() { // seyirLayoutFix\n\t\treturn grid;\n\t}\n\n"
      "\tpublic boolean isSelectionActive() {\n",
      "seyirLayoutFix")
patch("fermata/src/main/java/me/aap/fermata/ui/view/MediaItemViewHolder.java",
      "\t\twrapper.setViewHolder(this);\n\t\tgetItemView().rebind(old, wrapper);\n",
      "\t\twrapper.setViewHolder(this);\n"
      "\t\tMediaItemView seyirV = getItemView(); // seyirLayoutFix\n"
      "\t\tMediaItemListView seyirL = getListView();\n"
      "\t\tif ((seyirL != null) && (seyirV.seyirGrid != seyirL.seyirIsGrid())) {\n"
      "\t\t\tme.aap.fermata.ui.activity.MainActivityDelegate seyirA =\n"
      "\t\t\t\t\tme.aap.fermata.ui.activity.MainActivityDelegate.get(seyirV.getContext());\n"
      "\t\t\tseyirV.applyLayout(seyirV.getContext(), seyirL.seyirIsGrid(), seyirA.getPrefs().getTextIconSizePref(seyirA));\n"
      "\t\t\tif (old == wrapper) old = null;\n"
      "\t\t}\n"
      "\t\tseyirV.rebind(old, wrapper);\n",
      "seyirLayoutFix")

# 17) Harita kartında telefon ekranı: Seyir arkadayken ekran paylaşımı ekranı açılamıyor, telefona
#     bildirim gidiyordu (Haritalar'ı her seferinde telefondan açmak gerekiyordu). Görünmez pencereyle
#     arka plan engelini aşarak aç; açılmazsa eski yol (Shizuku / bildirim) devam eder.
patch(PA,
      "\t\t\t\tapp.startActivity(intent);\n\t\t\t} catch (Exception blocked) {\n",
      "\t\t\t\tme.aap.fermata.ui.fragment.HomeFragment.seyirStartActivity(app, intent); // seyirProjOverlay\n"
      "\t\t\t} catch (Exception blocked) {\n",
      "seyirProjOverlay")


# 19) Mesajlar: Fermata'nın bildirim dinleyicisi mesaj bildirimlerini de Seyir'e iletsin
patch("fermata/src/main/java/me/aap/fermata/media/service/MediaSessionListener.java",
      "public class MediaSessionListener extends NotificationListenerService {\n}",
      "public class MediaSessionListener extends NotificationListenerService {\n"
      "\t@Override // seyirMsgHook\n"
      "\tpublic void onNotificationPosted(android.service.notification.StatusBarNotification sbn) {\n"
      "\t\ttry {\n"
      "\t\t\tme.aap.fermata.ui.fragment.HomeFragment.seyirNotif(sbn);\n"
      "\t\t} catch (Throwable ignore) {\n"
      "\t\t}\n"
      "\t}\n"
      "}",
      "seyirMsgHook")
patch("fermata/src/main/AndroidManifest.xml",
      'android:value="conversations|alerting|ongoing|silent" />',
      'android:value="ongoing" /><!-- seyirMsgFilter -->',
      "seyirMsgFilter")


# 20) YouTube Müzik uygulamayla: müzik servislerini görebilmek için (paket görünürlüğü)
patch("fermata/src/main/AndroidManifest.xml",
      "    <queries>\n",
      "    <queries>\n        <intent><action android:name=\"android.media.browse.MediaBrowserService\" /></intent><!-- seyirMusicQ -->\n",
      "seyirMusicQ")


# 21) Arka ekran (Shizuku UserService): sınıf adı ve kurucuları küçültmede silinmesin
patch("proguard-rules.pro",
      "-keep class me.aap.fermata.auto.** { *; }\n",
      "-keep class me.aap.fermata.auto.** { *; }\n"
      "-keep class me.aap.fermata.ui.fragment.HomeFragment$VdService { *; } # seyirVdKeep\n",
      "seyirVdKeep")

# Seyir: direksiyon / arac ekrani medya dugmeleri, Fermata'da bir sey calmiyorsa YouTube Muzik'i
# kontrol etsin (seyirYtmBtn)
patch(MSC,
      "\t\tme.aap.fermata.ui.fragment.HomeFragment.seyirPlayRequested(); // seyirPlayReq\n",
      "\t\tme.aap.fermata.ui.fragment.HomeFragment.seyirPlayRequested(); // seyirPlayReq\n"
      "\t\tif (me.aap.fermata.ui.fragment.HomeFragment.seyirYtmMedia(1, getEngine() != null)) return; // seyirYtmBtn1\n",
      "seyirYtmBtn1")
patch(MSC,
      "\t\tme.aap.fermata.ui.fragment.HomeFragment.seyirPauseRequested(); // seyirPauseReq\n",
      "\t\tme.aap.fermata.ui.fragment.HomeFragment.seyirPauseRequested(); // seyirPauseReq\n"
      "\t\tif (me.aap.fermata.ui.fragment.HomeFragment.seyirYtmMedia(2, getEngine() != null)) return; // seyirYtmBtn2\n",
      "seyirYtmBtn2")
patch(MSC,
      "\tpublic void onSkipToNext() {\n",
      "\tpublic void onSkipToNext() {\n"
      "\t\tif (me.aap.fermata.ui.fragment.HomeFragment.seyirYtmMedia(3, getEngine() != null)) return; // seyirYtmBtn3\n",
      "seyirYtmBtn3")
patch(MSC,
      "\tpublic void onSkipToPrevious() {\n",
      "\tpublic void onSkipToPrevious() {\n"
      "\t\tif (me.aap.fermata.ui.fragment.HomeFragment.seyirYtmMedia(4, getEngine() != null)) return; // seyirYtmBtn4\n",
      "seyirYtmBtn4")

# Seyir Telefon: arama, son aramalar ve rehber izinleri (seyirPhonePerms)
patch("fermata/src/main/AndroidManifest.xml",
      "    <queries>\n",
      "    <uses-permission android:name=\"android.permission.READ_CONTACTS\" />\n"
      "    <uses-permission android:name=\"android.permission.READ_CALL_LOG\" />\n"
      "    <uses-permission android:name=\"android.permission.CALL_PHONE\" />\n"
      "    <!-- seyirPhonePerms -->\n"
      "    <queries>\n",
      "seyirPhonePerms")

# Seyir Mesajlar: sesle yeni SMS (seyirSmsPerm)
patch("fermata/src/main/AndroidManifest.xml",
      "    <!-- seyirPhonePerms -->\n",
      "    <uses-permission android:name=\"android.permission.SEND_SMS\" />\n"
      "    <!-- seyirPhonePerms --><!-- seyirSmsPerm -->\n",
      "seyirSmsPerm")

# Seyir Mesajlar: eski SMS'ler (seyirReadSms)
patch("fermata/src/main/AndroidManifest.xml",
      "    <!-- seyirPhonePerms --><!-- seyirSmsPerm -->\n",
      "    <uses-permission android:name=\"android.permission.READ_SMS\" />\n"
      "    <!-- seyirPhonePerms --><!-- seyirSmsPerm --><!-- seyirReadSms -->\n",
      "seyirReadSms")
# Seyir Mesajlar: WhatsApp'ta Gonder'e erisilebilirlik hizmetiyle basma (seyirA11yHook)
patch("fermata/src/auto/java/me/aap/fermata/auto/AccessibilityEventDispatcherService.java",
      "\t\tvar type = event.getEventType();\n",
      "\t\tvar type = event.getEventType();\n"
      "\t\tme.aap.fermata.ui.fragment.HomeFragment.seyirA11y(this, event); // seyirA11yHook\n",
      "seyirA11yHook")

# Seyir Mesajlar: bildirim dinleyicisi baglaninca bekleyen mesajlar da alinsin (seyirNotifConn)
patch("fermata/src/main/java/me/aap/fermata/media/service/MediaSessionListener.java",
      "\t@Override // seyirMsgHook\n",
      "\t@Override // seyirNotifConn\n"
      "\tpublic void onListenerConnected() {\n"
      "\t\tsuper.onListenerConnected();\n"
      "\t\ttry {\n"
      "\t\t\tme.aap.fermata.ui.fragment.HomeFragment.seyirNotifConnected(this);\n"
      "\t\t} catch (Throwable ignore) {\n"
      "\t\t}\n"
      "\t}\n\n"
      "\t@Override\n"
      "\tpublic void onListenerDisconnected() {\n"
      "\t\ttry {\n"
      "\t\t\tme.aap.fermata.ui.fragment.HomeFragment.seyirNotifConnected(null);\n"
      "\t\t} catch (Throwable ignore) {\n"
      "\t\t}\n"
      "\t\tsuper.onListenerDisconnected();\n"
      "\t}\n\n"
      "\t@Override // seyirMsgHook\n",
      "seyirNotifConn")

# Seyir Mesajlar: kendi bildirim dinleyicisi (butun turler), Fermata'ninki "hicbir tur" ile izinlendigi icin
# Samsung'da WhatsApp bildirimlerini alamiyordu (seyirMsgListener)
patch("fermata/src/main/AndroidManifest.xml",
      "        <service\n            android:name=\"me.aap.fermata.media.service.MediaSessionListener\"",
      "        <service\n"
      "            android:name=\"me.aap.fermata.ui.fragment.HomeFragment$SeyirNotifService\"\n"
      "            android:exported=\"true\"\n"
      "            android:label=\"Seyir Mesajlar\"\n"
      "            android:permission=\"android.permission.BIND_NOTIFICATION_LISTENER_SERVICE\">\n"
      "            <intent-filter>\n"
      "                <action android:name=\"android.service.notification.NotificationListenerService\" />\n"
      "            </intent-filter>\n"
      "            <!-- seyirMsgListener -->\n"
      "        </service>\n\n"
      "        <service\n            android:name=\"me.aap.fermata.media.service.MediaSessionListener\"",
      "seyirMsgListener")
patch("proguard-rules.pro",
      "-keep class me.aap.fermata.ui.fragment.HomeFragment$VdService { *; } # seyirVdKeep\n",
      "-keep class me.aap.fermata.ui.fragment.HomeFragment$VdService { *; } # seyirVdKeep\n"
      "-keep class me.aap.fermata.ui.fragment.HomeFragment$SeyirNotifService { *; } # seyirMsgKeep\n",
      "seyirMsgKeep")

# Seyir: gelen aramayi Seyir'den acma / reddetme (seyirAnswerCalls)
patch("fermata/src/main/AndroidManifest.xml",
      "    <!-- seyirPhonePerms --><!-- seyirSmsPerm --><!-- seyirReadSms -->\n",
      "    <uses-permission android:name=\"android.permission.ANSWER_PHONE_CALLS\" />\n"
      "    <!-- seyirPhonePerms --><!-- seyirSmsPerm --><!-- seyirReadSms --><!-- seyirAnswerCalls -->\n",
      "seyirAnswerCalls")

# Seyir: WhatsApp videolarini oynatmak icin dosya erisimi (seyirAllFiles)
patch("fermata/src/main/AndroidManifest.xml",
      "    <!-- seyirPhonePerms --><!-- seyirSmsPerm --><!-- seyirReadSms --><!-- seyirAnswerCalls -->\n",
      "    <uses-permission android:name=\"android.permission.MANAGE_EXTERNAL_STORAGE\" />\n"
      "    <!-- seyirPhonePerms --><!-- seyirSmsPerm --><!-- seyirReadSms --><!-- seyirAnswerCalls --><!-- seyirAllFiles -->\n",
      "seyirAllFiles")

# Seyir: park suresi hatirlatmasi (seyirParkAlarm)
patch("fermata/src/main/AndroidManifest.xml",
      "            <!-- seyirMsgListener -->\n        </service>\n",
      "            <!-- seyirMsgListener -->\n        </service>\n"
      "        <receiver android:name=\"me.aap.fermata.ui.fragment.HomeFragment$ParkAlarm\" android:exported=\"false\" /><!-- seyirParkAlarm -->\n",
      "seyirParkAlarm")
patch("proguard-rules.pro",
      "-keep class me.aap.fermata.ui.fragment.HomeFragment$SeyirNotifService { *; } # seyirMsgKeep\n",
      "-keep class me.aap.fermata.ui.fragment.HomeFragment$SeyirNotifService { *; } # seyirMsgKeep\n"
      "-keep class me.aap.fermata.ui.fragment.HomeFragment$ParkAlarm { *; } # seyirParkKeep\n",
      "seyirParkKeep")

# Seyir: YouTube tam ekranda sonraki videolar paneli (seyirFsHook)
patch("modules/web/src/main/java/me/aap/fermata/addon/web/FermataChromeClient.java",
      "\t\tsetFullScreen(a, true);\n",
      "\t\tsetFullScreen(a, true);\n"
      "\t\ttry { me.aap.fermata.ui.fragment.HomeFragment.seyirFsShown(view, getWebView()); } catch (Throwable ignore) {} // seyirFsHook\n",
      "seyirFsHook")
patch("modules/web/src/main/java/me/aap/fermata/addon/web/FermataChromeClient.java",
      "\t\tsetFullScreen(a, false);\n",
      "\t\tsetFullScreen(a, false);\n"
      "\t\ttry { me.aap.fermata.ui.fragment.HomeFragment.seyirFsHidden(); } catch (Throwable ignore) {} // seyirFsHook2\n",
      "seyirFsHook2")

# Seyir: internetsiz "Hey Jarvis" uyandirma (Vosk) - muzik calarken de dinler, sesi kesmez (seyirVoskDep)
patch("fermata/build.gradle",
      "    implementation 'dev.rikka.shizuku:provider:13.1.5'\n",
      "    implementation 'dev.rikka.shizuku:provider:13.1.5'\n"
      "    implementation 'com.alphacephei:vosk-android:0.3.47@aar' // seyirVoskDep\n"
      "    implementation 'net.java.dev.jna:jna:5.13.0@aar'\n",
      "seyirVoskDep")
patch("proguard-rules.pro",
      "-keep class me.aap.fermata.ui.fragment.HomeFragment$ParkAlarm { *; } # seyirParkKeep\n",
      "-keep class me.aap.fermata.ui.fragment.HomeFragment$ParkAlarm { *; } # seyirParkKeep\n"
      "-keep class com.sun.jna.** { *; } # seyirVoskKeep\n"
      "-keepclassmembers class * extends com.sun.jna.** { public *; }\n"
      "-keep class org.vosk.** { *; }\n"
      "-dontwarn java.awt.**\n",
      "seyirVoskKeep")

# Seyir: Fermata'nin kendi alt menusu (klasor, favori, liste...) hic gorunmesin. Acilista bir an
# gorunup bazen altta kalici kaliyordu; Seyir'in kendi alt cubugu var. (seyirNoNavBar)
patch("fermata/src/main/java/me/aap/fermata/ui/view/FermataNavBarView.java",
      "\tprotected boolean interceptTouchEvent(MotionEvent e) {\n",
      "\t@Override\n"
      "\tpublic void setVisibility(int visibility) { // seyirNoNavBar\n"
      "\t\tsuper.setVisibility(GONE);\n"
      "\t}\n\n"
      "\t@Override\n"
      "\tprotected void onMeasure(int w, int h) {\n"
      "\t\tsuper.setVisibility(GONE);\n"
      "\t\tsetMeasuredDimension(0, 0);\n"
      "\t}\n\n"
      "\tprotected boolean interceptTouchEvent(MotionEvent e) {\n",
      "seyirNoNavBar")
# Acilista eski oynatici paneli de gizli baslasin (Seyir kendi oynaticisini kurana kadar gorunuyordu)
patch(MAD,
      "\t\tcontrolPanel.bind(getMediaServiceBinder());\n",
      "\t\tcontrolPanel.bind(getMediaServiceBinder());\n"
      "\t\tme.aap.fermata.ui.fragment.HomeFragment.seyirEarly(this); // seyirEarlyHide\n",
      "seyirEarlyHide")

# Seyir: arac direksiyon / ses tusuyla acilan asistan da Seyir'in asistani olsun (eski Fermata gorunumu cikmasin) (seyirVoiceKey)
patch(MAD,
      "\tpublic void startVoiceAssistant() {\n",
      "\tpublic void startVoiceAssistant() {\n"
      "\t\ttry { if (me.aap.fermata.ui.fragment.HomeFragment.seyirVoiceKey(this)) return; } catch (Throwable ignore) {} // seyirVoiceKey\n",
      "seyirVoiceKey")

# Seyir: dolandiricilara karsi arama suzgeci (seyirCallGuard)
patch("fermata/src/main/AndroidManifest.xml",
      "            <!-- seyirMsgListener -->\n        </service>\n",
      "            <!-- seyirMsgListener -->\n        </service>\n"
      "        <service android:name=\"me.aap.fermata.ui.fragment.HomeFragment$SeyirCallGuard\" android:exported=\"true\"\n"
      "            android:permission=\"android.permission.BIND_SCREENING_SERVICE\">\n"
      "            <intent-filter><action android:name=\"android.telecom.CallScreeningService\" /></intent-filter>\n"
      "        </service><!-- seyirCallGuard -->\n",
      "seyirCallGuard")
patch("proguard-rules.pro",
      "-keep class me.aap.fermata.ui.fragment.HomeFragment$SeyirNotifService { *; } # seyirMsgKeep\n",
      "-keep class me.aap.fermata.ui.fragment.HomeFragment$SeyirNotifService { *; } # seyirMsgKeep\n"
      "-keep class me.aap.fermata.ui.fragment.HomeFragment$SeyirCallGuard { *; } # seyirCallGuardKeep\n",
      "seyirCallGuardKeep")

# Seyir: liste + oynatici ekrani bolmesin, liste oynaticinin ustunde (seyirOverlaySplit)
patch(BL,
      "\t\tgl.setLayoutParams(lp);\n\t\ta.fireBroadcastEvent(MODE_CHANGED);",
      "\t\tgl.setLayoutParams(lp);\n\t\t" + HF + ".seyirOverlaySplit(this, mode == Mode.BOTH); // seyirOverlaySplit\n\t\ta.fireBroadcastEvent(MODE_CHANGED);",
      "seyirOverlaySplit")

# Seyir: kart karuselinde logolar icin SeyirLogos'u disaridan kullanilabilir yap
SLG = "fermata/src/main/java/me/aap/fermata/ui/view/SeyirLogos.java"
patch(SLG,
      "final class SeyirLogos {\n\tinterface Callback {",
      "public final class SeyirLogos { // seyirLogosPublic\n\tpublic interface Callback {",
      "seyirLogosPublic")
patch(SLG,
      "\tstatic void find(Context ctx, String rawName, Callback cb) {",
      "\tpublic static void find(Context ctx, String rawName, Callback cb) { // seyirLogosFindPublic",
      "seyirLogosFindPublic")

# Seyir: VLC yeni yayini hazirlarken (setMedia) ana is parcacigi donuyordu (onceki ag yayini kapanirken
# saniyelerce bekleyebiliyor) -> uygulama "yanit vermiyor" olup kapaniyordu. setMedia arka planda yapilir.
VLE = "modules/vlc/src/main/java/me/aap/fermata/engine/vlc/VlcEngine.java"
patch(VLE,
      "\t\tthis.source = source.prepare();\n\t\tpendingPosition = -1;\n\t\tplayer.setMedia(media);\n\t\tsource.release();\n\t\tif (off > 0) player.setTime(off);\n\t\tlistener.onEnginePrepared(this);\n\t}\n",
      "\t\tthis.source = source.prepare();\n\t\tpendingPosition = -1;\n"
      "\t\tfinal Object prep = this.source; // seyirAsyncSetMedia\n"
      "\t\tSEYIR_EXEC.execute(() -> {\n"
      "\t\t\ttry {\n\t\t\t\tplayer.setMedia(media);\n\t\t\t} catch (Throwable ex) {\n\t\t\t\tandroid.util.Log.e(\"Seyir\", \"setMedia\", ex);\n\t\t\t}\n"
      "\t\t\tSEYIR_MAIN.post(() -> {\n"
      "\t\t\t\tsource.release();\n"
      "\t\t\t\tif (this.source != prep) return; // bu arada baska kanal secildi\n"
      "\t\t\t\tif (off > 0) player.setTime(off);\n"
      "\t\t\t\tlistener.onEnginePrepared(this);\n"
      "\t\t\t});\n\t\t});\n\t}\n\n"
      "\tprivate static final java.util.concurrent.ExecutorService SEYIR_EXEC = java.util.concurrent.Executors.newSingleThreadExecutor();\n"
      "\tprivate static final android.os.Handler SEYIR_MAIN = new android.os.Handler(android.os.Looper.getMainLooper());\n",
      "seyirAsyncSetMedia")

# Seyir: telefondaki sarki calarken yatay ekranda muzik calar (kart karuseli) acilsin
patch(BL,
      "\t\tif ((newItem == null) || !newItem.isVideo() || (eng == null) || !eng.isSplitModeSupported()) {\n\t\t\tsetMode(Mode.FRAME);\n",
      "\t\tif ((newItem == null) || !newItem.isVideo() || (eng == null) || !eng.isSplitModeSupported()) {\n"
      "\t\t\tsetMode(" + HF + ".Deck.musicDeck(newItem, this) ? Mode.BOTH : Mode.FRAME); // seyirMusicDeck\n",
      "seyirMusicDeck")

# Seyir: "Kanal ekle > Baglanti ile liste ekle" M3U ekranini dogrudan acsin
patch("fermata/src/main/java/me/aap/fermata/ui/fragment/FoldersFragment.java",
      "\tpublic void addFolderPicker() {\n",
      "\tpublic void seyirAddM3u() {\n\t\taddFolderVfs(M3U_ID, R.string.m3u_playlist);\n\t}\n\n\tpublic void addFolderPicker() {\n",
      "seyirAddM3u")

# Seyir: goruntusuz yayinda (radyo) olcu 0 gelince video yuzeyi 0 genislige kuculuyor, sonra TV kanali hic baslamiyordu
patch("fermata/src/main/java/me/aap/fermata/ui/view/VideoView.java",
      "\t\tfloat videoHeight = eng.getVideoHeight();\n",
      "\t\tfloat videoHeight = eng.getVideoHeight();\n\t\tif ((videoWidth <= 0) || (videoHeight <= 0)) return; // seyirZeroSize\n",
      "seyirZeroSize")

# Seyir: Ayarlar'in Ark ekrani ayni ayar tanimlarini okusun; kucuk pencereler alttan buyuk dugmelerle acilsin
patch("depends/utils/src/main/java/me/aap/utils/pref/PreferenceSet.java",
      "\tList<Supplier<? extends PreferenceView.Opts>> getPreferences() {\n",
      "\tpublic List<Supplier<? extends PreferenceView.Opts>> seyirPrefs() {\n\t\treturn preferences;\n\t}\n\n"
      "\tList<Supplier<? extends PreferenceView.Opts>> getPreferences() {\n",
      "seyirPrefs")
OMV = "depends/utils/src/main/java/me/aap/utils/ui/menu/OverlayMenuView.java"
patch(OMV,
      "\t\tbuilder.consumer.apply(builder).main().onSuccess(ignore -> {\n",
      "\t\tbuilder.consumer.apply(builder).main().onSuccess(ignore -> {\n"
      "\t\t\tif ((seyirHook != null) && (this.builder == builder)) seyirHook.accept(this, true); // seyirSheetOpen\n",
      "seyirSheetOpen")
patch(OMV,
      "\t\tif (ch != null) ch.menuClosed(this);\n\t\tif (f != null) f.requestFocus();\n",
      "\t\tif (seyirHook != null) seyirHook.accept(this, false); // seyirSheetClose\n"
      "\t\tif (ch != null) ch.menuClosed(this);\n\t\tif (f != null) f.requestFocus();\n",
      "seyirSheetClose")
patch(OMV,
      "\t@Nullable\n\tMenuBuilder builder;\n",
      "\tpublic static java.util.function.BiConsumer<OverlayMenuView, Boolean> seyirHook; // seyirHookField\n\n"
      "\t@Nullable\n\tMenuBuilder builder;\n",
      "seyirHookField")
patch("depends/utils/src/main/java/me/aap/utils/ui/menu/OverlayMenuItemView.java",
      "\t\tsetRightIcon(checked ? R.drawable.check_box : R.drawable.check_box_blank);\n",
      "\t\tsetTag(checked); // seyirChecked\n\t\tsetRightIcon(checked ? R.drawable.check_box : R.drawable.check_box_blank);\n",
      "seyirChecked")

# Altyazi ekrani Seyir temasinda
patch("fermata/src/main/java/me/aap/fermata/ui/fragment/SubtitlesFragment.java",
      "\t\treturn new SubtitlesView(requireContext(), null);\n",
      "\t\tvar seyirV = new SubtitlesView(requireContext(), null); // seyirSubs\n"
      "\t\tHomeFragment.seyirSubs(seyirV);\n"
      "\t\treturn seyirV;\n",
      "seyirSubs")
patch("fermata/src/main/java/me/aap/fermata/ui/view/SubtitlesView.java",
      "\t\t\t\ti.setText(fromHtml(text.getText(), FROM_HTML_MODE_LEGACY));\n",
      "\t\t\t\ti.setText(fromHtml(text.getText(), FROM_HTML_MODE_LEGACY));\n"
      "\t\t\t\tme.aap.fermata.ui.fragment.HomeFragment.seyirSubRow(i, text == active); // seyirSubRow\n",
      "seyirSubRow")

# Yolculuk ozeti: arac ekrani kapaninca yolculuk biter; bildirime dokununca sayfasi acilir
patch("fermata/src/auto/java/me/aap/fermata/auto/MainCarActivity.java",
      "\t\tRailSession.visible(this, false);\n\t\tsuper.onDestroy();\n",
      "\t\tRailSession.visible(this, false);\n\t\tsuper.onDestroy();\n"
      "\t\tme.aap.fermata.ui.fragment.HomeFragment.seyirCarGone(); // seyirCarGone\n",
      "seyirCarGone")
patch(MAD,
      "\t\tsuper.onActivityNewIntent(intent);\n",
      "\t\tsuper.onActivityNewIntent(intent);\n"
      "\t\tme.aap.fermata.ui.fragment.HomeFragment.seyirIntent(this, intent); // seyirIntent\n",
      "seyirIntent")
