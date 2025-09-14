package com.experimental.proxy.util;

import java.util.concurrent.ThreadLocalRandom;

public class BackoffCalculator {
    public static long nextIntervalMs(String strategy, int attempt, long baseMs, long maxMs, double jitter) {
        if (attempt < 1) attempt = 1;
        long interval;
        String s = strategy == null ? "exponential" : strategy.toLowerCase();
        switch (s) {
            case "fixed":
                interval = baseMs;
                break;
            case "linear":
                interval = baseMs * attempt;
                break;
            case "randomjitter":
            case "exponential":
            default:
                long exp = baseMs * (1L << Math.max(0, attempt - 1));
                interval = Math.min(maxMs, exp);
        }
        if (jitter > 0) {
            double lo = Math.max(0.0, 1.0 - jitter);
            double hi = 1.0 + jitter;
            double factor = lo + ThreadLocalRandom.current().nextDouble() * (hi - lo);
            interval = (long) Math.max(0, Math.floor(interval * factor));
        }
        return Math.min(interval, maxMs);
    }
}


