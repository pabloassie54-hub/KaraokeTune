package com.karaoketune.app;

import android.Manifest;
import android.app.Activity;
import android.content.ContentValues;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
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
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {

    private static final int REQ_PERMS = 1;
    private static final int REQ_CAPTURE = 2;

    private static final int ACCENT = Color.parseColor("#FF4F8B");
    private static final int GOLD = Color.parseColor("#FFD166");
    private static final int BG = Color.parseColor("#14121F");
    private static final int CARD = Color.parseColor("#1F1C2E");

    private final Handler ui = new Handler(Looper.getMainLooper());
    private SharedPreferences prefs;

    private Button recBtn, processBtn, playBtn, saveBtn, shareBtn;
    private TextView status, timer;
    private Switch autotuneSw;
    private Spinner keySp, scaleSp;
    private final List<Runnable> savers = new ArrayList<>();

    private MediaPlayer player;
    private File renderedFile;
    private boolean renderedUpToDate = false;
    private Uri savedUri;
    private boolean processing = false;

    // Valores de los controles
    private int speed, strength, room, damp, revMix, voiceVol, musicVol, offset;
    private final int[] eq = new int[5];

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("ajustes", MODE_PRIVATE);
        renderedFile = new File(getCacheDir(), "mezcla.wav");
        buildUi();
        ui.post(tick);
    }

    // ------------------------------------------------------------------ UI

    private void buildUi() {
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(BG);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        root.setPadding(pad, pad, pad, dp(40));
        sv.addView(root);

        TextView title = new TextView(this);
        title.setText("🎤 KaraokeTune");
        title.setTextSize(26);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(Color.WHITE);
        root.addView(title);

        TextView hint = text("Pon la música en cualquier app (YouTube, Spotify…), vuelve aquí y pulsa Grabar. "
                + "Usa auriculares para que la música no se cuele en el micrófono.", 13, Color.LTGRAY);
        root.addView(hint);

        // --- Grabación
        LinearLayout recCard = card(root, "Grabación");
        timer = text("00:00", 40, Color.WHITE);
        timer.setGravity(Gravity.CENTER);
        timer.setTypeface(Typeface.MONOSPACE);
        recCard.addView(timer);
        recBtn = button("● GRABAR", ACCENT);
        recBtn.setOnClickListener(v -> onRecordClick());
        recCard.addView(recBtn);
        status = text("", 13, GOLD);
        status.setGravity(Gravity.CENTER);
        recCard.addView(status);

        // --- Autotune
        LinearLayout at = card(root, "Autotune");
        autotuneSw = new Switch(this);
        autotuneSw.setText("Activar autotune");
        autotuneSw.setTextColor(Color.WHITE);
        autotuneSw.setChecked(prefs.getBoolean("at", true));
        autotuneSw.setOnCheckedChangeListener((c, on) -> changed());
        savers.add(() -> prefs.edit().putBoolean("at", autotuneSw.isChecked()).apply());
        at.addView(autotuneSw);

        at.addView(text("Tonalidad", 14, Color.LTGRAY));
        keySp = spinner(AutoTune.KEYS, "key", 0);
        at.addView(keySp);
        at.addView(text("Escala", 14, Color.LTGRAY));
        scaleSp = spinner(AutoTune.SCALE_NAMES, "scale", 1);
        at.addView(scaleSp);

        slider(at, "Velocidad de corrección", "speed", 0, 200, 15, " ms", v -> speed = v,
                "0 ms = efecto robótico. Más alto = más natural.");
        slider(at, "Intensidad", "strength", 0, 100, 100, " %", v -> strength = v, null);

        // --- Reverb
        LinearLayout rv = card(root, "Reverb");
        slider(rv, "Cantidad (mezcla)", "revmix", 0, 100, 25, " %", v -> revMix = v, null);
        slider(rv, "Tamaño de la sala", "room", 0, 100, 50, " %", v -> room = v, null);
        slider(rv, "Amortiguación", "damp", 0, 100, 50, " %", v -> damp = v,
                "Más alto = sonido más cálido y apagado.");

        // --- Ecualizador
        LinearLayout eqc = card(root, "Ecualizador de la voz");
        for (int i = 0; i < 5; i++) {
            final int idx = i;
            slider(eqc, Equalizer.LABELS[i], "eq" + i, -12, 12, 0, " dB", v -> eq[idx] = v, null);
        }

        // --- Mezcla
        LinearLayout mx = card(root, "Mezcla");
        slider(mx, "Volumen de la voz", "vvol", 0, 200, 100, " %", v -> voiceVol = v, null);
        slider(mx, "Volumen de la música", "mvol", 0, 200, 80, " %", v -> musicVol = v, null);
        slider(mx, "Sincronizar voz", "offset", -500, 500, 0, " ms", v -> offset = v,
                "Si tu voz suena tarde (p. ej. con auriculares Bluetooth), súbelo para adelantarla.");

        // --- Resultado
        LinearLayout res = card(root, "Resultado");
        processBtn = button("⚙ PROCESAR Y ESCUCHAR", Color.parseColor("#7B61FF"));
        processBtn.setOnClickListener(v -> processAndPlay());
        res.addView(processBtn);
        playBtn = button("▶ ESCUCHAR / PARAR", Color.parseColor("#3A3550"));
        playBtn.setOnClickListener(v -> togglePlay());
        res.addView(playBtn);
        saveBtn = button("💾 GUARDAR EN MÚSICA", Color.parseColor("#2E9E6A"));
        saveBtn.setOnClickListener(v -> save(false));
        res.addView(saveBtn);
        shareBtn = button("📤 COMPARTIR", Color.parseColor("#3A3550"));
        shareBtn.setOnClickListener(v -> save(true));
        res.addView(shareBtn);

        setContentView(sv);
        updateButtons();
    }

    private interface IntSetter { void set(int v); }

    private void slider(LinearLayout parent, String label, String key, int min, int max, int def,
                        String unit, IntSetter setter, String help) {
        TextView tv = text("", 14, Color.WHITE);
        tv.setPadding(0, dp(10), 0, 0);
        parent.addView(tv);
        SeekBar sb = new SeekBar(this);
        sb.setMax(max - min);
        int start = prefs.getInt(key, def);
        sb.setProgress(start - min);
        setter.set(start);
        tv.setText(label + ": " + start + unit);
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean user) {
                int v = p + min;
                setter.set(v);
                tv.setText(label + ": " + v + unit);
                if (user) changed();
            }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) { }
        });
        sb.setOnLongClickListener(v -> { sb.setProgress(def - min); changed(); return true; });
        savers.add(() -> prefs.edit().putInt(key, sb.getProgress() + min).apply());
        parent.addView(sb);
        if (help != null) parent.addView(text(help, 12, Color.GRAY));
    }

    private Spinner spinner(String[] items, String key, int def) {
        Spinner sp = new Spinner(this);
        ArrayAdapter<String> ad = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_dropdown_item, items);
        sp.setAdapter(ad);
        sp.setSelection(prefs.getInt(key, def));
        sp.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) { changed(); }
            @Override public void onNothingSelected(AdapterView<?> p) { }
        });
        savers.add(() -> prefs.edit().putInt(key, sp.getSelectedItemPosition()).apply());
        return sp;
    }

    private LinearLayout card(LinearLayout root, String title) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        int p = dp(14);
        c.setPadding(p, p, p, p);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(CARD);
        bg.setCornerRadius(dp(16));
        c.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(14);
        root.addView(c, lp);
        TextView t = text(title.toUpperCase(Locale.ROOT), 13, ACCENT);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setLetterSpacing(0.1f);
        c.addView(t);
        return c;
    }

    private TextView text(String s, float size, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        return t;
    }

    private Button button(String s, int color) {
        Button b = new Button(this);
        b.setText(s);
        b.setTextColor(Color.WHITE);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(color);
        bg.setCornerRadius(dp(28));
        b.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(52));
        lp.topMargin = dp(10);
        b.setLayoutParams(lp);
        return b;
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private void changed() {
        renderedUpToDate = false;
        savedUri = null;
    }

    private boolean hasRecording() {
        File v = RecordService.voiceFile(this);
        return v.exists() && v.length() > 44100;
    }

    private void updateButtons() {
        boolean rec = RecordService.running;
        recBtn.setText(rec ? "■ DETENER" : "● GRABAR");
        boolean can = !rec && !processing && hasRecording();
        processBtn.setEnabled(can);
        playBtn.setEnabled(can);
        saveBtn.setEnabled(can);
        shareBtn.setEnabled(can);
        float a = can ? 1f : 0.4f;
        processBtn.setAlpha(a); playBtn.setAlpha(a); saveBtn.setAlpha(a); shareBtn.setAlpha(a);
    }

    private boolean wasRunning = false;
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (RecordService.running) {
                long s = (System.currentTimeMillis() - RecordService.startedAt) / 1000;
                timer.setText(String.format(Locale.ROOT, "%02d:%02d", s / 60, s % 60));
                if (!wasRunning) {
                    status.setText(RecordService.capturingMusic
                            ? "Grabando voz + audio interno" : "Grabando solo la voz");
                }
            } else if (wasRunning) {
                status.setText("Grabación lista. Ajusta los efectos y pulsa Procesar.");
                changed();
            }
            if (RecordService.lastError != null) {
                Toast.makeText(MainActivity.this, RecordService.lastError, Toast.LENGTH_LONG).show();
                RecordService.lastError = null;
            }
            wasRunning = RecordService.running;
            updateButtons();
            ui.postDelayed(this, 300);
        }
    };

    // ------------------------------------------------------------ Grabar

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
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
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
            Toast.makeText(this, "Necesito permiso de micrófono para grabar tu voz",
                    Toast.LENGTH_LONG).show();
        }
    }

    private void askCapture() {
        MediaProjectionManager mpm = getSystemService(MediaProjectionManager.class);
        Toast.makeText(this, "Acepta el aviso para grabar el sonido del móvil",
                Toast.LENGTH_SHORT).show();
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
            Toast.makeText(this, "Sin permiso de audio interno: se grabará solo tu voz",
                    Toast.LENGTH_LONG).show();
        }
        startForegroundService(i);
    }

    // ---------------------------------------------------------- Procesar

    private AudioProcessor.Params params() {
        AudioProcessor.Params p = new AudioProcessor.Params();
        p.autotuneOn = autotuneSw.isChecked();
        p.key = keySp.getSelectedItemPosition();
        p.scale = scaleSp.getSelectedItemPosition();
        p.speedMs = speed;
        p.strength = strength / 100f;
        for (int i = 0; i < 5; i++) p.eqDb[i] = eq[i];
        p.reverbRoom = room / 100f;
        p.reverbDamp = damp / 100f;
        p.reverbMix = revMix / 100f;
        p.voiceVol = voiceVol / 100f;
        p.musicVol = musicVol / 100f;
        p.offsetMs = offset;
        return p;
    }

    private void processAndPlay() { render(this::startPlayer); }

    private void render(Runnable after) {
        if (processing) return;
        if (renderedUpToDate && renderedFile.exists()) { after.run(); return; }
        stopPlayer();
        processing = true;
        updateButtons();
        final AudioProcessor.Params p = params();
        status.setText("Procesando… 0%");
        new Thread(() -> {
            try {
                AudioProcessor.render(RecordService.voiceFile(this), RecordService.musicFile(this),
                        renderedFile, p, f -> ui.post(() ->
                                status.setText("Procesando… " + Math.round(f * 100) + "%")));
                ui.post(() -> {
                    processing = false;
                    renderedUpToDate = true;
                    status.setText("¡Listo!");
                    updateButtons();
                    after.run();
                });
            } catch (Throwable e) {
                ui.post(() -> {
                    processing = false;
                    status.setText("Error al procesar: " + e.getMessage());
                    updateButtons();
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
            status.setText("Reproduciendo… (pulsa Escuchar/Parar para detener)");
        } catch (Exception e) {
            status.setText("No se pudo reproducir: " + e.getMessage());
            stopPlayer();
        }
    }

    private void stopPlayer() {
        if (player != null) {
            try { player.stop(); } catch (Exception ignored) { }
            player.release();
            player = null;
        }
    }

    // ----------------------------------------------------------- Guardar

    private void save(boolean share) {
        render(() -> {
            if (savedUri == null) {
                try {
                    String name = "KaraokeTune_" + new SimpleDateFormat("yyyyMMdd_HHmmss",
                            Locale.ROOT).format(new Date()) + ".wav";
                    ContentValues v = new ContentValues();
                    v.put(MediaStore.Audio.Media.DISPLAY_NAME, name);
                    v.put(MediaStore.Audio.Media.MIME_TYPE, "audio/x-wav");
                    v.put(MediaStore.Audio.Media.RELATIVE_PATH,
                            Environment.DIRECTORY_MUSIC + "/KaraokeTune");
                    Uri uri = getContentResolver().insert(
                            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, v);
                    if (uri == null) throw new Exception("sin acceso al almacenamiento");
                    try (InputStream in = new FileInputStream(renderedFile);
                         OutputStream out = getContentResolver().openOutputStream(uri)) {
                        byte[] buf = new byte[1 << 16];
                        int r;
                        while ((r = in.read(buf)) > 0) out.write(buf, 0, r);
                    }
                    savedUri = uri;
                    Toast.makeText(this, "Guardado en Música/KaraokeTune/" + name,
                            Toast.LENGTH_LONG).show();
                } catch (Exception e) {
                    Toast.makeText(this, "Error al guardar: " + e.getMessage(),
                            Toast.LENGTH_LONG).show();
                    return;
                }
            } else if (!share) {
                Toast.makeText(this, "Ya estaba guardado", Toast.LENGTH_SHORT).show();
            }
            if (share) {
                Intent s = new Intent(Intent.ACTION_SEND);
                s.setType("audio/x-wav");
                s.putExtra(Intent.EXTRA_STREAM, savedUri);
                s.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                startActivity(Intent.createChooser(s, "Compartir canción"));
            }
        });
    }

    @Override
    protected void onPause() {
        super.onPause();
        for (Runnable r : savers) r.run();
    }

    @Override
    protected void onDestroy() {
        ui.removeCallbacksAndMessages(null);
        stopPlayer();
        super.onDestroy();
    }
}
