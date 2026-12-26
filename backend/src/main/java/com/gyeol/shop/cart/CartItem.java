package com.gyeol.shop.cart;

import com.gyeol.shop.member.Member;
import com.gyeol.shop.product.ProductOption;
import jakarta.persistence.*;
import lombok.*;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(uniqueConstraints = @UniqueConstraint(columnNames = {"member_id", "option_id"}))
public class CartItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "member_id")
    private Member member;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "option_id")
    private ProductOption option;

    @Setter
    @Column(nullable = false)
    private int quantity;

    public CartItem(Member member, ProductOption option, int quantity) {
        this.member = member;
        this.option = option;
        this.quantity = quantity;
    }
}
