package com.sgu.busticket.service;

import com.sgu.busticket.entity.Promotion;
import com.sgu.busticket.repository.PromotionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;

@Service
public class PromotionService {

    public record PromotionRequest(Long id, String code, String name, String description,
                                   String discountType, BigDecimal discountValue, BigDecimal minOrderAmount,
                                   BigDecimal maxDiscountAmount, String startsAt, String endsAt,
                                   Integer usageLimit, Boolean active) {
    }

    public record DiscountQuote(String code, BigDecimal subtotal, BigDecimal discountAmount,
                                BigDecimal totalAmount, String message) {
    }

    private final PromotionRepository promotionRepository;
    private final Clock clock;

    public PromotionService(PromotionRepository promotionRepository, Clock clock) {
        this.promotionRepository = promotionRepository;
        this.clock = clock;
    }

    public List<Promotion> findAll() {
        return promotionRepository.findAllByOrderByCreatedAtDesc();
    }

    public DiscountQuote quote(String rawCode, BigDecimal rawSubtotal) {
        BigDecimal subtotal = money(rawSubtotal);
        if (rawCode == null || rawCode.isBlank()) {
            return new DiscountQuote(null, subtotal, zero(), subtotal, "");
        }

        String code = normalizeCode(rawCode);
        Promotion promotion = promotionRepository.findByCodeIgnoreCase(code)
                .orElseThrow(() -> new IllegalArgumentException("Mã khuyến mãi không tồn tại!"));
        validateAvailable(promotion, subtotal);

        BigDecimal discount;
        if ("FIXED".equalsIgnoreCase(promotion.getDiscountType())) {
            discount = money(promotion.getDiscountValue());
        } else if ("PERCENT".equalsIgnoreCase(promotion.getDiscountType())) {
            discount = subtotal.multiply(money(promotion.getDiscountValue()))
                    .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        } else {
            throw new IllegalArgumentException("Loại giảm giá không hợp lệ!");
        }
        if (promotion.getMaxDiscountAmount() != null) {
            discount = discount.min(money(promotion.getMaxDiscountAmount()));
        }
        discount = discount.max(zero()).min(subtotal);
        return new DiscountQuote(code, subtotal, discount, subtotal.subtract(discount),
                "Đã áp dụng mã " + code);
    }

    /**
     * Khóa/giữ suất mã khuyến mãi nguyên tử (atomic) ngay tại thời điểm tạo đơn giữ ghế hoặc bán vé tại quầy,
     * chống race condition vượt quá usageLimit và đảm bảo cổng thanh toán VNPay không bao giờ bị rollback sau khi trừ tiền.
     */
    @Transactional
    public DiscountQuote reserveCoupon(String rawCode, BigDecimal rawSubtotal) {
        DiscountQuote discountQuote = quote(rawCode, rawSubtotal);
        if (discountQuote.code() != null) {
            consume(discountQuote.code());
        }
        return discountQuote;
    }

    @Transactional
    public void consume(String rawCode) {
        if (rawCode == null || rawCode.isBlank()) return;
        LocalDateTime now = LocalDateTime.now(clock);
        if (promotionRepository.incrementUsage(normalizeCode(rawCode), now) == 0) {
            throw new IllegalStateException("Mã khuyến mãi đã hết lượt sử dụng hoặc đã bị tắt!");
        }
    }

    @Transactional
    public void releaseCoupon(String rawCode) {
        if (rawCode == null || rawCode.isBlank()) return;
        promotionRepository.decrementUsage(normalizeCode(rawCode));
    }

    @Transactional
    public Promotion save(PromotionRequest request) {
        if (request == null || request.code() == null || request.code().isBlank()
                || request.name() == null || request.name().isBlank()) {
            throw new IllegalArgumentException("Vui lòng nhập mã và tên chương trình khuyến mãi!");
        }
        String code = normalizeCode(request.code());
        if (code.length() > 30) throw new IllegalArgumentException("Mã khuyến mãi tối đa 30 ký tự!");
        Promotion promotion = request.id() == null
                ? new Promotion()
                : promotionRepository.findById(request.id()).orElseThrow(() -> new IllegalArgumentException("Không tìm thấy chương trình khuyến mãi!"));
        promotionRepository.findByCodeIgnoreCase(code).ifPresent(existing -> {
            if (!existing.getId().equals(promotion.getId())) {
                throw new IllegalArgumentException("Mã khuyến mãi đã tồn tại!");
            }
        });
        promotion.setCode(code);
        promotion.setName(request.name().trim());
        promotion.setDescription(clean(request.description()));
        String discountType = normalizeType(request.discountType());
        promotion.setDiscountType(discountType);
        promotion.setDiscountValue(nonNegative(request.discountValue(), "Giá trị giảm giá không hợp lệ!"));
        if ("PERCENT".equals(discountType) && promotion.getDiscountValue().compareTo(BigDecimal.valueOf(100)) > 0) {
            throw new IllegalArgumentException("Mức giảm phần trăm không được vượt quá 100%!");
        }
        promotion.setMinOrderAmount(nonNegative(request.minOrderAmount(), "Giá trị đơn tối thiểu không hợp lệ!"));
        promotion.setMaxDiscountAmount(request.maxDiscountAmount() == null ? null
                : nonNegative(request.maxDiscountAmount(), "Mức giảm tối đa không hợp lệ!"));
        promotion.setStartsAt(parseDate(request.startsAt()));
        promotion.setEndsAt(parseDate(request.endsAt()));
        if (promotion.getStartsAt() != null && promotion.getEndsAt() != null && promotion.getEndsAt().isBefore(promotion.getStartsAt())) {
            throw new IllegalArgumentException("Thời điểm kết thúc phải sau thời điểm bắt đầu!");
        }
        promotion.setUsageLimit(request.usageLimit() == null || request.usageLimit() < 0 ? null : request.usageLimit());
        promotion.setActive(request.active() == null || request.active());
        return promotionRepository.save(promotion);
    }

    @Transactional
    public boolean delete(Long id) {
        if (!promotionRepository.existsById(id)) return false;
        promotionRepository.deleteById(id);
        return true;
    }

    private void validateAvailable(Promotion promotion, BigDecimal subtotal) {
        LocalDateTime now = LocalDateTime.now(clock);
        if (!promotion.isActive()) throw new IllegalArgumentException("Mã khuyến mãi hiện không hoạt động!");
        if (promotion.getStartsAt() != null && now.isBefore(promotion.getStartsAt())) {
            throw new IllegalArgumentException("Mã khuyến mãi chưa bắt đầu!");
        }
        if (promotion.getEndsAt() != null && now.isAfter(promotion.getEndsAt())) {
            throw new IllegalArgumentException("Mã khuyến mãi đã hết hạn!");
        }
        int usedCount = promotion.getUsedCount() == null ? 0 : promotion.getUsedCount();
        if (promotion.getUsageLimit() != null && usedCount >= promotion.getUsageLimit()) {
            throw new IllegalArgumentException("Mã khuyến mãi đã hết lượt sử dụng!");
        }
        if (subtotal.compareTo(money(promotion.getMinOrderAmount())) < 0) {
            throw new IllegalArgumentException("Đơn hàng chưa đạt giá trị tối thiểu để dùng mã này!");
        }
    }

    private String normalizeCode(String code) {
        return code.trim().toUpperCase(Locale.ROOT);
    }

    private String normalizeType(String type) {
        String normalized = type == null ? "PERCENT" : type.trim().toUpperCase(Locale.ROOT);
        if (!"PERCENT".equals(normalized) && !"FIXED".equals(normalized)) {
            throw new IllegalArgumentException("Loại giảm giá chỉ có PERCENT hoặc FIXED!");
        }
        return normalized;
    }

    private LocalDateTime parseDate(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String normalized = value.trim().replace(' ', 'T');
        if (normalized.length() == 10) {
            normalized = normalized + "T00:00";
        }
        return LocalDateTime.parse(normalized);
    }

    private BigDecimal nonNegative(BigDecimal value, String message) {
        BigDecimal result = money(value);
        if (result.compareTo(BigDecimal.ZERO) < 0) throw new IllegalArgumentException(message);
        return result;
    }

    private BigDecimal money(BigDecimal value) {
        return value == null ? zero() : value.setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal zero() {
        return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    }

    private String clean(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
