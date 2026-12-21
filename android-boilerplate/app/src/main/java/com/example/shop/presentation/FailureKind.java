package com.example.shop.presentation;

import com.example.shop.network.NetworkFailure;
import java.net.ConnectException;
import java.net.NoRouteToHostException;
import java.net.UnknownHostException;

public final class FailureKind {
    private FailureKind(){}
    public static boolean offline(Exception error){
        if(error instanceof NetworkFailure)return ((NetworkFailure)error).kind==NetworkFailure.Kind.OFFLINE;
        return error instanceof UnknownHostException||error instanceof ConnectException||error instanceof NoRouteToHostException;
    }
    public static NetworkFailure.Kind type(Exception error){
        if(error instanceof NetworkFailure)return ((NetworkFailure)error).kind;
        return error instanceof org.json.JSONException?NetworkFailure.Kind.PROTOCOL:NetworkFailure.Kind.LOCAL;
    }
}
