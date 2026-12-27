package com.gyeol.shop.pricealert;

import com.gyeol.shop.product.TimeSale;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface PriceAlertRepository extends JpaRepository<PriceAlert, Long> {

    Optional<PriceAlert> findByMemberIdAndOptionId(Long memberId, Long optionId);

    /** 희망 가격이 된 것이 최근 순서로 먼저 나오고, 기다리는 것(null)은 뒤에 나옵니다. */
    @EntityGraph(attributePaths = {"option.product.brand"})
    @Query("""
            select a from PriceAlert a where a.member.id = :memberId and a.option.product.onSale
            order by a.reachedAt desc, a.id desc""")
    List<PriceAlert> findAllByMember(Long memberId);

    @Query("""
            select count(a) from PriceAlert a
            where a.member.id = :memberId and a.reachedAt is not null and not a.read and a.option.product.onSale""")
    long countUnread(Long memberId);

    record Candidate(Long memberId, int targetPrice, int productPrice) {
    }

    /** 기다리는 신청 가운데 지금 살 수 있는 상품의 것. 많을 수 있어 거르는 데 필요한 값만 읽습니다. */
    @Query("""
            select new com.gyeol.shop.pricealert.PriceAlertRepository$Candidate(a.member.id, a.targetPrice,"""
            + TimeSale.PRICE_AT_NOW + """
            )
            from PriceAlert a join a.option o join o.product p
            where a.reachedAt is null and o.stock > 0 and p.onSale
              and (p.release.opensAt is null or p.release.opensAt <= :now)""")
    List<Candidate> findCandidates(Instant now);

    /**
     * emailVerified가 false면 남의 주소일 수 있어 메일은 보내지 않고 사이트 안에서만 알립니다.
     * timeSaleEndsAt은 타임세일 중이 아니면 null입니다.
     */
    record Waiting(Long id, Long memberId, String email, boolean emailVerified, int targetPrice, String size, Long productId,
                   String productName, String brand, int productPrice, Instant timeSaleEndsAt) {
    }

    @Query("""
            select new com.gyeol.shop.pricealert.PriceAlertRepository$Waiting(
                a.id, a.member.id, a.member.email,
                case when a.member.emailVerifiedAt is null then false else true end,
                a.targetPrice, o.size, p.id, p.name, p.brand.name,""" + TimeSale.PRICE_AT_NOW + """
                , case when p.timeSale.startsAt <= :now and p.timeSale.endsAt > :now then p.timeSale.endsAt else null end)
            from PriceAlert a join a.option o join o.product p
            where a.member.id in :memberIds and a.reachedAt is null and o.stock > 0 and p.onSale
              and (p.release.opensAt is null or p.release.opensAt <= :now)
            order by a.id""")
    List<Waiting> findWaiting(Collection<Long> memberIds, Instant now);

    /** 그사이 다른 서버가 알렸거나 회원이 희망 가격을 바꾸거나 취소했으면 0을 돌려줍니다. */
    @Modifying
    @Query("""
            update PriceAlert a set a.reachedAt = :now, a.reachedPrice = :price
            where a.id = :id and a.reachedAt is null and a.targetPrice = :targetPrice""")
    int markReached(Long id, int targetPrice, long price, Instant now);

    @Modifying
    @Query("""
            update PriceAlert a set a.read = true
            where a.member.id = :memberId and a.option.id in :optionIds and a.reachedAt is not null""")
    void markRead(Long memberId, Collection<Long> optionIds);

    @Modifying
    @Query("delete from PriceAlert a where a.member.id = :memberId and a.option.id = :optionId")
    void deleteByMemberAndOption(Long memberId, Long optionId);
}
