package com.example.MyProject.REVIEW.service;

import com.example.MyProject.common.exception.BusinessException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 2-layer review & comment moderation guard:
 * - Layer 1 (deterministic, zero-latency): Vietnamese/English profanity, personal insults,
 *   punctuation/leetspeak obfuscation, spam links, and competitor promotion detection
 *   while preserving polite 1-2 star constructive product feedback.
 * - Layer 2 (optional AI classification via Groq when review.moderation.ai-enabled=true):
 *   catches subtle personal attacks with safe fail-open behavior.
 */
@Slf4j
@Component
public class ReviewModerationGuard {

    public static final int MAX_COMMENT_LENGTH = 1000;

    public static final String PROFANITY_REJECT_MESSAGE =
            "Nội dung đánh giá chứa ngôn từ không phù hợp hoặc mang tính xúc phạm. "
                    + "Vui lòng sử dụng ngôn từ văn minh, lịch sự khi góp ý sản phẩm.";

    public static final String SPAM_LINK_REJECT_MESSAGE =
            "Nội dung đánh giá không được chứa đường dẫn liên kết bên ngoài hoặc tin nhắn rác.";

    public static final String COMPETITOR_REJECT_MESSAGE =
            "Nội dung đánh giá không được chứa nội dung quảng cáo hoặc nhắc đến đơn vị bán lẻ khác.";

    public static final String MEANINGLESS_REJECT_MESSAGE =
            "Nội dung nhận xét quá ngắn hoặc không có ý nghĩa. Vui lòng chia sẻ trải nghiệm thực tế của bạn.";

    private static final Pattern COMBINING_MARKS = Pattern.compile("\\p{M}+");
    private static final Pattern REPEATED_CHARS = Pattern.compile("(.)\\1{2,}", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Pattern PUNCT_BETWEEN_CHARS = Pattern.compile("(?<=\\p{L})[._*\\-~+|/\\\\^]+(?=\\p{L})", Pattern.UNICODE_CHARACTER_CLASS);
    private static final Pattern SPACED_SINGLE_LETTERS = Pattern.compile("(?<!\\p{L})(\\p{L})(?:\\s+(\\p{L})){2,}(?!\\p{L})", Pattern.UNICODE_CHARACTER_CLASS);
    private static final Pattern EXTERNAL_LINK_PATTERN = Pattern.compile(
            "(?i)(https?://|www\\.|zalo\\.me/|t\\.me/|bit\\.ly/|tinyurl\\.com/|shopee\\.vn|lazada\\.vn|tiki\\.vn)"
    );
    private static final Pattern ALNUM_CHAR = Pattern.compile("[\\p{L}\\p{N}]", Pattern.UNICODE_CHARACTER_CLASS);

    /**
     * Accent-sensitive banned words/phrases (matched on NFC lowercase with punctuation converted to spaces).
     * Words like "lồn", "ngu", "cút", "đụ" are checked WITH tone marks so legitimate computer terms
     * like "màn hình lớn", "chế độ ngủ", "ngôn ngữ" are NEVER falsely flagged.
     */
    private static final List<String> ACCENTED_BANNED_PHRASES = List.of(
            "lồn", "cặc", "buồi", "địt", "đụ", "đéo", "đĩ",
            "ngu", "đồ ngu", "thằng ngu", "bọn ngu", "lũ ngu", "con ngu",
            "cút", "xéo", "chó đẻ", "óc chó", "con chó", "đồ chó", "thằng chó", "lũ chó",
            "khốn nạn", "mất dạy", "vô học", "rác rưởi", "shop rác", "hàng rác", "đồ rác",
            "bẩn thỉu", "đê tiện", "vô liêm sỉ",
            "lừa đảo", "treo đầu dê", "ăn cướp", "hàng giả", "hàng nhái", "hàng dựng", "hàng lởm"
    );

    /**
     * Unambiguous accent-free standalone tokens (slang, abbreviations, English profanity).
     * Excludes tokens like "cac" ("các"), "deo" ("đeo"), "buoi" ("buổi"), "dit" ("đít")
     * which are handled accurately via ACCENTED_BANNED_PHRASES and multi-word phrases below.
     */
    private static final List<String> ACCENT_FREE_BANNED_TOKENS = List.of(
            "dm", "dkm", "dmm", "dcm", "dcmn", "djt",
            "vcl", "vl", "vkl", "cl", "cc", "clgt", "ccc", "cmn", "cmnr", "vler", "vlon",
            "wtf", "stfu", "fuck", "fucking", "fucker", "fvck", "fck", "bitch", "asshole",
            "shit", "bullshit", "bastard", "dick", "pussy", "cunt", "scam", "scammer"
    );

    /**
     * Unambiguous accent-free multi-word phrases (zero collision with normal Vietnamese tech phrases).
     */
    private static final List<String> ACCENT_FREE_BANNED_PHRASES = List.of(
            "dit me", "dit con me", "du ma", "du me", "deo hieu", "deo ra gi",
            "oc cho", "cho de", "thang cho", "lu cho",
            "thang ngu", "bon ngu", "lu ngu",
            "shop ngu", "nhan vien ngu", "ky thuat ngu", "lam an ngu", "tu van ngu", "phuc vu ngu",
            "ngu qua", "ngu lam", "ngu ngoc", "ngu dot", "ngu si", "ngu xu", "ngu hoc", "cuc ngu", "sieu ngu", "ngu nhu",
            "khon nan", "mat day", "vo hoc", "vo van hoa", "rac ruoi", "shop rac", "hang rac", "cua hang rac",
            "lua dao", "shop lua", "cua hang lua", "an cuop", "treo dau de", "hang gia", "hang nhai",
            "dau buoi", "vai lon", "vai cac", "vai ca lon",
            "nhu lon", "nhu buoi", "nhu cc", "nhu cl", "nhu cut", "an cut", "cut ngay", "bien di"
    );

    private final List<String> blockedCompetitors;
    private final RestClient restClient;
    private final boolean aiEnabled;
    private final String groqApiKey;
    private final String groqApiUrl;
    private final String groqModel;

    @Autowired
    public ReviewModerationGuard(
            @Value("${chatbot.blocked-competitors:" + ChatbotGuardrail.DEFAULT_BLOCKED_COMPETITORS + "}")
            String blockedCompetitorsCsv,
            @Value("${review.moderation.ai-enabled:false}") boolean aiEnabled,
            @Value("${groq.api.key:}") String groqApiKey,
            @Value("${groq.api.url:https://api.groq.com/openai/v1/chat/completions}") String groqApiUrl,
            @Value("${groq.model:qwen/qwen3.8-27b}") String groqModel,
            @Autowired(required = false) RestClient restClient
    ) {
        this.blockedCompetitors = Arrays.stream(
                        (blockedCompetitorsCsv == null || blockedCompetitorsCsv.isBlank()
                                ? ChatbotGuardrail.DEFAULT_BLOCKED_COMPETITORS
                                : blockedCompetitorsCsv).split(","))
                .map(ChatbotGuardrail::normalize)
                .map(ChatbotGuardrail::toAlnumSpace)
                .filter(s -> !s.isBlank())
                .distinct()
                .toList();
        this.aiEnabled = aiEnabled;
        this.groqApiKey = groqApiKey;
        this.groqApiUrl = groqApiUrl;
        this.groqModel = groqModel;
        this.restClient = restClient;
    }

    public ReviewModerationGuard() {
        this(ChatbotGuardrail.DEFAULT_BLOCKED_COMPETITORS, false, "", "", "", null);
    }

    /**
     * Validates a customer review comment and throws {@link BusinessException} if inappropriate.
     *
     * @return trimmed safe comment (or empty string if null/blank)
     */
    public String validateAndSanitize(String rawComment) {
        if (rawComment == null || rawComment.isBlank()) {
            throw new BusinessException(MEANINGLESS_REJECT_MESSAGE);
        }

        String trimmed = rawComment.trim();
        if (trimmed.length() > MAX_COMMENT_LENGTH) {
            throw new BusinessException("Nội dung đánh giá quá dài (tối đa " + MAX_COMMENT_LENGTH + " ký tự).");
        }

        Optional<String> violation = checkComment(trimmed);
        if (violation.isPresent()) {
            throw new BusinessException(violation.get());
        }

        return trimmed;
    }

    /**
     * Checks a review comment and returns an Optional rejection reason if blocked.
     */
    public Optional<String> checkComment(String rawComment) {
        if (rawComment == null || rawComment.isBlank()) {
            return Optional.of(MEANINGLESS_REJECT_MESSAGE);
        }

        String trimmed = rawComment.trim();
        if (trimmed.length() > MAX_COMMENT_LENGTH) {
            return Optional.of("Nội dung đánh giá quá dài (tối đa " + MAX_COMMENT_LENGTH + " ký tự).");
        }

        // 1. Block external URLs / phishing / redirect links
        if (EXTERNAL_LINK_PATTERN.matcher(trimmed).find()) {
            log.info("Review blocked: contains external link");
            return Optional.of(SPAM_LINK_REJECT_MESSAGE);
        }

        // 2. Check meaningful alphanumeric content (not just symbols or "aaaaaa")
        int alnumCount = countAlnum(trimmed);
        String collapsedSample = REPEATED_CHARS.matcher(trimmed).replaceAll("$1");
        if (alnumCount < 3 || countAlnum(collapsedSample) < 2) {
            return Optional.of(MEANINGLESS_REJECT_MESSAGE);
        }

        // 3. De-obfuscate punctuation/spaced letters & collapse repeated chars while keeping Vietnamese accents
        String deobfuscated = deobfuscatePreservingAccents(trimmed);

        // 3a. Accent-sensitive check (NFC lowercase)
        String accentedWords = toUnicodeWords(deobfuscated);
        if (containsAnyWordOrPhrase(accentedWords, ACCENTED_BANNED_PHRASES)) {
            log.info("Review blocked by accented profanity/insult filter");
            return Optional.of(PROFANITY_REJECT_MESSAGE);
        }

        // 3b. Accent-free + leetspeak check
        String accentFree = toAccentFreeAlnum(applyLeetspeak(deobfuscated));
        if (containsAnyWordOrPhrase(accentFree, ACCENT_FREE_BANNED_TOKENS)
                || containsAnyWordOrPhrase(accentFree, ACCENT_FREE_BANNED_PHRASES)) {
            log.info("Review blocked by accent-free/leetspeak profanity filter");
            return Optional.of(PROFANITY_REJECT_MESSAGE);
        }

        // Also check raw accent-free without leetspeak conversion (so numbers like "100%" or "i5 13400" stay untouched)
        String plainAccentFree = toAccentFreeAlnum(deobfuscated);
        if (containsAnyWordOrPhrase(plainAccentFree, ACCENT_FREE_BANNED_TOKENS)
                || containsAnyWordOrPhrase(plainAccentFree, ACCENT_FREE_BANNED_PHRASES)) {
            log.info("Review blocked by plain accent-free profanity filter");
            return Optional.of(PROFANITY_REJECT_MESSAGE);
        }

        // 4. Competitor store mention check
        if (containsAnyWordOrPhrase(plainAccentFree, blockedCompetitors)) {
            log.info("Review blocked: mentions competitor store");
            return Optional.of(COMPETITOR_REJECT_MESSAGE);
        }

        // 5. Optional Layer 2: AI contextual moderation (fail-open if disabled or unreachable)
        if (aiEnabled && restClient != null && groqApiKey != null && !groqApiKey.isBlank() && trimmed.length() >= 12) {
            if (isFlaggedByAiSafely(trimmed)) {
                log.info("Review blocked by Layer-2 AI moderation");
                return Optional.of(PROFANITY_REJECT_MESSAGE);
            }
        }

        return Optional.empty();
    }

    static String deobfuscatePreservingAccents(String input) {
        String s = Normalizer.normalize(input, Normalizer.Form.NFC).toLowerCase(Locale.ROOT);
        // Remove separators inserted inside words: n.g.u -> ngu, l*ồ*n -> lồn, đ_ị_t -> địt
        s = PUNCT_BETWEEN_CHARS.matcher(s).replaceAll("");
        // Collapse spaced single-letter sequences (3+ single letters): n g u -> ngu, d k m -> dkm
        Matcher m = SPACED_SINGLE_LETTERS.matcher(s);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            m.appendReplacement(sb, Matcher.quoteReplacement(m.group().replaceAll("\\s+", "")));
        }
        m.appendTail(sb);
        // Collapse 3+ repeated identical characters: nguuuu -> ngu, đmmmm -> đm
        return REPEATED_CHARS.matcher(sb.toString()).replaceAll("$1");
    }

    private static String applyLeetspeak(String text) {
        StringBuilder sb = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            boolean prevLetter = i > 0 && Character.isLetter(text.charAt(i - 1));
            boolean nextLetter = (i + 1 < text.length()) && Character.isLetter(text.charAt(i + 1));
            if (prevLetter || nextLetter) {
                c = switch (c) {
                    case '0' -> 'o';
                    case '1', '!' -> 'i';
                    case '3' -> 'e';
                    case '4', '@' -> 'a';
                    case '$' -> 's';
                    default -> c;
                };
            }
            sb.append(c);
        }
        return sb.toString();
    }

    private static String toUnicodeWords(String text) {
        return text.replaceAll("[^\\p{L}\\p{N}\\s]", " ")
                .replaceAll("\\s+", " ")
                .trim();
    }

    private static String toAccentFreeAlnum(String text) {
        String replaced = text.replace('đ', 'd').replace('Đ', 'D');
        String decomposed = Normalizer.normalize(replaced, Normalizer.Form.NFD);
        return COMBINING_MARKS.matcher(decomposed)
                .replaceAll("")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9\\s]", " ")
                .replaceAll("\\s+", " ")
                .trim();
    }

    private static boolean containsAnyWordOrPhrase(String normalizedSpaceText, List<String> targets) {
        if (normalizedSpaceText == null || normalizedSpaceText.isBlank()) {
            return false;
        }
        String padded = " " + normalizedSpaceText + " ";
        for (String t : targets) {
            if (t != null && !t.isBlank() && padded.contains(" " + t + " ")) {
                return true;
            }
        }
        return false;
    }

    private static int countAlnum(String text) {
        int count = 0;
        Matcher m = ALNUM_CHAR.matcher(text);
        while (m.find()) {
            count++;
        }
        return count;
    }

    private boolean isFlaggedByAiSafely(String comment) {
        try {
            Map<String, Object> body = Map.of(
                    "model", groqModel,
                    "temperature", 0.0,
                    "max_tokens", 10,
                    "messages", List.of(
                            Map.of(
                                    "role", "system",
                                    "content", "Bạn là bộ kiểm duyệt bình luận sản phẩm công nghệ. "
                                            + "Trả lời ĐÚNG 1 từ: ALLOW nếu là khen hoặc góp ý/chê chất lượng sản phẩm lịch sự; "
                                            + "BLOCK nếu chứa chửi thề, xúc phạm nhân phẩm, công kích cá nhân, vu khống lừa đảo hoặc spam."
                            ),
                            Map.of("role", "user", "content", comment)
                    )
            );

            Map<?, ?> response = restClient.post()
                    .uri(groqApiUrl)
                    .header("Authorization", "Bearer " + groqApiKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(Map.class);

            if (response != null && response.get("choices") instanceof List<?> choices && !choices.isEmpty()) {
                Object first = choices.get(0);
                if (first instanceof Map<?, ?> choiceMap && choiceMap.get("message") instanceof Map<?, ?> msgMap) {
                    Object content = msgMap.get("content");
                    if (content != null && content.toString().toUpperCase(Locale.ROOT).contains("BLOCK")) {
                        return true;
                    }
                }
            }
        } catch (Exception e) {
            log.debug("AI review moderation skipped (fail-open): {}", e.getMessage());
        }
        return false;
    }
}
