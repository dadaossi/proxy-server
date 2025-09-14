package com.experimental.proxy.core.executor;

import com.experimental.proxy.util.BackoffCalculator;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class BackoffCalculatorTest {
    @Test
    void fixed_backoff() {
        long base = 1000, max = 10000;
        for (int i = 1; i <= 5; i++) {
            long d = BackoffCalculator.nextIntervalMs("fixed", i, base, max, 0.0);
            assertThat(d).isEqualTo(base);
        }
    }

    @Test
    void linear_backoff() {
        long base = 1000, max = 10000;
        assertThat(BackoffCalculator.nextIntervalMs("linear", 1, base, max, 0.0)).isEqualTo(1000);
        assertThat(BackoffCalculator.nextIntervalMs("linear", 3, base, max, 0.0)).isEqualTo(3000);
    }

    @Test
    void exponential_caps_at_max() {
        long base = 2000, max = 5000;
        long d1 = BackoffCalculator.nextIntervalMs("exponential", 1, base, max, 0.0);
        long d3 = BackoffCalculator.nextIntervalMs("exponential", 3, base, max, 0.0);
        assertThat(d1).isEqualTo(2000);
        assertThat(d3).isEqualTo(max);
    }

    @Test
    void jitter_within_bounds() {
        long base = 1000, max = 10000;
        for (int i = 0; i < 20; i++) {
            long d = BackoffCalculator.nextIntervalMs("fixed", 2, base, max, 0.5);
            assertThat(d).isBetween(500L, 1500L);
        }
    }
}


