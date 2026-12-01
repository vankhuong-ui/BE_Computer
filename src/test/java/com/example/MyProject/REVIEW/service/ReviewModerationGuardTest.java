package com.example.MyProject.REVIEW.service;

import com.example.MyProject.common.exception.BusinessException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ReviewModerationGuardTest {

    private final ReviewModerationGuard guard = new ReviewModerationGuard();

    @Test
    void allowsPolitePositiveAndConstructiveLowStarReviewsWithoutFalsePositives() {
        // Contains tricky Vietnamese words: "lớn", "chế độ ngủ", "ngôn ngữ", "các cổng", "đeo êm", "buổi sáng", "hàng dùng"
        assertThat(guard.validateAndSanitize(
                "Màn hình lớn 15.6 inch rất nét, chế độ ngủ hoạt động mượt, hỗ trợ đa ngôn ngữ tiếng Việt tốt."
        )).contains("Màn hình lớn");

        assertThat(guard.validateAndSanitize(
                "Các cổng USB kết nối ổn, tai nghe tặng kèm đeo êm, giao hàng buổi sáng rất đúng hẹn, hàng dùng bền."
        )).contains("Các cổng USB");

        // Polite 2-star constructive criticism must be allowed
        assertThat(guard.validateAndSanitize(
                "Máy thiết kế đẹp nhưng khi render video nặng quạt hơi ồn và pin tụt nhanh hơn kỳ vọng."
        )).contains("quạt hơi ồn");
    }

    @Test
    void blocksVietnameseAndEnglishProfanityAndPersonalInsults() {
        assertThatThrownBy(() -> guard.validateAndSanitize("Nhân viên tư vấn ngu quá, thái độ mất dạy"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("không phù hợp");

        assertThatThrownBy(() -> guard.validateAndSanitize("Máy như cái lồn, phí tiền"))
                .isInstanceOf(BusinessException.class);

        assertThatThrownBy(() -> guard.validateAndSanitize("Shop lam an ngu vl, hang rac ruoi"))
                .isInstanceOf(BusinessException.class);

        assertThat(guard.validateAndSanitize("Bán hàng lừa đảo khách hàng"))
                .contains("lừa đảo");
        assertThat(guard.validateAndSanitize("Sản phẩm được quảng cáo là hàng mới nhưng máy tôi nhận là hàng dựng."))
                .contains("hàng dựng");

        assertThatThrownBy(() -> guard.validateAndSanitize("What the fuck terrible bullshit"))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void blocksObfuscatedPunctuationSpacedAndLeetspeakProfanity() {
        assertThatThrownBy(() -> guard.validateAndSanitize("Shop tư vấn n.g.u thật sự"))
                .isInstanceOf(BusinessException.class);

        assertThatThrownBy(() -> guard.validateAndSanitize("Đồ d*k*m làm ăn chán"))
                .isInstanceOf(BusinessException.class);

        assertThatThrownBy(() -> guard.validateAndSanitize("Thái độ n g u không chịu được"))
                .isInstanceOf(BusinessException.class);

        assertThatThrownBy(() -> guard.validateAndSanitize("Nhân viên nguuuuuu quá"))
                .isInstanceOf(BusinessException.class);

        assertThatThrownBy(() -> guard.validateAndSanitize("Chán v@i l0n luôn"))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void blocksExternalSpamLinksButAllowsRetailerComparisons() {
        assertThatThrownBy(() -> guard.validateAndSanitize("Mua giá rẻ hơn tại https://example.com/km"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("đường dẫn liên kết");

        assertThat(guard.validateAndSanitize("Qua cellphones mua rẻ hơn nhiều anh em ơi"))
                .contains("cellphones");

        assertThat(guard.validateAndSanitize("Ở GearVN giá thấp hơn nhưng trải nghiệm tại HK COMPUTER tốt."))
                .contains("GearVN");
        assertThat(guard.validateAndSanitize("Ở Shopee.vn giá thấp hơn nhưng dịch vụ tại cửa hàng tốt."))
                .contains("Shopee.vn");
    }

    @Test
    void blocksBlankOrMeaninglessRepeatedCharacterComments() {
        assertThatThrownBy(() -> guard.validateAndSanitize("   "))
                .isInstanceOf(BusinessException.class);

        assertThatThrownBy(() -> guard.validateAndSanitize("aaaaaaaaaa"))
                .isInstanceOf(BusinessException.class);
    }
}
