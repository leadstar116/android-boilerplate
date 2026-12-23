package com.example.shop.ui;

import android.view.Gravity;
import android.view.View;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.example.shop.R;
import com.example.shop.data.ThemeTokens;

/** Programmatic 56dp bar; the root adds safe-area padding and host supplies Back action. */
@android.annotation.SuppressLint("ViewConstructor")
final class ShopAppBar extends LinearLayout {
    private final ImageButton backButton;
    private final TextView label;
    ShopAppBar(AppActivity host,String title,boolean child,Runnable back){
        super(host);setOrientation(HORIZONTAL);setGravity(Gravity.CENTER_VERTICAL);
        setMinimumHeight(host.dp(ThemeTokens.APP_BAR_DP));
        backButton=new ImageButton(host);backButton.setImageResource(R.drawable.ic_back);
        backButton.setBackground(ShopControls.surface(host,ThemeTokens.SURFACE,ThemeTokens.DIVIDER,12));
        backButton.setContentDescription(host.getString(R.string.back));backButton.setOnClickListener(v->back.run());
        backButton.setOnFocusChangeListener((view,focused)->backButton.setBackground(ShopControls.surface(host,
            ThemeTokens.SURFACE,focused?ThemeTokens.FOCUS:ThemeTokens.DIVIDER,12)));
        addView(backButton,new LayoutParams(host.dp(ThemeTokens.TOUCH_MIN_DP),host.dp(ThemeTokens.TOUCH_MIN_DP)));
        label=host.text(title,ThemeTokens.APP_BAR_SP,ThemeTokens.INK,true);
        label.setGravity(Gravity.CENTER_VERTICAL);label.setPadding(host.dp(child?12:0),0,0,0);
        label.setMaxLines(2);label.setEllipsize(android.text.TextUtils.TruncateAt.END);
        addView(label,new LayoutParams(0,-2,1));
        setChild(child);
    }
    void setChild(boolean child){
        backButton.setVisibility(child?View.VISIBLE:View.GONE);
        label.setPadding(child?Math.round(12*getResources().getDisplayMetrics().density):0,0,0,0);
    }
}
