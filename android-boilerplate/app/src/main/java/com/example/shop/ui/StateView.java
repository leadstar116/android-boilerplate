package com.example.shop.ui;

import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.example.shop.R;
import com.example.shop.presentation.ScreenState;

/** Shared loading/empty/error/offline affordance for Activity content. */
final class StateView extends LinearLayout {
    private final TextView message;
    private final Button retry;
    StateView(AppActivity activity,Runnable retryAction){
        super(activity);setOrientation(VERTICAL);setGravity(Gravity.CENTER);
        message=activity.text("",14,AppActivity.MUTED,false);message.setGravity(Gravity.CENTER);
        addView(message,new LayoutParams(-1,-2));
        retry=activity.button(activity.getString(R.string.retry),true,retryAction);
        addView(retry,new LayoutParams(-1,-2));retry.setVisibility(View.GONE);
        setVisibility(View.GONE);
    }
    void show(ScreenState.Kind state,String contentMessage){
        int defaultText;
        switch(state){
            case LOADING:defaultText=R.string.loading_products;break;
            case EMPTY:defaultText=R.string.no_matching_products;break;
            case OFFLINE:defaultText=R.string.offline_retry;break;
            case ERROR:defaultText=R.string.connection_retry;break;
            default:defaultText=0;
        }
        String text=contentMessage!=null?contentMessage:defaultText==0?"":getContext().getString(defaultText);
        message.setText(text);
        retry.setVisibility(state==ScreenState.Kind.ERROR||state==ScreenState.Kind.OFFLINE?View.VISIBLE:View.GONE);
        setVisibility(text.isEmpty()?View.GONE:View.VISIBLE);
    }
}
