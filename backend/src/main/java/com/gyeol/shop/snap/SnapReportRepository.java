package com.gyeol.shop.snap;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface SnapReportRepository extends JpaRepository<SnapReport, Long> {

    boolean existsBySnapIdAndMemberId(Long snapId, Long memberId);

    List<SnapReport> findBySnapIdInAndHandledAtIsNullOrderById(Collection<Long> snapIds);

    @Modifying
    @Query("update SnapReport r set r.handledAt = :now where r.snap.id = :snapId and r.handledAt is null")
    void handleAll(Long snapId, Instant now);
}
