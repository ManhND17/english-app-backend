package com.example.english_app.dto.request.billing;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GooglePlayVerifyRequest {

    /** Subscription product id in Play Console, e.g. pro_max. */
    @NotBlank(message = "productId is required")
    @Size(max = 100)
    private String productId;

    /** PurchaseDetails.verificationData.serverVerificationData from the in_app_purchase plugin. */
    @NotBlank(message = "purchaseToken is required")
    @Size(max = 500)
    private String purchaseToken;
}
