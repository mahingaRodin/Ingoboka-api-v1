package com.ingoboka_api.v1.common.config;

import com.ingoboka_api.v1.common.exception.BusinessException;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

@Component
public class DemoMode {
    private final boolean enabled;

    public DemoMode(Environment env) {
        String mode = env.getProperty("ingoboka.app.mode", "production");
        enabled = "demo".equals(mode) || "development".equals(mode);
        boolean production = env.matchesProfiles("prod", "production");
        if (enabled && production) {
            throw new IllegalStateException("Demo mode conflicts with production profile");
        }
        if (!enabled && (env.getProperty("ingoboka.seed.demo.enabled", Boolean.class, false)
                || env.getProperty("ingoboka.enrollment.sandbox-auto-approve", Boolean.class, false)
                || "log".equalsIgnoreCase(env.getProperty("ingoboka.security.otp.delivery-channel", "").trim()))) {
            throw new IllegalStateException("Sandbox flags require explicit demo or development mode");
        }
        if (enabled && (env.getProperty("ingoboka.sms.africastalking.enabled", Boolean.class, false)
                || env.getProperty("ingoboka.sms.mtn-bulk.enabled", Boolean.class, false))) {
            throw new IllegalStateException("Disable external SMS for demonstration");
        }
    }

    public boolean enabled() { return enabled; }

    public void requireDemo() {
        if (!enabled) throw new BusinessException("Simulation is disabled");
    }
}
