package com.karaoketune.app;

import java.util.Arrays;

/**
 * Efecto autotune: detecta la nota que cantas (algoritmo YIN) y la corrige
 * a la nota más cercana de la escala elegida (técnica PSOLA, que conserva
 * el timbre de la voz).
 */
public final class AutoTune {

    public static final String[] KEYS = {
            "Do", "Do#", "Re", "Re#", "Mi", "Fa", "Fa#", "Sol", "Sol#", "La", "La#", "Si"};

    public static final String[] SCALE_NAMES = {
            "Cromática (todas las notas)", "Mayor", "Menor natural", "Menor armónica",
            "Pentatónica mayor", "Pentatónica menor", "Blues"};

    private static final int[][] SCALES = {
            {0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11},
            {0, 2, 4, 5, 7, 9, 11},
            {0, 2, 3, 5, 7, 8, 10},
            {0, 2, 3, 5, 7, 8, 11},
            {0, 2, 4, 7, 9},
            {0, 3, 5, 7, 10},
            {0, 3, 5, 6, 7, 10}};

    private static final int HOP = 512;          // resolución del análisis (~11 ms)
    private static final int DECIM = 4;          // analizamos el tono a 11 kHz (más rápido)
    private static final float MIN_F = 75f, MAX_F = 1000f;

    public interface Progress { void update(float fraction); }

    /**
     * @param speedMs  velocidad de corrección: 0 = efecto robótico instantáneo
     * @param strength intensidad 0..1
     */
    public static float[] process(float[] x, int sr, int key, int scaleIdx,
                                  float speedMs, float strength, Progress progress) {
        int n = x.length;
        if (n < HOP * 4) return x.clone();

        float[] f0 = detectPitch(x, sr, progress);
        int nf = f0.length;

        // Corrección (en semitonos) para cada trozo
        int[] scale = SCALES[Math.max(0, Math.min(SCALES.length - 1, scaleIdx))];
        boolean[] inScale = new boolean[12];
        for (int s : scale) inScale[s] = true;

        float[] ratio = new float[nf];
        double hopSec = (double) HOP / sr;
        double alpha = speedMs <= 0.5f ? 1.0 : 1.0 - Math.exp(-hopSec / (speedMs / 1000.0));
        double corr = 0;
        boolean prevVoiced = false;
        for (int i = 0; i < nf; i++) {
            if (f0[i] <= 0) {
                ratio[i] = 1f;
                prevVoiced = false;
                continue;
            }
            double midi = 69.0 + 12.0 * Math.log(f0[i] / 440.0) / Math.log(2.0);
            int base = (int) Math.round(midi);
            double best = midi, bestDist = 1e9;
            for (int m = base - 6; m <= base + 6; m++) {
                int pc = ((m - key) % 12 + 12) % 12;
                if (!inScale[pc]) continue;
                double d = Math.abs(m - midi);
                if (d < bestDist) { bestDist = d; best = m; }
            }
            double target = (best - midi) * strength;
            if (!prevVoiced) corr = (alpha >= 1.0) ? target : corr * 0.5;
            corr += alpha * (target - corr);
            ratio[i] = (float) Math.pow(2.0, corr / 12.0);
            prevVoiced = true;
        }

        return psola(x, sr, f0, ratio);
    }

    // ---------- Detección de tono (YIN) ----------

    private static float[] detectPitch(float[] x, int sr, Progress progress) {
        // Filtro paso bajo + reducción de muestras
        Equalizer.Biquad lp = Equalizer.Biquad.lowPass(sr, 2000, 0.707);
        int m = x.length / DECIM;
        float[] d = new float[m];
        for (int i = 0, j = 0; j < m; i++) {
            float y = lp.process(x[i]);
            if (i % DECIM == 0) d[j++] = y;
        }
        int dsr = sr / DECIM;
        int tauMin = (int) (dsr / MAX_F);
        int tauMax = (int) (dsr / MIN_F) + 1;
        int w = 512;                          // ventana de integración
        int hop = HOP / DECIM;
        int nf = x.length / HOP + 1;
        float[] f0 = new float[nf];
        double[] diff = new double[tauMax + 2];

        for (int f = 0; f < nf; f++) {
            if (progress != null && (f & 255) == 0) progress.update(0.5f * f / nf);
            int start = f * hop - w / 2;
            if (start < 0 || start + w + tauMax >= m) { f0[f] = 0; continue; }

            double energy = 0;
            for (int j = 0; j < w; j++) energy += d[start + j] * d[start + j];
            if (Math.sqrt(energy / w) < 0.015) { f0[f] = 0; continue; }   // silencio

            for (int tau = 1; tau <= tauMax; tau++) {
                double s = 0;
                for (int j = 0; j < w; j++) {
                    double v = d[start + j] - d[start + j + tau];
                    s += v * v;
                }
                diff[tau] = s;
            }
            // Diferencia normalizada acumulada
            diff[0] = 1;
            double run = 0;
            for (int tau = 1; tau <= tauMax; tau++) {
                run += diff[tau];
                diff[tau] = run > 0 ? diff[tau] * tau / run : 1;
            }
            int found = -1;
            for (int tau = tauMin; tau < tauMax; tau++) {
                if (diff[tau] < 0.15) {
                    while (tau + 1 < tauMax && diff[tau + 1] < diff[tau]) tau++;
                    found = tau;
                    break;
                }
            }
            if (found < 0) {
                int bestT = tauMin;
                for (int tau = tauMin; tau < tauMax; tau++) if (diff[tau] < diff[bestT]) bestT = tau;
                if (diff[bestT] > 0.3) { f0[f] = 0; continue; }
                found = bestT;
            }
            double t = found;
            if (found > 1 && found < tauMax) {
                double a = diff[found - 1], b = diff[found], c = diff[found + 1];
                double den = a - 2 * b + c;
                if (Math.abs(den) > 1e-12) t = found + 0.5 * (a - c) / den;
            }
            f0[f] = (float) (dsr / t);
        }

        // Filtro de mediana para quitar saltos erróneos
        float[] out = f0.clone();
        float[] win = new float[5];
        for (int i = 2; i < nf - 2; i++) {
            if (f0[i] <= 0) continue;
            int c = 0;
            for (int k = -2; k <= 2; k++) if (f0[i + k] > 0) win[c++] = f0[i + k];
            if (c >= 3) {
                Arrays.sort(win, 0, c);
                out[i] = win[c / 2];
            }
        }
        return out;
    }

    // ---------- Cambio de tono (PSOLA) ----------

    private static float[] psola(float[] x, int sr, float[] f0, float[] ratio) {
        int n = x.length, nf = f0.length;
        int unvoicedP = sr / 150;

        int cap = n / (sr / 1000) + 16;
        int[] marks = new int[cap];
        int[] per = new int[cap];
        float[] rat = new float[cap];
        int count = 0;

        int t = 0, prev = -1;
        boolean prevVoiced = false;
        while (t < n) {
            int fi = Math.min(t / HOP, nf - 1);
            boolean voiced = f0[fi] > 0;
            int p;
            if (voiced) {
                p = Math.max(8, Math.round(sr / f0[fi]));
                int lo, hi;
                if (!prevVoiced) { lo = t; hi = t + p; }
                else { int r = p / 5; lo = t - r; hi = t + r; }
                if (prev >= 0) lo = Math.max(lo, prev + p / 2);
                hi = Math.min(hi, n - 1);
                if (lo <= hi) {
                    int best = lo;
                    for (int k = lo + 1; k <= hi; k++) if (x[k] > x[best]) best = k;
                    t = best;
                }
            } else {
                p = unvoicedP;
            }
            if (t >= n) break;
            if (count == cap) {
                cap *= 2;
                marks = Arrays.copyOf(marks, cap);
                per = Arrays.copyOf(per, cap);
                rat = Arrays.copyOf(rat, cap);
            }
            marks[count] = t;
            per[count] = p;
            rat[count] = voiced ? ratio[fi] : 1f;
            count++;
            prev = t;
            prevVoiced = voiced;
            t += p;
        }
        if (count == 0) return x.clone();

        float[] out = new float[n];
        float[] wsum = new float[n];
        double ts = marks[0];
        int k = 0;
        while (ts < n) {
            while (k + 1 < count && Math.abs(marks[k + 1] - ts) <= Math.abs(marks[k] - ts)) k++;
            int p = per[k];
            int c = marks[k];
            int center = (int) Math.round(ts);
            for (int j = -p; j <= p; j++) {
                int si = c + j, di = center + j;
                if (si < 0 || si >= n || di < 0 || di >= n) continue;
                float w = (float) (0.5 * (1.0 + Math.cos(Math.PI * j / p)));
                out[di] += x[si] * w;
                wsum[di] += w;
            }
            ts += p / rat[k];
        }
        for (int i = 0; i < n; i++) {
            if (wsum[i] > 0.2f) out[i] /= wsum[i];
            else out[i] /= 0.2f;
        }
        return out;
    }
}
