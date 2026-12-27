package com.ingoboka_api.v1.common.requests;

import com.ingoboka_api.v1.common.exception.BusinessException;

public record ApplicationConsent(boolean productTerms, boolean sharing, boolean demoAcknowledged, String language) {
    public static void require(ApplicationConsent evidence, boolean demo) {
        if (evidence == null || !evidence.productTerms || !evidence.sharing
                || (demo && !evidence.demoAcknowledged)
                || !("rw".equals(evidence.language) || "en".equals(evidence.language))) {
            throw new BusinessException("Confirm product terms, data sharing and applicable demo limitations");
        }
    }
}
