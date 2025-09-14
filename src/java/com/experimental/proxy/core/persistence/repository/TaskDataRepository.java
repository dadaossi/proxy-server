package com.experimental.proxy.core.persistence.repository;

import com.experimental.proxy.core.persistence.entity.TaskDataEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface TaskDataRepository extends JpaRepository<TaskDataEntity, String> {
    Optional<TaskDataEntity> findByTaskId(String taskId);
    Optional<TaskDataEntity> findByIdempotencyKeyAndTenantId(String idempotencyKey, String tenantId);
    Optional<TaskDataEntity> findTopByParentTaskIdOrderByCreatedAtDesc(String parentTaskId);
}


