package com.gyeol.shop.point;

import com.gyeol.shop.member.Member;
import jakarta.persistence.*;
import java.time.Instant;
import lombok.*;

/** 적립금이 바뀐 기록. 고치거나 지우지 않고 쌓기만 하므로 합계가 회원의 잔액과 같습니다. */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(indexes = @Index(name = "idx_point_history_member_product", columnList = "member_id, productId"))
public class PointHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "member_id")
    private Member member;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PointType type;

    /** 늘었으면 양수, 줄었으면 음수(원) */
    @Column(nullable = false)
    private long amount;

    /** 주문 때문에 바뀐 것이 아니면 null입니다. */
    private Long orderId;

    /** 리뷰 때문에 바뀐 것이 아니면 null입니다. */
    private Long productId;

    @Column(nullable = false)
    private Instant createdAt;

    PointHistory(Member member, PointType type, long amount, Long orderId, Long productId) {
        this.member = member;
        this.type = type;
        this.amount = amount;
        this.orderId = orderId;
        this.productId = productId;
        this.createdAt = Instant.now();
    }
}
