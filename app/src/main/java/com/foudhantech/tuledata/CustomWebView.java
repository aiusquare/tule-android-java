package com.foudhantech.tuledata;

import android.content.Context;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.webkit.WebView;

public class CustomWebView extends WebView {

    private float initialY;

    public CustomWebView(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getAction()) {
            case MotionEvent.ACTION_DOWN:
                initialY = event.getY();
                break;
            case MotionEvent.ACTION_MOVE:
                float deltaY = event.getY() - initialY;
                if (deltaY > 100 && canScrollVertically(-1)) {
                    // User is trying to scroll up but WebView can still scroll up
                    return super.onTouchEvent(event);
                }
        }
        return super.onTouchEvent(event);
    }
}
