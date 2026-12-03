package com.karaoketune.app;

/** Ecualizador de 5 bandas. */
public final class Equalizer {

    public static final int[] FREQS = {100, 300, 1000, 3000, 8000};
    public static final String[] LABELS = {
            "Graves (100 Hz)", "Medios-graves (300 Hz)", "Medios (1 kHz)",
            "Presencia (3 kHz)", "Brillo (8 kHz)"};

    /** Aplica el ecualizador (ganancias en dB, de -12 a +12). */
    public static void apply(float[] x, int sr, float[] gainsDb) {
        Biquad[] bands = new Biquad[FREQS.length];
        for (int i = 0; i < FREQS.length; i++) {
            float g = gainsDb[i];
            if (i == 0) bands[i] = Biquad.lowShelf(sr, FREQS[i], g);
            else if (i == FREQS.length - 1) bands[i] = Biquad.highShelf(sr, FREQS[i], g);
            else bands[i] = Biquad.peaking(sr, FREQS[i], 1.0, g);
        }
        for (Biquad b : bands) {
            if (b == null) continue;
            for (int i = 0; i < x.length; i++) x[i] = b.process(x[i]);
        }
    }

    /** Filtro biquad (fórmulas de R. Bristow-Johnson). */
    public static final class Biquad {
        private final double b0, b1, b2, a1, a2;
        private double z1, z2;

        private Biquad(double b0, double b1, double b2, double a0, double a1, double a2) {
            this.b0 = b0 / a0; this.b1 = b1 / a0; this.b2 = b2 / a0;
            this.a1 = a1 / a0; this.a2 = a2 / a0;
        }

        public float process(float in) {
            double out = b0 * in + z1;
            z1 = b1 * in - a1 * out + z2;
            z2 = b2 * in - a2 * out;
            return (float) out;
        }

        static Biquad lowPass(int sr, double f, double q) {
            double w = 2 * Math.PI * f / sr, cs = Math.cos(w), al = Math.sin(w) / (2 * q);
            return new Biquad((1 - cs) / 2, 1 - cs, (1 - cs) / 2, 1 + al, -2 * cs, 1 - al);
        }

        static Biquad peaking(int sr, double f, double q, double db) {
            if (Math.abs(db) < 0.01) return null;
            double A = Math.pow(10, db / 40), w = 2 * Math.PI * f / sr;
            double cs = Math.cos(w), al = Math.sin(w) / (2 * q);
            return new Biquad(1 + al * A, -2 * cs, 1 - al * A, 1 + al / A, -2 * cs, 1 - al / A);
        }

        static Biquad lowShelf(int sr, double f, double db) {
            if (Math.abs(db) < 0.01) return null;
            double A = Math.pow(10, db / 40), w = 2 * Math.PI * f / sr;
            double cs = Math.cos(w), al = Math.sin(w) / 2 * Math.sqrt(2), sq = 2 * Math.sqrt(A) * al;
            return new Biquad(A * ((A + 1) - (A - 1) * cs + sq), 2 * A * ((A - 1) - (A + 1) * cs),
                    A * ((A + 1) - (A - 1) * cs - sq), (A + 1) + (A - 1) * cs + sq,
                    -2 * ((A - 1) + (A + 1) * cs), (A + 1) + (A - 1) * cs - sq);
        }

        static Biquad highShelf(int sr, double f, double db) {
            if (Math.abs(db) < 0.01) return null;
            double A = Math.pow(10, db / 40), w = 2 * Math.PI * f / sr;
            double cs = Math.cos(w), al = Math.sin(w) / 2 * Math.sqrt(2), sq = 2 * Math.sqrt(A) * al;
            return new Biquad(A * ((A + 1) + (A - 1) * cs + sq), -2 * A * ((A - 1) + (A + 1) * cs),
                    A * ((A + 1) + (A - 1) * cs - sq), (A + 1) - (A - 1) * cs + sq,
                    2 * ((A - 1) - (A + 1) * cs), (A + 1) - (A - 1) * cs - sq);
        }
    }
}
