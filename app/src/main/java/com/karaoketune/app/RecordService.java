package com.karaoketune.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioPlaybackCaptureConfiguration;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.Log;

import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;

/**
 * Servicio que graba a la vez el micrófono (tu voz) y el sonido interno
 * del móvil (la música), cada uno en su propio archivo.
 */
public class RecordService extends Service {

    public static final String ACTION_START = "start";
    public static final String ACTION_STOP = "stop";
    public static final String EXTRA_CODE = "code";
    public static final String EXTRA_DATA = "data";

    public static volatile boolean running = false;
    public static volatile long startedAt = 0;
    public static volatile boolean capturingMusic = false;
    public static volatile String lastError = null;

    private static final String CHANNEL = "rec";
    private static final String TAG = "KaraokeTune";

    private MediaProjection projection;
    private Thread voiceThread, musicThread;
    private volatile boolean stopFlag;

    public static File voiceFile(android.content.Context c) { return new File(c.getFilesDir(), "voice.pcm"); }
    public static File musicFile(android.content.Context c) { return new File(c.getFilesDir(), "music.pcm"); }

    @Override
    public IBinder onBind(Intent intent) { return null; }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null || ACTION_STOP.equals(intent.getAction())) {
            stopRecording();
            return START_NOT_STICKY;
        }
        if (running) return START_NOT_STICKY;

        int code = intent.getIntExtra(EXTRA_CODE, 0);
        Intent data = intent.getParcelableExtra(EXTRA_DATA);
        boolean wantMusic = data != null;

        // Hay que mostrar la notificación ANTES de pedir el permiso de captura
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Grabación",
                NotificationManager.IMPORTANCE_LOW));
        Notification n = new Notification.Builder(this, CHANNEL)
                .setContentTitle("KaraokeTune")
                .setContentText("Grabando…")
                .setSmallIcon(android.R.drawable.presence_audio_online)
                .setOngoing(true)
                .build();
        int type = 0;
        if (wantMusic) type |= ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION;
        if (Build.VERSION.SDK_INT >= 30) type |= ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE;
        try {
            if (type != 0) startForeground(1, n, type);
            else startForeground(1, n);
        } catch (Exception e) {
            Log.e(TAG, "startForeground", e);
            lastError = "No se pudo iniciar la grabación: " + e.getMessage();
            stopSelf();
            return START_NOT_STICKY;
        }

        lastError = null;
        capturingMusic = false;
        if (wantMusic) {
            try {
                MediaProjectionManager mpm = getSystemService(MediaProjectionManager.class);
                projection = mpm.getMediaProjection(code, data);
                projection.registerCallback(new MediaProjection.Callback() {
                    @Override public void onStop() { }
                }, new Handler(Looper.getMainLooper()));
            } catch (Exception e) {
                Log.e(TAG, "projection", e);
                projection = null;
                lastError = "No se pudo capturar el audio interno; solo se grabará la voz.";
            }
        }

        startRecording();
        return START_NOT_STICKY;
    }

    @SuppressWarnings("MissingPermission")
    private void startRecording() {
        int sr = AudioProcessor.SAMPLE_RATE;
        stopFlag = false;

        AudioRecord mic;
        try {
            int minBuf = AudioRecord.getMinBufferSize(sr, AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT);
            mic = new AudioRecord(MediaRecorder.AudioSource.MIC, sr, AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT, Math.max(minBuf * 4, 8192));
        } catch (Exception e) {
            lastError = "No se pudo abrir el micrófono.";
            stopSelf();
            return;
        }

        AudioRecord music = null;
        if (projection != null) {
            try {
                AudioPlaybackCaptureConfiguration cfg =
                        new AudioPlaybackCaptureConfiguration.Builder(projection)
                                .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                                .addMatchingUsage(AudioAttributes.USAGE_GAME)
                                .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
                                .build();
                AudioFormat fmt = new AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sr)
                        .setChannelMask(AudioFormat.CHANNEL_IN_STEREO)
                        .build();
                int minBuf = AudioRecord.getMinBufferSize(sr, AudioFormat.CHANNEL_IN_STEREO,
                        AudioFormat.ENCODING_PCM_16BIT);
                music = new AudioRecord.Builder()
                        .setAudioFormat(fmt)
                        .setBufferSizeInBytes(Math.max(minBuf * 4, 16384))
                        .setAudioPlaybackCaptureConfig(cfg)
                        .build();
            } catch (Exception e) {
                Log.e(TAG, "music capture", e);
                music = null;
                lastError = "No se pudo capturar el audio interno; solo se grabará la voz.";
            }
        }

        musicFile(this).delete();
        final AudioRecord fMic = mic, fMusic = music;
        voiceThread = new Thread(() -> loop(fMic, voiceFile(this)), "voice");
        if (fMusic != null) {
            musicThread = new Thread(() -> loop(fMusic, musicFile(this)), "music");
            capturingMusic = true;
        }
        // Arrancamos los dos lo más juntos posible para que estén sincronizados
        if (fMusic != null) fMusic.startRecording();
        fMic.startRecording();
        startedAt = System.currentTimeMillis();
        running = true;
        voiceThread.start();
        if (musicThread != null) musicThread.start();
    }

    private void loop(AudioRecord rec, File file) {
        byte[] buf = new byte[4096];
        try (OutputStream out = new BufferedOutputStream(new FileOutputStream(file), 1 << 16)) {
            while (!stopFlag) {
                int r = rec.read(buf, 0, buf.length);
                if (r > 0) out.write(buf, 0, r);
                else if (r < 0) break;
            }
        } catch (Exception e) {
            Log.e(TAG, "loop", e);
        } finally {
            try { rec.stop(); } catch (Exception ignored) { }
            rec.release();
        }
    }

    private void stopRecording() {
        stopFlag = true;
        try {
            if (voiceThread != null) voiceThread.join(2000);
            if (musicThread != null) musicThread.join(2000);
        } catch (InterruptedException ignored) { }
        voiceThread = null;
        musicThread = null;
        if (projection != null) {
            projection.stop();
            projection = null;
        }
        running = false;
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }

    @Override
    public void onDestroy() {
        if (running) stopRecording();
        super.onDestroy();
    }
}
