package com.gyeol.shop.product;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Brand {

    private static final int DEFAULT_COMMISSION_RATE = 20;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 50)
    private String name;

    /** 판매 수수료율(%). 주문할 때 배송에 복사하므로, 바꾸면 그 뒤의 주문부터 적용됩니다. */
    @Column(nullable = false)
    private int commissionRate = DEFAULT_COMMISSION_RATE;

    public Brand(String name) {
        this.name = name;
    }

    public void changeCommissionRate(int commissionRate) {
        this.commissionRate = commissionRate;
    }
}
