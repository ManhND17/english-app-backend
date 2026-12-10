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
public class AppStoreVerifyRequest {

    @NotBlank(message = "productId is required")
    @Size(max = 100)
    private String productId;

    /** StoreKit 2 Transaction.jwsRepresentation (serverVerificationData in the in_app_purchase plugin). */
    @NotBlank(message = "signedTransaction is required")
    @Size(max = 20000)
    private String signedTransaction;
}
