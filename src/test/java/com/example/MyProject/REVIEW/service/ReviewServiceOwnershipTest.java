package com.example.MyProject.REVIEW.service;

import com.example.MyProject.AUTH.entity.Account;
import com.example.MyProject.AUTH.entity.Useraddresses;
import com.example.MyProject.ORDER.entity.Orders;
import com.example.MyProject.ORDER.service.OrdersService;
import com.example.MyProject.PRODUCT.entity.Products;
import com.example.MyProject.PRODUCT.service.ProductService;
import com.example.MyProject.REVIEW.dto.review.ReviewResponse;
import com.example.MyProject.REVIEW.entity.Review;
import com.example.MyProject.REVIEW.mapper.ReviewMapper;
import com.example.MyProject.REVIEW.repository.ReviewRepository;
import com.example.MyProject.REVIEW.service.impl.ReviewServiceImpl;
import com.example.MyProject.common.exception.BusinessException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReviewServiceOwnershipTest {

    @Mock private ReviewRepository reviewRepository;
    @Mock private OrdersService ordersService;
    @Mock private ProductService productService;

    private final ReviewMapper reviewMapper = Mappers.getMapper(ReviewMapper.class);
    private ReviewServiceImpl reviewService;

    @BeforeEach
    void setUp() {
        reviewService = new ReviewServiceImpl(
                reviewRepository,
                ordersService,
                productService,
                reviewMapper,
                new ReviewModerationGuard()
        );
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void reviewMapperPopulatesSenderNameAccountIdAndMasksEmailFallback() {
        Review namedReview = buildReview(101L, 7L, "Nguyễn Văn Khương", "khuong@gmail.com", "Laptop Dell 7490");
        ReviewResponse res1 = reviewMapper.toResponse(namedReview);

        assertThat(res1.accountId()).isEqualTo(7L);
        assertThat(res1.reviewerName()).isEqualTo("Nguyễn Văn Khương");
        assertThat(res1.productName()).isEqualTo("Laptop Dell 7490");

        Review emailOnlyReview = buildReview(102L, 8L, "", "minhanh99@gmail.com", "Chuột Logitech G304");
        ReviewResponse res2 = reviewMapper.toResponse(emailOnlyReview);

        assertThat(res2.accountId()).isEqualTo(8L);
        assertThat(res2.reviewerName()).isEqualTo("minh***");
        assertThat(res2.reviewerName()).doesNotContain("@gmail.com");
    }

    @Test
    void deleteMyReviewAllowsAuthorAndBlocksOtherUsers() {
        Review review = buildReview(55L, 7L, "Nguyễn Văn Khương", "khuong@gmail.com", "Laptop Dell 7490");
        when(reviewRepository.findWithDetailsById(55L)).thenReturn(Optional.of(review));

        authenticateAs(99L, "other@gmail.com");
        assertThatThrownBy(() -> reviewService.deleteMyReview(55L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("chính mình");
        verify(reviewRepository, never()).delete(review);

        authenticateAs(7L, "khuong@gmail.com");
        reviewService.deleteMyReview(55L);
        verify(reviewRepository).delete(review);
    }

    @Test
    void getAdminReviewsForwardsNormalizedStarAndKeywordFilters() {
        Review review = buildReview(60L, 7L, "Trần Minh", "minh@gmail.com", "Asus Vivobook 15");
        PageRequest pageable = PageRequest.of(0, 15);
        when(reviewRepository.filterAdminReviews(5L, -1, 3, "%lag%", pageable))
                .thenReturn(new PageImpl<>(List.of(review), pageable, 1));

        var page = reviewService.getAdminReviews(5L, null, 3, "  Lag ", pageable);

        assertThat(page.getTotalElements()).isEqualTo(1);
        assertThat(page.getContent().get(0).reviewerName()).isEqualTo("Trần Minh");
    }

    private void authenticateAs(Long id, String email) {
        Account acc = new Account();
        acc.setId(id);
        acc.setGmail(email);
        acc.setAccountname("User " + id);
        acc.setRole("USER");
        acc.setEnabled(true);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(acc, null, acc.getAuthorities())
        );
    }

    private Review buildReview(Long reviewId, Long accountId, String accountName, String gmail, String productName) {
        Account acc = new Account();
        acc.setId(accountId);
        acc.setAccountname(accountName);
        acc.setGmail(gmail);
        acc.setRole("USER");
        acc.setEnabled(true);

        Useraddresses ua = new Useraddresses();
        ua.setAccount(acc);
        ua.setUsername(accountName);

        Orders order = new Orders();
        order.setId(900L);
        order.setUseraddresses(ua);
        order.setReceiverName(accountName);

        Products product = new Products();
        product.setId(5L);
        product.setNameProduct(productName);
        product.setImage("/api/media/p5.png");

        return Review.builder()
                .id(reviewId)
                .order(order)
                .product(product)
                .rating(4)
                .comment("Máy chạy êm, đóng gói kỹ.")
                .createdAt(LocalDateTime.now())
                .build();
    }
}
