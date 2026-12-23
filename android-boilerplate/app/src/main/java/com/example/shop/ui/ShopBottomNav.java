package com.example.shop.ui;

import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.example.shop.R;
import com.example.shop.data.ThemeTokens;

/** Programmatic four-destination bar with host navigation; narrow/200% font uses two rows. */
@android.annotation.SuppressLint("ViewConstructor")
final class ShopBottomNav extends LinearLayout {
    private static final NavigationState.Tab[] TABS=NavigationState.Tab.values();
    private static final int[] LABELS={R.string.shop_tab,R.string.explore,R.string.account,R.string.settings};
    private static final int[] ICONS={R.drawable.ic_tab_shop,R.drawable.ic_tab_explore,R.drawable.ic_tab_account,R.drawable.ic_tab_settings};
    ShopBottomNav(AppActivity host,NavigationState.Tab selected){
        super(host);setOrientation(VERTICAL);
        float widthDp=getResources().getConfiguration().screenWidthDp;
        boolean twoRows=widthDp<360||getResources().getConfiguration().fontScale>=1.8f;
        int columns=twoRows?2:4;
        for(int start=0;start<4;start+=columns){
            LinearLayout row=new LinearLayout(host);row.setOrientation(HORIZONTAL);
            for(int i=start;i<start+columns;i++){
                final NavigationState.Tab destination=TABS[i];
                LinearLayout item=new LinearLayout(host);item.setOrientation(VERTICAL);item.setGravity(Gravity.CENTER);
                boolean active=destination==selected;
                item.setMinimumHeight(host.dp(ThemeTokens.BOTTOM_NAV_DP));
                item.setBackground(ShopControls.surface(host,ThemeTokens.SURFACE,
                    active?ThemeTokens.essentialOutline(host.accent,ThemeTokens.SURFACE):ThemeTokens.DIVIDER,10));
                ImageView icon=new ImageView(host);icon.setImageResource(ICONS[i]);
                icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                item.addView(icon,new LayoutParams(host.dp(24),host.dp(24)));
                TextView label=host.text(host.getString(LABELS[i]),ThemeTokens.LABEL_SP,ThemeTokens.INK,active);
                label.setGravity(Gravity.CENTER);label.setMaxLines(2);
                item.addView(label,new LayoutParams(-1,-2));
                item.setContentDescription(host.getString(active?R.string.selected_tab:R.string.tab_destination,host.getString(LABELS[i])));
                ShopControls.selected(item,active);
                item.setOnFocusChangeListener((view,focused)->item.setBackground(ShopControls.surface(host,ThemeTokens.SURFACE,
                    focused?ThemeTokens.FOCUS:active?ThemeTokens.essentialOutline(host.accent,ThemeTokens.SURFACE):ThemeTokens.DIVIDER,10)));
                item.setFocusable(true);item.setOnClickListener(v->host.navigateTab(destination));
                row.addView(item,new LayoutParams(0,-2,1));
            }
            addView(row,new LayoutParams(-1,-2));
        }
    }
}
