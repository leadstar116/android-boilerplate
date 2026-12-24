package com.example.shop.presentation;

import com.example.shop.data.AuthUser;

/** Account UI state. Only VALID may use signed-in copy. */
public final class AuthState {
    public enum Kind {
        CHECKING, UNVERIFIED, VALID, EXPIRED, SIGNED_OUT, SIGNING_IN, SIGNING_OUT, REVOKING,
        OFFLINE, ERROR, LOCAL_STORAGE_ERROR, CAPACITY_ERROR, REVOCATION_PENDING, REVOCATION_FAILED,
        RESETTING
    }
    public final Kind kind;
    public final AuthUser user;
    public final boolean revocationPending;
    public final int httpStatus;
    public AuthState(Kind kind,AuthUser user,boolean revocationPending,int httpStatus){
        this.kind=kind;this.user=user;this.revocationPending=revocationPending;this.httpStatus=httpStatus;
    }
}
