package com.experimental.proxy.util;

import java.security.SecureRandom;
import java.time.Instant;

public final class IdGenerator {
    private static final SecureRandom RANDOM = new SecureRandom();

    private IdGenerator() {}

    private static String bytesToHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            int v = b & 0xFF;
            String s = Integer.toHexString(v);
            if (s.length() == 1) sb.append('0');
            sb.append(s);
        }
        return sb.toString();
    }

    public static String newId(String prefix) {
        byte[] rnd = new byte[8];
        RANDOM.nextBytes(rnd);
        long ts = Instant.now().toEpochMilli();
        return prefix + "_" + ts + "_" + bytesToHex(rnd);
    }
}


