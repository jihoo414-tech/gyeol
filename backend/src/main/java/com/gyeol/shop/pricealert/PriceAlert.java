package com.gyeol.shop.pricealert;

import com.gyeol.shop.member.Member;
import com.gyeol.shop.product.ProductOption;
import jakarta.persistence.*;
import java.time.Instant;
import lombok.*;

/** 회원이 사이즈에 걸어 둔 희망 가격. 사이즈마다 하나만 두고 다시 신청하면 처음 상태로 되돌립니다. */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(uniqueConstraints = @UniqueConstraint(columnNames = {"member_id", "option_id"}))
public class PriceAlert {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "member_id")
    private Member member;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "option_id")
    private ProductOption option;

    /** 희망 가격(원). 쿠폰까지 쓴 가격과 비교합니다. */
    @Column(nullable = false)
    private int targetPrice;

    /** 희망 가격이 된 시각. 아직 기다리는 중이면 null입니다. */
    private Instant reachedAt;

    /** 알릴 때 이 회원이 살 수 있던 가격(원) */
    private Long reachedPrice;

    @Column(name = "is_read", nullable = false)
    private boolean read;

    PriceAlert(Member member, ProductOption option, int targetPrice) {
        this.member = member;
        this.option = option;
        this.targetPrice = targetPrice;
    }

    void waitFor(int targetPrice) {
        this.targetPrice = targetPrice;
        reachedAt = null;
        reachedPrice = null;
        read = false;
    }
}
