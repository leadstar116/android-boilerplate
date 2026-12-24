package com.example.shop.presentation;

import java.util.regex.Pattern;

/** Pure presentation decisions. A local AuthUser never makes a session verified. */
public final class AuthViewPolicy {
    public enum Mode {LOGIN, REGISTER}
    public enum Status {
        CHECKING, UNVERIFIED, VERIFIED, EXPIRED, NONE, SIGNING_IN, SIGNING_OUT,
        REVOKING, OFFLINE_USER, OFFLINE_FORM, VERIFY_ERROR, INVALID, DUPLICATE,
        LIMITED, REQUEST_ERROR, STORAGE_ERROR, CAPACITY, REVOCATION_PENDING,
        REVOCATION_FAILED, REVOCATION_PENDING_USER, REVOCATION_FAILED_USER, RESETTING
    }
    public enum Invalid {NONE, EMAIL, PASSWORD}
    private static final Pattern EMAIL=Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");
    public final Mode mode;
    public final Status status;
    public final boolean form,identity,verified,busy,submit,changeMode,signOut,retry,retryPending,reset,pendingNote;

    private AuthViewPolicy(Mode mode,Status status,boolean form,boolean identity,boolean verified,
                           boolean busy,boolean submit,boolean changeMode,boolean signOut,
                           boolean retry,boolean retryPending,boolean reset,boolean pendingNote){
        this.mode=mode;this.status=status;this.form=form;this.identity=identity;this.verified=verified;
        this.busy=busy;this.submit=submit;this.changeMode=changeMode;this.signOut=signOut;
        this.retry=retry;this.retryPending=retryPending;this.reset=reset;this.pendingNote=pendingNote;
    }
    public static AuthViewPolicy derive(AuthState state,Mode mode,boolean canRetry,boolean canReset){
        boolean user=state.user!=null;
        boolean identity=user&&state.kind!=AuthState.Kind.CHECKING&&state.kind!=AuthState.Kind.SIGNED_OUT&&
            state.kind!=AuthState.Kind.EXPIRED&&state.kind!=AuthState.Kind.SIGNING_IN&&
            state.kind!=AuthState.Kind.RESETTING;
        boolean busy=state.kind==AuthState.Kind.CHECKING||state.kind==AuthState.Kind.UNVERIFIED||
            state.kind==AuthState.Kind.SIGNING_IN||state.kind==AuthState.Kind.SIGNING_OUT||
            state.kind==AuthState.Kind.REVOKING||state.kind==AuthState.Kind.RESETTING;
        boolean form=!identity&&state.kind!=AuthState.Kind.CHECKING&&state.kind!=AuthState.Kind.UNVERIFIED&&
            state.kind!=AuthState.Kind.REVOKING&&state.kind!=AuthState.Kind.SIGNING_OUT&&
            state.kind!=AuthState.Kind.RESETTING;
        boolean capacity=state.kind==AuthState.Kind.CAPACITY_ERROR;
        boolean pending=state.revocationPending;
        Status status=status(state,mode);
        return new AuthViewPolicy(mode,status,form,identity,
            state.kind==AuthState.Kind.VALID&&identity,busy,form&&!busy&&!capacity,form&&!busy,
            identity&&(!busy||state.kind==AuthState.Kind.UNVERIFIED),
            canRetry&&!busy&&!(pending&&(state.kind==AuthState.Kind.EXPIRED||
                state.kind==AuthState.Kind.CAPACITY_ERROR||state.kind==AuthState.Kind.REVOCATION_PENDING||
                state.kind==AuthState.Kind.REVOCATION_FAILED)),
            pending&&!busy,
            canReset&&!busy,
            pending&&state.kind!=AuthState.Kind.REVOCATION_PENDING&&
                state.kind!=AuthState.Kind.REVOCATION_FAILED&&state.kind!=AuthState.Kind.CAPACITY_ERROR);
    }
    private static Status status(AuthState state,Mode mode){
        switch(state.kind){
            case CHECKING:return Status.CHECKING;
            case UNVERIFIED:return Status.UNVERIFIED;
            case VALID:return state.user==null?Status.VERIFY_ERROR:Status.VERIFIED;
            case EXPIRED:return Status.EXPIRED;
            case SIGNED_OUT:return Status.NONE;
            case SIGNING_IN:return Status.SIGNING_IN;
            case SIGNING_OUT:return Status.SIGNING_OUT;
            case REVOKING:return Status.REVOKING;
            case RESETTING:return Status.RESETTING;
            case OFFLINE:return state.user==null?Status.OFFLINE_FORM:Status.OFFLINE_USER;
            case LOCAL_STORAGE_ERROR:return Status.STORAGE_ERROR;
            case CAPACITY_ERROR:return Status.CAPACITY;
            case REVOCATION_PENDING:return state.user==null?Status.REVOCATION_PENDING:Status.REVOCATION_PENDING_USER;
            case REVOCATION_FAILED:return state.user==null?Status.REVOCATION_FAILED:Status.REVOCATION_FAILED_USER;
            case ERROR:
                if(state.user!=null)return Status.VERIFY_ERROR;
                if(state.httpStatus==429)return Status.LIMITED;
                if(state.httpStatus==409&&mode==Mode.REGISTER)return Status.DUPLICATE;
                if(state.httpStatus==400||state.httpStatus==401)return Status.INVALID;
                return Status.REQUEST_ERROR;
            default:throw new IllegalArgumentException("Unknown auth state");
        }
    }
    public static Invalid validate(String address,String secret){
        if(address==null||address.length()>254||!EMAIL.matcher(address).matches())return Invalid.EMAIL;
        return secret==null||secret.length()<8||secret.length()>128?Invalid.PASSWORD:Invalid.NONE;
    }
}
