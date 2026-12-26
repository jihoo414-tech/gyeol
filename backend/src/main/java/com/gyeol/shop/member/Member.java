package com.gyeol.shop.member;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Member {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 190)
    private String email;

    @Column(nullable = false)
    private String passwordHash;

    @Column(nullable = false, length = 30)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Role role = Role.USER;

    /** 적립금(원). 이미 쓴 적립금이 반품으로 취소되면 음수가 되고, 다시 쌓일 때 채워집니다. */
    @Column(nullable = false)
    private long pointBalance;

    public Member(String email, String passwordHash, String name) {
        this.email = email;
        this.passwordHash = passwordHash;
        this.name = name;
    }

    /** 회원 행을 잠그고 불러야 합니다. */
    public void changePoints(long amount) {
        pointBalance += amount;
    }

    static Member admin(String email, String passwordHash) {
        Member member = new Member(email, passwordHash, "관리자");
        member.role = Role.ADMIN;
        return member;
    }
}
