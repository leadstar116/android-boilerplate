package com.example.shop.presentation;

import org.json.JSONObject;

/** Account UI state. Only VALID may use signed-in copy. */
public final class AuthState {
    public enum Kind {
        CHECKING, UNVERIFIED, VALID, EXPIRED, SIGNED_OUT, SIGNING_IN, SIGNING_OUT, REVOKING,
        OFFLINE, ERROR, LOCAL_STORAGE_ERROR, REVOCATION_FAILED
    }
    public final Kind kind;
    public final JSONObject user;
    public final int httpStatus;
    public AuthState(Kind kind,JSONObject user,int httpStatus){
        this.kind=kind;this.user=user;this.httpStatus=httpStatus;
    }
}
