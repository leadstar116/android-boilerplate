package com.example.shop.ui;

import android.os.Bundle;
import android.graphics.Color;
import android.text.InputFilter;
import android.widget.*;

public final class SettingsActivity extends AppActivity {
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);root();titleBar("Settings");
        LinearLayout content=scrollContent();fill(content,text("Theme color",20,INK,true));space(content,8);
        fill(content,text("Choose the accent used for buttons, highlights and inputs.",14,MUTED,false));space(content,18);
        int[] colors={0xff245b51,0xff1d4ed8,0xff9333ea,0xffb45309,0xffbd294d,0xff263238};
        String[] names={"Forest","Ocean","Violet","Amber","Rose","Slate"};
        for(int i=0;i<colors.length;i++){
            final int c=colors[i];
            Button swatch=button(names[i]+(accent==c?"  ✓":""),true,()->save(c));
            swatch.setBackground(shape(c,12));swatch.setTextColor(contrast(c));fill(content,swatch);space(content,8);
        }
        space(content,12);
        fill(content,text("Custom hex color",15,INK,true));
        EditText value=new EditText(this);value.setSingleLine(true);value.setFilters(new InputFilter[]{new InputFilter.LengthFilter(7)});
        value.setText(String.format(java.util.Locale.US,"#%06X",accent&0xffffff));tint(value);value.setContentDescription("Hex color");fill(content,value);
        fill(content,button("Apply custom color",true,()->{
            String hex=value.getText().toString().trim();
            if(!hex.matches("#[0-9a-fA-F]{6}")){value.setError("Use #RRGGBB");return;}
            save(Color.parseColor(hex));
        }));
        space(content,8);fill(content,button("Reset to default",false,()->save(com.example.shop.data.ThemePreferences.DEFAULT)));
    }
    private void save(int color){app.theme.setAccent(color);recreate();}
}
