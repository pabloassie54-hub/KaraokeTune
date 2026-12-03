package com.karaoketune.app;

/** Reverb tipo "Freeverb" (8 filtros peine + 4 pasa-todo). */
public final class Reverb {

    private static final int[] COMBS = {1116, 1188, 1277, 1356, 1422, 1491, 1557, 1617};
    private static final int[] ALLPASSES = {556, 441, 341, 225};

    /**
     * @param room tamaño de la sala 0..1
     * @param damp amortiguación (absorbe agudos) 0..1
     * @param mix  cantidad de reverb 0..1
     */
    public static void apply(float[] x, int sr, float room, float damp, float mix) {
        if (mix <= 0.001f) return;
        double scale = sr / 44100.0;
        float feedback = room * 0.28f + 0.7f;
        float damping = damp * 0.4f;

        float[][] cb = new float[COMBS.length][];
        int[] ci = new int[COMBS.length];
        float[] cf = new float[COMBS.length];
        for (int i = 0; i < COMBS.length; i++) cb[i] = new float[(int) (COMBS[i] * scale)];
        float[][] ab = new float[ALLPASSES.length][];
        int[] ai = new int[ALLPASSES.length];
        for (int i = 0; i < ALLPASSES.length; i++) ab[i] = new float[(int) (ALLPASSES[i] * scale)];

        float dry = 1f - mix * 0.4f;
        float wet = mix * 1.2f;
        for (int n = 0; n < x.length; n++) {
            float in = x[n] * 0.015f;
            float acc = 0;
            for (int i = 0; i < cb.length; i++) {
                float[] b = cb[i];
                float out = b[ci[i]];
                cf[i] = out * (1 - damping) + cf[i] * damping;
                b[ci[i]] = in + cf[i] * feedback;
                if (++ci[i] >= b.length) ci[i] = 0;
                acc += out;
            }
            for (int i = 0; i < ab.length; i++) {
                float[] b = ab[i];
                float bo = b[ai[i]];
                float out = -acc + bo;
                b[ai[i]] = acc + bo * 0.5f;
                if (++ai[i] >= b.length) ai[i] = 0;
                acc = out;
            }
            x[n] = x[n] * dry + acc * wet * 3f;
        }
    }
}
