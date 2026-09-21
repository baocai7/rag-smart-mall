package com.example.smartmall.auth.domain;

public record ProtectedMobile(byte[] cipherText, byte[] lookupHash) {

    public ProtectedMobile {
        cipherText = cipherText.clone();
        lookupHash = lookupHash.clone();
    }

    @Override
    public byte[] cipherText() {
        return cipherText.clone();
    }

    @Override
    public byte[] lookupHash() {
        return lookupHash.clone();
    }
}
