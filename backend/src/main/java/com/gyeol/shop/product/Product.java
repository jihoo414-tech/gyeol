package com.gyeol.shop.product;

import com.gyeol.shop.common.ApiException;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import lombok.*;
import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.Formula;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
/** 바뀐 열만 저장합니다. 상품을 고치는 동안 주문이 올린 salesCount를 옛 값으로 덮어쓰지 않습니다. */
@DynamicUpdate
@Table(indexes = {
        @Index(name = "idx_product_category", columnList = "category"),
        @Index(name = "idx_product_sales_count", columnList = "salesCount"),
        @Index(name = "idx_product_approval", columnList = "approval"),
        @Index(name = "idx_product_sub_category", columnList = "subCategory")})
public class Product {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Brand brand;

    @Column(nullable = false, length = 100)
    private String name;

    /** 하위 분류에서 정해집니다. 분류로 찾을 때 쓰려고 저장해 둡니다. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Category category;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SubCategory subCategory;

    @Column(nullable = false, length = 1000)
    private String description;

    /** 정가(원) */
    @Column(nullable = false)
    private int listPrice;

    @Column(nullable = false)
    private int discountRate;

    /** 타임세일이 아닐 때의 판매가(원). 지금 판매가는 priceAt입니다. */
    @Column(nullable = false)
    private int salePrice;

    @Column(nullable = false, length = 7)
    private String colorHex;

    @Column(nullable = false)
    private long salesCount;

    /** 신상품순의 기준. 승인이 필요한 상품은 등록한 때가 아니라 승인받아 팔기 시작한 때입니다. */
    @Column(nullable = false)
    private Instant createdAt;

    /** false면 상점에 보이지 않고 주문할 수 없습니다. 승인받지 않은 상품은 늘 false입니다. */
    @Column(nullable = false)
    private boolean onSale = true;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ProductApproval approval = ProductApproval.APPROVED;

    /** 승인을 거절한 이유. 거절한 상태가 아니면 null입니다. */
    @Column(length = 200)
    private String approvalRejectReason;

    /** 한정 발매가 아니면 null입니다. */
    @Setter
    private LimitedRelease release;

    /** 정한 적이 없으면 null입니다. 시작 전이거나 이미 끝난 세일도 들어 있습니다. */
    private TimeSale timeSale;

    /** 저장하지 않고 조회할 때 셉니다. 리뷰를 쓰거나 지워도 따로 맞출 필요가 없습니다. */
    @Formula("(select count(*) from review r where r.product_id = id)")
    private long reviewCount;

    /** 리뷰가 없으면 null입니다. */
    @Formula("(select avg(r.rating) from review r where r.product_id = id)")
    private Double averageRating;

    @OneToMany(mappedBy = "product", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    private List<ProductOption> options = new ArrayList<>();

    /** 앞에 있는 사진이 대표 사진입니다. */
    @OneToMany(mappedBy = "product", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("sortOrder, id")
    private List<ProductImage> images = new ArrayList<>();

    @Builder
    private Product(Brand brand, String name, SubCategory subCategory, String description,
                    int listPrice, int discountRate, String colorHex, long salesCount, Instant createdAt) {
        edit(brand, name, subCategory, description, listPrice, discountRate, colorHex);
        this.salesCount = salesCount;
        this.createdAt = createdAt;
    }

    void edit(Brand brand, String name, SubCategory subCategory, String description,
              int listPrice, int discountRate, String colorHex) {
        int salePrice = discounted(listPrice, discountRate);
        this.brand = brand;
        this.name = name;
        this.category = subCategory.getCategory();
        this.subCategory = subCategory;
        this.description = description;
        this.listPrice = listPrice;
        this.discountRate = discountRate;
        this.salePrice = salePrice;
        this.colorHex = colorHex;
        // 정가가 바뀌면 세일 가격도 바뀝니다. 끝난 세일은 그 가격으로 결제하는 중인 손님이 있을 수 있어 그대로 둡니다.
        if (timeSale != null && !timeSale.isEndedAt(Instant.now())) {
            changeTimeSale(timeSale.discountRate(), timeSale.startsAt(), timeSale.endsAt());
        }
    }

    private static int discounted(int listPrice, int discountRate) {
        int price = Math.toIntExact((long) listPrice * (100 - discountRate) / 100 / 10 * 10);
        if (price == 0) {
            throw ApiException.badRequest("할인한 판매가가 10원 이상이어야 합니다. 정가나 할인율을 바꿔 주세요.");
        }
        return price;
    }

    void changeTimeSale(int discountRate, Instant startsAt, Instant endsAt) {
        int price = discounted(listPrice, discountRate);
        if (price >= salePrice) {
            throw ApiException.conflict("타임세일 가격(%,d원)이 평소 판매가(%,d원)보다 낮아야 합니다. 할인율을 확인해 주세요."
                    .formatted(price, salePrice));
        }
        timeSale = new TimeSale(discountRate, price, startsAt, endsAt);
    }

    void removeTimeSale() {
        timeSale = null;
    }

    public boolean isTimeSaleAt(Instant time) {
        return timeSale != null && timeSale.isActiveAt(time);
    }

    /** 그 시각의 판매가(원) */
    public int priceAt(Instant time) {
        return isTimeSaleAt(time) ? timeSale.price() : salePrice;
    }

    /** 그 시각의 할인율(%) */
    public int discountRateAt(Instant time) {
        return isTimeSaleAt(time) ? timeSale.discountRate() : discountRate;
    }

    /** openedAt에 결제창을 연 손님이 now에 낼 판매가(원). 결제하는 사이 세일이 끝나도 잠시 세일 가격을 지킵니다. */
    public int priceForPayment(Instant openedAt, Instant now) {
        return timeSale != null && timeSale.coversPayment(openedAt, now) ? timeSale.price() : salePrice;
    }

    public void setOnSale(boolean onSale) {
        if (onSale && approval != ProductApproval.APPROVED) {
            throw ApiException.conflict("관리자가 승인해야 판매할 수 있습니다.");
        }
        this.onSale = onSale;
    }

    /** 새로 등록했거나 거절된 상품의 승인을 요청합니다. */
    void requestApproval() {
        onSale = false;
        approval = ProductApproval.PENDING;
        approvalRejectReason = null;
    }

    /** 승인하면 바로 판매합니다. */
    void approve() {
        requirePending();
        approval = ProductApproval.APPROVED;
        onSale = true;
        // 승인을 오래 기다린 상품도 신상품 앞쪽에 나오게 합니다.
        createdAt = Instant.now();
    }

    void rejectApproval(String reason) {
        requirePending();
        approval = ProductApproval.REJECTED;
        approvalRejectReason = reason;
    }

    private void requirePending() {
        if (approval != ProductApproval.PENDING) {
            throw ApiException.conflict("이미 처리한 상품입니다. 새로고침해 주세요.");
        }
    }

    public void addOption(String size, int stock) {
        options.add(new ProductOption(this, size, stock));
    }

    void addImage(String imageId) {
        images.add(new ProductImage(this, imageId, images.isEmpty() ? 0 : images.getLast().getSortOrder() + 1));
    }

    void makeMainImage(ProductImage image) {
        image.setSortOrder(images.getFirst().getSortOrder() - 1);
    }

    /** 사진이 없으면 null입니다. */
    public String getMainImageId() {
        return images.isEmpty() ? null : images.getFirst().getImageId();
    }
}
