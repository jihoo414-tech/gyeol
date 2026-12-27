package com.gyeol.shop.question;

import com.gyeol.shop.common.ApiException;
import com.gyeol.shop.common.PageResponse;
import com.gyeol.shop.member.LoginMember;
import com.gyeol.shop.member.ManagedBrandReader;
import com.gyeol.shop.member.MemberRepository;
import com.gyeol.shop.member.Role;
import com.gyeol.shop.product.Product;
import com.gyeol.shop.product.ProductRepository;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class QuestionService {

    private static final int PAGE_SIZE = 10;
    private static final Sort NEWEST = Sort.by(Sort.Direction.DESC, "id");

    private final QuestionRepository questionRepository;
    private final ProductRepository productRepository;
    private final MemberRepository memberRepository;
    private final ManagedBrandReader managedBrandReader;

    /** 볼 수 없는 비밀글이면 content와 answer가 null입니다. answered로 답변 여부만 알 수 있습니다. */
    public record QuestionResponse(Long id, String content, boolean secret, String author, Instant createdAt,
                                   boolean answered, String answer, Instant answeredAt, boolean mine) {
        /** viewer는 로그인하지 않았으면 null입니다. canAnswer는 답할 수 있는 관리자나 담당자인지입니다. */
        static QuestionResponse from(Question q, LoginMember viewer, boolean canAnswer) {
            boolean mine = viewer != null && q.getMember().getId().equals(viewer.getId());
            boolean readable = !q.isSecret() || mine || canAnswer;
            return new QuestionResponse(q.getId(), readable ? q.getContent() : null, q.isSecret(),
                    q.getMember().getMaskedName(), q.getCreatedAt(), q.getAnsweredAt() != null,
                    readable ? q.getAnswer() : null, q.getAnsweredAt(), mine);
        }
    }

    /** 상품 상세 밖에서 어느 상품의 문의인지 함께 보여 줍니다. */
    public record ProductQuestion(QuestionResponse question, Long productId, String brand, String productName,
                                  boolean onSale) {
        static ProductQuestion from(Question q, LoginMember viewer, boolean canAnswer) {
            Product product = q.getProduct();
            return new ProductQuestion(QuestionResponse.from(q, viewer, canAnswer), product.getId(),
                    product.getBrand().getName(), product.getName(), product.isOnSale());
        }
    }

    @Transactional(readOnly = true)
    public PageResponse<QuestionResponse> list(Long productId, LoginMember viewer, int page) {
        var pageable = pageable(page, NEWEST);
        Product product = productRepository.findById(productId).orElseThrow(QuestionService::productNotFound);
        boolean canAnswer = viewer != null && canAnswer(viewer, product);
        return PageResponse.from(questionRepository.findByProductId(productId, pageable)
                .map(q -> QuestionResponse.from(q, viewer, canAnswer)));
    }

    @Transactional(readOnly = true)
    public PageResponse<ProductQuestion> mine(LoginMember member, int page) {
        return PageResponse.from(questionRepository.findByMemberId(member.getId(), pageable(page, NEWEST))
                .map(q -> ProductQuestion.from(q, member, false)));
    }

    /** 답변을 기다리는 문의는 오래된 것부터, 나머지는 최신 것부터 보여 줍니다. brandId가 null이면 모든 브랜드를 봅니다. */
    @Transactional(readOnly = true)
    public PageResponse<ProductQuestion> listAll(LoginMember viewer, Long brandId, Boolean answered, int page) {
        Sort sort = Boolean.FALSE.equals(answered) ? Sort.by("id") : NEWEST;
        return PageResponse.from(questionRepository.findAllByAnswered(answered, brandId, pageable(page, sort))
                .map(q -> ProductQuestion.from(q, viewer, true)));
    }

    public Long ask(Long memberId, Long productId, String content, boolean secret) {
        Product product = productRepository.findById(productId).filter(Product::isOnSale)
                .orElseThrow(QuestionService::productNotFound);
        return questionRepository.save(new Question(product, memberRepository.getReferenceById(memberId),
                content, secret)).getId();
    }

    /** 본인 문의에서만 찾으므로 남의 문의는 없는 것으로 봅니다. */
    public void delete(Long memberId, Long id) {
        questionRepository.delete(questionRepository.findForUpdate(id)
                .filter(q -> q.getMember().getId().equals(memberId))
                .orElseThrow(QuestionService::notFound));
    }

    /** 다른 브랜드 상품의 문의는 없는 것으로 봅니다. */
    @Transactional(readOnly = true)
    public void requireBrand(Long id, Long brandId) {
        if (!questionRepository.existsByIdAndProductBrandId(id, brandId)) {
            throw notFound();
        }
    }

    /** 이미 답한 문의면 답변을 고칩니다. */
    public void answer(Long id, String answer) {
        questionRepository.findForUpdate(id).orElseThrow(QuestionService::notFound).answer(answer);
    }

    private boolean canAnswer(LoginMember viewer, Product product) {
        return viewer.getRole() == Role.ADMIN || managedBrandReader.managedBrand(viewer.getId())
                .filter(brand -> brand.id().equals(product.getBrand().getId())).isPresent();
    }

    private static PageRequest pageable(int page, Sort sort) {
        if (page < 0) {
            throw ApiException.badRequest("페이지 정보가 올바르지 않습니다.");
        }
        return PageRequest.of(page, PAGE_SIZE, sort);
    }

    private static ApiException notFound() {
        return ApiException.notFound("문의를 찾을 수 없습니다.");
    }

    private static ApiException productNotFound() {
        return ApiException.notFound("상품을 찾을 수 없습니다.");
    }
}
