package com.experimental.proxy.core.persistence.repository;

import com.experimental.proxy.core.persistence.entity.TaskEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.domain.Pageable;
import org.springframework.data.repository.query.Param;
import javax.persistence.LockModeType;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

public interface TaskRepository extends JpaRepository<TaskEntity, String> {
    Optional<TaskEntity> findByIdempotencyKeyAndTenantId(String idempotencyKey, String tenantId);

    @Lock(LockModeType.OPTIMISTIC)
    Optional<TaskEntity> findByTaskId(String taskId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from TaskEntity t where t.taskId = :taskId")
    Optional<TaskEntity> lockByTaskId(@Param("taskId") String taskId);

    @Query("select t from TaskEntity t where t.status in :statuses and (t.nextRunAt is null or t.nextRunAt <= :now) and (t.leaseExpiresAt is null or t.leaseExpiresAt <= :now) order by t.createdAt asc")
    List<TaskEntity> findSchedulable(@Param("statuses") List<String> statuses, @Param("now") OffsetDateTime now);

    @Query("select t from TaskEntity t where t.status in :statuses and (t.nextRunAt is null or t.nextRunAt <= :now) and (t.leaseExpiresAt is null or t.leaseExpiresAt <= :now) order by t.createdAt asc")
    List<TaskEntity> findSchedulablePage(@Param("statuses") List<String> statuses, @Param("now") OffsetDateTime now, Pageable pageable);

    @Query("select t from TaskEntity t where t.status in :statuses and t.leaseExpiresAt is not null and t.leaseExpiresAt <= :now order by t.createdAt asc")
    List<TaskEntity> findWithExpiredLease(@Param("statuses") List<String> statuses, @Param("now") OffsetDateTime now);

    Optional<TaskEntity> findTopByParentTaskIdOrderByCreatedAtDesc(String parentTaskId);
}


