package com.example.english_app.dto.response.billing;

import com.example.english_app.entity.enums.PlanName;
import lombok.Builder;
import lombok.Data;

import java.util.List;

@Data
@Builder
public class AppStoreProductsResponse {
    private String bundleId;
    /** Pass as appAccountToken (applicationUserName in in_app_purchase) when starting the purchase. */
    private String appAccountToken;
    private List<Product> products;

    @Data
    @Builder
    public static class Product {
        private Long planId;
        private PlanName plan;
        /** Load the price from the App Store with this id; never show a hard-coded price. */
        private String productId;
        private Integer durationDays;
        private String description;
    }
}
