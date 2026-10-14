package com.example.english_app.dto.response.billing;

import com.example.english_app.entity.enums.PlanName;
import lombok.Builder;
import lombok.Data;

import java.util.List;

@Data
@Builder
public class GooglePlayProductsResponse {
    private String packageName;
    /** Pass as obfuscatedAccountId (applicationUserName in in_app_purchase) when launching the purchase. */
    private String obfuscatedAccountId;
    private List<Product> products;

    @Data
    @Builder
    public static class Product {
        private Long planId;
        private PlanName plan;
        /** Load price and offers from Google Play with this id; never show a hard-coded price. */
        private String productId;
        private Integer durationDays;
        private String description;
    }
}
