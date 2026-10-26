package com.example.english_app.service.auth;

import com.example.english_app.config.AppTimeZone;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class EmailService {
    private final JavaMailSender mailSender;

    @Value("${spring.mail.username}")
    private String fromEmail;

    @Value("${app.frontend-url}")
    private String frontendUrl;

    @Value("${app.public-base-url}")
    private String publicBaseUrl;

    @Value("${app.support-email:}")
    private String supportEmail;

    private static final DateTimeFormatter CREATED_AT = DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy");

    // Gửi email reset password
    @Async
    public void sendResetPasswordEmail(String email,
            String resetToken) {
        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(fromEmail);
            message.setTo(email);
            message.setSubject("Đặt lại mật khẩu");
            message.setText(
                    "Nhấn vào link để đặt lại mật khẩu:\n\n"
                            + frontendUrl + "/reset-password?token="
                            + resetToken
                            + "\n\nLink có hiệu lực trong 15 phút.");
            mailSender.send(message);
            log.info("Reset password email sent successfully to {}", email);
        } catch (Exception e) {
            log.error("Failed to send reset password email to {}", email, e);
        }
    }

    /**
     * Welcome email after sign-up: login details, the first three steps, what the app offers, the free plan.
     * HTML with a plain-text alternative (templates/email/welcome.*). Sent in the background; a failure is only logged.
     */
    @Async
    public void sendWelcomeEmail(String email, String fullName) {
        try {
            String name = fullName == null || fullName.isBlank() ? "bạn" : fullName.trim();
            String createdAt = LocalDateTime.now(AppTimeZone.ZONE).format(CREATED_AT);
            String support = supportEmail == null || supportEmail.isBlank() ? ""
                    : " hoặc liên hệ " + supportEmail;
            Map<String, String> values = Map.of("fullName", name, "email", email, "createdAt", createdAt,
                    "supportSentence", support);

            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, StandardCharsets.UTF_8.name());
            helper.setFrom(fromEmail, "English App");
            helper.setTo(email);
            helper.setSubject("Chào mừng " + name + " đến với English App");
            helper.setText(fill("templates/email/welcome.txt", values, false),
                    fill("templates/email/welcome.html", values, true));
            mailSender.send(message);
            log.info("Welcome email sent successfully to {}", email);
        } catch (Exception e) {
            log.error("Failed to send welcome email to {}", email, e);
        }
    }

    /** A template from the class path with each {{key}} replaced; values are HTML-escaped for the HTML part. */
    static String fill(String template, Map<String, String> values, boolean html) throws IOException {
        String text;
        try (InputStream in = new ClassPathResource(template).getInputStream()) {
            text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        for (Map.Entry<String, String> value : values.entrySet()) {
            text = text.replace("{{" + value.getKey() + "}}",
                    html ? HtmlUtils.htmlEscape(value.getValue(), StandardCharsets.UTF_8.name()) : value.getValue());
        }
        return text;
    }

    @Async
    public void sendAccountDeletionVerificationEmail(String email, String token) {
        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(fromEmail);
            message.setTo(email);
            message.setSubject("Xác nhận yêu cầu xóa tài khoản English App");
            message.setText(
                    "Chúng tôi nhận được yêu cầu xóa tài khoản English App của bạn.\n\n"
                            + "Xác nhận tại:\n"
                            // Keep the one-time token in the URL fragment so it is not sent in
                            // HTTP access logs or Referer headers when the page is loaded.
                            + publicBaseUrl + "/legal/account-deletion-confirm.html#token=" + token
                            + "\n\nLiên kết có hiệu lực trong 30 phút. "
                            + "Nếu bạn không gửi yêu cầu này, hãy bỏ qua email.");
            mailSender.send(message);
            log.info("Account-deletion verification email sent");
        } catch (Exception exception) {
            log.error("Failed to send account-deletion verification email", exception);
        }
    }
}
