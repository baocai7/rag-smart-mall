package com.example.smartmall.trade.domain;

import java.time.Instant;
import java.util.Arrays;

public record CheckoutAddressRevision(
        long addressId,
        Instant updatedAt,
        byte[] receiverCipher,
        byte[] phoneCipher,
        byte[] phoneHash,
        String provinceCode,
        String cityCode,
        String districtCode,
        byte[] detailCipher) {

    public CheckoutAddressRevision {
        receiverCipher = receiverCipher.clone();
        phoneCipher = phoneCipher.clone();
        phoneHash = phoneHash.clone();
        detailCipher = detailCipher.clone();
    }

    @Override
    public byte[] receiverCipher() {
        return receiverCipher.clone();
    }

    @Override
    public byte[] phoneCipher() {
        return phoneCipher.clone();
    }

    @Override
    public byte[] phoneHash() {
        return phoneHash.clone();
    }

    @Override
    public byte[] detailCipher() {
        return detailCipher.clone();
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof CheckoutAddressRevision that)) {
            return false;
        }
        return addressId == that.addressId
                && updatedAt.equals(that.updatedAt)
                && Arrays.equals(receiverCipher, that.receiverCipher)
                && Arrays.equals(phoneCipher, that.phoneCipher)
                && Arrays.equals(phoneHash, that.phoneHash)
                && provinceCode.equals(that.provinceCode)
                && cityCode.equals(that.cityCode)
                && districtCode.equals(that.districtCode)
                && Arrays.equals(detailCipher, that.detailCipher);
    }

    @Override
    public int hashCode() {
        int result = Long.hashCode(addressId);
        result = 31 * result + updatedAt.hashCode();
        result = 31 * result + Arrays.hashCode(receiverCipher);
        result = 31 * result + Arrays.hashCode(phoneCipher);
        result = 31 * result + Arrays.hashCode(phoneHash);
        result = 31 * result + provinceCode.hashCode();
        result = 31 * result + cityCode.hashCode();
        result = 31 * result + districtCode.hashCode();
        result = 31 * result + Arrays.hashCode(detailCipher);
        return result;
    }
}
