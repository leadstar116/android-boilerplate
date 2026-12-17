package com.example.shop.presentation;

import com.example.shop.network.ApiClient;
import java.io.IOException;

public final class FailureKind {
    private FailureKind(){}
    public static boolean offline(Exception error){return error instanceof IOException&&!(error instanceof ApiClient.ApiException);}
}
