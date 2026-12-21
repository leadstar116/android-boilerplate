package com.example.shop.presentation;

import com.example.shop.network.NetworkFailure;
import org.junit.Test;
import java.io.IOException;
import static org.junit.Assert.*;

public final class FailureKindTest {
    @Test public void onlyEvidenceBasedConnectivityFailureIsOffline(){
        assertTrue(FailureKind.offline(new NetworkFailure(NetworkFailure.Kind.OFFLINE,"unavailable")));
        assertFalse(FailureKind.offline(new NetworkFailure(NetworkFailure.Kind.TIMEOUT,"late")));
        assertFalse(FailureKind.offline(new NetworkFailure(NetworkFailure.Kind.TLS,"secure")));
        assertFalse(FailureKind.offline(new IOException("unknown I/O")));
        assertFalse(FailureKind.offline(new IllegalStateException("storage")));
        assertEquals(NetworkFailure.Kind.LOCAL,FailureKind.type(new IllegalStateException("storage")));
        assertEquals(NetworkFailure.Kind.PROTOCOL,FailureKind.type(new org.json.JSONException("bad payload")));
    }
}
