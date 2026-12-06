package com.karaoketune.app;

import android.Manifest;
import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.ClipData;
import android.content.ContentValues;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.media.MediaPlayer;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {

    private static final int REQ_PERMS = 1, REQ_CAPTURE = 2;

    // Un color de texto distinto para cada ventana
    private static final int[] COLORS = {
            0xFFFFFFFF,   // 01 Grabar   - blanco
            0xFFFFC72C,   // 02 Tono     - amarillo
            0xFF4D7CFF,   // 03 Espacio  - azul
            0xFFFF3B30,   // 04 Color    - rojo
            0xFF1ED6C3,   // 05 Mezcla   - turquesa
            0xFFFF6B1A};  // 06 Ajustes  - naranja
    private static final String[] TITLES = {"GRABAR", "TONO", "ESPACIO", "COLOR", "MEZCLA", "AJUSTES"};
    private static final String[] KEYS = {
            "DO", "DO#", "RE", "RE#", "MI", "FA", "FA#", "SOL", "SOL#", "LA", "LA#", "SI"};
    private static final String[] SCALES = {
            "CROMÁTICA", "MAYOR", "MENOR", "MENOR ARMÓNICA", "PENTA MAYOR", "PENTA MENOR", "BLUES"};
    private static final String[] FORMATS = {"M4A  LIGERO", "WAV  MÁXIMA CALIDAD"};

    private final Handler ui = new Handler(Looper.getMainLooper());
    private SharedPreferences prefs;

    private Pager pager;
    private Ui.Indicator indicator;
    private Ui.PlayButton playBtn;
    private Ui.RecordButton recBtn;
    private TextView timer, recStatus, swipeHint, barText, exportBtn, exportHint;
    private View progressLine;
    private int barColor = COLORS[0];

    private MediaPlayer player;
    private File renderedFile;
    private boolean renderedUpToDate = false, processing = false, wasRunning = false;

    // ------------------------------------------------------------------ Ciclo de vida

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(Color.BLACK);
        getWindow().setNavigationBarColor(Color.BLACK);
        getWindow().setBackgroundDrawable(new ColorDrawable(Color.BLACK));
        prefs = getSharedPreferences("ajustes", MODE_PRIVATE);
        renderedFile = new File(getCacheDir(), "mezcla.wav");
        Ui.initFonts(this);
        buildUi();
        ui.post(tick);
    }

    @Override
    protected void onDestroy() {
        ui.removeCallbacksAndMessages(null);
        stopPlayer();
        super.onDestroy();
    }

    private int dp(float v) { return Math.round(Ui.dp(this, v)); }

    // ------------------------------------------------------------------ Interfaz

    private void buildUi() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);

        pager = new Pager(this);
        pager.addPage(buildRecordPage());
        pager.addPage(buildTonePage());
        pager.addPage(buildSpacePage());
        pager.addPage(buildColorPage());
        pager.addPage(buildMixPage());
        pager.addPage(buildSettingsPage());
        pager.setListener(i -> onPageChanged(i));
        root.addView(pager, new FrameLayout.LayoutParams(-1, -1));

        root.addView(buildBottomBar(), new FrameLayout.LayoutParams(-1, dp(72), Gravity.BOTTOM));

        setContentView(root);
        pager.setMaxPage(hasRecording() ? TITLES.length - 1 : 0);
        refreshBar();
    }

    /** Estructura común: número grande, figura geométrica y título. */
    private LinearLayout pageFrame(int idx, int glyph, ViewGroup[] outerHolder) {
        int color = COLORS[idx];
        FrameLayout outer = new FrameLayout(this);
        outer.setBackgroundColor(Color.BLACK);
        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(32), dp(40), dp(32), dp(96));
        sv.addView(col);
        outer.addView(sv, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView num = Ui.text(this, String.format(Locale.ROOT, "%02d", idx + 1), 64, color, Ui.light, 0f);
        head.addView(num, new LinearLayout.LayoutParams(0, -2, 1));
        if (glyph >= 0) head.addView(new Ui.Glyph(this, glyph, color), new LinearLayout.LayoutParams(dp(34), dp(34)));
        col.addView(head);

        TextView title = Ui.text(this, TITLES[idx], 13, color, Ui.medium, 0.4f);
        title.setPadding(0, dp(6), 0, 0);
        col.addView(title);
        View bar = new View(this);
        bar.setBackgroundColor(color);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(dp(32), dp(4));
        blp.topMargin = dp(14);
        blp.bottomMargin = dp(36);
        col.addView(bar, blp);

        outerHolder[0] = outer;
        return col;
    }

    private View buildRecordPage() {
        int color = COLORS[0];
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        col.setPadding(dp(32), dp(56), dp(32), dp(96));
        col.setBackgroundColor(Color.BLACK);

        TextView logo = Ui.text(this, "KaraokeTune", 50, color, Ui.logo, 0f);
        logo.setGravity(Gravity.CENTER);
        col.addView(logo);
        TextView ver = Ui.text(this, "VERSIÓN 2.0", 10, Ui.alpha(color, 0.45f), Ui.medium, 0.5f);
        ver.setGravity(Gravity.CENTER);
        ver.setPadding(0, dp(10), 0, 0);
        col.addView(ver);

        col.addView(new View(this), new LinearLayout.LayoutParams(1, 0, 1));

        recBtn = new Ui.RecordButton(this);
        recBtn.setOnClickListener(v -> onRecordClick());
        col.addView(recBtn, new LinearLayout.LayoutParams(dp(176), dp(176)));

        timer = Ui.text(this, "00:00", 44, color, Ui.light, 0.05f);
        timer.setGravity(Gravity.CENTER);
        timer.setPadding(0, dp(28), 0, 0);
        col.addView(timer);

        recStatus = Ui.text(this, "PULSA PARA GRABAR", 10, Ui.alpha(color, 0.5f), Ui.medium, 0.35f);
        recStatus.setGravity(Gravity.CENTER);
        recStatus.setPadding(0, dp(12), 0, 0);
        col.addView(recStatus);

        col.addView(new View(this), new LinearLayout.LayoutParams(1, 0, 1));

        swipeHint = Ui.text(this, "DESLIZA PARA EDITAR   →", 10, color, Ui.medium, 0.35f);
        swipeHint.setGravity(Gravity.CENTER);
        col.addView(swipeHint);
        return col;
    }

    private View buildTonePage() {
        ViewGroup[] h = new ViewGroup[1];
        LinearLayout col = pageFrame(1, Ui.Glyph.TRIANGLE, h);
        int c = COLORS[1];
        toggle(col, c, "AUTOTUNE", "at", true);
        selector(col, c, "TONALIDAD", KEYS, "key", 0);
        selector(col, c, "ESCALA", SCALES, "scale", 1);
        space(col, 12);
        slider(col, c, "CORRECCIÓN", "speed", 0, 200, 15, " MS", false, "ROBOT", "NATURAL");
        slider(col, c, "INTENSIDAD", "strength", 0, 100, 100, " %", false, null, null);
        return h[0];
    }

    private View buildSpacePage() {
        ViewGroup[] h = new ViewGroup[1];
        LinearLayout col = pageFrame(2, Ui.Glyph.CIRCLE, h);
        int c = COLORS[2];
        slider(col, c, "REVERB", "revmix", 0, 100, 25, " %", false, "SECO", "HÚMEDO");
        slider(col, c, "SALA", "room", 0, 100, 50, " %", false, "PEQUEÑA", "CATEDRAL");
        return h[0];
    }

    private View buildColorPage() {
        ViewGroup[] h = new ViewGroup[1];
        LinearLayout col = pageFrame(3, Ui.Glyph.SQUARE, h);
        int c = COLORS[3];
        String[] names = {"GRAVES", "MEDIOS", "AGUDOS"};
        for (int i = 0; i < 3; i++) slider(col, c, names[i], "eq" + i, -12, 12, 0, " DB", true, null, null);
        return h[0];
    }

    private View buildMixPage() {
        ViewGroup[] h = new ViewGroup[1];
        LinearLayout col = pageFrame(4, Ui.Glyph.HALF, h);
        int c = COLORS[4];
        slider(col, c, "VOZ", "vvol", 0, 200, 100, " %", false, null, null);
        slider(col, c, "MÚSICA", "mvol", 0, 200, 80, " %", false, null, null);
        space(col, 28);
        exportBtn = Ui.button(this, "", c, true);
        exportBtn.setOnClickListener(v -> export());
        col.addView(exportBtn, new LinearLayout.LayoutParams(-1, dp(56)));
        exportHint = Ui.text(this, "", 10, Ui.alpha(c, 0.5f), Ui.medium, 0.3f);
        exportHint.setGravity(Gravity.CENTER);
        exportHint.setPadding(0, dp(14), 0, 0);
        col.addView(exportHint);
        refreshExportLabels();
        return h[0];
    }

    private View buildSettingsPage() {
        ViewGroup[] h = new ViewGroup[1];
        LinearLayout col = pageFrame(5, Ui.Glyph.BARS, h);
        int c = COLORS[5];

        ImageView tribal = new ImageView(this);
        tribal.setImageResource(R.drawable.tribal);
        tribal.setScaleType(ImageView.ScaleType.FIT_CENTER);
        tribal.setAlpha(0.14f);
        tribal.setPadding(dp(24), dp(80), dp(24), dp(80));
        h[0].addView(tribal, 0, new FrameLayout.LayoutParams(-1, -1));

        selector(col, c, "FORMATO", FORMATS, "format", 0);
        Ui.Toggle share = toggle(col, c, "EXPORTAR CON COMPARTIR", "share", true);
        share.setListener(v -> { prefs.edit().putBoolean("share", v == 1).apply(); refreshExportLabels(); });
        space(col, 8);
        slider(col, c, "SINCRONIZAR VOZ", "offset", -500, 500, 0, " MS", true, "RETRASAR", "ADELANTAR");
        space(col, 28);
        TextView reset = Ui.button(this, "RESTABLECER AJUSTES", c, false);
        reset.setOnClickListener(v -> {
            boolean asked = prefs.getBoolean("askedNotif", false);
            prefs.edit().clear().putBoolean("askedNotif", asked).apply();
            stopPlayer();
            recreate();
        });
        col.addView(reset, new LinearLayout.LayoutParams(-1, dp(56)));
        TextView foot = Ui.text(this, "KARAOKETUNE 2.0", 9, Ui.alpha(c, 0.4f), Ui.medium, 0.5f);
        foot.setGravity(Gravity.CENTER);
        foot.setPadding(0, dp(28), 0, 0);
        col.addView(foot);
        return h[0];
    }

    private View buildBottomBar() {
        FrameLayout bar = new FrameLayout(this);
        bar.setBackgroundColor(Color.BLACK);

        progressLine = new View(this);
        progressLine.setPivotX(0);
        progressLine.setScaleX(0);
        bar.addView(progressLine, new FrameLayout.LayoutParams(-1, dp(2), Gravity.TOP));

        indicator = new Ui.Indicator(this, TITLES.length);
        indicator.setListener(i -> pager.goTo(i));
        FrameLayout.LayoutParams ilp = new FrameLayout.LayoutParams(-2, -2, Gravity.START | Gravity.CENTER_VERTICAL);
        ilp.leftMargin = dp(28);
        bar.addView(indicator, ilp);

        barText = Ui.text(this, "", 9, Color.WHITE, Ui.medium, 0.35f);
        barText.setGravity(Gravity.CENTER);
        bar.addView(barText, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));

        playBtn = new Ui.PlayButton(this);
        playBtn.setOnClickListener(v -> togglePlay());
        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(dp(48), dp(48), Gravity.END | Gravity.CENTER_VERTICAL);
        plp.rightMargin = dp(20);
        bar.addView(playBtn, plp);
        return bar;
    }

    private void onPageChanged(int i) {
        int to = COLORS[i];
        ValueAnimator a = ValueAnimator.ofObject(new ArgbEvaluator(), barColor, to);
        a.setDuration(300);
        a.addUpdateListener(an -> { barColor = (int) an.getAnimatedValue(); refreshBar(); });
        a.start();
    }

    private void refreshBar() {
        indicator.set(pager.getCurrent(), pager.getMaxPage(), barColor);
        playBtn.setColor(barColor);
        barText.setTextColor(barColor);
        progressLine.setBackgroundColor(barColor);
        boolean can = !RecordService.running && hasRecording() && !processing;
        playBtn.setEnabled(can || player != null);
        exportBtn.setAlpha(can ? 1f : 0.35f);
        exportBtn.setEnabled(can);
    }

    private void refreshExportLabels() {
        boolean share = prefs.getBoolean("share", true);
        exportBtn.setText(share ? "EXPORTAR Y COMPARTIR" : "EXPORTAR");
        exportHint.setText(share ? "SE ABRIRÁ COMPARTIR: WHATSAPP, CORREO..." : "SE GUARDARÁ EN MÚSICA / KARAOKETUNE");
    }

    private void space(LinearLayout col, int h) {
        col.addView(new View(this), new LinearLayout.LayoutParams(1, dp(h)));
    }

    // ------------------------------------------------------------------ Controles

    private void slider(LinearLayout col, int color, String label, String key, int min, int max,
                        int def, String unit, boolean center, String l, String r) {
        Ui.LineSlider s = new Ui.LineSlider(this, label, min, max, prefs.getInt(key, def), def,
                unit, color, center, l, r);
        s.setListener(v -> { prefs.edit().putInt(key, v).apply(); changed(); });
        col.addView(s, new LinearLayout.LayoutParams(-1, -2));
    }

    private Ui.Toggle toggle(LinearLayout col, int color, String label, String key, boolean def) {
        Ui.Toggle t = new Ui.Toggle(this, label, prefs.getBoolean(key, def), color);
        t.setListener(v -> { prefs.edit().putBoolean(key, v == 1).apply(); changed(); });
        col.addView(t, new LinearLayout.LayoutParams(-1, -2));
        return t;
    }

    private void selector(LinearLayout col, int color, String label, String[] items, String key, int def) {
        Ui.Selector s = new Ui.Selector(this, label, items, prefs.getInt(key, def), color);
        s.setListener(v -> { prefs.edit().putInt(key, v).apply(); changed(); });
        col.addView(s, new LinearLayout.LayoutParams(-1, -2));
    }

    private void changed() { renderedUpToDate = false; }

    private boolean hasRecording() {
        File v = RecordService.voiceFile(this);
        return v.exists() && v.length() > 44100;
    }

    // ------------------------------------------------------------------ Estado periódico

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            boolean rec = RecordService.running;
            recBtn.setRecording(rec);
            if (rec) {
                long s = (System.currentTimeMillis() - RecordService.startedAt) / 1000;
                timer.setText(String.format(Locale.ROOT, "%02d:%02d", s / 60, s % 60));
                recStatus.setText(RecordService.capturingMusic ? "GRABANDO VOZ + AUDIO INTERNO" : "GRABANDO SOLO VOZ");
                if (pager.getMaxPage() != 0) pager.setMaxPage(0);
            } else {
                if (wasRunning) {
                    recStatus.setText("TOMA LISTA");
                    changed();
                } else if (!hasRecording()) {
                    recStatus.setText("PULSA PARA GRABAR");
                } else if (recStatus.getText().length() == 0 || "PULSA PARA GRABAR".contentEquals(recStatus.getText())) {
                    recStatus.setText("TOMA LISTA");
                }
                int want = hasRecording() ? TITLES.length - 1 : 0;
                if (pager.getMaxPage() != want) pager.setMaxPage(want);
            }
            swipeHint.setVisibility(!rec && hasRecording() ? View.VISIBLE : View.INVISIBLE);
            if (RecordService.lastError != null) {
                Toast.makeText(MainActivity.this, RecordService.lastError, Toast.LENGTH_LONG).show();
                RecordService.lastError = null;
            }
            wasRunning = rec;
            refreshBar();
            ui.postDelayed(this, 300);
        }
    };

    // ------------------------------------------------------------------ Grabar

    private void onRecordClick() {
        if (RecordService.running) {
            Intent i = new Intent(this, RecordService.class);
            i.setAction(RecordService.ACTION_STOP);
            startService(i);
            return;
        }
        stopPlayer();
        List<String> need = new ArrayList<>();
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
            need.add(Manifest.permission.RECORD_AUDIO);
        if (Build.VERSION.SDK_INT >= 33 && !prefs.getBoolean("askedNotif", false)
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            need.add(Manifest.permission.POST_NOTIFICATIONS);
            prefs.edit().putBoolean("askedNotif", true).apply();
        }
        if (!need.isEmpty()) {
            requestPermissions(need.toArray(new String[0]), REQ_PERMS);
            return;
        }
        askCapture();
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] perms, int[] res) {
        super.onRequestPermissionsResult(req, perms, res);
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            askCapture();
        } else {
            Toast.makeText(this, "Hace falta permiso de micrófono para grabar tu voz", Toast.LENGTH_LONG).show();
        }
    }

    private void askCapture() {
        MediaProjectionManager mpm = getSystemService(MediaProjectionManager.class);
        startActivityForResult(mpm.createScreenCaptureIntent(), REQ_CAPTURE);
    }

    @Override
    protected void onActivityResult(int req, int code, Intent data) {
        super.onActivityResult(req, code, data);
        if (req != REQ_CAPTURE) return;
        Intent i = new Intent(this, RecordService.class);
        i.setAction(RecordService.ACTION_START);
        if (code == RESULT_OK && data != null) {
            i.putExtra(RecordService.EXTRA_CODE, code);
            i.putExtra(RecordService.EXTRA_DATA, data);
        } else {
            Toast.makeText(this, "Sin permiso de audio interno: se grabará solo tu voz", Toast.LENGTH_LONG).show();
        }
        startForegroundService(i);
    }

    // ------------------------------------------------------------------ Procesar

    private AudioProcessor.Params params() {
        AudioProcessor.Params p = new AudioProcessor.Params();
        p.autotuneOn = prefs.getBoolean("at", true);
        p.key = prefs.getInt("key", 0);
        p.scale = prefs.getInt("scale", 1);
        p.speedMs = prefs.getInt("speed", 15);
        p.strength = prefs.getInt("strength", 100) / 100f;
        for (int i = 0; i < p.eqDb.length; i++) p.eqDb[i] = prefs.getInt("eq" + i, 0);
        p.reverbMix = prefs.getInt("revmix", 25) / 100f;
        p.reverbRoom = prefs.getInt("room", 50) / 100f;
        p.reverbDamp = 0.5f;
        p.voiceVol = prefs.getInt("vvol", 100) / 100f;
        p.musicVol = prefs.getInt("mvol", 80) / 100f;
        p.offsetMs = prefs.getInt("offset", 0);
        return p;
    }

    private void showProgress(String label, float f) {
        barText.setText(label + "  " + Math.round(f * 100) + " %");
        progressLine.setScaleX(f);
        playBtn.setProgress(f);
    }

    private void clearProgress(String msg) {
        barText.setText(msg);
        progressLine.setScaleX(0);
        playBtn.setProgress(-1);
    }

    private void render(Runnable after) {
        if (processing) return;
        if (renderedUpToDate && renderedFile.exists()) { after.run(); return; }
        stopPlayer();
        processing = true;
        refreshBar();
        final AudioProcessor.Params p = params();
        showProgress("PROCESANDO", 0);
        new Thread(() -> {
            try {
                AudioProcessor.render(RecordService.voiceFile(this), RecordService.musicFile(this),
                        renderedFile, p, f -> ui.post(() -> showProgress("PROCESANDO", f)));
                ui.post(() -> {
                    processing = false;
                    renderedUpToDate = true;
                    clearProgress("");
                    refreshBar();
                    after.run();
                });
            } catch (Throwable e) {
                ui.post(() -> {
                    processing = false;
                    clearProgress("ERROR");
                    refreshBar();
                    Toast.makeText(this, "Error al procesar: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
            }
        }).start();
    }

    private void togglePlay() {
        if (player != null) { stopPlayer(); return; }
        render(this::startPlayer);
    }

    private void startPlayer() {
        stopPlayer();
        try {
            player = new MediaPlayer();
            player.setDataSource(renderedFile.getAbsolutePath());
            player.setOnCompletionListener(mp -> stopPlayer());
            player.prepare();
            player.start();
            playBtn.setPlaying(true);
        } catch (Exception e) {
            Toast.makeText(this, "No se pudo reproducir", Toast.LENGTH_SHORT).show();
            stopPlayer();
        }
    }

    private void stopPlayer() {
        if (player != null) {
            try { player.stop(); } catch (Exception ignored) { }
            player.release();
            player = null;
        }
        if (playBtn != null) playBtn.setPlaying(false);
    }

    // ------------------------------------------------------------------ Exportar

    private void export() {
        render(() -> {
            processing = true;
            refreshBar();
            final boolean m4a = prefs.getInt("format", 0) == 0;
            final boolean share = prefs.getBoolean("share", true);
            new Thread(() -> {
                try {
                    File dir = ShareProvider.exportDir(this);
                    File[] old = dir.listFiles();
                    if (old != null) for (File f : old) f.delete();
                    String name = "KaraokeTune_" + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.ROOT)
                            .format(new Date()) + (m4a ? ".m4a" : ".wav");
                    File out = new File(dir, name);
                    if (m4a) {
                        M4aEncoder.encode(renderedFile, out, f -> ui.post(() -> showProgress("EXPORTANDO", f)));
                    } else {
                        copy(renderedFile, out);
                    }
                    ui.post(() -> {
                        processing = false;
                        clearProgress("");
                        refreshBar();
                        if (share) shareFile(out);
                        else saveToMusic(out);
                    });
                } catch (Throwable e) {
                    ui.post(() -> {
                        processing = false;
                        clearProgress("ERROR");
                        refreshBar();
                        Toast.makeText(this, "Error al exportar: " + e.getMessage(), Toast.LENGTH_LONG).show();
                    });
                }
            }).start();
        });
    }

    private void shareFile(File f) {
        Uri uri = ShareProvider.uriFor(f);
        Intent s = new Intent(Intent.ACTION_SEND);
        s.setType(ShareProvider.mimeFor(f.getName()));
        s.putExtra(Intent.EXTRA_STREAM, uri);
        s.putExtra(Intent.EXTRA_SUBJECT, "Mi canción - KaraokeTune");
        s.setClipData(ClipData.newRawUri(f.getName(), uri));
        s.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivity(Intent.createChooser(s, "Compartir canción"));
    }

    private void saveToMusic(File f) {
        try {
            ContentValues v = new ContentValues();
            v.put(MediaStore.Audio.Media.DISPLAY_NAME, f.getName());
            v.put(MediaStore.Audio.Media.MIME_TYPE, ShareProvider.mimeFor(f.getName()));
            v.put(MediaStore.Audio.Media.RELATIVE_PATH, Environment.DIRECTORY_MUSIC + "/KaraokeTune");
            Uri uri = getContentResolver().insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, v);
            if (uri == null) throw new Exception("sin acceso al almacenamiento");
            try (InputStream in = new FileInputStream(f);
                 OutputStream out = getContentResolver().openOutputStream(uri)) {
                byte[] buf = new byte[1 << 16];
                int r;
                while ((r = in.read(buf)) > 0) out.write(buf, 0, r);
            }
            Toast.makeText(this, "Guardado en Música/KaraokeTune", Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            Toast.makeText(this, "Error al guardar: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private static void copy(File from, File to) throws java.io.IOException {
        try (InputStream in = new FileInputStream(from); OutputStream out = new FileOutputStream(to)) {
            byte[] buf = new byte[1 << 16];
            int r;
            while ((r = in.read(buf)) > 0) out.write(buf, 0, r);
        }
    }
}
