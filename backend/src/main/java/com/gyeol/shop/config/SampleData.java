package com.gyeol.shop.config;

import com.gyeol.shop.coupon.*;
import com.gyeol.shop.member.MemberGrade;
import com.gyeol.shop.product.*;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** 상품이나 쿠폰이 하나도 없을 때만 샘플을 넣습니다. */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty("app.seed.enabled")
public class SampleData implements ApplicationRunner {

    private final BrandRepository brandRepository;
    private final ProductRepository productRepository;
    private final CouponRepository couponRepository;

    private record Row(int brand, String name, SubCategory subCategory, int price, int discount, String color, int sales) {
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (productRepository.count() == 0) {
            addProducts();
        }
        if (couponRepository.count() == 0) {
            addCoupons();
        }
    }

    private void addCoupons() {
        Instant expiresAt = Instant.now().plus(30, ChronoUnit.DAYS);
        couponRepository.saveAll(List.of(
                Coupon.builder().name("첫 구매 5,000원 할인").discountType(DiscountType.FIXED).discountValue(5000)
                        .minOrderPrice(30000).totalQuantity(1000).expiresAt(expiresAt).build(),
                Coupon.builder().name("겨울옷 10% 할인").discountType(DiscountType.PERCENT).discountValue(10)
                        .minOrderPrice(100000).maxDiscountPrice(20000).totalQuantity(300).expiresAt(expiresAt).build(),
                Coupon.builder().name("선착순 3명 30% 할인").discountType(DiscountType.PERCENT).discountValue(30)
                        .minOrderPrice(0).maxDiscountPrice(50000).totalQuantity(3).expiresAt(expiresAt).build(),
                Coupon.builder().name("실버 등급 7% 할인").discountType(DiscountType.PERCENT).discountValue(7)
                        .minOrderPrice(50000).maxDiscountPrice(10000).totalQuantity(1000).expiresAt(expiresAt)
                        .minGrade(MemberGrade.SILVER).build(),
                Coupon.builder().name("골드 등급 15% 할인").discountType(DiscountType.PERCENT).discountValue(15)
                        .minOrderPrice(50000).maxDiscountPrice(30000).totalQuantity(1000).expiresAt(expiresAt)
                        .minGrade(MemberGrade.GOLD).build()));
    }

    private void addProducts() {
        List<Brand> brands = brandRepository.saveAll(List.of(
                new Brand("소금창고"), new Brand("오후네시"), new Brand("모래와 실"), new Brand("북쪽마당")));
        List<Row> rows = List.of(
                new Row(0, "워시드 코튼 티셔츠", SubCategory.TSHIRT, 39000, 20, "#D9D2C3", 412),
                new Row(1, "브이넥 라이트 니트", SubCategory.KNIT, 68000, 0, "#7C8B6F", 268),
                new Row(2, "헤비 저지 스웨트셔츠", SubCategory.SWEATSHIRT, 72000, 15, "#33415C", 531),
                new Row(3, "물결 조직 풀오버", SubCategory.KNIT, 89000, 30, "#B5573A", 187),
                new Row(0, "캔버스 워크 재킷", SubCategory.JACKET, 158000, 25, "#8A6B45", 344),
                new Row(1, "소프트 울 하프 코트", SubCategory.COAT, 289000, 10, "#4A4A48", 129),
                new Row(3, "경량 패딩 재킷", SubCategory.PADDING, 198000, 35, "#5C7285", 602),
                new Row(2, "코듀로이 셔츠 재킷", SubCategory.JACKET, 129000, 0, "#6B3E36", 211),
                new Row(2, "와이드 턱 팬츠", SubCategory.SLACKS, 79000, 20, "#3B3A36", 478),
                new Row(0, "생지 스트레이트 데님", SubCategory.DENIM, 98000, 10, "#2F4468", 389),
                new Row(1, "이지 밴딩 팬츠", SubCategory.COTTON_PANTS, 59000, 0, "#A89F8D", 295),
                new Row(3, "퍼티그 카고 팬츠", SubCategory.CARGO_PANTS, 86000, 15, "#5D6346", 240),
                new Row(2, "스웨이드 로우 스니커즈", SubCategory.SNEAKERS, 119000, 20, "#9A7B5F", 456),
                new Row(3, "트레일 하이킹 슈즈", SubCategory.OUTDOOR_SHOES, 149000, 30, "#4F5B52", 321),
                new Row(1, "라운드 토 더비", SubCategory.DRESS_SHOES, 178000, 0, "#2B2523", 98),
                new Row(0, "데일리 캔버스 토트", SubCategory.TOTE_BAG, 45000, 10, "#E0D6BE", 517),
                new Row(3, "롤탑 백팩", SubCategory.BACKPACK, 112000, 25, "#3E5C5A", 276),
                new Row(1, "반달 숄더백", SubCategory.SHOULDER_BAG, 84000, 0, "#A4493D", 164));

        Instant now = Instant.now();
        for (int i = 0; i < rows.size(); i++) {
            Row row = rows.get(i);
            Product product = Product.builder()
                    .brand(brands.get(row.brand())).name(row.name()).subCategory(row.subCategory())
                    .description(describe(row.subCategory().getCategory()))
                    .listPrice(row.price()).discountRate(row.discount()).colorHex(row.color())
                    .salesCount(row.sales()).createdAt(now.minus((i * 7L) % 18, ChronoUnit.DAYS))
                    .build();
            List<String> sizes = switch (row.subCategory().getCategory()) {
                case TOP, OUTER -> List.of("S", "M", "L", "XL");
                case PANTS -> List.of("28", "30", "32", "34");
                case SHOES -> List.of("250", "260", "270", "280");
                case BAG -> List.of("FREE");
            };
            for (int s = 0; s < sizes.size(); s++) {
                // 품절 화면도 확인할 수 있게 일부 옵션은 재고를 0으로 둡니다.
                product.addOption(sizes.get(s), (i + s) % 7 == 6 ? 0 : 12 + (i * 3 + s * 5) % 20);
            }
            productRepository.save(product);
        }
    }

    private static String describe(Category category) {
        return switch (category) {
            case TOP -> "어깨와 품에 여유를 두어 한 장으로도, 겹쳐 입기에도 편합니다. 찬물에 뒤집어 세탁해 주세요.";
            case OUTER -> "안에 두꺼운 옷을 입어도 답답하지 않은 품입니다. 안쪽 주머니가 하나 있습니다.";
            case PANTS -> "허리는 안정적으로 잡아 주고 허벅지부터 곧게 떨어집니다. 처음 세탁할 때는 단독 세탁을 권합니다.";
            case SHOES -> "발볼이 넓다면 반 치수 크게 고르세요. 안창은 분리해서 말릴 수 있습니다.";
            case BAG -> "하루 짐을 넣기에 넉넉한 크기입니다. 안쪽에 작은 소지품 주머니가 있습니다.";
        };
    }
}
