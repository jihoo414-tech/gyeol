package com.gyeol.shop.review;

import com.gyeol.shop.member.LoginMember;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class ReviewController {

    private final ReviewService reviewService;

    public record WriteRequest(
            @NotNull(message = "상품을 선택해 주세요.") Long productId,
            @Min(value = 1, message = "별점을 선택해 주세요.")
            @Max(value = 5, message = "별점은 5점까지 줄 수 있습니다.") int rating,
            @NotBlank(message = "리뷰 내용을 입력해 주세요.")
            @Size(max = 1000, message = "리뷰는 1000자 이하로 입력해 주세요.") String content) {
    }

    public record EditRequest(
            @Min(value = 1, message = "별점을 선택해 주세요.")
            @Max(value = 5, message = "별점은 5점까지 줄 수 있습니다.") int rating,
            @NotBlank(message = "리뷰 내용을 입력해 주세요.")
            @Size(max = 1000, message = "리뷰는 1000자 이하로 입력해 주세요.") String content) {
    }

    public record ReviewCreated(Long id) {
    }

    public record ImageAdded(String imageId) {
    }

    /** 로그인하지 않아도 볼 수 있습니다. */
    @GetMapping("/products/{productId}/reviews")
    public ReviewService.ProductReviews list(@PathVariable Long productId,
                                             @RequestParam(defaultValue = "NEWEST") ReviewSort sort,
                                             @RequestParam(defaultValue = "0") int page) {
        return reviewService.list(productId, sort, page);
    }

    @GetMapping("/reviews/mine")
    public ReviewService.MyReview mine(@AuthenticationPrincipal LoginMember member, @RequestParam Long productId) {
        return reviewService.mine(member.getId(), productId);
    }

    @PostMapping("/reviews")
    @ResponseStatus(HttpStatus.CREATED)
    public ReviewCreated write(@AuthenticationPrincipal LoginMember member, @Valid @RequestBody WriteRequest request) {
        return new ReviewCreated(reviewService.write(member.getId(), request.productId(),
                request.rating(), request.content()));
    }

    @PutMapping("/reviews/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void edit(@AuthenticationPrincipal LoginMember member, @PathVariable Long id,
                     @Valid @RequestBody EditRequest request) {
        reviewService.edit(member.getId(), id, request.rating(), request.content());
    }

    @DeleteMapping("/reviews/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal LoginMember member, @PathVariable Long id) {
        reviewService.delete(member.getId(), id);
    }

    @PostMapping("/reviews/{id}/images")
    @ResponseStatus(HttpStatus.CREATED)
    public ImageAdded addImage(@AuthenticationPrincipal LoginMember member, @PathVariable Long id,
                               @RequestParam MultipartFile file) {
        return new ImageAdded(reviewService.addImage(member.getId(), id, file));
    }

    @DeleteMapping("/reviews/{id}/images/{imageId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeImage(@AuthenticationPrincipal LoginMember member, @PathVariable Long id,
                            @PathVariable String imageId) {
        reviewService.removeImage(member.getId(), id, imageId);
    }
}
