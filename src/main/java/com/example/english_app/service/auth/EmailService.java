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

    @Value("${app.public-base-url}")
    private String publicBaseUrl;

    @Value("${app.support-email:}")
    private String supportEmail;

    static final String APP_NAME = "NexLingo";
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy");
    private static final DateTimeFormatter SUBJECT_TIME = DateTimeFormatter.ofPattern("HH:mm dd/MM");

    /**
     * Forgot password code, entered in the app or on the web sign-in page. The code is also in the subject so it
     * shows in the notification; the time keeps Gmail from folding a second code into the first email's conversation.
     */
    @Async
    public void sendResetPasswordOtpEmail(String email, String otp, long validMinutes) {
        try {
            LocalDateTime now = LocalDateTime.now(AppTimeZone.ZONE);
            send(email, otp + " là mã đặt lại mật khẩu " + APP_NAME + " (" + now.format(SUBJECT_TIME) + ")",
                    "reset-password",
                    Map.of("email", email, "requestedAt", now.format(TIME), "otp", otp,
                            "validMinutes", String.valueOf(validMinutes), "supportSentence", supportSentence()));
            log.info("Reset password email sent successfully to {}", email);
        } catch (Exception e) {
            log.error("Failed to send reset password email to {}", email, e);
        }
    }

    /** Sign-up code: the account is created only once this code is entered in the app. Same layout as the reset code. */
    @Async
    public void sendRegisterOtpEmail(String email, String otp, long validMinutes) {
        try {
            LocalDateTime now = LocalDateTime.now(AppTimeZone.ZONE);
            send(email, otp + " là mã xác minh đăng ký " + APP_NAME + " (" + now.format(SUBJECT_TIME) + ")",
                    "register-otp",
                    Map.of("email", email, "requestedAt", now.format(TIME), "otp", otp,
                            "validMinutes", String.valueOf(validMinutes), "supportSentence", supportSentence()));
            log.info("Sign-up code email sent successfully to {}", email);
        } catch (Exception e) {
            log.error("Failed to send sign-up code email to {}", email, e);
        }
    }

    /**
     * Welcome email after sign-up: login details, the first three steps, what the app offers, the free plan.
     * Sent in the background; a failure is only logged.
     */
    @Async
    public void sendWelcomeEmail(String email, String fullName) {
        try {
            String name = fullName == null || fullName.isBlank() ? "bạn" : fullName.trim();
            send(email, "Chào mừng " + name + " đến với " + APP_NAME, "welcome",
                    Map.of("fullName", name, "email", email,
                            "createdAt", LocalDateTime.now(AppTimeZone.ZONE).format(TIME),
                            "supportSentence", supportSentence()));
            log.info("Welcome email sent successfully to {}", email);
        } catch (Exception e) {
            log.error("Failed to send welcome email to {}", email, e);
        }
    }

    /** HTML email with a plain-text alternative, from templates/email/{template}.html and .txt. */
    private void send(String to, String subject, String template, Map<String, String> values) throws Exception {
        MimeMessage message = mailSender.createMimeMessage();
        MimeMessageHelper helper = new MimeMessageHelper(message, true, StandardCharsets.UTF_8.name());
        helper.setFrom(fromEmail, APP_NAME);
        helper.setTo(to);
        helper.setSubject(subject);
        helper.setText(fill("templates/email/" + template + ".txt", values, false),
                fill("templates/email/" + template + ".html", values, true));
        mailSender.send(message);
    }

    private String supportSentence() {
        return supportEmail == null || supportEmail.isBlank() ? "" : "; cần hỗ trợ, liên hệ " + supportEmail;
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
            message.setSubject("Xác nhận yêu cầu xóa tài khoản " + APP_NAME);
            message.setText(
                    "Chúng tôi nhận được yêu cầu xóa tài khoản " + APP_NAME + " của bạn.\n\n"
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
