package com.experimental.proxy.scheduler.local.queue;

import com.experimental.proxy.config.TaskProperties;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;

import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;

public class InMemoryTaskQueue implements TaskQueue {
    private final BlockingQueue<String> queue;
    private final java.util.concurrent.atomic.AtomicLong rejected = new java.util.concurrent.atomic.AtomicLong(0);

    public InMemoryTaskQueue(TaskProperties props, MeterRegistry meterRegistry) {
        this.queue = new LinkedBlockingQueue<>(Math.max(1, props.getQueue().getCapacity()));
        Gauge.builder("task_queue_size", queue::size).register(meterRegistry);
        Gauge.builder("task_queue_capacity", () -> props.getQueue().getCapacity()).register(meterRegistry);
        Gauge.builder("task_queue_rejected", rejected::get).register(meterRegistry);
    }

    @Override
    public boolean enqueue(String taskId) {
        boolean ok = queue.offer(taskId);
        if (!ok) rejected.incrementAndGet();
        return ok;
    }

    @Override
    public String tryDequeue() {
        return queue.poll();
    }
}


