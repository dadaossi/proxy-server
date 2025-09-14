package com.experimental.proxy.scheduler.local.queue;

public interface TaskQueue {
    boolean enqueue(String taskId); // 非阻塞入队，队满时返回 false
    String tryDequeue(); // 非阻塞获取，若无则返回 null
}
