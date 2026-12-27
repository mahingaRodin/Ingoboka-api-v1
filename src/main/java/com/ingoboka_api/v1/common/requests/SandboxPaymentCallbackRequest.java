package com.ingoboka_api.v1.common.requests;

import lombok.Data;

@Data
public class SandboxPaymentCallbackRequest {

    @jakarta.validation.constraints.NotBlank
    private String providerReference;
    private java.math.BigDecimal amount;
    private String currency;
    @jakarta.validation.constraints.Pattern(regexp="SUCCESS|FAILED|PENDING")
    @jakarta.validation.constraints.NotBlank
    private String status;
    private String idempotencyKey;
}
