package com.experimental.proxy.scheduler.core;

import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.CompletableFuture;

/**
 * 异步任务结果
 * 用于处理异步HTTP请求的任务执行结果
 * 支持在指定线程池中执行回调，避免阻塞IO线程
 */
public class AsyncTaskResult {
    private final CompletableFuture<TaskResult> future;
    private final String taskId;
    private final long startTime;
    private final ThreadPoolTaskExecutor callbackExecutor;
    
    public AsyncTaskResult(String taskId, CompletableFuture<TaskResult> future) {
        this.taskId = taskId;
        this.future = future;
        this.startTime = System.currentTimeMillis();
        this.callbackExecutor = null;
    }
    
    public AsyncTaskResult(String taskId, CompletableFuture<TaskResult> future, ThreadPoolTaskExecutor callbackExecutor) {
        this.taskId = taskId;
        this.future = future;
        this.startTime = System.currentTimeMillis();
        this.callbackExecutor = callbackExecutor;
    }
    
    public CompletableFuture<TaskResult> getFuture() {
        return future;
    }
    
    public String getTaskId() {
        return taskId;
    }
    
    public long getStartTime() {
        return startTime;
    }
    
    public long getElapsedTime() {
        return System.currentTimeMillis() - startTime;
    }
    
    /**
     * 添加成功回调
     * 如果提供了callbackExecutor，则在回调线程池中执行，避免阻塞IO线程
     */
    public AsyncTaskResult onSuccess(java.util.function.Consumer<TaskResult> callback) {
        if (callbackExecutor != null) {
            future.thenAcceptAsync(result -> {
                if (result.isSuccess()) {
                    callback.accept(result);
                }
            }, callbackExecutor);
        } else {
            future.thenAccept(result -> {
                if (result.isSuccess()) {
                    callback.accept(result);
                }
            });
        }
        return this;
    }
    
    /**
     * 添加失败回调
     * 如果提供了callbackExecutor，则在回调线程池中执行，避免阻塞IO线程
     */
    public AsyncTaskResult onFailure(java.util.function.Consumer<TaskResult> callback) {
        if (callbackExecutor != null) {
            future.thenAcceptAsync(result -> {
                if (!result.isSuccess()) {
                    callback.accept(result);
                }
            }, callbackExecutor);
        } else {
            future.thenAccept(result -> {
                if (!result.isSuccess()) {
                    callback.accept(result);
                }
            });
        }
        return this;
    }
    
    /**
     * 添加完成回调（无论成功失败）
     * 如果提供了callbackExecutor，则在回调线程池中执行，避免阻塞IO线程
     */
    public AsyncTaskResult onComplete(java.util.function.Consumer<TaskResult> callback) {
        if (callbackExecutor != null) {
            future.thenAcceptAsync(callback, callbackExecutor);
        } else {
            future.thenAccept(callback);
        }
        return this;
    }
    
    /**
     * 添加异常回调
     * 如果提供了callbackExecutor，则在回调线程池中执行，避免阻塞IO线程
     */
    public AsyncTaskResult onException(java.util.function.Consumer<Throwable> callback) {
        if (callbackExecutor != null) {
            future.exceptionallyAsync(throwable -> {
                callback.accept(throwable);
                return TaskResult.failure(throwable.getMessage());
            }, callbackExecutor);
        } else {
            future.exceptionally(throwable -> {
                callback.accept(throwable);
                return TaskResult.failure(throwable.getMessage());
            });
        }
        return this;
    }
}
