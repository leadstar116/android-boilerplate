package com.example.shop.ui;

import android.os.Bundle;
import android.text.InputFilter;
import android.widget.*;
import com.example.shop.R;
import com.example.shop.data.ThemeTokens;

public final class SettingsActivity extends AppActivity {
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);root();titleBar(getString(R.string.settings));
        LinearLayout content=scrollContent();fill(content,text(getString(R.string.theme_color),20,INK,true));space(content,8);
        fill(content,text(getString(R.string.theme_description),14,MUTED,false));space(content,18);
        int[] colors=ThemeTokens.predefinedAccents();
        int[] names={R.string.forest,R.string.ocean,R.string.violet,R.string.amber,R.string.rose,R.string.slate};
        for(int i=0;i<colors.length;i++){
            final int c=colors[i];
            Button swatch=button(getString(names[i])+(accent==c?getString(R.string.selected_suffix):""),true,()->save(c));
            fill(content,swatch);space(content,8);
        }
        space(content,12);fill(content,text(getString(R.string.custom_hex_color),15,INK,true));
        EditText value=new EditText(this);value.setSingleLine(true);value.setFilters(new InputFilter[]{new InputFilter.LengthFilter(7)});
        value.setText(String.format(java.util.Locale.US,"#%06X",accent&0xffffff));ShopControls.field(this,value);value.setContentDescription(getString(R.string.hex_color));fill(content,value);
        fill(content,button(getString(R.string.apply_custom_color),true,()->{
            try{save(services.theme().previewAccent(value.getText().toString()));}
            catch(IllegalArgumentException bad){value.setError(getString(R.string.hex_format_error));}
        }));
        space(content,8);fill(content,button(getString(R.string.reset_default),false,()->save(com.example.shop.data.ThemePreferences.DEFAULT)));
        bottomNav(NavigationState.Tab.SETTINGS);
    }
    private void save(int color){services.theme().setAccent(color);recreate();}
}
