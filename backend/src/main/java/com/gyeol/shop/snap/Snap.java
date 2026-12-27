package com.gyeol.shop.snap;

import com.gyeol.shop.member.Member;
import com.gyeol.shop.product.Product;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import lombok.*;

/** 회원이 올린 코디 사진 한 장과 사진 속 상품 */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Snap {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "member_id")
    private Member member;

    @Column(nullable = false, unique = true, columnDefinition = "char(36)")
    private String imageId;

    /** 쓰지 않았으면 빈 문자열입니다. */
    @Column(nullable = false, length = 500)
    private String content;

    /** 관리자가 숨기면 true. 올린 사람과 관리자만 볼 수 있습니다. */
    @Setter
    @Column(nullable = false)
    private boolean hidden;

    @Column(nullable = false)
    private Instant createdAt;

    @ManyToMany
    @JoinTable(name = "snap_product", joinColumns = @JoinColumn(name = "snap_id"),
            inverseJoinColumns = @JoinColumn(name = "product_id"))
    @OrderColumn(name = "sort_order", nullable = false)
    private List<Product> products = new ArrayList<>();

    /** snap_like의 줄 수와 같아야 합니다. 스냅 행을 잠그고 좋아요를 저장하거나 지울 때 함께 바꿉니다. */
    @Column(nullable = false)
    private long likeCount;

    public Snap(Member member, String imageId, String content, List<Product> products) {
        this.member = member;
        this.imageId = imageId;
        this.content = content.strip();
        this.products.addAll(products);
        this.createdAt = Instant.now();
    }

    void addLike() {
        likeCount++;
    }

    void removeLikes(int removed) {
        likeCount -= removed;
    }
}
