package com.example.shop.data;

import java.nio.ByteBuffer;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Version-one authenticated binary envelope; the provider owns encryption IV generation. */
final class AuthCipher {
    private static final int MAGIC=0x41555448;
    private AuthCipher(){}
    static byte[] encrypt(SecretKey key,byte[] plain,byte[] aad) throws Exception {
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE,key);
        byte[] iv=cipher.getIV();
        if(iv==null||iv.length!=12)throw new IllegalStateException("Unsupported authentication cipher IV");
        cipher.updateAAD(aad);
        byte[] encrypted=cipher.doFinal(plain);
        if(cipher.getParameters()==null||cipher.getParameters().getParameterSpec(GCMParameterSpec.class).getTLen()!=128)
            throw new IllegalStateException("Unsupported authentication cipher tag");
        if(encrypted.length<16)throw new IllegalStateException("Invalid authentication ciphertext");
        return ByteBuffer.allocate(4+12+encrypted.length).putInt(MAGIC).put(iv).put(encrypted).array();
    }
    static byte[] decrypt(SecretKey key,byte[] bytes,byte[] aad) throws Exception {
        if(bytes==null||bytes.length<33)throw new IllegalStateException("Authentication state unavailable");
        ByteBuffer buffer=ByteBuffer.wrap(bytes);
        if(buffer.getInt()!=MAGIC)throw new IllegalStateException("Unknown authentication state");
        byte[] iv=new byte[12],encrypted=new byte[buffer.remaining()-12];buffer.get(iv);buffer.get(encrypted);
        if(encrypted.length<16)throw new IllegalStateException("Invalid authentication ciphertext");
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE,key,new GCMParameterSpec(128,iv));
        cipher.updateAAD(aad);
        return cipher.doFinal(encrypted);
    }
}
