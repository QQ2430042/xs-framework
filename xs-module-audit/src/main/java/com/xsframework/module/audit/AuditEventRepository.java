package com.xsframework.module.audit;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface AuditEventRepository extends JpaRepository<AuditEventEntity, String> {

    @Query("""
            select e from AuditEventEntity e
            where (:tenantId is null or e.tenantId = :tenantId)
              and (:actionCode is null or e.actionCode = :actionCode)
              and (:from is null or e.occurredAt >= :from)
              and (:to is null or e.occurredAt <= :to)
            order by e.occurredAt desc
            """)
    List<AuditEventEntity> query(@Param("tenantId") String tenantId,
                                 @Param("actionCode") String actionCode,
                                 @Param("from") Instant from,
                                 @Param("to") Instant to);
}
