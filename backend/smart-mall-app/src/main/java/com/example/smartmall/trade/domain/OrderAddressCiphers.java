package com.example.smartmall.trade.domain;

import java.util.Arrays;

public record OrderAddressCiphers(
        byte[] receiverCipher,
        byte[] phoneCipher,
        byte[] phoneHash,
        String provinceCode,
        String cityCode,
        String districtCode,
        byte[] detailCipher,
        byte[] snapshotHash) {

    public OrderAddressCiphers {
        receiverCipher = receiverCipher.clone();
        phoneCipher = phoneCipher.clone();
        phoneHash = phoneHash.clone();
        detailCipher = detailCipher.clone();
        snapshotHash = snapshotHash.clone();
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
    public byte[] snapshotHash() {
        return snapshotHash.clone();
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof OrderAddressCiphers that)) {
            return false;
        }
        return Arrays.equals(receiverCipher, that.receiverCipher)
                && Arrays.equals(phoneCipher, that.phoneCipher)
                && Arrays.equals(phoneHash, that.phoneHash)
                && provinceCode.equals(that.provinceCode)
                && cityCode.equals(that.cityCode)
                && districtCode.equals(that.districtCode)
                && Arrays.equals(detailCipher, that.detailCipher)
                && Arrays.equals(snapshotHash, that.snapshotHash);
    }

    @Override
    public int hashCode() {
        int result = Arrays.hashCode(receiverCipher);
        result = 31 * result + Arrays.hashCode(phoneCipher);
        result = 31 * result + Arrays.hashCode(phoneHash);
        result = 31 * result + provinceCode.hashCode();
        result = 31 * result + cityCode.hashCode();
        result = 31 * result + districtCode.hashCode();
        result = 31 * result + Arrays.hashCode(detailCipher);
        result = 31 * result + Arrays.hashCode(snapshotHash);
        return result;
    }
}
