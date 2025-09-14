package com.experimental.proxy.scheduler.impl;

import com.experimental.proxy.config.TaskProperties;
import com.experimental.proxy.core.persistence.entity.TaskDataEntity;
import com.experimental.proxy.core.persistence.entity.TaskStateEntity;
import com.experimental.proxy.core.persistence.repository.TaskStateRepository;
import com.experimental.proxy.scheduler.core.TaskScheduler;
import com.experimental.proxy.scheduler.core.TaskStateService;
import com.experimental.proxy.scheduler.local.queue.TaskQueue;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 基于本地内存队列的任务调度器实现
 * 使用定时任务扫描数据库，将可调度任务加入内存队列
 */
@Component("localTaskScheduler")
@ConditionalOnProperty(name = "task.scheduler.type", havingValue = "local", matchIfMissing = true)
public class LocalTaskScheduler implements TaskScheduler {
    private static final Logger log = LoggerFactory.getLogger(LocalTaskScheduler.class);
    
    private final TaskStateRepository taskStateRepository;
    private final TaskQueue taskQueue;
    private final TaskProperties taskProperties;
    private final TaskStateService taskStateService;
    private final AtomicBoolean running = new AtomicBoolean(true);

    public LocalTaskScheduler(TaskStateRepository taskStateRepository,
                             TaskQueue taskQueue, 
                             TaskProperties taskProperties, 
                             TaskStateService taskStateService) {
        this.taskStateRepository = taskStateRepository;
        this.taskQueue = taskQueue;
        this.taskProperties = taskProperties;
        this.taskStateService = taskStateService;
    }

    @Override
    public void start() {
        running.set(true);
        log.info("LocalTaskScheduler started");
    }

    @Override
    public void stop() {
        running.set(false);
        log.info("LocalTaskScheduler stopped");
    }

    @Override
    public boolean isRunning() {
        return running.get();
    }

    @Override
    public String getType() {
        return "local";
    }

    @Override
    @Transactional
    public boolean createAndSubmitTask(TaskDataEntity taskData, Integer maxRetryCount) {
        if (!running.get()) {
            log.warn("Scheduler not running, cannot submit task: {}", taskData.getTaskId());
            return false;
        }
        
        String taskId = taskData.getTaskId();
        
        // 1. 创建TaskStateEntity并保存到数据库
        TaskStateEntity state = new TaskStateEntity();
        state.setTaskId(taskId);
        state.setStatus("PENDING");
        state.setAttemptCount(0);
        state.setMaxRetryCount(maxRetryCount != null ? maxRetryCount : 5);
        state.setNextRunAt(OffsetDateTime.now());
        state.setCreatedAt(OffsetDateTime.now());
        state.setUpdatedAt(OffsetDateTime.now());
        
        taskStateRepository.save(state);
        log.debug("Task state created: {}", taskId);
        return true;
    }

    @Scheduled(fixedDelay = 100)
    public void scanAndEnqueue() {
        if (!running.get()) return;
        
        List<String> statuses = List.of("PENDING", "WAITING_RETRY");
        var now = OffsetDateTime.now();
        Pageable page = PageRequest.of(0, Math.max(10, taskProperties.getScan().getPageSize()));
        
        while (true) {
            var batch = taskStateRepository.findSchedulablePage(statuses, now, page);
            if (batch.isEmpty()) break;
            
            for (TaskStateEntity t : batch) {
                String taskId = t.getTaskId();
                log.debug("processing task : {} status {} nextRun {}", taskId, t.getStatus(), t.getNextRunAt());
                
                // 先更新状态为SCHEDULING，再入队（避免竞态条件）
                if (!"SCHEDULING".equals(t.getStatus())) {
                    try {
                        taskStateService.markScheduling(taskId, taskProperties.getLease().getSchedulingTtlMs());
                    } catch (Exception e) {
                        log.warn("Failed to mark task as scheduling: {}", taskId, e);
                        continue; // 跳过这个任务，继续处理下一个
                    }
                }
                
                // 将任务加入队列
                boolean enqueued = taskQueue.enqueue(taskId);
                if (enqueued) {
                    log.debug("task enqueued successfully: {}", taskId);
                } else {
                    log.info("task queue full : {}", taskId);
                    // 队列满了，释放租约让任务重新进入PENDING状态
                    try {
                        taskStateService.releaseExpiredLease(taskId);
                    } catch (Exception e) {
                        log.warn("Failed to release lease for task: {}", taskId, e);
                    }
                    return; // 队列已满，提前结束本轮
                }
            }
            
            if (batch.size() < page.getPageSize()) break;
        }
    }

    @Scheduled(fixedDelay = 5000)
    public void releaseExpiredLeases() {
        if (!running.get()) return;
        
        List<String> statuses = List.of("SCHEDULING", "LEASED", "RUNNING");
        var now = OffsetDateTime.now();
        var expired = taskStateRepository.findWithExpiredLease(statuses, now);
        
        for (TaskStateEntity t : expired) {
            log.info("task release : {}", t.getTaskId());
            taskStateService.releaseExpiredLease(t.getTaskId());
        }
    }
    
    @Override
    @Transactional
    public boolean cancelTask(String taskId) {
        if (!running.get()) {
            log.warn("Scheduler not running, cannot cancel task: {}", taskId);
            return false;
        }
        
        Optional<TaskStateEntity> opt = taskStateRepository.findByTaskId(taskId);
        if (opt.isEmpty()) {
            log.warn("Task not found: {}", taskId);
            return false;
        }
        
        TaskStateEntity state = opt.get();
        String currentStatus = state.getStatus();
        
        // 只有PENDING和WAITING_RETRY状态的任务可以取消
        if (!"PENDING".equals(currentStatus) && !"WAITING_RETRY".equals(currentStatus)) {
            log.warn("Task {} cannot be cancelled, current status: {}", taskId, currentStatus);
            return false;
        }
        
        // 如果任务在队列中，需要从队列中移除
        if ("SCHEDULING".equals(currentStatus)) {
            // 释放租约，让任务重新进入PENDING状态
            taskStateService.releaseExpiredLease(taskId);
        }
        
        // 更新任务状态为CANCELLED
        state.setStatus("CANCELLED");
        state.setUpdatedAt(OffsetDateTime.now());
        taskStateRepository.save(state);
        
        log.info("Task cancelled successfully: {}", taskId);
        return true;
    }
    
}
