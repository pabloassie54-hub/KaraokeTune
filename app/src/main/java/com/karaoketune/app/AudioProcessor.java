package com.karaoketune.app;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;

/**
 * Une todo: lee la voz y la música grabadas, aplica los efectos a la voz
 * y mezcla el resultado en un archivo WAV estéreo.
 */
public final class AudioProcessor {

    public static final int SAMPLE_RATE = 44100;

    public static final class Params {
        public boolean autotuneOn = true;
        public int key = 0;
        public int scale = 1;
        public float speedMs = 20f;
        public float strength = 1f;
        public float[] eqDb = new float[Equalizer.FREQS.length];
        public float reverbRoom = 0.5f, reverbDamp = 0.5f, reverbMix = 0.25f;
        public float voiceVol = 1f, musicVol = 0.8f;
        public int offsetMs = 0;   // positivo = adelantar la voz
    }

    public static void render(File voicePcm, File musicPcm, File outWav, Params p,
                              AutoTune.Progress progress) throws IOException {
        int sr = SAMPLE_RATE;

        // 1. Voz (mono, 16 bits)
        float[] voice = readMono16(voicePcm);
        int off = (int) ((long) p.offsetMs * sr / 1000);
        voice = shift(voice, off);

        // 2. Normalizar la voz (con un máximo de x10 para no subir ruido)
        float peak = 0;
        for (float v : voice) peak = Math.max(peak, Math.abs(v));
        if (peak > 0.0005f) {
            float g = Math.min(10f, 0.8f / peak);
            for (int i = 0; i < voice.length; i++) voice[i] *= g;
        }

        // 3. Efectos
        if (p.autotuneOn) {
            voice = AutoTune.process(voice, sr, p.key, p.scale, p.speedMs, p.strength, progress);
        }
        if (progress != null) progress.update(0.75f);
        Equalizer.apply(voice, sr, p.eqDb);
        Reverb.apply(voice, sr, p.reverbRoom, p.reverbDamp, p.reverbMix);
        if (progress != null) progress.update(0.85f);

        // 4. Mezcla con la música (estéreo), en dos pasadas: medir pico y escribir
        long musicFrames = musicPcm != null && musicPcm.exists() ? musicPcm.length() / 4 : 0;
        long frames = Math.max(voice.length, musicFrames);
        float mix_peak = 0;
        for (int pass = 0; pass < 2; pass++) {
            float gain = (pass == 1 && mix_peak > 0.98f) ? 0.98f / mix_peak : 1f;
            InputStream min = musicFrames > 0
                    ? new BufferedInputStream(new FileInputStream(musicPcm), 1 << 16) : null;
            OutputStream out = null;
            if (pass == 1) {
                out = new BufferedOutputStream(new FileOutputStream(outWav), 1 << 16);
                writeWavHeader(out, frames, sr, 2);
            }
            byte[] mb = new byte[4096 * 4];
            byte[] ob = new byte[4096 * 4];
            long pos = 0;
            try {
                while (pos < frames) {
                    int chunk = (int) Math.min(4096, frames - pos);
                    int got = 0;
                    if (min != null) got = readFully(min, mb, chunk * 4) / 4;
                    for (int i = 0; i < chunk; i++) {
                        float l = 0, r = 0;
                        if (i < got) {
                            l = (short) ((mb[i * 4] & 0xff) | (mb[i * 4 + 1] << 8)) / 32768f;
                            r = (short) ((mb[i * 4 + 2] & 0xff) | (mb[i * 4 + 3] << 8)) / 32768f;
                        }
                        long vi = pos + i;
                        float v = vi < voice.length ? voice[(int) vi] * p.voiceVol : 0f;
                        l = l * p.musicVol + v;
                        r = r * p.musicVol + v;
                        if (pass == 0) {
                            mix_peak = Math.max(mix_peak, Math.max(Math.abs(l), Math.abs(r)));
                        } else {
                            int sl = clamp16(l * gain), srr = clamp16(r * gain);
                            ob[i * 4] = (byte) sl; ob[i * 4 + 1] = (byte) (sl >> 8);
                            ob[i * 4 + 2] = (byte) srr; ob[i * 4 + 3] = (byte) (srr >> 8);
                        }
                    }
                    if (out != null) out.write(ob, 0, chunk * 4);
                    pos += chunk;
                }
            } finally {
                if (min != null) min.close();
                if (out != null) out.close();
            }
            if (progress != null) progress.update(pass == 0 ? 0.92f : 1f);
        }
    }

    private static float[] shift(float[] v, int off) {
        if (off == 0) return v;
        float[] r = new float[v.length];
        for (int i = 0; i < r.length; i++) {
            int src = i + off;
            r[i] = (src >= 0 && src < v.length) ? v[src] : 0f;
        }
        return r;
    }

    private static int clamp16(float f) {
        int s = Math.round(f * 32767f);
        return Math.max(-32768, Math.min(32767, s));
    }

    private static int readFully(InputStream in, byte[] b, int len) throws IOException {
        int total = 0;
        while (total < len) {
            int r = in.read(b, total, len - total);
            if (r < 0) break;
            total += r;
        }
        return total;
    }

    public static float[] readMono16(File f) throws IOException {
        if (f == null || !f.exists()) return new float[0];
        int n = (int) (f.length() / 2);
        float[] out = new float[n];
        byte[] buf = new byte[1 << 16];
        try (DataInputStream in = new DataInputStream(
                new BufferedInputStream(new FileInputStream(f), 1 << 16))) {
            int idx = 0;
            while (idx < n) {
                int want = Math.min(buf.length, (n - idx) * 2);
                int got = readFully(in, buf, want);
                if (got < 2) break;
                for (int i = 0; i + 1 < got; i += 2) {
                    out[idx++] = (short) ((buf[i] & 0xff) | (buf[i + 1] << 8)) / 32768f;
                }
            }
        }
        return out;
    }

    public static void writeWavHeader(OutputStream o, long frames, int sr, int ch) throws IOException {
        long dataLen = frames * ch * 2;
        byte[] h = new byte[44];
        put(h, 0, "RIFF"); le32(h, 4, 36 + dataLen); put(h, 8, "WAVE");
        put(h, 12, "fmt "); le32(h, 16, 16); le16(h, 20, 1); le16(h, 22, ch);
        le32(h, 24, sr); le32(h, 28, (long) sr * ch * 2); le16(h, 32, ch * 2); le16(h, 34, 16);
        put(h, 36, "data"); le32(h, 40, dataLen);
        o.write(h);
    }

    private static void put(byte[] b, int o, String s) {
        for (int i = 0; i < 4; i++) b[o + i] = (byte) s.charAt(i);
    }

    private static void le32(byte[] b, int o, long v) {
        b[o] = (byte) v; b[o + 1] = (byte) (v >> 8); b[o + 2] = (byte) (v >> 16); b[o + 3] = (byte) (v >> 24);
    }

    private static void le16(byte[] b, int o, int v) {
        b[o] = (byte) v; b[o + 1] = (byte) (v >> 8);
    }
}
