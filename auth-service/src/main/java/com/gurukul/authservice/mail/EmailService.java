package com.gurukul.authservice.mail;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/**
 * Best-effort SMTP email service (routes to Mailpit locally or real SMTP in prod).
 */
@Slf4j
@Service
public class EmailService {

    private final JavaMailSender mailSender;
    private final boolean enabled;
    private final String fromAddress;

    public EmailService(
            ObjectProvider<JavaMailSender> mailSenderProvider,
            @Value("${app.mail.enabled:true}") boolean enabled,
            @Value("${app.mail.from:noreply@gurukul.tutor}") String fromAddress) {
        this.mailSender = mailSenderProvider.getIfAvailable();
        this.enabled = enabled;
        this.fromAddress = fromAddress;
    }

    @Async
    public void sendEmail(String to, String subject, String body) {
        if (!enabled || mailSender == null || !StringUtils.hasText(to)) {
            log.info("Email skipped (enabled={}, senderPresent={}, to={}): {}", enabled, mailSender != null, to, subject);
            return;
        }
        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(fromAddress);
            message.setTo(to.trim());
            message.setSubject(subject);
            message.setText(body);
            mailSender.send(message);
            log.info("Sent email to={} subject='{}'", to, subject);
        } catch (Exception ex) {
            log.warn("Failed to send email to={} subject='{}': {}", to, subject, ex.getMessage());
        }
    }
}
