package com.example.smartmall.shared.trace;

import java.math.BigInteger;
import java.security.SecureRandom;
import java.time.Clock;

public class TraceIdGenerator {

    private static final char[] CROCKFORD_BASE32 =
            "0123456789ABCDEFGHJKMNPQRSTVWXYZ".toCharArray();
    private static final BigInteger BASE_MASK = BigInteger.valueOf(31);

    private final Clock clock;
    private final SecureRandom random;

    public TraceIdGenerator() {
        this(Clock.systemUTC(), new SecureRandom());
    }

    public TraceIdGenerator(Clock clock, SecureRandom random) {
        this.clock = clock;
        this.random = random;
    }

    public String next() {
        byte[] value = new byte[16];
        long timestamp = clock.millis();
        for (int index = 5; index >= 0; index--) {
            value[index] = (byte) timestamp;
            timestamp >>>= 8;
        }

        byte[] entropy = new byte[10];
        random.nextBytes(entropy);
        System.arraycopy(entropy, 0, value, 6, entropy.length);

        BigInteger number = new BigInteger(1, value);
        char[] encoded = new char[26];
        for (int index = encoded.length - 1; index >= 0; index--) {
            encoded[index] = CROCKFORD_BASE32[number.and(BASE_MASK).intValue()];
            number = number.shiftRight(5);
        }
        return new String(encoded);
    }
}
