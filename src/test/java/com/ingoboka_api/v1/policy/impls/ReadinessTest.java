package com.ingoboka_api.v1.policy.impls;

import com.ingoboka_api.v1.common.config.DemoMode;
import com.ingoboka_api.v1.common.enums.PolicyStatus;
import com.ingoboka_api.v1.common.exception.BusinessException;
import com.ingoboka_api.v1.common.requests.ApplicationConsent;
import com.ingoboka_api.v1.policy.models.Policy;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import static org.junit.jupiter.api.Assertions.*;

class ReadinessTest {
    @Test void productionRejectsSimulation() {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("prod");
        assertThrows(BusinessException.class, () -> new DemoMode(env).requireDemo());
        for (String property : new String[]{"ingoboka.seed.demo.enabled","ingoboka.enrollment.sandbox-auto-approve",
                "ingoboka.security.otp.delivery-channel", "ingoboka.app.mode"}) {
            MockEnvironment invalid = new MockEnvironment();
            invalid.setActiveProfiles("prod");
            invalid.setProperty(property, property.endsWith("channel") ? "log" : property.endsWith("mode") ? "demo" : "true");
            assertThrows(IllegalStateException.class, () -> new DemoMode(invalid));
        }
    }

    @Test void productionRejectsBothUssdDemoRoutesEvenWithGatewayKey() {
        var gateway = new com.ingoboka_api.v1.ussd.controllers.UssdGatewayController(
                new DemoMode(new MockEnvironment()), null);
        org.springframework.test.util.ReflectionTestUtils.setField(gateway, "ussdEnabled", true);
        org.springframework.test.util.ReflectionTestUtils.setField(gateway, "gatewayApiKey", "fixture");
        assertEquals("END USSD disabled", gateway.callback("id", "+250780000001", "*477#", "", "fixture"));
        assertThrows(BusinessException.class,
                () -> gateway.simulate("id", "+250780000001", "", "*477#", "fixture"));
    }

    @Test void demoRejectsLiveSms() {
        var env = new MockEnvironment().withProperty("ingoboka.app.mode", "demo");
        new DemoMode(env).requireDemo();
        env.setProperty("ingoboka.sms.africastalking.enabled", "true");
        assertThrows(IllegalStateException.class, () -> new DemoMode(env));
    }

    @Test void allAcknowledgementsRequired() {
        assertThrows(BusinessException.class, () -> ApplicationConsent.require(null, true));
        for (int i=0; i<7; i++) {
            var evidence = new ApplicationConsent((i&1)>0, (i&2)>0, (i&4)>0, "rw");
            assertThrows(BusinessException.class, () -> ApplicationConsent.require(evidence, true));
        }
        ApplicationConsent.require(new ApplicationConsent(true,true,true,"rw"),true);
    }

    @Test void dateOverridesStaleActiveStatusOnly() {
        Policy p = new Policy();
        p.setEndDate(LocalDate.now().minusDays(2));
        p.setStatus(PolicyStatus.ACTIVE);
        assertEquals(PolicyStatus.EXPIRED, PolicyServiceImpl.effectiveStatus(p));
        p.setStatus(PolicyStatus.CANCELLED);
        assertEquals(PolicyStatus.CANCELLED, PolicyServiceImpl.effectiveStatus(p));
    }
}
