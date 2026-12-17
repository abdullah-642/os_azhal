package io.azhal.launcher;

import android.content.Context;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.widget.HorizontalScrollView;

/** Horizontal scroller that always settles on a whole page. */
public class Pager extends HorizontalScrollView {
    private VelocityTracker tracker;
    private int startPage;
    private int pageCount = 1;

    public Pager(Context c) {
        super(c);
        setHorizontalScrollBarEnabled(false);
        setOverScrollMode(View.OVER_SCROLL_NEVER);
        setFillViewport(true);
        setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
    }

    public void setPageCount(int n) {
        pageCount = Math.max(1, n);
    }

    public int currentPage() {
        int w = getWidth();
        return w == 0 ? 0 : Math.round((float) getScrollX() / w);
    }

    public void goTo(int page, boolean smooth) {
        int x = Math.max(0, Math.min(pageCount - 1, page)) * getWidth();
        if (smooth) smoothScrollTo(x, 0); else scrollTo(x, 0);
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent e) {
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN) begin(e);
        else if (tracker != null) tracker.addMovement(e);
        return super.onInterceptTouchEvent(e);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) begin(e);
        else if (tracker != null) tracker.addMovement(e);

        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            float vx = 0;
            if (tracker != null) {
                tracker.computeCurrentVelocity(1000);
                vx = tracker.getXVelocity();
                tracker.recycle();
                tracker = null;
            }
            super.onTouchEvent(e);
            settle(vx);
            return true;
        }
        return super.onTouchEvent(e);
    }

    private void begin(MotionEvent e) {
        if (tracker != null) tracker.recycle();
        tracker = VelocityTracker.obtain();
        tracker.addMovement(e);
        startPage = currentPage();
    }

    private void settle(float vx) {
        int w = getWidth();
        if (w == 0) return;
        float flick = 350 * getResources().getDisplayMetrics().density;
        int target;
        if (vx < -flick) target = startPage + 1;
        else if (vx > flick) target = startPage - 1;
        else target = Math.round((float) getScrollX() / w);
        target = Math.max(startPage - 1, Math.min(startPage + 1, target));
        final int page = target;
        post(new Runnable() {
            @Override public void run() { goTo(page, true); }
        });
    }

    @Override
    public void fling(int velocityX) {
        // paging replaces free flinging
    }
}
