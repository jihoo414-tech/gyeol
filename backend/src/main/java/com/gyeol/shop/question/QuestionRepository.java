package com.gyeol.shop.question;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface QuestionRepository extends JpaRepository<Question, Long> {

    @EntityGraph(attributePaths = "member")
    Page<Question> findByProductId(Long productId, Pageable pageable);

    @EntityGraph(attributePaths = {"member", "product.brand"})
    Page<Question> findByMemberId(Long memberId, Pageable pageable);

    /** 관리자용. answered가 null이면 모두 찾습니다. */
    @EntityGraph(attributePaths = {"member", "product.brand"})
    @Query("""
            select q from Question q
            where :answered is null or (:answered = true and q.answeredAt is not null)
               or (:answered = false and q.answeredAt is null)""")
    Page<Question> findAllByAnswered(Boolean answered, Pageable pageable);

    /** 고객의 삭제와 관리자의 답변이 겹쳐도 하나씩 처리되도록 행을 잠급니다. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select q from Question q where q.id = :id")
    Optional<Question> findForUpdate(Long id);
}
