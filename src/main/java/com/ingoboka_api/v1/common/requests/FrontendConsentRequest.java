package com.ingoboka_api.v1.common.requests;

import lombok.Data;

@Data
public class FrontendConsentRequest {

    private boolean privacyAccepted;
    private boolean demoAcknowledged;
    private String language;
    private boolean dataProcessing;
    private boolean marketing;
    private boolean termsAccepted;
}
