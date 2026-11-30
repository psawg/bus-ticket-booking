package com.sgu.busticket.graphql;

import com.sgu.busticket.entity.Promotion;
import com.sgu.busticket.security.CurrentUser;
import com.sgu.busticket.service.PromotionService;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;

import java.math.BigDecimal;
import java.util.List;

@Controller
public class PromotionGraphQlController {

    public record PromotionInput(Long id, String code, String name, String description,
                                 String discountType, Double discountValue, Double minOrderAmount,
                                 Double maxDiscountAmount, String startsAt, String endsAt,
                                 Integer usageLimit, Boolean active) {
        PromotionService.PromotionRequest toRequest() {
            return new PromotionService.PromotionRequest(id, code, name, description, discountType,
                    decimal(discountValue), decimal(minOrderAmount), decimal(maxDiscountAmount),
                    startsAt, endsAt, usageLimit, active);
        }

        private static BigDecimal decimal(Double value) {
            return value == null ? null : BigDecimal.valueOf(value);
        }
    }

    private final PromotionService promotionService;
    private final CurrentUser currentUser;

    public PromotionGraphQlController(PromotionService promotionService, CurrentUser currentUser) {
        this.promotionService = promotionService;
        this.currentUser = currentUser;
    }

    @QueryMapping
    public List<Promotion> promotions() {
        currentUser.requireRole("ADMIN");
        return promotionService.findAll();
    }

    @MutationMapping
    public Promotion savePromotion(@Argument PromotionInput input) {
        currentUser.requireRole("ADMIN");
        return promotionService.save(input.toRequest());
    }

    @MutationMapping
    public boolean deletePromotion(@Argument Long id) {
        currentUser.requireRole("ADMIN");
        return promotionService.delete(id);
    }
}
