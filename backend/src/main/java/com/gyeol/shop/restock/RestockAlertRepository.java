package com.gyeol.shop.restock;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface RestockAlertRepository extends JpaRepository<RestockAlert, Long> {

    Optional<RestockAlert> findByMemberIdAndOptionId(Long memberId, Long optionId);

    /** 재입고된 것이 최근 순서로 먼저 나오고, 기다리는 것(null)은 뒤에 나옵니다. */
    @EntityGraph(attributePaths = {"option.product.brand"})
    @Query("""
            select a from RestockAlert a where a.member.id = :memberId and a.option.product.onSale
            order by a.restockedAt desc, a.id desc""")
    List<RestockAlert> findAllByMember(Long memberId);

    @Query("""
            select count(a) from RestockAlert a
            where a.member.id = :memberId and a.restockedAt is not null and not a.read and a.option.product.onSale""")
    long countUnread(Long memberId);

    /**
     * 이제 살 수 있게 된 옵션을 기다리던 신청을 모두 재입고로 바꿉니다.
     * 재고나 판매 상태를 바꾼 트랜잭션에서, 옵션 행을 잠근 채로 불러야 그사이 들어온 신청을 놓치지 않습니다.
     */
    @Modifying(flushAutomatically = true)
    @Query("""
            update RestockAlert a set a.restockedAt = :now
            where a.restockedAt is null and a.option.id in (
                select o.id from ProductOption o where o.id in :optionIds and o.stock > 0 and o.product.onSale)""")
    int markRestocked(Collection<Long> optionIds, Instant now);

    /** 메일 한 통에 필요한 정보 */
    record MailTarget(Long optionId, String size, Long productId, String productName, String brand, String email) {
    }

    /**
     * markRestocked와 같은 트랜잭션에서 같은 시각을 넘기면, 방금 재입고로 바꾼 신청만 찾습니다.
     * 남의 주소로 메일이 가지 않게 이메일을 인증한 회원만 찾습니다.
     */
    @Query("""
            select new com.gyeol.shop.restock.RestockAlertRepository$MailTarget(
                o.id, o.size, p.id, p.name, p.brand.name, a.member.email)
            from RestockAlert a join a.option o join o.product p
            where o.id in :optionIds and a.restockedAt = :now and a.member.emailVerifiedAt is not null
            order by a.id""")
    List<MailTarget> findMailTargets(Collection<Long> optionIds, Instant now);

    @Modifying
    @Query("""
            update RestockAlert a set a.read = true
            where a.member.id = :memberId and a.option.id in :optionIds and a.restockedAt is not null""")
    void markRead(Long memberId, Collection<Long> optionIds);

    @Modifying
    @Query("delete from RestockAlert a where a.member.id = :memberId and a.option.id = :optionId")
    void deleteByMemberAndOption(Long memberId, Long optionId);
}
