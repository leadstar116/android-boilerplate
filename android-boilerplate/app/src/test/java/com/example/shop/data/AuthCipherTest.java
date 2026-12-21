package com.example.shop.data;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Arrays;
import javax.crypto.spec.SecretKeySpec;
import org.junit.Test;
import static org.junit.Assert.*;

/** Host format checks; real AndroidKeyStore policy is covered only by device instrumentation. */
public class AuthCipherTest {
    @Test public void providerGeneratedIvIsUniqueAndVersionOneEnvelopeRoundTrips() throws Exception {
        byte[] bytes=new byte[32];new SecureRandom().nextBytes(bytes);
        SecretKeySpec key=new SecretKeySpec(bytes,"AES");
        byte[] aad="shop.auth.state.v1".getBytes(StandardCharsets.UTF_8);
        byte[] plain="same plaintext".getBytes(StandardCharsets.UTF_8);
        byte[] first=AuthCipher.encrypt(key,plain,aad),second=AuthCipher.encrypt(key,plain,aad);
        assertEquals(0x41555448,ByteBuffer.wrap(first).getInt());
        assertEquals(0x41555448,ByteBuffer.wrap(second).getInt());
        assertFalse(Arrays.equals(Arrays.copyOfRange(first,4,16),Arrays.copyOfRange(second,4,16)));
        assertArrayEquals(plain,AuthCipher.decrypt(key,first,aad));
        assertArrayEquals(plain,AuthCipher.decrypt(key,second,aad));
    }
    @Test public void wrongAadAndTamperingNeverDecrypt() throws Exception {
        byte[] keyBytes=new byte[32];new SecureRandom().nextBytes(keyBytes);
        SecretKeySpec key=new SecretKeySpec(keyBytes,"AES");
        byte[] aad="shop.auth.state.v1".getBytes(StandardCharsets.UTF_8);
        byte[] encrypted=AuthCipher.encrypt(key,new byte[]{1,2,3},aad);
        try{AuthCipher.decrypt(key,encrypted,"wrong".getBytes(StandardCharsets.UTF_8));fail();}catch(Exception expected){}
        encrypted[encrypted.length-1]^=1;
        try{AuthCipher.decrypt(key,encrypted,aad);fail();}catch(Exception expected){}
    }
}
