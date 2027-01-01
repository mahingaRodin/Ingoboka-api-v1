package com.ingoboka_api.v1.ussd.sandbox;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class SandboxCallbackTest {
    private static final String FORM = "sessionId=abc&phoneNumber=%2B250780000001&serviceCode=%2A384%2A36408%23&text=";

    @Test void acceptsProviderFormAndLanguage() {
        assertTrue(SandboxCallback.callback(FORM).startsWith("CON Ingoboka DEMO\n1. Serivise"));
        assertTrue(SandboxCallback.callback(FORM + "6%2A2").contains("Insurance services"));
        assertTrue(SandboxCallback.callback(FORM + "6*2*6*1").contains("Serivise"));
    }

    @Test void rejectsBadRequests() {
        for (var form : new String[]{FORM.replace("36408", "00000"), FORM.replace("abc", ""),
                FORM + "%zz", FORM + "&text=1", ""}) {
            assertTrue(SandboxCallback.callback(form).startsWith("END "));
        }
    }

    @Test void examplesNeverUseCallerInformation() {
        assertTrue(SandboxCallback.callback(FORM + "6*2*1*1*1").contains("No money moved"));
        assertTrue(SandboxCallback.callback(FORM + "6*2*3*9").contains("cancelled"));
        assertTrue(SandboxCallback.callback(FORM + "6*2*4*1").contains("No account created"));
        assertTrue(SandboxCallback.callback(FORM + "6*2*5").startsWith("END Help"));
        assertTrue(SandboxCallback.callback(FORM + "6*2*4*0").contains("Insurance services"));
        var wallet = SandboxCallback.callback(FORM + "2");
        assertEquals(wallet, SandboxCallback.callback(FORM.replace("000001","000002")+"2"));
        assertFalse(wallet.contains("780000001"));
        assertTrue(SandboxCallback.menu("7*0").contains("Serivise"));
    }
}
