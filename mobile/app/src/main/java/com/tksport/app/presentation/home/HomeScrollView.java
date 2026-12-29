package com.tksport.app.presentation.home;

import android.content.Context;
import android.util.AttributeSet;
import android.view.MotionEvent;
import androidx.core.widget.NestedScrollView;

public final class HomeScrollView extends NestedScrollView {
    private float x,y;
    private boolean atTop;
    private Runnable refresh;

    public HomeScrollView(Context context, AttributeSet attrs) { super(context,attrs); }
    public void setRefresh(Runnable callback) { refresh=callback; }

    @Override public boolean dispatchTouchEvent(MotionEvent event) {
        switch(event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                x=event.getX(); y=event.getY(); atTop=!canScrollVertically(-1); break;
            case MotionEvent.ACTION_POINTER_DOWN:
            case MotionEvent.ACTION_CANCEL:
                atTop=false; break;
            case MotionEvent.ACTION_UP:
                float delta=event.getY()-y;
                if(atTop && !canScrollVertically(-1) && delta>96*getResources().getDisplayMetrics().density
                        && delta>2*Math.abs(event.getX()-x) && refresh!=null) refresh.run();
                atTop=false; break;
        }
        return super.dispatchTouchEvent(event);
    }
}