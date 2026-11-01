/*
 * Author: 一苇杭之 · Copyright ©2026 Lrtwjhs
 */

package com.lumina.weather.ui;

import android.content.Context;
import android.util.AttributeSet;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;

/* JADX INFO: loaded from: C:\Users\Admin\AppData\Local\Temp\yunjia_apk\classes.dex */
public class SwipeFrameLayout extends FrameLayout {
    private final GestureDetector detector;
    private boolean ignoreGesture;
    private OnSwipeListener listener;

    public interface OnSwipeListener {
        void onSwipeLeft();

        void onSwipeRight();
    }

    public SwipeFrameLayout(Context context) {
        super(context);
        this.ignoreGesture = false;
        this.detector = makeDetector(context);
    }

    public SwipeFrameLayout(Context context, AttributeSet attributeSet) {
        super(context, attributeSet);
        this.ignoreGesture = false;
        this.detector = makeDetector(context);
    }

    public void setOnSwipeListener(OnSwipeListener onSwipeListener) {
        this.listener = onSwipeListener;
    }

    private GestureDetector makeDetector(Context context) {
        return new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() { // from class: com.lumina.weather.ui.SwipeFrameLayout.1
            @Override // android.view.GestureDetector.SimpleOnGestureListener, android.view.GestureDetector.OnGestureListener
            public boolean onFling(MotionEvent motionEvent, MotionEvent motionEvent2, float f, float f2) {
                if (SwipeFrameLayout.this.ignoreGesture || motionEvent == null || motionEvent2 == null || SwipeFrameLayout.this.listener == null) {
                    return false;
                }
                float x = motionEvent2.getX() - motionEvent.getX();
                if (Math.abs(x) <= Math.abs(motionEvent2.getY() - motionEvent.getY()) * 1.6f || Math.abs(f) <= 700.0f) {
                    return false;
                }
                if (x < 0.0f) {
                    SwipeFrameLayout.this.listener.onSwipeLeft();
                } else {
                    SwipeFrameLayout.this.listener.onSwipeRight();
                }
                return true;
            }
        });
    }

    @Override // android.view.ViewGroup, android.view.View
    public boolean dispatchTouchEvent(MotionEvent motionEvent) {
        int actionMasked = motionEvent.getActionMasked();
        if (actionMasked == 0) {
            this.ignoreGesture = hitsHorizontalScroller(this, motionEvent.getX(), motionEvent.getY());
        }
        this.detector.onTouchEvent(motionEvent);
        boolean zDispatchTouchEvent = super.dispatchTouchEvent(motionEvent);
        if (actionMasked == 1 || actionMasked == 3) {
            this.ignoreGesture = false;
        }
        return zDispatchTouchEvent;
    }

    private boolean hitsHorizontalScroller(ViewGroup viewGroup, float f, float f2) {
        float scrollX = f + viewGroup.getScrollX();
        float scrollY = f2 + viewGroup.getScrollY();
        for (int childCount = viewGroup.getChildCount() - 1; childCount >= 0; childCount--) {
            View childAt = viewGroup.getChildAt(childCount);
            if (childAt.getVisibility() == 0) {
                float left = scrollX - childAt.getLeft();
                float top = scrollY - childAt.getTop();
                if (left >= 0.0f && top >= 0.0f && left <= childAt.getWidth() && top <= childAt.getHeight()) {
                    if (childAt instanceof HorizontalScrollView) {
                        return true;
                    }
                    if ((childAt instanceof ViewGroup) && hitsHorizontalScroller((ViewGroup) childAt, left, top)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }
}
