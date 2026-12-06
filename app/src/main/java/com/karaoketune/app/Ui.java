package com.karaoketune.app;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.View;
import android.widget.TextView;

/** Componentes visuales minimalistas (estilo Bauhaus). */
public final class Ui {

    private Ui() { }

    // ------------------------------------------------------------ Tipografías

    public static Typeface logo, light, medium;

    public static void initFonts(Context c) {
        light = load(c, "fonts/Poppins-Light.ttf", Typeface.create("sans-serif-light", Typeface.NORMAL));
        medium = load(c, "fonts/Poppins-Medium.ttf", Typeface.create("sans-serif-medium", Typeface.NORMAL));
        logo = load(c, "fonts/Yellowtail-Regular.ttf", Typeface.create(Typeface.SERIF, Typeface.BOLD_ITALIC));
    }

    private static Typeface load(Context c, String path, Typeface fallback) {
        try {
            return Typeface.createFromAsset(c.getAssets(), path);
        } catch (Exception e) {
            return fallback;
        }
    }

    public static float dp(Context c, float v) {
        return v * c.getResources().getDisplayMetrics().density;
    }

    public static float sp(Context c, float v) {
        return v * c.getResources().getDisplayMetrics().scaledDensity;
    }

    public static TextView text(Context c, String s, float size, int color, Typeface tf, float spacing) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setTypeface(tf);
        t.setLetterSpacing(spacing);
        t.setIncludeFontPadding(false);
        return t;
    }

    public static int alpha(int color, float a) {
        return Color.argb(Math.round(a * 255), Color.red(color), Color.green(color), Color.blue(color));
    }

    private static Paint textPaint(Context c, float sizeSp, Typeface tf, float spacing) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setTextSize(sp(c, sizeSp));
        p.setTypeface(tf);
        p.setLetterSpacing(spacing);
        return p;
    }

    // ------------------------------------------------------------ Deslizador

    public interface IntListener { void changed(int v); }

    /** Línea fina con un cuadrado como tirador. Doble toque = valor por defecto. */
    public static class LineSlider extends View {
        private final String label, unit;
        private final int min, max, def;
        private final boolean center;
        private final String leftEnd, rightEnd;
        private int value, color;
        private IntListener listener;
        private final Paint label_p, value_p, end_p, line_p;
        private long lastDown;
        private boolean resetting;

        public LineSlider(Context c, String label, int min, int max, int value, int def,
                          String unit, int color, boolean center, String leftEnd, String rightEnd) {
            super(c);
            this.label = label; this.min = min; this.max = max; this.def = def;
            this.unit = unit; this.color = color; this.center = center;
            this.leftEnd = leftEnd; this.rightEnd = rightEnd;
            this.value = Math.max(min, Math.min(max, value));
            label_p = textPaint(c, 11, medium, 0.2f);
            value_p = textPaint(c, 11, medium, 0.1f);
            value_p.setTextAlign(Paint.Align.RIGHT);
            end_p = textPaint(c, 9, medium, 0.2f);
            line_p = new Paint(Paint.ANTI_ALIAS_FLAG);
        }

        public void setListener(IntListener l) { listener = l; }

        @Override
        protected void onMeasure(int w, int h) {
            int height = (int) dp(getContext(), leftEnd != null ? 84 : 68);
            setMeasuredDimension(getDefaultSize(getSuggestedMinimumWidth(), w), height);
        }

        private float x0() { return dp(getContext(), 7); }
        private float x1() { return getWidth() - dp(getContext(), 7); }

        @Override
        protected void onDraw(Canvas cv) {
            Context c = getContext();
            float ty = dp(c, 16);
            label_p.setColor(color);
            value_p.setColor(alpha(color, 0.6f));
            cv.drawText(label, 0, ty, label_p);
            String v = (center && value > 0 ? "+" : "") + value + unit;
            cv.drawText(v, getWidth(), ty, value_p);

            float y = dp(c, 44);
            float x0 = x0(), x1 = x1();
            line_p.setColor(alpha(color, 0.25f));
            line_p.setStrokeWidth(dp(c, 1));
            cv.drawLine(x0, y, x1, y, line_p);

            float pos = x0 + (value - min) / (float) (max - min) * (x1 - x0);
            float from = center ? x0 + (0 - min) / (float) (max - min) * (x1 - x0) : x0;
            line_p.setColor(color);
            line_p.setStrokeWidth(dp(c, 2));
            cv.drawLine(from, y, pos, y, line_p);

            float k = dp(c, 6);
            line_p.setStyle(Paint.Style.FILL);
            cv.drawRect(pos - k, y - k, pos + k, y + k, line_p);

            if (leftEnd != null) {
                end_p.setColor(alpha(color, 0.45f));
                end_p.setTextAlign(Paint.Align.LEFT);
                cv.drawText(leftEnd, 0, y + dp(c, 26), end_p);
                end_p.setTextAlign(Paint.Align.RIGHT);
                cv.drawText(rightEnd, getWidth(), y + dp(c, 26), end_p);
            }
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                    long now = System.currentTimeMillis();
                    if (now - lastDown < 300) {
                        resetting = true;
                        set(def);
                    } else {
                        resetting = false;
                        fromX(e.getX());
                    }
                    lastDown = now;
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (!resetting) fromX(e.getX());
                    return true;
                default:
                    return true;
            }
        }

        private void fromX(float x) {
            float f = (x - x0()) / (x1() - x0());
            set(min + Math.round(f * (max - min)));
        }

        private void set(int v) {
            v = Math.max(min, Math.min(max, v));
            if (v == value) return;
            value = v;
            invalidate();
            if (listener != null) listener.changed(v);
        }
    }

    // ------------------------------------------------------------ Interruptor

    public static class Toggle extends View {
        private final String label;
        private final int color;
        private boolean on;
        private IntListener listener;
        private final Paint tp, bp;

        public Toggle(Context c, String label, boolean on, int color) {
            super(c);
            this.label = label; this.on = on; this.color = color;
            tp = textPaint(c, 11, medium, 0.2f);
            bp = new Paint(Paint.ANTI_ALIAS_FLAG);
            setOnClickListener(v -> {
                this.on = !this.on;
                invalidate();
                if (listener != null) listener.changed(this.on ? 1 : 0);
            });
        }

        public void setListener(IntListener l) { listener = l; }

        @Override
        protected void onMeasure(int w, int h) {
            setMeasuredDimension(getDefaultSize(getSuggestedMinimumWidth(), w), (int) dp(getContext(), 56));
        }

        @Override
        protected void onDraw(Canvas cv) {
            Context c = getContext();
            float cy = getHeight() / 2f;
            tp.setColor(color);
            cv.drawText(label, 0, cy + dp(c, 4), tp);
            float s = dp(c, 9);
            float cx = getWidth() - s - dp(c, 1);
            bp.setColor(color);
            bp.setStrokeWidth(dp(c, 1.5f));
            bp.setStyle(on ? Paint.Style.FILL : Paint.Style.STROKE);
            cv.drawRect(cx - s, cy - s, cx + s, cy + s, bp);
        }
    }

    // ------------------------------------------------------------ Selector  < VALOR >

    public static class Selector extends View {
        private final String label;
        private final String[] items;
        private final int color;
        private int index;
        private IntListener listener;
        private final Paint lp, vp, ap;
        private float leftArrowX;

        public Selector(Context c, String label, String[] items, int index, int color) {
            super(c);
            this.label = label; this.items = items; this.color = color;
            this.index = Math.max(0, Math.min(items.length - 1, index));
            lp = textPaint(c, 11, medium, 0.2f);
            vp = textPaint(c, 13, medium, 0.15f);
            vp.setTextAlign(Paint.Align.CENTER);
            ap = new Paint(Paint.ANTI_ALIAS_FLAG);
        }

        public void setListener(IntListener l) { listener = l; }

        @Override
        protected void onMeasure(int w, int h) {
            setMeasuredDimension(getDefaultSize(getSuggestedMinimumWidth(), w), (int) dp(getContext(), 56));
        }

        @Override
        protected void onDraw(Canvas cv) {
            Context c = getContext();
            float cy = getHeight() / 2f;
            lp.setColor(alpha(color, 0.6f));
            cv.drawText(label, 0, cy + dp(c, 4), lp);

            String v = items[index];
            float vw = vp.measureText(v);
            float a = dp(c, 5);
            float rightArrowX = getWidth() - a - dp(c, 2);
            float valueCx = rightArrowX - dp(c, 22) - vw / 2;
            leftArrowX = valueCx - vw / 2 - dp(c, 22);
            vp.setColor(color);
            cv.drawText(v, valueCx, cy + dp(c, 5), vp);

            ap.setColor(color);
            ap.setStyle(Paint.Style.FILL);
            Path p = new Path();
            p.moveTo(rightArrowX + a, cy); p.lineTo(rightArrowX - a, cy - a * 1.2f);
            p.lineTo(rightArrowX - a, cy + a * 1.2f); p.close();
            p.moveTo(leftArrowX - a, cy); p.lineTo(leftArrowX + a, cy - a * 1.2f);
            p.lineTo(leftArrowX + a, cy + a * 1.2f); p.close();
            cv.drawPath(p, ap);
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            if (e.getActionMasked() == MotionEvent.ACTION_UP) {
                float x = e.getX();
                boolean prev = x < leftArrowX + dp(getContext(), 20)
                        && x > leftArrowX - dp(getContext(), 40);
                index = (index + (prev ? items.length - 1 : 1)) % items.length;
                invalidate();
                if (listener != null) listener.changed(index);
            }
            return true;
        }
    }

    // ------------------------------------------------------------ Botón rectangular

    public static TextView button(Context c, String s, int color, boolean filled) {
        TextView b = text(c, s, 12, filled ? Color.BLACK : color, medium, 0.3f);
        b.setGravity(android.view.Gravity.CENTER);
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        if (filled) bg.setColor(color);
        else bg.setStroke((int) dp(c, 1.5f), color);
        b.setBackground(bg);
        b.setClickable(true);
        b.setMinHeight((int) dp(c, 54));
        return b;
    }

    // ------------------------------------------------------------ Botón de grabar

    public static class RecordButton extends View {
        private float morph = 0;
        private boolean recording;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();

        public RecordButton(Context c) { super(c); setClickable(true); }

        public void setRecording(boolean rec) {
            if (rec == recording) return;
            recording = rec;
            ValueAnimator a = ValueAnimator.ofFloat(morph, rec ? 1f : 0f);
            a.setDuration(260);
            a.addUpdateListener(an -> { morph = (float) an.getAnimatedValue(); invalidate(); });
            a.start();
        }

        @Override
        protected void onDraw(Canvas cv) {
            float cx = getWidth() / 2f, cy = getHeight() / 2f;
            float rad = Math.min(cx, cy) - dp(getContext(), 2);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(getContext(), 1.5f));
            p.setColor(Color.argb(110, 255, 255, 255));
            cv.drawCircle(cx, cy, rad, p);
            p.setStyle(Paint.Style.FILL);
            p.setColor(Color.parseColor("#FF3B30"));
            float h = rad * (0.62f + (0.34f - 0.62f) * morph);
            float corner = h + (dp(getContext(), 3) - h) * morph;
            r.set(cx - h, cy - h, cx + h, cy + h);
            cv.drawRoundRect(r, corner, corner, p);
        }
    }

    // ------------------------------------------------------------ Botón escuchar

    public static class PlayButton extends View {
        private int color = Color.WHITE;
        private boolean playing;
        private float progress = -1;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();

        public PlayButton(Context c) { super(c); setClickable(true); }

        public void setColor(int c) { color = c; invalidate(); }
        public void setPlaying(boolean b) { playing = b; invalidate(); }
        public void setProgress(float f) { progress = f; invalidate(); }

        @Override
        protected void onDraw(Canvas cv) {
            Context c = getContext();
            float cx = getWidth() / 2f, cy = getHeight() / 2f;
            float s = dp(c, 8);
            p.setColor(isEnabled() ? color : alpha(color, 0.25f));
            p.setStyle(Paint.Style.FILL);
            if (playing) {
                cv.drawRect(cx - s * 0.8f, cy - s * 0.8f, cx + s * 0.8f, cy + s * 0.8f, p);
            } else {
                Path t = new Path();
                t.moveTo(cx - s * 0.7f, cy - s);
                t.lineTo(cx + s, cy);
                t.lineTo(cx - s * 0.7f, cy + s);
                t.close();
                cv.drawPath(t, p);
            }
            float rad = Math.min(cx, cy) - dp(c, 2);
            r.set(cx - rad, cy - rad, cx + rad, cy + rad);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(c, 1.5f));
            p.setColor(alpha(color, isEnabled() ? 0.3f : 0.12f));
            cv.drawCircle(cx, cy, rad, p);
            if (progress >= 0) {
                p.setColor(color);
                cv.drawArc(r, -90, 360 * progress, false, p);
            }
        }
    }

    // ------------------------------------------------------------ Indicador de páginas

    public static class Indicator extends View {
        private final int count;
        private int current, enabledMax, color = Color.WHITE;
        private IntListener listener;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        public Indicator(Context c, int count) { super(c); this.count = count; }

        public void setListener(IntListener l) { listener = l; }
        public void set(int current, int enabledMax, int color) {
            this.current = current; this.enabledMax = enabledMax; this.color = color; invalidate();
        }

        private float slot() { return dp(getContext(), 20); }

        @Override
        protected void onMeasure(int w, int h) {
            setMeasuredDimension((int) (slot() * count + dp(getContext(), 12)), (int) dp(getContext(), 48));
        }

        @Override
        protected void onDraw(Canvas cv) {
            Context c = getContext();
            float cy = getHeight() / 2f, s = dp(c, 3);
            for (int i = 0; i < count; i++) {
                float x = i * slot() + dp(c, 4);
                if (i == current) {
                    p.setColor(color);
                    cv.drawRect(x, cy - s, x + dp(c, 14), cy + s, p);
                } else {
                    p.setColor(i <= enabledMax ? alpha(color, 0.35f) : Color.argb(255, 40, 40, 40));
                    cv.drawRect(x, cy - s, x + 2 * s, cy + s, p);
                }
            }
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            if (e.getActionMasked() == MotionEvent.ACTION_UP && listener != null) {
                int i = (int) ((e.getX() - dp(getContext(), 4) + dp(getContext(), 3)) / slot());
                if (i >= 0 && i < count) listener.changed(i);
            }
            return true;
        }
    }

    // ------------------------------------------------------------ Figura geométrica

    public static class Glyph extends View {
        public static final int TRIANGLE = 0, CIRCLE = 1, SQUARE = 2, HALF = 3, BARS = 4;
        private final int type, color;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        public Glyph(Context c, int type, int color) { super(c); this.type = type; this.color = color; }

        @Override
        protected void onDraw(Canvas cv) {
            float w = getWidth(), h = getHeight(), m = Math.min(w, h);
            p.setColor(color);
            switch (type) {
                case TRIANGLE: {
                    Path t = new Path();
                    t.moveTo(w / 2, (h - m) / 2); t.lineTo((w + m) / 2, (h + m) / 2);
                    t.lineTo((w - m) / 2, (h + m) / 2); t.close();
                    cv.drawPath(t, p);
                    break;
                }
                case CIRCLE: cv.drawCircle(w / 2, h / 2, m / 2, p); break;
                case SQUARE: cv.drawRect((w - m) / 2, (h - m) / 2, (w + m) / 2, (h + m) / 2, p); break;
                case HALF:
                    cv.drawArc(new RectF((w - m) / 2, (h - m) / 2, (w + m) / 2, (h + m) / 2),
                            180, 180, true, p);
                    break;
                default: {
                    float b = m / 5;
                    cv.drawRect((w - m) / 2, (h - m) / 2, (w - m) / 2 + b, (h + m) / 2, p);
                    cv.drawRect(w / 2 - b / 2, (h - m) / 2 + m * 0.3f, w / 2 + b / 2, (h + m) / 2, p);
                    cv.drawRect((w + m) / 2 - b, (h - m) / 2 + m * 0.6f, (w + m) / 2, (h + m) / 2, p);
                }
            }
        }
    }
}
