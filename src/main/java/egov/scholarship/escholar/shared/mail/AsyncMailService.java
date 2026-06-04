package egov.scholarship.escholar.shared.mail;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

/** Sends plain-text notification and verification emails asynchronously. */
@Slf4j
@Service
@RequiredArgsConstructor
public class AsyncMailService {

    private final JavaMailSender mailSender;

    @Value("${spring.mail.username:}")
    private String fromEmail;

    /** Sends a plain-text email asynchronously when mail credentials are configured. */
    @Async
    public void sendTextEmail(String to, String subject, String body) {
        if (fromEmail == null || fromEmail.isBlank() || fromEmail.equalsIgnoreCase("your-gmail@gmail.com")) {
            log.warn("MAIL_USERNAME is not configured. Skipped sending email '{}' to {}", subject, to);
            return;
        }

        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(fromEmail);
            message.setTo(to);
            message.setSubject(subject);
            message.setText(body);
            mailSender.send(message);
            log.info("Email '{}' sent asynchronously to {}", subject, to);
        } catch (Exception ex) {
            log.error("Failed to send async email '{}' to {}: {}", subject, to, ex.getMessage());
        }
    }
}
