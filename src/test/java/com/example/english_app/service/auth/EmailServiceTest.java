package com.example.english_app.service.auth;

import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.ByteArrayOutputStream;
import java.util.Map;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class EmailServiceTest {

    @Test
    void welcomeEmailHasAnHtmlAndATextPartWithTheLearnersDetails() throws Exception {
        JavaMailSender sender = mock(JavaMailSender.class);
        when(sender.createMimeMessage()).thenReturn(new MimeMessage(Session.getInstance(new Properties())));
        EmailService service = new EmailService(sender);
        ReflectionTestUtils.setField(service, "fromEmail", "noreply@example.com");
        ReflectionTestUtils.setField(service, "supportEmail", "help@example.com");

        service.sendWelcomeEmail("lan@example.com", "Lan <b>");

        ArgumentCaptor<MimeMessage> sent = ArgumentCaptor.forClass(MimeMessage.class);
        verify(sender).send(sent.capture());
        ByteArrayOutputStream raw = new ByteArrayOutputStream();
        sent.getValue().writeTo(raw);
        String mime = raw.toString(java.nio.charset.StandardCharsets.UTF_8);
        assertThat(mime).contains("text/html").contains("text/plain");
        assertThat(sent.getValue().getAllRecipients()[0].toString()).isEqualTo("lan@example.com");
    }

    @Test
    void templatesAreFilledAndTheHtmlPartIsEscaped() throws Exception {
        Map<String, String> values = Map.of("fullName", "Lan <b>", "email", "lan@example.com",
                "createdAt", "08:00 26/10/2026", "supportSentence", " hoặc liên hệ help@example.com");

        String html = EmailService.fill("templates/email/welcome.html", values, true);
        String text = EmailService.fill("templates/email/welcome.txt", values, false);

        assertThat(html).contains("Lan &lt;b&gt;").contains("lan@example.com").doesNotContain("{{");
        assertThat(text).contains("Chào Lan <b>").contains("help@example.com").doesNotContain("{{");
    }

    @Test
    void resetEmailCarriesTheCodeAndHasNoLink() throws Exception {
        JavaMailSender sender = mock(JavaMailSender.class);
        when(sender.createMimeMessage()).thenReturn(new MimeMessage(Session.getInstance(new Properties())));
        EmailService service = new EmailService(sender);
        ReflectionTestUtils.setField(service, "fromEmail", "noreply@example.com");

        service.sendResetPasswordOtpEmail("lan@example.com", "042917", 10);

        ArgumentCaptor<MimeMessage> sent = ArgumentCaptor.forClass(MimeMessage.class);
        verify(sender).send(sent.capture());
        // The code shows in the notification; the time keeps a second code out of the first email's conversation.
        assertThat(sent.getValue().getSubject()).startsWith("042917 là mã đặt lại mật khẩu NexLingo (");
        assertThat(text(sent.getValue()))
                .contains("042917").contains("10 phút")
                .doesNotContain("http").doesNotContain("{{");
    }

    @Test
    void signUpEmailCarriesTheCode() throws Exception {
        JavaMailSender sender = mock(JavaMailSender.class);
        when(sender.createMimeMessage()).thenReturn(new MimeMessage(Session.getInstance(new Properties())));
        EmailService service = new EmailService(sender);
        ReflectionTestUtils.setField(service, "fromEmail", "noreply@example.com");

        service.sendRegisterOtpEmail("lan@example.com", "731204", 10);

        ArgumentCaptor<MimeMessage> sent = ArgumentCaptor.forClass(MimeMessage.class);
        verify(sender).send(sent.capture());
        assertThat(sent.getValue().getSubject()).startsWith("731204 là mã xác minh đăng ký NexLingo (");
        assertThat(text(sent.getValue()))
                .contains("731204").contains("hoàn tất đăng ký").contains("10 phút")
                .doesNotContain("http").doesNotContain("{{");
    }

    /** Every text part of the message, decoded. */
    private static String text(jakarta.mail.Part part) throws Exception {
        Object content = part.getContent();
        if (content instanceof String string) return string;
        StringBuilder all = new StringBuilder();
        if (content instanceof jakarta.mail.Multipart multipart) {
            for (int i = 0; i < multipart.getCount(); i++) all.append(text(multipart.getBodyPart(i)));
        }
        return all.toString();
    }
}
