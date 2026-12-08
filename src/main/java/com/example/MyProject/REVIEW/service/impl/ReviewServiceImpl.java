package com.example.MyProject.REVIEW.service.impl;

import com.example.MyProject.AUTH.entity.Account;
import com.example.MyProject.ORDER.entity.Orders;
import com.example.MyProject.ORDER.service.OrdersService;
import com.example.MyProject.PRODUCT.entity.Products;
import com.example.MyProject.PRODUCT.service.CatalogReadCache;
import com.example.MyProject.PRODUCT.service.ProductService;
import com.example.MyProject.REVIEW.dto.review.CreateReviewRequest;
import com.example.MyProject.REVIEW.dto.review.ReviewResponse;
import com.example.MyProject.REVIEW.entity.Review;
import com.example.MyProject.REVIEW.mapper.ReviewMapper;
import com.example.MyProject.REVIEW.repository.ReviewRepository;
import com.example.MyProject.REVIEW.service.ReviewModerationGuard;
import com.example.MyProject.REVIEW.service.ReviewService;
import com.example.MyProject.common.SecurityUtils;
import com.example.MyProject.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ReviewServiceImpl implements ReviewService {

    private final ReviewRepository reviewRepository;
    private final OrdersService ordersService;
    private final ProductService productService;
    private final ReviewMapper reviewMapper;
    private final ReviewModerationGuard reviewModerationGuard;
    @Autowired(required = false)
    private CatalogReadCache catalogReadCache;

    @Transactional
    @Override
    public void createReview(CreateReviewRequest request) {
        String cleanComment = reviewModerationGuard.validateAndSanitize(request.comment());

        Account account = SecurityUtils.requireCurrentAccount();

        Orders order = ordersService.requireOwnedOrderWithDetails(request.orderId(), account.getId());

        if (!"PAID".equals(order.getStatus()) && !"COMPLETED".equals(order.getStatus())) {
            throw new BusinessException("Chỉ được đánh giá sản phẩm sau khi đơn hàng đã thanh toán thành công");
        }

        boolean productInOrder = order.getOrderItems() != null && order.getOrderItems().stream()
                .anyMatch(item -> item.getProducts() != null && item.getProducts().getId().equals(request.productId()));
        if (!productInOrder) {
            throw new BusinessException("Sản phẩm không nằm trong đơn hàng này");
        }

        Products product = productService.requireProductById(request.productId());

        if (reviewRepository.existsByOrderIdAndProductId(request.orderId(), request.productId())) {
            throw new BusinessException("Sản phẩm trong đơn hàng này đã được đánh giá trước đó");
        }

        Review review = reviewMapper.toEntity(request);
        review.setComment(cleanComment);
        review.setOrder(order);
        review.setProduct(product);

        reviewRepository.save(review);
        evictCatalogCache();
    }

    @Transactional(readOnly = true)
    @Override
    public Page<ReviewResponse> getReviewsByProductId(Long productId, Pageable pageable) {
        return reviewRepository.findByProductId(productId, pageable).map(reviewMapper::toResponse);
    }

    @Transactional(readOnly = true)
    @Override
    public Page<ReviewResponse> getAdminReviews(Long productId, Integer rating, Integer maxRating, String keyword, Pageable pageable) {
        long safeProductId = (productId != null && productId > 0) ? productId : -1L;
        int safeRating = (rating != null && rating >= 1 && rating <= 5) ? rating : -1;
        int safeMaxRating = (maxRating != null && maxRating >= 1 && maxRating <= 5) ? maxRating : -1;
        String kwPattern = (keyword != null && !keyword.isBlank())
                ? "%" + keyword.trim().toLowerCase() + "%"
                : "";
        return reviewRepository.filterAdminReviews(safeProductId, safeRating, safeMaxRating, kwPattern, pageable)
                .map(reviewMapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isReviewed(Long orderId, Long productId) {
        Account account = SecurityUtils.requireCurrentAccount();
        ordersService.requireOwnedOrderWithDetails(orderId, account.getId());
        return reviewRepository.existsByOrderIdAndProductId(orderId, productId);
    }

    @Override
    @Transactional
    public void deleteMyReview(Long reviewId) {
        if (reviewId == null) {
            throw new BusinessException("Mã đánh giá không hợp lệ");
        }
        Account current = SecurityUtils.requireCurrentAccount();
        Review review = reviewRepository.findWithDetailsById(reviewId)
                .orElseThrow(() -> new BusinessException("Đánh giá không tồn tại hoặc đã bị xóa"));

        Long ownerId = (review.getOrder() != null
                && review.getOrder().getUseraddresses() != null
                && review.getOrder().getUseraddresses().getAccount() != null)
                ? review.getOrder().getUseraddresses().getAccount().getId()
                : null;

        if (ownerId == null || !ownerId.equals(current.getId())) {
            throw new BusinessException("Bạn chỉ có thể xóa đánh giá của chính mình");
        }
        reviewRepository.delete(review);
        evictCatalogCache();
    }

    @Override
    @Transactional
    public void deleteReviewByAdmin(Long reviewId) {
        if (reviewId == null || !reviewRepository.existsById(reviewId)) {
            throw new BusinessException("Đánh giá không tồn tại hoặc đã bị xóa");
        }
        reviewRepository.deleteById(reviewId);
        evictCatalogCache();
    }

    private void evictCatalogCache() {
        if (catalogReadCache != null) {
            catalogReadCache.evictAll();
        }
    }
}
