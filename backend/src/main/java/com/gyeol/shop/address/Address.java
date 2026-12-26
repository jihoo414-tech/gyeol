package com.gyeol.shop.address;

import com.gyeol.shop.member.Member;
import jakarta.persistence.*;
import lombok.*;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(indexes = @Index(name = "idx_address_member", columnList = "member_id"))
public class Address {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "member_id")
    private Member member;

    @Column(nullable = false, length = 30)
    private String receiverName;

    @Column(nullable = false, length = 20)
    private String phone;

    @Column(nullable = false, length = 200)
    private String address;

    /** 배송지가 하나라도 있으면 회원마다 하나만 true입니다. AddressService가 지킵니다. */
    @Setter(AccessLevel.PACKAGE)
    @Column(name = "is_default", nullable = false)
    private boolean defaultAddress;

    Address(Member member, String receiverName, String phone, String address, boolean defaultAddress) {
        this.member = member;
        this.defaultAddress = defaultAddress;
        edit(receiverName, phone, address);
    }

    void edit(String receiverName, String phone, String address) {
        this.receiverName = receiverName.strip();
        this.phone = phone.strip();
        this.address = address.strip();
    }
}
