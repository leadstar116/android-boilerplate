package com.example.shop.network;

import java.io.IOException;

/** Safe transport outcome. Messages contain no request, token, or server body. */
public class NetworkFailure extends IOException {
    public enum Kind { CANCELLED, OFFLINE, TIMEOUT, TLS, HTTP, RATE_LIMIT, PROTOCOL, BODY_LIMIT, QUEUE, TRANSPORT, LOCAL }
    public final Kind kind;
    public NetworkFailure(Kind kind,String message){super(message);this.kind=kind;}
    public NetworkFailure(Kind kind,String message,Throwable cause){super(message,cause);this.kind=kind;}
}
