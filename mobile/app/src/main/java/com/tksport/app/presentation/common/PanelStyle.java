package com.tksport.app.presentation.common;

import android.view.Gravity;
import android.widget.TextView;
import androidx.annotation.DrawableRes;
import com.tksport.app.R;

public final class PanelStyle {
    private PanelStyle() {}

    private static int dp(TextView view, int units) {
        return Math.round(view.getResources().getDisplayMetrics().density * units);
    }

    public static void heading(TextView view, @DrawableRes int icon) {
        view.setCompoundDrawablesRelativeWithIntrinsicBounds(icon, 0, 0, 0);
        view.setCompoundDrawablePadding(dp(view, 10));
        view.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        view.setTextColor(view.getContext().getColor(R.color.tk_primary));
    }

    public static void empty(TextView view, @DrawableRes int icon) {
        view.setBackgroundResource(R.drawable.bg_field);
        view.setTextAppearance(R.style.TextAppearance_TKSport_Body);
        view.setCompoundDrawablesRelativeWithIntrinsicBounds(0, icon, 0, 0);
        view.setCompoundDrawablePadding(dp(view, 12));
        view.setGravity(Gravity.CENTER);
        int margin = dp(view, 20);
        view.setPadding(margin, margin, margin, margin);
    }
}
