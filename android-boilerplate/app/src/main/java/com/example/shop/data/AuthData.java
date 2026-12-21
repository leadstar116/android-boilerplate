package com.example.shop.data;

import org.json.JSONObject;

/** Strict server and disk validation before any authentication decision. */
public final class AuthData {
    private AuthData(){}
    public static final int MAX_PENDING=64;
    public static final long MAX_TOKEN_AGE=8L*24*60*60*1000;
    public static String token(JSONObject session) throws Exception {
        if(session==null||!(session.opt("token") instanceof String))throw new IllegalStateException("Invalid session response");
        String token=session.getString("token");
        if(!token.matches("[A-Za-z0-9_-]{43}"))throw new IllegalStateException("Invalid session response");
        return token;
    }
    public static long expiry(JSONObject session,long now) throws Exception {
        Object raw=session==null?null:session.opt("expiresAt");
        if(!(raw instanceof Integer||raw instanceof Long))throw new IllegalStateException("Invalid session response");
        long expiry=((Number)raw).longValue();
        if(now<0||now>Long.MAX_VALUE-MAX_TOKEN_AGE||expiry<=now||expiry>now+MAX_TOKEN_AGE)throw new IllegalStateException("Invalid session response");
        return expiry;
    }
    public static AuthUser session(JSONObject session,long now) throws Exception {
        token(session);expiry(session,now);
        if(!(session.opt("user") instanceof JSONObject))throw new IllegalStateException("Invalid session response");
        return AuthUser.from(session.getJSONObject("user"));
    }
    public static AuthUser profile(JSONObject profile,AuthUser expected) throws Exception {
        if(profile==null||!(profile.opt("user") instanceof JSONObject))throw new IllegalStateException("Invalid profile response");
        AuthUser actual=AuthUser.from(profile.getJSONObject("user"));
        if(actual.id!=expected.id||!actual.email.equals(expected.email))throw new IllegalStateException("Invalid profile response");
        return actual;
    }
}
