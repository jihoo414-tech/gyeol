package com.gyeol.shop.snap;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface SnapRepository extends JpaRepository<Snap, Long> {

    /** 모두에게 보이는 스냅. productId가 null이면 상품을 가리지 않습니다. */
    @EntityGraph(attributePaths = "member")
    @Query("""
            select s from Snap s
            where not s.hidden
              and (:productId is null or exists (select p.id from s.products p where p.id = :productId))
            """)
    Page<Snap> findVisible(Long productId, Pageable pageable);

    @EntityGraph(attributePaths = "member")
    Page<Snap> findByMemberId(Long memberId, Pageable pageable);

    /** 숨긴 것까지 모두 찾습니다. */
    @EntityGraph(attributePaths = "member")
    @Query("select s from Snap s")
    Page<Snap> findAllWithMember(Pageable pageable);

    @EntityGraph(attributePaths = "member")
    Page<Snap> findByHiddenTrue(Pageable pageable);

    /** 아직 확인하지 않은 신고가 있는 스냅 */
    @EntityGraph(attributePaths = "member")
    @Query("""
            select s from Snap s
            where exists (select r.id from SnapReport r where r.snap = s and r.handledAt is null)
            """)
    Page<Snap> findReported(Pageable pageable);

    long countByMemberIdAndCreatedAtAfter(Long memberId, Instant after);

    /** 삭제와 숨김이 겹쳐도 하나씩 처리되도록 행을 잠급니다. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Snap s where s.id = :id")
    Optional<Snap> findForUpdate(Long id);
}
