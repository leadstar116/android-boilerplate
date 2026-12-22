package com.example.shop.ui;

import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.ProgressBar;
import com.example.shop.R;
import com.example.shop.presentation.ScreenState;
import com.example.shop.network.NetworkFailure;

/** Shared loading/empty/error/offline affordance for Activity content. */
final class StateView extends LinearLayout {
    private final TextView message;
    private final Button retry;
    private final ProgressBar pending;
    StateView(AppActivity activity,Runnable retryAction){
        super(activity);setOrientation(VERTICAL);setGravity(Gravity.CENTER);
        pending=new ProgressBar(activity);addView(pending,new LayoutParams(activity.dp(32),activity.dp(32)));
        message=activity.text("",14,AppActivity.MUTED,false);message.setGravity(Gravity.CENTER);
        message.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        addView(message,new LayoutParams(-1,-2));
        retry=activity.button(activity.getString(R.string.retry),true,retryAction);
        addView(retry,new LayoutParams(-1,-2));retry.setVisibility(View.GONE);
        setVisibility(View.GONE);
    }
    static int failureText(NetworkFailure.Kind kind){
        if(kind==null)return R.string.connection_retry;
        switch(kind){
            case OFFLINE:return R.string.offline_retry;
            case TIMEOUT:return R.string.request_timeout;
            case RATE_LIMIT:return R.string.request_rate_limited;
            case TLS:return R.string.secure_connection_error;
            case PROTOCOL:case BODY_LIMIT:return R.string.invalid_server_response;
            case QUEUE:return R.string.request_busy;
            case LOCAL:return R.string.local_request_error;
            default:return R.string.connection_retry;
        }
    }
    void show(ScreenState.Kind state,String contentMessage){show(state,contentMessage,null);}
    void show(ScreenState.Kind state,String contentMessage,NetworkFailure.Kind failure){
        int defaultText;
        switch(state){
            case LOADING:defaultText=R.string.loading_products;break;
            case EMPTY:defaultText=R.string.no_matching_products;break;
            case OFFLINE:defaultText=R.string.offline_retry;break;
            case ERROR:defaultText=failureText(failure);break;
            default:defaultText=0;
        }
        String text=contentMessage!=null?contentMessage:defaultText==0?"":getContext().getString(defaultText);
        if(!text.contentEquals(message.getText()))message.setText(text);
        pending.setVisibility(state==ScreenState.Kind.LOADING?View.VISIBLE:View.GONE);
        retry.setVisibility(state==ScreenState.Kind.ERROR||state==ScreenState.Kind.OFFLINE?View.VISIBLE:View.GONE);
        setVisibility(text.isEmpty()&&state!=ScreenState.Kind.LOADING?View.GONE:View.VISIBLE);
    }
}
