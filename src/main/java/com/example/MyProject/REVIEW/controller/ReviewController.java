package com.example.MyProject.REVIEW.controller;

import com.example.MyProject.common.ApiResponse;
import com.example.MyProject.common.BaseController;
import com.example.MyProject.REVIEW.dto.review.CreateReviewRequest;
import com.example.MyProject.REVIEW.dto.review.ReviewResponse;
import com.example.MyProject.REVIEW.service.ReviewService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/reviews")
public class ReviewController extends BaseController {

    private final ReviewService reviewService;

    // 1. Tạo đánh giá (Cần Token User - Bắt buộc truyền productId và orderId để kiểm tra)
    @PostMapping
    @PreAuthorize("hasAnyAuthority('USER', 'ROLE_USER')")
    public ApiResponse<ReviewResponse> createReview(@Valid @RequestBody CreateReviewRequest request) {
        reviewService.createReview(request);
        return successResponse("Đánh giá sản phẩm thành công!");
    }

    // 2. Đọc bình luận theo Product ID (Public - Cho mọi người xem)
    @GetMapping("/product/{product_id}")
    public ApiResponse<Page<ReviewResponse>> getReviewsByProduct(
            @PathVariable("product_id") Long productId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {
        PageRequest pageable = PageRequest.of(page, size, Sort.by("createdAt").descending());
        return successDataResponse("Lấy danh sách đánh giá thành công!", reviewService.getReviewsByProductId(productId, pageable));
    }
    @GetMapping("/check")
    @PreAuthorize("hasAnyAuthority('USER', 'ROLE_USER')")
    public ApiResponse<Boolean> checkReviewed(
            @RequestParam Long orderId,
            @RequestParam Long productId
    ) {
        boolean reviewed = reviewService.isReviewed(orderId, productId);
        return successDataResponse("Check review status", reviewed);
    }

    // 3. Người dùng tự xóa đánh giá của chính họ
    @DeleteMapping("/{id}")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<String> deleteMyReview(@PathVariable("id") Long id) {
        reviewService.deleteMyReview(id);
        return successResponse("Đã xóa đánh giá của bạn!");
    }

    // 4. Quản trị viên tra cứu, lọc danh sách đánh giá theo sản phẩm / số sao / từ khóa
    @GetMapping("/admin")
    @PreAuthorize("hasAnyAuthority('ADMIN', 'ROLE_ADMIN')")
    public ApiResponse<Page<ReviewResponse>> getAdminReviews(
            @RequestParam(required = false) Long productId,
            @RequestParam(required = false) Integer rating,
            @RequestParam(required = false) Integer maxRating,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "15") int size
    ) {
        int safePage = Math.max(0, page);
        int safeSize = Math.max(1, Math.min(size, 50));
        PageRequest pageable = PageRequest.of(safePage, safeSize, Sort.by("createdAt").descending());
        return successDataResponse(
                "Lấy danh sách quản trị đánh giá thành công!",
                reviewService.getAdminReviews(productId, rating, maxRating, keyword, pageable)
        );
    }

    // 5. Quản trị viên xóa đánh giá vi phạm
    @DeleteMapping("/admin/{id}")
    @PreAuthorize("hasAnyAuthority('ADMIN', 'ROLE_ADMIN')")
    public ApiResponse<String> deleteReviewByAdmin(@PathVariable("id") Long id) {
        reviewService.deleteReviewByAdmin(id);
        return successResponse("Đã xóa đánh giá thành công!");
    }
}
