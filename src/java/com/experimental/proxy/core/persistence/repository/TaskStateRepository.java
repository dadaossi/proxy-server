package com.experimental.proxy.core.persistence.repository;

import com.experimental.proxy.core.persistence.entity.TaskStateEntity;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import javax.persistence.LockModeType;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

public interface TaskStateRepository extends JpaRepository<TaskStateEntity, String> {
    @Lock(LockModeType.OPTIMISTIC)
    Optional<TaskStateEntity> findByTaskId(String taskId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from TaskStateEntity t where t.taskId = :taskId")
    Optional<TaskStateEntity> lockByTaskId(@Param("taskId") String taskId);

    @Query("select t from TaskStateEntity t where t.status in :statuses and (t.nextRunAt is null or t.nextRunAt <= :now) and (t.leaseExpiresAt is null or t.leaseExpiresAt <= :now) order by t.createdAt asc")
    List<TaskStateEntity> findSchedulablePage(@Param("statuses") List<String> statuses, @Param("now") OffsetDateTime now, Pageable pageable);

    @Query("select t from TaskStateEntity t where t.status in :statuses and t.leaseExpiresAt is not null and t.leaseExpiresAt <= :now order by t.createdAt asc")
    List<TaskStateEntity> findWithExpiredLease(@Param("statuses") List<String> statuses, @Param("now") OffsetDateTime now);
}


