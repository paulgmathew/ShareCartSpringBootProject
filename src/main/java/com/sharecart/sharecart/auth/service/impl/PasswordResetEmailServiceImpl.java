package com.sharecart.sharecart.auth.service.impl;

import com.sharecart.sharecart.auth.service.PasswordResetEmailService;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

@Slf4j
@Service
public class PasswordResetEmailServiceImpl implements PasswordResetEmailService {

    private final RestClient restClient = RestClient.create();

    @Value("${app.mailtrap.api-token:}")
    private String mailtrapApiToken;

    @Value("${app.mailtrap.send-endpoint:https://send.api.mailtrap.io/api/send}")
    private String mailtrapSendEndpoint;

    @Value("${app.mail.from}")
    private String fromAddress;

    @Value("${app.mail.from-name:ShareCart}")
    private String fromName;

    @Value("classpath:templates/emails/password-reset-email.html")
    private Resource templateResource;

    @Override
    public void sendPasswordResetEmail(
            String toEmail,
            String recipientName,
            String resetLink,
            String resetCode
    ) {
        if (mailtrapApiToken == null || mailtrapApiToken.isBlank()) {
            throw new IllegalStateException(
                    "Mailtrap API token is missing. Set MAILTRAP_API_TOKEN."
            );
        }
        String displayName =
                recipientName == null || recipientName.isBlank()
                        ? "there"
                        : recipientName;
        String html = readTemplate()
                .replace("{{name}}", escapeHtml(displayName))
                .replace("{{resetLink}}", escapeHtml(resetLink))
                .replace("{{resetCode}}", escapeHtml(resetCode));
        String text =
                "Hi " + displayName + ",\n\n"
                + "Reset your ShareCart password: " + resetLink + "\n\n"
                + "Or enter this code in the app: " + resetCode + "\n"
                + "The code expires in 10 minutes.\n\n"
                + "If you did not request this, ignore this email.";

        Map<String, Object> payload = Map.of(
                "from", Map.of("email", fromAddress, "name", fromName),
                "to", List.of(Map.of("email", toEmail)),
                "subject", "Reset your ShareCart password",
                "text", text,
                "html", html,
                "category", "Password Reset"
        );

        restClient.post()
                .uri(mailtrapSendEndpoint)
                .header("Authorization", "Bearer " + mailtrapApiToken)
                .contentType(MediaType.APPLICATION_JSON)
                .body(payload)
                .retrieve()
                .toBodilessEntity();
        log.info("Password reset email sent to={}", toEmail);
    }

    private String readTemplate() {
        try (InputStream input = templateResource.getInputStream()) {
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException ex) {
            throw new IllegalStateException(
                    "Unable to load password reset email template.",
                    ex
            );
        }
    }

    private String escapeHtml(String value) {
        return value
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }
}
