package com.karaoketune.app;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;

import java.util.ArrayList;
import java.util.List;

/** Ventanas que se deslizan en horizontal con fundido. */
public class Pager extends FrameLayout {

    public interface Listener { void onPage(int index); }

    private static final float PARALLAX = 0.45f;

    private final List<View> pages = new ArrayList<>();
    private int current = 0, maxPage = 0;
    private float downX, downY, dragDx;
    private boolean dragging;
    private VelocityTracker vt;
    private final int slop;
    private ValueAnimator anim;
    private Listener listener;

    public Pager(Context c) {
        super(c);
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
    }

    public void setListener(Listener l) { listener = l; }
    public int getCurrent() { return current; }
    public int getMaxPage() { return maxPage; }

    public void addPage(View v) {
        pages.add(v);
        addView(v, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        v.setVisibility(pages.size() == 1 ? VISIBLE : INVISIBLE);
    }

    public void setMaxPage(int m) {
        maxPage = Math.max(0, Math.min(m, pages.size() - 1));
        if (current > maxPage) jumpTo(maxPage);
    }

    public void goTo(int i) {
        if (i == current || i < 0 || i > maxPage) return;
        if (anim != null && anim.isRunning()) return;
        animateTo(i, 0);
    }

    public void jumpTo(int i) {
        if (anim != null) anim.cancel();
        current = i;
        reset();
        if (listener != null) listener.onPage(current);
    }

    @Override
    public boolean shouldDelayChildPressedState() { return false; }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getX();
                downY = e.getY();
                dragging = false;
                return false;
            case MotionEvent.ACTION_MOVE:
                if (!dragging) startDragIfNeeded(e);
                return dragging;
            default:
                return false;
        }
    }

    private void startDragIfNeeded(MotionEvent e) {
        float dx = e.getX() - downX, dy = e.getY() - downY;
        if (maxPage > 0 && Math.abs(dx) > slop && Math.abs(dx) > Math.abs(dy) * 1.3f) {
            if (anim != null && anim.isRunning()) return;
            dragging = true;
            downX = e.getX();
            dragDx = 0;
            if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (vt == null) vt = VelocityTracker.obtain();
        vt.addMovement(e);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getX();
                downY = e.getY();
                dragging = false;
                return true;
            case MotionEvent.ACTION_MOVE:
                if (!dragging) startDragIfNeeded(e);
                if (dragging) {
                    float dx = e.getX() - downX;
                    if ((dx < 0 && current >= maxPage) || (dx > 0 && current <= 0)) dx *= 0.25f;
                    dragDx = dx;
                    render(dx, dx < 0 ? current + 1 : current - 1);
                }
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (dragging) {
                    vt.computeCurrentVelocity(1000);
                    float v = vt.getXVelocity();
                    int w = getWidth();
                    int target = current;
                    if ((dragDx < -w * 0.22f || v < -900) && current < maxPage) target = current + 1;
                    else if ((dragDx > w * 0.22f || v > 900) && current > 0) target = current - 1;
                    animateTo(target, dragDx);
                }
                dragging = false;
                vt.recycle();
                vt = null;
                return true;
            default:
                return true;
        }
    }

    private void render(float dx, int neighbor) {
        int w = getWidth();
        if (w == 0) return;
        if (neighbor < 0 || neighbor > maxPage || neighbor == current) neighbor = -1;
        float f = Math.min(1f, Math.abs(dx) / w);
        for (int i = 0; i < pages.size(); i++) {
            if (i != current && i != neighbor) pages.get(i).setVisibility(INVISIBLE);
        }
        View cur = pages.get(current);
        cur.setVisibility(VISIBLE);
        cur.setTranslationX(dx * PARALLAX);
        cur.setAlpha(1f - f);
        if (neighbor >= 0) {
            View n = pages.get(neighbor);
            n.setVisibility(VISIBLE);
            float sign = neighbor > current ? 1f : -1f;
            n.setTranslationX(sign * w * PARALLAX * (1f - f));
            n.setAlpha(f);
        }
    }

    private void animateTo(final int target, float fromDx) {
        int w = getWidth();
        final float endDx = target > current ? -w : (target < current ? w : 0);
        final int neighbor = target != current ? target : (fromDx < 0 ? current + 1 : current - 1);
        if (anim != null) anim.cancel();
        anim = ValueAnimator.ofFloat(fromDx, endDx);
        anim.setDuration(380);
        anim.setInterpolator(new DecelerateInterpolator(1.6f));
        anim.addUpdateListener(a -> render((float) a.getAnimatedValue(), neighbor));
        anim.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator a) {
                current = target;
                reset();
                if (listener != null) listener.onPage(current);
            }
        });
        anim.start();
    }

    private void reset() {
        for (int i = 0; i < pages.size(); i++) {
            View p = pages.get(i);
            p.setTranslationX(0);
            p.setAlpha(1f);
            p.setVisibility(i == current ? VISIBLE : INVISIBLE);
        }
    }
}
