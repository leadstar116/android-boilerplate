package com.example.shop.presentation;

import com.example.shop.network.NetworkFailure;

/** Immutable state shared by native screens. Data may be retained while a refresh runs. */
public final class ScreenState<T> {
    public enum Kind { LOADING, CONTENT, EMPTY, ERROR, OFFLINE }
    public final Kind kind;
    public final T data;
    public final String message;
    public final NetworkFailure.Kind failure;
    public final int httpStatus;

    private ScreenState(Kind kind, T data, String message) {
        this(kind,data,message,null,0);
    }
    private ScreenState(Kind kind,T data,String message,NetworkFailure.Kind failure){
        this(kind,data,message,failure,0);
    }
    private ScreenState(Kind kind,T data,String message,NetworkFailure.Kind failure,int httpStatus){
        this.kind=kind;this.data=data;this.message=message;this.failure=failure;this.httpStatus=httpStatus;
    }
    public static <T> ScreenState<T> loading(T previous){return new ScreenState<>(Kind.LOADING,previous,null);}
    public static <T> ScreenState<T> content(T data){return new ScreenState<>(Kind.CONTENT,data,null);}
    public static <T> ScreenState<T> empty(T data){return new ScreenState<>(Kind.EMPTY,data,null);}
    public static <T> ScreenState<T> error(T previous,String message){return new ScreenState<>(Kind.ERROR,previous,message);}
    public static <T> ScreenState<T> offline(T previous,String message){return new ScreenState<>(Kind.OFFLINE,previous,message);}
    public static <T> ScreenState<T> error(T previous,String message,NetworkFailure.Kind failure){return new ScreenState<>(Kind.ERROR,previous,message,failure);}
    public static <T> ScreenState<T> errorHttp(T previous,NetworkFailure.Kind failure,int status){
        return new ScreenState<>(Kind.ERROR,previous,null,failure,status);
    }
    public static <T> ScreenState<T> offline(T previous,String message,NetworkFailure.Kind failure){return new ScreenState<>(Kind.OFFLINE,previous,message,failure);}
}
