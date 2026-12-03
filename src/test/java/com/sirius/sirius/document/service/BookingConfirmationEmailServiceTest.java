package com.sirius.sirius.document.service;

import com.sirius.sirius.document.model.DocumentFormat;
import com.sirius.sirius.document.dto.GeneratedDocument;
import com.sirius.sirius.document.service.BookingConfirmationEmailSender;
import com.sirius.sirius.document.service.BookingConfirmationEmailService;
import com.sirius.sirius.document.service.DocumentService;
import com.sirius.sirius.exception.ForbiddenException;
import com.sirius.sirius.exception.ServiceUnavailableException;
import com.sirius.sirius.exception.TooManyRequestsException;
import com.sirius.sirius.exception.ValidationException;
import com.sirius.sirius.security.HotelAccessService;
import com.sirius.sirius.store.entity.UserEntity;
import com.sirius.sirius.store.entity.reservation.ReservationEntity;
import com.sirius.sirius.store.enums.Role;
import com.sirius.sirius.store.repository.ReservationRepository;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mail.javamail.JavaMailSender;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Optional;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class BookingConfirmationEmailServiceTest {
    private ReservationRepository reservations;
    private HotelAccessService hotelAccess;
    private BookingConfirmationEmailSender sender;
    private MutableClock clock;
    private BookingConfirmationEmailService service;
    private UserEntity user;
    private ReservationEntity reservation;

    @BeforeEach
    void setUp() {
        reservations = mock(ReservationRepository.class);
        hotelAccess = mock(HotelAccessService.class);
        sender = mock(BookingConfirmationEmailSender.class);
        clock = new MutableClock(Instant.parse("2026-01-01T00:00:00Z"));
        service = new BookingConfirmationEmailService(reservations, hotelAccess, sender, clock,
                "hotel@example.com", 2, 2);
        user = new UserEntity();
        user.setId(10L);
        user.setRole(Role.RECEPTIONIST);
        reservation = new ReservationEntity();
        reservation.setId(1L);
        reservation.setConfirmationNumber("CN-123");
        reservation.setGuestEmail("guest@example.com");
        when(reservations.findById(anyLong())).thenReturn(Optional.of(reservation));
        when(hotelAccess.isAdmin()).thenReturn(false);
    }

    @Test
    void sendsOnlyToReservationGuestAndUsesFixedSubject() {
        service.send(1L, "GUEST@example.com", " Summer group ", user);

        verify(sender).send(1L, "GUEST@example.com", "Booking confirmation CN-123 - Summer group", "hotel@example.com");
    }

    @Test
    void rejectsOtherRecipientForHotelUser() {
        assertThrows(ForbiddenException.class, () -> service.send(1L, "attacker@example.com", null, user));
        verifyNoInteractions(sender);
    }

    @Test
    void adminMayUseAnyRecipient() {
        when(hotelAccess.isAdmin()).thenReturn(true);

        service.send(1L, "other@example.com", null, user);

        verify(sender).send(1L, "other@example.com", "Booking confirmation CN-123", "hotel@example.com");
    }

    @Test
    void rejectsHeaderInjectionAndOverlongSuffix() {
        assertThrows(ValidationException.class, () -> service.send(1L, "guest@example.com", "hello\r\nBcc:x", user));
        assertThrows(ValidationException.class, () -> service.send(1L, "guest@example.com", "x".repeat(61), user));
        verifyNoInteractions(sender);
    }

    @Test
    void enforcesReservationAndUserHourlyLimitsAndResetsAfterHour() {
        service.send(1L, "guest@example.com", null, user);
        service.send(1L, "guest@example.com", null, user);
        assertThrows(TooManyRequestsException.class, () -> service.send(1L, "guest@example.com", null, user));

        ReservationEntity secondReservation = new ReservationEntity();
        secondReservation.setId(2L);
        secondReservation.setConfirmationNumber("CN-456");
        secondReservation.setGuestEmail("guest@example.com");
        when(reservations.findById(2L)).thenReturn(Optional.of(secondReservation));
        assertThrows(TooManyRequestsException.class, () -> service.send(2L, "guest@example.com", null, user));

        clock.advanceSeconds(3601);
        service.send(1L, "guest@example.com", null, user);
    }

    @Test
    void missingFromAddressReturnsServiceUnavailable() {
        BookingConfirmationEmailService unconfigured = new BookingConfirmationEmailService(
                reservations, hotelAccess, sender, clock, " ", 2, 2);

        assertThrows(ServiceUnavailableException.class,
                () -> unconfigured.send(1L, "guest@example.com", null, user));
        verifyNoInteractions(sender);
    }

    @Test
    void asyncSenderBuildsMessageAndUsesMockMailSender() throws Exception {
        JavaMailSender mailSender = mock(JavaMailSender.class);
        DocumentService documents = mock(DocumentService.class);
        MimeMessage message = new MimeMessage(Session.getInstance(new Properties()));
        when(mailSender.createMimeMessage()).thenReturn(message);
        when(documents.generateBookingConfirmation(1L, DocumentFormat.PDF))
                .thenReturn(new GeneratedDocument(new byte[]{1, 2}, "application/pdf", "confirmation.pdf"));

        new BookingConfirmationEmailSender(mailSender, documents)
                .send(1L, "guest@example.com", "Booking confirmation CN-123", "hotel@example.com");

        verify(mailSender).send(message);
        assertEquals("Booking confirmation CN-123", message.getSubject());
        assertEquals("guest@example.com", message.getAllRecipients()[0].toString());
    }

    private static final class MutableClock extends Clock {
        private Instant instant;
        private MutableClock(Instant instant) { this.instant = instant; }
        void advanceSeconds(long seconds) { instant = instant.plusSeconds(seconds); }
        @Override public ZoneId getZone() { return ZoneId.of("UTC"); }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return instant; }
    }
}
