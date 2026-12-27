package com.gyeol.shop.snap;

import com.gyeol.shop.common.ApiException;
import com.gyeol.shop.common.PageResponse;
import com.gyeol.shop.image.ImageService;
import com.gyeol.shop.member.LoginMember;
import com.gyeol.shop.member.Member;
import com.gyeol.shop.member.MemberRepository;
import com.gyeol.shop.member.Role;
import com.gyeol.shop.product.Product;
import com.gyeol.shop.product.ProductController.ProductSummary;
import com.gyeol.shop.product.ProductRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
@RequiredArgsConstructor
public class SnapService {

    private static final int PAGE_SIZE = 12;
    private static final int MAX_PRODUCTS = 10;
    private static final int MAX_CONTENT = 500;
    /** 사진을 DB에 저장하므로 한 회원이 계속 올려 자리를 다 쓰지 못하게 합니다. */
    private static final int MAX_PER_DAY = 10;

    private final SnapRepository snapRepository;
    private final SnapLikeRepository likeRepository;
    private final SnapReportRepository reportRepository;
    private final ProductRepository productRepository;
    private final MemberRepository memberRepository;
    private final ImageService imageService;

    public record SnapSummary(Long id, String imageId, String author, long likeCount, boolean hidden) {
        static SnapSummary from(Snap s) {
            return new SnapSummary(s.getId(), s.getImageId(), s.getMember().getMaskedName(), s.getLikeCount(),
                    s.isHidden());
        }
    }

    /** products에는 지금 판매하는 상품만 넣습니다. liked, reported, mine은 보는 사람 기준입니다. */
    public record SnapDetail(SnapSummary snap, String content, Instant createdAt, List<ProductSummary> products,
                             boolean liked, boolean reported, boolean mine) {
    }

    public record ReportResponse(Long id, ReportReason reason, Instant createdAt) {
    }

    /** reports에는 아직 확인하지 않은 신고만 넣습니다. */
    public record AdminSnap(SnapSummary snap, String content, Instant createdAt, List<ReportResponse> reports) {
    }

    @Transactional(readOnly = true)
    public PageResponse<SnapSummary> list(Long productId, SnapSort sort, int page) {
        return PageResponse.from(snapRepository.findVisible(productId, pageable(page, sort)).map(SnapSummary::from));
    }

    /** 숨겨진 스냅도 보여 줘서 올린 사람이 상태를 알 수 있게 합니다. */
    @Transactional(readOnly = true)
    public PageResponse<SnapSummary> mine(Long memberId, int page) {
        return PageResponse.from(snapRepository.findByMemberId(memberId, pageable(page, SnapSort.NEWEST))
                .map(SnapSummary::from));
    }

    /** viewer는 로그인하지 않았으면 null입니다. */
    @Transactional(readOnly = true)
    public SnapDetail detail(Long id, LoginMember viewer) {
        Snap snap = findVisible(id, viewer);
        return new SnapDetail(SnapSummary.from(snap), snap.getContent(), snap.getCreatedAt(),
                snap.getProducts().stream().filter(Product::isOnSale).map(ProductSummary::from).toList(),
                viewer != null && likeRepository.existsBySnapIdAndMemberId(id, viewer.getId()),
                viewer != null && reportRepository.existsBySnapIdAndMemberId(id, viewer.getId()),
                isMine(snap, viewer));
    }

    @Transactional
    public Long upload(Long memberId, MultipartFile file, String content, List<Long> productIds) {
        List<Long> ids = productIds.stream().distinct().toList();
        if (ids.isEmpty() || ids.size() > MAX_PRODUCTS) {
            throw ApiException.badRequest("사진 속 상품을 1개부터 %d개까지 골라 주세요.".formatted(MAX_PRODUCTS));
        }
        if (content.strip().length() > MAX_CONTENT) {
            throw ApiException.badRequest("내용은 %d자 이하로 입력해 주세요.".formatted(MAX_CONTENT));
        }
        // 회원 행을 잠가 동시에 올려도 하루 개수를 넘지 않게 합니다.
        Member member = memberRepository.findForUpdate(memberId)
                .orElseThrow(() -> ApiException.notFound("회원을 찾을 수 없습니다."));
        if (snapRepository.countByMemberIdAndCreatedAtAfter(memberId, Instant.now().minus(Duration.ofDays(1)))
                >= MAX_PER_DAY) {
            throw ApiException.conflict("스냅은 하루에 %d개까지 올릴 수 있습니다.".formatted(MAX_PER_DAY));
        }
        List<Product> products = productRepository.findAllById(ids).stream().filter(Product::isOnSale)
                .sorted(Comparator.comparingInt(p -> ids.indexOf(p.getId()))).toList();
        if (products.size() != ids.size()) {
            throw ApiException.conflict("판매하지 않는 상품이 있습니다. 상품을 다시 골라 주세요.");
        }
        return snapRepository.save(new Snap(member, imageService.save(file), content, products)).getId();
    }

    /** 좋아요와 신고 기록은 DB가 함께 지웁니다. 남의 스냅은 없는 것으로 봅니다. */
    @Transactional
    public void delete(Long memberId, Long id) {
        Snap snap = snapRepository.findForUpdate(id).filter(s -> s.getMember().getId().equals(memberId))
                .orElseThrow(SnapService::notFound);
        snapRepository.delete(snap);
        snapRepository.flush();
        imageService.delete(snap.getImageId());
    }

    /** 이미 좋아요를 눌렀으면 그대로 둡니다. 스냅 행을 잠가 동시에 눌러도 좋아요 수가 어긋나지 않습니다. */
    @Transactional
    public void like(LoginMember member, Long id) {
        Snap snap = snapRepository.findForUpdate(id).filter(s -> isVisible(s, member))
                .orElseThrow(SnapService::notFound);
        if (!likeRepository.existsBySnapIdAndMemberId(id, member.getId())) {
            likeRepository.save(new SnapLike(snap, memberRepository.getReferenceById(member.getId())));
            snap.addLike();
        }
    }

    @Transactional
    public void unlike(Long memberId, Long id) {
        snapRepository.findForUpdate(id)
                .ifPresent(snap -> snap.removeLikes(likeRepository.deleteBySnapAndMember(id, memberId)));
    }

    public void report(LoginMember member, Long id, ReportReason reason) {
        Snap snap = findVisible(id, member);
        if (isMine(snap, member)) {
            throw ApiException.conflict("내가 올린 스냅은 신고할 수 없습니다.");
        }
        if (reportRepository.existsBySnapIdAndMemberId(id, member.getId())) {
            throw duplicateReport();
        }
        try {
            reportRepository.saveAndFlush(
                    new SnapReport(snap, memberRepository.getReferenceById(member.getId()), reason));
        } catch (DataIntegrityViolationException e) {
            throw reportRepository.existsBySnapIdAndMemberId(id, member.getId()) ? duplicateReport() : notFound();
        }
    }

    /** status가 null이면 모두 찾습니다. */
    @Transactional(readOnly = true)
    public PageResponse<AdminSnap> listAll(SnapStatus status, int page) {
        var pageable = pageable(page, SnapSort.NEWEST);
        var snaps = switch (status) {
            case null -> snapRepository.findAllWithMember(pageable);
            case REPORTED -> snapRepository.findReported(pageable);
            case HIDDEN -> snapRepository.findByHiddenTrue(pageable);
        };
        Map<Long, List<ReportResponse>> reports = reportRepository
                .findBySnapIdInAndHandledAtIsNullOrderById(snaps.map(Snap::getId).getContent()).stream()
                .collect(Collectors.groupingBy(r -> r.getSnap().getId(), Collectors.mapping(
                        r -> new ReportResponse(r.getId(), r.getReason(), r.getCreatedAt()), Collectors.toList())));
        return PageResponse.from(snaps.map(s -> new AdminSnap(SnapSummary.from(s), s.getContent(), s.getCreatedAt(),
                reports.getOrDefault(s.getId(), List.of()))));
    }

    /** 숨기거나 그대로 두기로 정하면 쌓인 신고는 확인한 것으로 봅니다. */
    @Transactional
    public void review(Long id, boolean hidden) {
        snapRepository.findForUpdate(id).orElseThrow(SnapService::notFound).setHidden(hidden);
        reportRepository.handleAll(id, Instant.now());
    }

    private Snap findVisible(Long id, LoginMember viewer) {
        return snapRepository.findById(id).filter(s -> isVisible(s, viewer)).orElseThrow(SnapService::notFound);
    }

    private static boolean isVisible(Snap snap, LoginMember viewer) {
        return !snap.isHidden() || isMine(snap, viewer) || (viewer != null && viewer.getRole() == Role.ADMIN);
    }

    private static boolean isMine(Snap snap, LoginMember viewer) {
        return viewer != null && snap.getMember().getId().equals(viewer.getId());
    }

    private static PageRequest pageable(int page, SnapSort sort) {
        if (page < 0) {
            throw ApiException.badRequest("페이지 정보가 올바르지 않습니다.");
        }
        return PageRequest.of(page, PAGE_SIZE, sort.getSort());
    }

    private static ApiException notFound() {
        return ApiException.notFound("스냅을 찾을 수 없습니다.");
    }

    private static ApiException duplicateReport() {
        return ApiException.conflict("이미 신고한 스냅입니다.");
    }
}
