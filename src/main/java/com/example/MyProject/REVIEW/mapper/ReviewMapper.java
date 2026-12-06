package com.example.MyProject.REVIEW.mapper;

import com.example.MyProject.AUTH.entity.Account;
import com.example.MyProject.AUTH.entity.Useraddresses;
import com.example.MyProject.ORDER.entity.Orders;
import com.example.MyProject.PRODUCT.entity.Products;
import com.example.MyProject.REVIEW.dto.review.CreateReviewRequest;
import com.example.MyProject.REVIEW.dto.review.ReviewResponse;
import com.example.MyProject.REVIEW.entity.Review;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING)
public interface ReviewMapper {

    @Mapping(source = "order.id", target = "orderId")
    @Mapping(source = "product.id", target = "productId")
    @Mapping(target = "accountId", expression = "java(resolveAccountId(review))")
    @Mapping(target = "reviewerName", expression = "java(resolveReviewerName(review))")
    @Mapping(target = "productName", expression = "java(resolveProductName(review))")
    @Mapping(target = "productImage", expression = "java(resolveProductImage(review))")
    ReviewResponse toResponse(Review review);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "product", ignore = true)
    @Mapping(target = "order", ignore = true)
    Review toEntity(CreateReviewRequest request);

    default Long resolveAccountId(Review review) {
        if (review == null || review.getOrder() == null) return null;
        Useraddresses ua = review.getOrder().getUseraddresses();
        if (ua == null || ua.getAccount() == null) return null;
        return ua.getAccount().getId();
    }

    default String resolveReviewerName(Review review) {
        if (review == null) return "Khách hàng";
        Orders order = review.getOrder();
        Useraddresses ua = order != null ? order.getUseraddresses() : null;
        Account acc = ua != null ? ua.getAccount() : null;

        if (acc != null && acc.getAccountname() != null && !acc.getAccountname().isBlank()) {
            String accName = acc.getAccountname().trim();
            if (!accName.contains("@")) {
                return accName;
            }
        }
        if (order != null && order.getReceiverName() != null && !order.getReceiverName().isBlank()) {
            return order.getReceiverName().trim();
        }
        if (ua != null && ua.getUsername() != null && !ua.getUsername().isBlank()) {
            return ua.getUsername().trim();
        }
        if (acc != null && acc.getGmail() != null && !acc.getGmail().isBlank()) {
            return maskEmailPrefix(acc.getGmail().trim());
        }
        if (acc != null && acc.getAccountname() != null && !acc.getAccountname().isBlank()) {
            return maskEmailPrefix(acc.getAccountname().trim());
        }
        return "Khách hàng";
    }

    default String maskEmailPrefix(String rawEmail) {
        int atIdx = rawEmail.indexOf('@');
        String local = atIdx > 0 ? rawEmail.substring(0, atIdx) : rawEmail;
        if (local.length() <= 2) {
            return local + "***";
        }
        return local.substring(0, Math.min(4, local.length())) + "***";
    }

    default String resolveProductName(Review review) {
        Products p = review != null ? review.getProduct() : null;
        return p != null ? p.getNameProduct() : null;
    }

    default String resolveProductImage(Review review) {
        Products p = review != null ? review.getProduct() : null;
        return p != null ? p.getImage() : null;
    }
}
