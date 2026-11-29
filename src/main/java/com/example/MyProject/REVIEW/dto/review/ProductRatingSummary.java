package com.example.MyProject.REVIEW.dto.review;

public record ProductRatingSummary(
        Long productId,
        Double avgRating,
        long reviewCount
) {
}
