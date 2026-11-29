package com.sirius.sirius.document.service;

import com.sirius.sirius.exception.ForbiddenException;
import com.sirius.sirius.exception.NotFoundException;
import com.sirius.sirius.exception.ServiceUnavailableException;
import com.sirius.sirius.exception.TooManyRequestsException;
import com.sirius.sirius.exception.ValidationException;
import com.sirius.sirius.security.HotelAccessService;
import com.sirius.sirius.store.entity.UserEntity;
import com.sirius.sirius.store.entity.reservation.ReservationEntity;
import com.sirius.sirius.store.repository.ReservationRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;

@Service
public class BookingConfirmationEmailService {
    private static final Duration RATE_WINDOW = Duration.ofHours(1);
    private static final String SUBJECT_PREFIX = "Booking confirmation ";

    private final ReservationRepository reservationRepository;
    private final HotelAccessService hotelAccess;
    private final BookingConfirmationEmailSender emailSender;
    private final Clock clock;
    private final String fromAddress;
    private final int maxPerReservationPerHour;
    private final int maxPerUserPerHour;
    private final Map<Long, ArrayDeque<Instant>> reservationRequests = new HashMap<>();
    private final Map<Long, ArrayDeque<Instant>> userRequests = new HashMap<>();

    public BookingConfirmationEmailService(
            ReservationRepository reservationRepository,
            HotelAccessService hotelAccess,
            BookingConfirmationEmailSender emailSender,
            Clock clock,
            @Value("${app.mail.from:}") String fromAddress,
            @Value("${app.mail.confirmation.max-per-reservation-per-hour:5}") int maxPerReservationPerHour,
            @Value("${app.mail.confirmation.max-per-user-per-hour:20}") int maxPerUserPerHour
    ) {
        if (maxPerReservationPerHour < 1 || maxPerUserPerHour < 1) {
            throw new IllegalArgumentException("Email confirmation rate limits must be positive");
        }
        this.reservationRepository = reservationRepository;
        this.hotelAccess = hotelAccess;
        this.emailSender = emailSender;
        this.clock = clock;
        this.fromAddress = fromAddress;
        this.maxPerReservationPerHour = maxPerReservationPerHour;
        this.maxPerUserPerHour = maxPerUserPerHour;
    }

    @Transactional(readOnly = true)
    public void send(Long reservationId, String recipient, String subjectSuffix, UserEntity user) {
        if (subjectSuffix != null && subjectSuffix.length() > 60) {
            throw new ValidationException("Subject suffix must be at most 60 characters");
        }
        if (subjectSuffix != null && (subjectSuffix.indexOf('\r') >= 0 || subjectSuffix.indexOf('\n') >= 0)) {
            throw new ValidationException("Subject suffix must not contain line breaks");
        }
        if (user == null || user.getId() == null) {
            throw new ForbiddenException("Authenticated user is required to send booking confirmation emails");
        }

        ReservationEntity reservation = reservationRepository.findById(reservationId)
                .orElseThrow(() -> new NotFoundException("Reservation not found: " + reservationId));
        if (!hotelAccess.isAdmin() && !isAllowedRecipient(reservation, recipient)) {
            throw new ForbiddenException("You may only send booking confirmations to the reservation guest");
        }
        if (fromAddress == null || fromAddress.isBlank()) {
            throw new ServiceUnavailableException("Email is not configured. Set APP_MAIL_FROM and SMTP settings.");
        }

        String subject = SUBJECT_PREFIX + reservation.getConfirmationNumber();
        if (subjectSuffix != null && !subjectSuffix.isBlank()) {
            subject += " - " + subjectSuffix.trim();
        }
        reserveRateLimit(reservationId, user.getId());
        emailSender.send(reservationId, recipient, subject, fromAddress);
    }

    private boolean isAllowedRecipient(ReservationEntity reservation, String recipient) {
        return sameAddress(reservation.getGuestEmail(), recipient)
                || (reservation.getPrimaryGuest() != null
                    && sameAddress(reservation.getPrimaryGuest().getEmail(), recipient));
    }

    private boolean sameAddress(String allowed, String requested) {
        return allowed != null && requested != null && allowed.equalsIgnoreCase(requested);
    }

    private synchronized void reserveRateLimit(Long reservationId, Long userId) {
        Instant now = clock.instant();
        Instant cutoff = now.minus(RATE_WINDOW);
        prune(reservationRequests, cutoff);
        prune(userRequests, cutoff);
        ArrayDeque<Instant> reservationTimes = reservationRequests.computeIfAbsent(reservationId, ignored -> new ArrayDeque<>());
        ArrayDeque<Instant> userTimes = userRequests.computeIfAbsent(userId, ignored -> new ArrayDeque<>());
        if (reservationTimes.size() >= maxPerReservationPerHour || userTimes.size() >= maxPerUserPerHour) {
            throw new TooManyRequestsException("Booking confirmation email rate limit exceeded");
        }
        reservationTimes.addLast(now);
        userTimes.addLast(now);
    }

    private void prune(Map<Long, ArrayDeque<Instant>> requests, Instant cutoff) {
        requests.entrySet().removeIf(entry -> {
            ArrayDeque<Instant> times = entry.getValue();
            while (!times.isEmpty() && !times.peekFirst().isAfter(cutoff)) {
                times.removeFirst();
            }
            return times.isEmpty();
        });
    }
}
