package com.gyeol.shop.question;

import com.gyeol.shop.member.Member;
import com.gyeol.shop.product.Product;
import jakarta.persistence.*;
import java.time.Instant;
import lombok.*;

/** 상품 문의. 답변은 하나만 달리고 관리자와 브랜드 담당자가 고칠 수 있습니다. */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Question {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id")
    private Product product;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "member_id")
    private Member member;

    @Column(nullable = false, length = 1000)
    private String content;

    /** true면 쓴 사람, 관리자, 그 상품의 브랜드 담당자만 내용과 답변을 볼 수 있습니다. */
    @Column(nullable = false)
    private boolean secret;

    @Column(nullable = false)
    private Instant createdAt;

    /** 아직 답하지 않았으면 null입니다. */
    @Column(length = 1000)
    private String answer;

    /** 처음 답한 시각. 답변을 고쳐도 바뀌지 않습니다. */
    private Instant answeredAt;

    public Question(Product product, Member member, String content, boolean secret) {
        this.product = product;
        this.member = member;
        this.content = content.strip();
        this.secret = secret;
        this.createdAt = Instant.now();
    }

    public void answer(String answer) {
        this.answer = answer.strip();
        if (answeredAt == null) {
            answeredAt = Instant.now();
        }
    }
}
