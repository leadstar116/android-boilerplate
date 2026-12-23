package com.example.shop.ui;

import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.Gravity;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Button;
import android.widget.EditText;
import com.example.shop.R;
import com.example.shop.data.ThemeTokens;

/** Small native control styling shared by the shell and later screen work. */
final class ShopControls {
    private ShopControls(){}
    static GradientDrawable surface(AppActivity host,int fill,int stroke,int radiusDp){
        GradientDrawable shape=new GradientDrawable();shape.setColor(fill);shape.setCornerRadius(host.dp(radiusDp));
        shape.setStroke(host.dp(1),stroke);return shape;
    }
    static void button(AppActivity host,Button button,boolean primary){
        int fill=primary?host.accent:ThemeTokens.SURFACE;
        int stroke=primary?ThemeTokens.essentialOutline(fill,ThemeTokens.CANVAS):ThemeTokens.CONTROL_OUTLINE;
        actionColors(host,button,fill,primary?ThemeTokens.contrast(fill):ThemeTokens.INK,stroke,12);
        button.setMinHeight(host.dp(ThemeTokens.FIELD_MIN_DP));
        button.setAllCaps(false);
        button.setFocusable(true);
    }
    private static void actionColors(AppActivity host,Button button,int fill,int ink,int stroke,int radius){
        ColorStateList labels=new ColorStateList(new int[][]{new int[]{-android.R.attr.state_enabled},new int[]{}},
            new int[]{ThemeTokens.DISABLED_TEXT,ink});
        button.setTextColor(labels);
        StateListDrawable states=new StateListDrawable();
        states.addState(new int[]{-android.R.attr.state_enabled},
            surface(host,ThemeTokens.DISABLED_SURFACE,ThemeTokens.CONTROL_OUTLINE,radius));
        states.addState(new int[]{android.R.attr.state_focused},surface(host,fill,ThemeTokens.FOCUS,radius));
        states.addState(new int[]{},surface(host,fill,stroke,radius));
        button.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33000000),states,null));
    }
    static void field(AppActivity host,EditText field){
        field.setMinHeight(host.dp(ThemeTokens.FIELD_MIN_DP));
        field.setTextColor(ThemeTokens.INK);field.setHintTextColor(ThemeTokens.SECONDARY);
        field.setBackground(new RippleDrawable(ColorStateList.valueOf(0x22000000),
            surface(host,ThemeTokens.SURFACE,ThemeTokens.CONTROL_OUTLINE,12),null));
        field.setPadding(host.dp(12),host.dp(8),host.dp(12),host.dp(8));
        field.setOnFocusChangeListener((view,focused)->field.setBackground(new RippleDrawable(
            ColorStateList.valueOf(0x22000000),surface(host,ThemeTokens.SURFACE,
                focused?ThemeTokens.FOCUS:ThemeTokens.CONTROL_OUTLINE,12),null)));
    }
    static LinearLayout labeledField(AppActivity host,String label,EditText field){
        LinearLayout group=host.vertical();TextView caption=host.text(label,ThemeTokens.LABEL_SP,ThemeTokens.INK,true);
        group.addView(caption,new LinearLayout.LayoutParams(-1,-2));
        field(host,field);field.setId(View.generateViewId());caption.setLabelFor(field.getId());
        group.addView(field,new LinearLayout.LayoutParams(-1,-2));return group;
    }
    static Button chip(AppActivity host,String label,boolean selected,Runnable action){
        Button button=host.button(label+(selected?host.getString(R.string.selected_suffix):""),false,action);
        int fill=selected?host.accent:ThemeTokens.SURFACE;
        actionColors(host,button,fill,selected?ThemeTokens.contrast(fill):ThemeTokens.INK,
            selected?ThemeTokens.essentialOutline(fill,ThemeTokens.CANVAS):ThemeTokens.CONTROL_OUTLINE,20);
        button.setMinWidth(host.dp(ThemeTokens.TOUCH_MIN_DP));
        button.setContentDescription(selected?host.getString(R.string.selected_tab,label):label);
        if(selected){
            Drawable check=host.getDrawable(R.drawable.ic_check).mutate();check.setTint(ThemeTokens.contrast(fill));
            check.setBounds(0,0,host.dp(18),host.dp(18));button.setCompoundDrawablesRelative(check,null,null,null);
            button.setCompoundDrawablePadding(host.dp(6));
        }
        ShopControls.selected(button,selected);return button;
    }
    static Button swatch(AppActivity host,String label,int color,boolean selected,Runnable action){
        int fill=ThemeTokens.opaque(color),ink=ThemeTokens.contrast(fill);
        Button button=host.button(label+(selected?host.getString(R.string.selected_suffix):""),true,action);
        actionColors(host,button,fill,ink,ThemeTokens.essentialOutline(fill,ThemeTokens.CANVAS),12);
        ShopControls.selected(button,selected);
        button.setContentDescription(host.getString(selected?R.string.selected_tab:R.string.color_option,label));
        if(selected){
            Drawable check=host.getDrawable(R.drawable.ic_check).mutate();check.setTint(ink);
            check.setBounds(0,0,host.dp(18),host.dp(18));
            button.setCompoundDrawablesRelative(check,null,null,null);
            button.setCompoundDrawablePadding(host.dp(8));
        }
        return button;
    }
    /** Programmatic shell control: an AppActivity host is required for theme tokens and actions. */
    @android.annotation.SuppressLint("ViewConstructor")
    static final class SearchControl extends LinearLayout {
        final EditText input;
        SearchControl(AppActivity host,String initial){
            super(host);setOrientation(HORIZONTAL);setGravity(Gravity.CENTER_VERTICAL);
            setBackground(surface(host,ThemeTokens.SURFACE,ThemeTokens.CONTROL_OUTLINE,12));
            ImageView icon=new ImageView(host);icon.setImageResource(R.drawable.ic_search);
            icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            addView(icon,new LayoutParams(host.dp(ThemeTokens.TOUCH_MIN_DP),host.dp(24)));
            input=new EditText(host);input.setSingleLine(true);input.setTextSize(ThemeTokens.PRODUCT_TITLE_SP);
            input.setHint(R.string.search_hint);input.setContentDescription(host.getString(R.string.search_products));
            input.setBackgroundColor(android.graphics.Color.TRANSPARENT);input.setText(initial);
            input.setMinHeight(host.dp(ThemeTokens.FIELD_MIN_DP));
            input.setOnFocusChangeListener((view,focused)->setBackground(surface(host,ThemeTokens.SURFACE,
                focused?ThemeTokens.FOCUS:ThemeTokens.CONTROL_OUTLINE,12)));
            addView(input,new LayoutParams(0,-2,1));
            ImageButton clear=new ImageButton(host);clear.setImageResource(R.drawable.ic_clear);
            clear.setBackground(surface(host,ThemeTokens.SURFACE,ThemeTokens.CONTROL_OUTLINE,12));
            clear.setContentDescription(host.getString(R.string.clear_search));
            clear.setOnClickListener(view->input.setText(""));
            addView(clear,new LayoutParams(host.dp(ThemeTokens.TOUCH_MIN_DP),host.dp(ThemeTokens.TOUCH_MIN_DP)));
        }
    }
    static void selected(View view,boolean selected){view.setSelected(selected);view.setActivated(selected);}
}
