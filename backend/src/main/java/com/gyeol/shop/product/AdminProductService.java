package com.gyeol.shop.product;

import com.gyeol.shop.common.ApiException;
import com.gyeol.shop.common.PageResponse;
import com.gyeol.shop.image.ImageService;
import com.gyeol.shop.product.ProductController.OptionResponse;
import com.gyeol.shop.product.ProductController.ProductSummary;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
@RequiredArgsConstructor
@Transactional
public class AdminProductService {

    private static final int PAGE_SIZE = 20;
    private static final int MAX_IMAGES = 10;

    private final ProductRepository productRepository;
    private final ProductOptionRepository optionRepository;
    private final BrandRepository brandRepository;
    private final ApplicationEventPublisher events;
    private final ImageService imageService;
    private final ProductImageUsage imageUsage;

    public record ProductForm(String brand, String name, SubCategory subCategory, String description,
                              int listPrice, int discountRate, String colorHex) {
    }

    public record NewOption(String size, int stock) {
    }

    /** price는 세일 가격이고, active와 ended는 응답을 만든 시각의 상태입니다. 둘 다 false면 아직 시작하지 않았습니다. */
    public record AdminTimeSale(int discountRate, int price, Instant startsAt, Instant endsAt, boolean active,
                                boolean ended) {
        /** 정한 적이 없으면 null입니다. */
        static AdminTimeSale from(Product p) {
            TimeSale sale = p.getTimeSale();
            Instant now = Instant.now();
            return sale == null ? null : new AdminTimeSale(sale.discountRate(), sale.price(), sale.startsAt(),
                    sale.endsAt(), sale.isActiveAt(now), sale.isEndedAt(now));
        }
    }

    public record AdminProduct(ProductSummary product, boolean onSale, ProductApproval approval, long totalStock,
                               AdminTimeSale timeSale) {
        static AdminProduct from(Product p) {
            return new AdminProduct(ProductSummary.from(p), p.isOnSale(), p.getApproval(),
                    p.getOptions().stream().mapToLong(ProductOption::getStock).sum(),
                    AdminTimeSale.from(p));
        }
    }

    /**
     * rejectReason은 승인을 거절한 상태가 아니면 null입니다.
     * product의 할인율은 타임세일 중이면 세일 할인율이므로, 고칠 때 쓰는 평소 할인율은 regularDiscountRate로 따로 보냅니다.
     */
    public record AdminProductDetail(ProductSummary product, int regularDiscountRate, AdminTimeSale timeSale,
                                     String description, boolean onSale,
                                     ProductApproval approval, String rejectReason,
                                     List<OptionResponse> options, List<String> imageIds) {
    }

    /** 브랜드 담당자가 상품을 보거나 바꾸기 전에 부릅니다. 다른 브랜드의 상품은 없는 것으로 봅니다. */
    @Transactional(readOnly = true)
    public void requireBrand(Long id, Long brandId) {
        if (!productRepository.existsByIdAndBrandId(id, brandId)) {
            throw notFound();
        }
    }

    @Transactional(readOnly = true)
    public void requireOptionBrand(Long optionId, Long brandId) {
        if (!optionRepository.existsByIdAndProductBrandId(optionId, brandId)) {
            throw optionNotFound();
        }
    }

    /** brandId가 null이면 모든 브랜드, approval이 null이면 모든 승인 상태의 상품입니다. */
    @Transactional(readOnly = true)
    public PageResponse<AdminProduct> list(Long brandId, String q, ProductApproval approval, int page) {
        if (page < 0) {
            throw ApiException.badRequest("페이지 정보가 올바르지 않습니다.");
        }
        var pageable = PageRequest.of(page, PAGE_SIZE, Sort.by(Sort.Direction.DESC, "id"));
        return PageResponse.from(productRepository.searchAll(ProductController.toPattern(q), brandId, approval, pageable)
                .map(AdminProduct::from));
    }

    @Transactional(readOnly = true)
    public AdminProductDetail get(Long id) {
        Product p = find(id);
        return new AdminProductDetail(ProductSummary.from(p), p.getDiscountRate(), AdminTimeSale.from(p), p.getDescription(), p.isOnSale(),
                p.getApproval(), p.getApprovalRejectReason(),
                p.getOptions().stream().map(OptionResponse::from).toList(),
                p.getImages().stream().map(ProductImage::getImageId).toList());
    }

    public Long create(ProductForm form, List<NewOption> options) {
        return create(form, options, null);
    }

    /** 한정 발매가 아니면 release는 null입니다. */
    public Long create(ProductForm form, List<NewOption> options, LimitedRelease release) {
        return save(build(form, options, release));
    }

    /** 브랜드 담당자가 등록합니다. 관리자가 승인할 때까지 상점에 보이지 않습니다. */
    public Long createForApproval(ProductForm form, List<NewOption> options, LimitedRelease release) {
        Product product = build(form, options, release);
        product.requestApproval();
        return save(product);
    }

    private Product build(ProductForm form, List<NewOption> options, LimitedRelease release) {
        var sizes = new HashSet<String>();
        for (NewOption option : options) {
            if (!sizes.add(option.size().strip().toLowerCase(Locale.ROOT))) {
                throw duplicateSize();
            }
        }
        Product product = Product.builder().brand(brand(form.brand())).name(form.name().strip())
                .subCategory(form.subCategory()).description(form.description().strip())
                .listPrice(form.listPrice()).discountRate(form.discountRate()).colorHex(form.colorHex())
                .createdAt(Instant.now()).build();
        product.setRelease(release);
        options.forEach(option -> product.addOption(option.size().strip(), option.stock()));
        return product;
    }

    private Long save(Product product) {
        try {
            return productRepository.saveAndFlush(product).getId();
        } catch (DataIntegrityViolationException e) {
            // DB는 전각과 반각처럼 위에서 거르지 못한 차이도 같은 사이즈로 봅니다.
            throw duplicateSize();
        }
    }

    /** 정가와 타임세일을 함께 바꿔도 세일 가격이 옛 정가로 남지 않게 상품을 잠급니다. */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void edit(Long id, ProductForm form) {
        findForUpdate(id).edit(brand(form.brand()), form.name().strip(), form.subCategory(), form.description().strip(),
                form.listPrice(), form.discountRate(), form.colorHex());
    }

    /**
     * 판매를 멈춘 동안 들어온 재고는 다시 판매할 때 알립니다. 그때 겹치는 재고 변경을 놓치지 않게 옵션을 잠급니다.
     * 격리 수준은 adjustStock과 같은 이유로 낮춥니다.
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void changeOnSale(Long id, boolean onSale) {
        Product product = find(id);
        var optionIds = product.getOptions().stream().map(ProductOption::getId).toList();
        optionRepository.findAllForUpdate(optionIds);
        product.setOnSale(onSale);
        events.publishEvent(new OptionsReplenished(optionIds));
    }

    /** 승인 전에는 재입고 알림을 신청할 수 없으므로 알릴 옵션이 없습니다. */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void approve(Long id) {
        findForUpdate(id).approve();
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void rejectApproval(Long id, String reason) {
        findForUpdate(id).rejectApproval(reason.strip());
    }

    /** 거절된 상품을 고친 뒤 다시 승인을 요청합니다. */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void requestApproval(Long id) {
        Product product = findForUpdate(id);
        if (product.getApproval() != ProductApproval.REJECTED) {
            throw ApiException.conflict("거절된 상품만 다시 승인을 요청할 수 있습니다. 새로고침해 주세요.");
        }
        product.requestApproval();
    }

    /** null을 넘기면 일반 상품으로 되돌립니다. */
    public void changeRelease(Long id, LimitedRelease release) {
        find(id).setRelease(release);
    }

    /** startsAt이 지난 시각이면 바로 시작합니다. 진행 중인 세일을 바꾸면 가격도 바로 바뀝니다. */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void changeTimeSale(Long id, int discountRate, Instant startsAt, Instant endsAt) {
        if (!endsAt.isAfter(startsAt)) {
            throw ApiException.badRequest("종료 시각은 시작 시각보다 늦어야 합니다.");
        }
        if (!endsAt.isAfter(Instant.now())) {
            throw ApiException.badRequest("종료 시각이 이미 지났습니다.");
        }
        findForUpdate(id).changeTimeSale(discountRate, startsAt, endsAt);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void removeTimeSale(Long id) {
        findForUpdate(id).removeTimeSale();
    }

    public void addOption(Long id, String size, int stock) {
        Product product = find(id);
        if (optionRepository.findIdByProductAndSize(id, size.strip()).isPresent()) {
            throw duplicateSize();
        }
        product.addOption(size.strip(), stock);
        try {
            productRepository.flush();
        } catch (DataIntegrityViolationException e) {
            throw duplicateSize();
        }
    }

    /**
     * 재고를 늘리거나 줄이고 바뀐 재고를 돌려줍니다.
     * 값을 통째로 덮어쓰면 그사이 들어온 주문의 차감이 사라지므로, 행을 잠그고 증감만 합니다.
     * 기본 격리 수준에서는 알림을 바꿀 때 상품 행까지 잠가서, 취소나 반품과 서로 기다리다 실패할 수 있습니다.
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public int adjustStock(Long optionId, int change) {
        ProductOption option = optionRepository.findAllForUpdate(List.of(optionId)).stream().findFirst()
                .orElseThrow(AdminProductService::optionNotFound);
        option.adjustStock(change);
        events.publishEvent(new OptionsReplenished(List.of(optionId)));
        return option.getStock();
    }

    public String addImage(Long id, MultipartFile file) {
        Product product = find(id);
        if (product.getImages().size() >= MAX_IMAGES) {
            throw ApiException.conflict("사진은 상품마다 %d장까지 넣을 수 있습니다.".formatted(MAX_IMAGES));
        }
        String imageId = imageService.save(file);
        product.addImage(imageId);
        return imageId;
    }

    public void makeMainImage(Long id, String imageId) {
        Product product = find(id);
        product.makeMainImage(image(product, imageId));
    }

    public void removeImage(Long id, String imageId) {
        Product product = find(id);
        product.getImages().remove(image(product, imageId));
        productRepository.flush();
        if (!imageUsage.isUsed(imageId)) {
            imageService.delete(imageId);
        }
    }

    private static ProductImage image(Product product, String imageId) {
        return product.getImages().stream().filter(i -> i.getImageId().equals(imageId)).findFirst()
                .orElseThrow(() -> ApiException.notFound("사진을 찾을 수 없습니다."));
    }

    private Product findForUpdate(Long id) {
        return productRepository.findForUpdate(id).orElseThrow(AdminProductService::notFound);
    }

    private Product find(Long id) {
        return productRepository.findWithDetailsById(id)
                .orElseThrow(AdminProductService::notFound);
    }

    private Brand brand(String name) {
        try {
            return brandRepository.findByName(name.strip())
                    .orElseGet(() -> brandRepository.saveAndFlush(new Brand(name.strip())));
        } catch (DataIntegrityViolationException e) {
            throw ApiException.conflict("같은 이름의 브랜드가 방금 등록되었습니다. 다시 시도해 주세요.");
        }
    }

    private static ApiException notFound() {
        return ApiException.notFound("상품을 찾을 수 없습니다.");
    }

    private static ApiException optionNotFound() {
        return ApiException.notFound("상품 옵션을 찾을 수 없습니다.");
    }

    private static ApiException duplicateSize() {
        return ApiException.conflict("같은 사이즈가 이미 있습니다.");
    }
}
