package com.example.english_app.dto.response.billing;

import com.example.english_app.entity.enums.BillingStore;
import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.entity.enums.StoreEnvironment;
import com.example.english_app.entity.enums.StoreSubscriptionState;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Builder
public class StoreSubscriptionResponse {
    private PlanName plan;
    private BillingStore store;
    private String productId;
    /** ACTIVE, IN_GRACE_PERIOD and CANCELED (until expiresAt) grant the plan; PENDING waits for payment. */
    private StoreSubscriptionState state;
    /** True when the user has the plan right now; the app can rely on this instead of mapping states. */
    private boolean entitled;
    private LocalDateTime expiresAt;
    private boolean autoRenewing;
    private StoreEnvironment environment;
}
