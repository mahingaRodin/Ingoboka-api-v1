package com.ingoboka_api.v1.messaging.impls;

import com.ingoboka_api.v1.common.enums.NotificationChannel;
import com.ingoboka_api.v1.common.exception.BusinessException;
import com.ingoboka_api.v1.messaging.models.NotificationTemplate;
import com.ingoboka_api.v1.messaging.repositories.NotificationTemplateRepository;
import com.ingoboka_api.v1.messaging.services.NotificationTemplateService;
import com.ingoboka_api.v1.messaging.services.SmsDeliveryService;
import com.ingoboka_api.v1.messaging.services.UserNotificationService;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationTemplateServiceImpl implements NotificationTemplateService {
    private final com.ingoboka_api.v1.common.config.DemoMode demoMode;

    private final NotificationTemplateRepository notificationTemplateRepository;
    private final UserNotificationService userNotificationService;
    private final JavaMailSender mailSender;
    private final SmsDeliveryService smsDeliveryService;

    @Override
    public void sendTemplated(
            UUID userId,
            UUID organizationId,
            String templateCode,
            NotificationChannel channel,
            String recipientEmail,
            Map<String, String> variables) {
        NotificationTemplate template = notificationTemplateRepository
                .findByCodeAndActiveTrue(templateCode)
                .orElseThrow(() -> new BusinessException("Notification template not found: " + templateCode));

        String subject = render(template.getSubjectTemplate(), variables);
        String body = (demoMode.enabled() ? "[DEMO] " : "") + render(template.getBodyTemplate(), variables);

        userNotificationService.dispatch(userId, organizationId, channel, templateCode, subject, body);

        if (channel == NotificationChannel.EMAIL && recipientEmail != null && !recipientEmail.isBlank()) {
            try {
                SimpleMailMessage message = new SimpleMailMessage();
                message.setTo(recipientEmail);
                message.setSubject(subject);
                message.setText(body);
                if (!demoMode.enabled()) mailSender.send(message);
            } catch (Exception ex) {
                log.warn("Email delivery failed for {}", templateCode);
            }
        } else if (channel == NotificationChannel.SMS) {
            String phone = recipientEmail;
            if (phone != null && !phone.isBlank()) {
                if (!demoMode.enabled()) smsDeliveryService.send(phone, "Ingoboka: Please sign in to review an update.");
            } else {
                log.warn("SMS skipped for {} — no phone recipient", templateCode);
            }
        }
    }

    @Override
    public void notifyAllChannels(
            UUID userId,
            UUID organizationId,
            String templateCode,
            String email,
            String phone,
            Map<String, String> variables) {
        notifyAllChannels(userId, organizationId, templateCode, email, phone, variables, 0, null, null);
    }

    @Override
    public void notifyAllChannels(
            UUID userId,
            UUID organizationId,
            String templateCode,
            String email,
            String phone,
            Map<String, String> variables,
            int priority,
            String referenceType,
            UUID referenceId) {
        NotificationTemplate template = notificationTemplateRepository
                .findByCodeAndActiveTrue(templateCode)
                .orElse(null);
        if (template == null) {
            log.warn("Notification template not found: {}", templateCode);
            return;
        }

        String subject = render(template.getSubjectTemplate(), variables);
        String body = (demoMode.enabled() ? "[DEMO] " : "") + render(template.getBodyTemplate(), variables);

        userNotificationService.dispatch(
                userId,
                organizationId,
                NotificationChannel.IN_APP,
                templateCode,
                subject,
                body,
                priority,
                referenceType,
                referenceId);

        if (email != null && !email.isBlank()) {
            userNotificationService.dispatch(
                    userId, organizationId, NotificationChannel.EMAIL, templateCode, subject, body);
            try {
                SimpleMailMessage message = new SimpleMailMessage();
                message.setTo(email);
                message.setSubject(subject);
                message.setText(body);
                if (!demoMode.enabled()) mailSender.send(message);
            } catch (Exception ex) {
                log.warn("Email delivery failed for {}", templateCode);
            }
        }

        if (phone != null && !phone.isBlank()) {
            userNotificationService.dispatch(
                    userId, organizationId, NotificationChannel.SMS, templateCode, subject, body);
            try {
                if (!demoMode.enabled()) smsDeliveryService.send(phone, "Ingoboka: Please sign in to review an update.");
            } catch (Exception ex) {
                log.warn("SMS delivery failed for {}", templateCode);
            }
        }
    }

    private String render(String template, Map<String, String> variables) {
        String result = template;
        for (Map.Entry<String, String> entry : variables.entrySet()) {
            result = result.replace("{{" + entry.getKey() + "}}", entry.getValue() != null ? entry.getValue() : "");
        }
        return result;
    }
}
