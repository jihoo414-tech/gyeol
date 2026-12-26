package com.gyeol.shop.restock;

import com.gyeol.shop.member.Member;
import com.gyeol.shop.product.ProductOption;
import jakarta.persistence.*;
import java.time.Instant;
import lombok.*;

/** 회원이 품절된 사이즈에 신청한 재입고 알림. 사이즈마다 하나만 두고 다시 신청하면 처음 상태로 되돌립니다. */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(uniqueConstraints = @UniqueConstraint(columnNames = {"member_id", "option_id"}))
public class RestockAlert {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "member_id")
    private Member member;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "option_id")
    private ProductOption option;

    /** 재고가 들어온 시각. 아직 기다리는 중이면 null입니다. */
    private Instant restockedAt;

    @Column(name = "is_read", nullable = false)
    private boolean read;

    RestockAlert(Member member, ProductOption option) {
        this.member = member;
        this.option = option;
    }

    void waitAgain() {
        restockedAt = null;
        read = false;
    }
}
