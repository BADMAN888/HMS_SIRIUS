package com.sirius.sirius.document.service;

import com.sirius.sirius.document.model.DocumentFormat;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.util.ByteArrayDataSource;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class BookingConfirmationEmailSender {
    private final JavaMailSender mailSender;
    private final DocumentService documentService;

    @Async("mailTaskExecutor")
    public void send(Long reservationId, String recipient, String subject, String fromAddress) {
        try {
            var confirmation = documentService.generateBookingConfirmation(reservationId, DocumentFormat.PDF);
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            helper.setFrom(fromAddress);
            helper.setTo(recipient);
            helper.setSubject(subject);
            helper.setText("Вітаємо! У вкладенні підтвердження вашого бронювання.\n\n"
                    + "Hello! Please find your booking confirmation attached.");
            helper.addAttachment(confirmation.fileName(), new ByteArrayDataSource(
                    confirmation.content(), confirmation.contentType()));
            mailSender.send(message);
        } catch (Exception exception) {
            log.error("Could not send booking confirmation email for reservation {}", reservationId, exception);
        }
    }
}
