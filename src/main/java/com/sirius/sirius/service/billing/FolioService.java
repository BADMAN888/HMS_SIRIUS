
package com.sirius.sirius.service.billing;

import com.sirius.sirius.dto.FolioRequest;
import com.sirius.sirius.dto.FolioPartiesRequest;
import com.sirius.sirius.dto.FolioResponse;
import com.sirius.sirius.exception.ConflictException;
import com.sirius.sirius.exception.ForbiddenException;
import com.sirius.sirius.exception.NotFoundException;
import com.sirius.sirius.exception.UnauthorizedException;
import com.sirius.sirius.exception.ValidationException;
import com.sirius.sirius.mappers.FolioMapper;
import com.sirius.sirius.store.entity.UserEntity;
import com.sirius.sirius.store.entity.billing.AccrualEntity;
import com.sirius.sirius.store.entity.billing.CustomerEntity;
import com.sirius.sirius.store.entity.billing.FolioEntity;
import com.sirius.sirius.store.entity.billing.FolioStatusHistoryEntity;
import com.sirius.sirius.store.entity.billing.LegalEntityEntity;
import com.sirius.sirius.store.entity.hotel.HotelEntity;
import com.sirius.sirius.store.entity.reservation.ReservationEntity;
import com.sirius.sirius.store.enums.FolioStatus;
import com.sirius.sirius.store.enums.Role;
import com.sirius.sirius.store.repository.AccrualRepository;
import com.sirius.sirius.store.repository.CustomerRepository;
import com.sirius.sirius.store.repository.FolioRepository;
import com.sirius.sirius.store.repository.FolioStatusHistoryRepository;
import com.sirius.sirius.store.repository.HotelRepository;
import com.sirius.sirius.store.repository.ReservationRepository;
import com.sirius.sirius.store.repository.LegalEntityRepository;
import com.sirius.sirius.security.HotelAccessService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional
public class FolioService {

    private final FolioRepository folioRepository;
    private final HotelRepository hotelRepository;
    private final ReservationRepository reservationRepository;
    private final CustomerRepository customerRepository;
    private final AccrualRepository accrualRepository;
    private final FolioStatusHistoryRepository folioStatusHistoryRepository;
    private final FolioMapper folioMapper;
    private final LegalEntityRepository legalEntityRepository;
    private final HotelAccessService hotelAccess;
    private final Clock clock;

    public FolioResponse create(FolioRequest request) {
        HotelEntity hotel = findHotel(request.hotelId());

        ReservationEntity reservation = request.reservationId() == null
                ? null
                : findReservation(request.reservationId());

        validateReservationHotel(reservation, hotel);

        CustomerEntity recipient = request.recipientId() == null
                ? null
                : findCustomer(request.recipientId());
        validateRecipientInReservation(recipient, reservation);

        CustomerEntity payer = request.payerId() == null
                ? null
                : findCustomer(request.payerId());

        FolioEntity folio = FolioEntity.builder()
                .hotel(hotel)
                .reservation(reservation)
                .recipient(recipient)
                .payer(payer)
                .serviceProvider(request.serviceProviderId() == null
                        ? null
                        : findServiceProvider(hotel, request.serviceProviderId()))
                .status(FolioStatus.OPEN)
                .totalAmount(BigDecimal.ZERO)
                .paidAmount(BigDecimal.ZERO)
                .build();

        return folioMapper.toResponse(folioRepository.save(folio));
    }

    public FolioResponse updateParties(Long folioId, FolioPartiesRequest request) {
        FolioEntity folio = findFolioForUpdate(folioId);
        ensureFolioIsOpen(folio);
        ReservationEntity reservation = findReservation(request.reservationId());
        validateReservationHotel(reservation, folio.getHotel());
        CustomerEntity recipient = findCustomer(request.recipientId());
        validateRecipientInReservation(recipient, reservation);
        folio.setReservation(reservation);
        folio.setRecipient(recipient);
        folio.setPayer(findCustomer(request.payerId()));
        folio.setServiceProvider(request.serviceProviderId() == null
                ? null
                : findServiceProvider(folio.getHotel(), request.serviceProviderId()));
        return folioMapper.toResponse(folioRepository.save(folio));
    }

    private LegalEntityEntity findServiceProvider(HotelEntity hotel, Long legalEntityId) {
        if (!legalEntityRepository.existsByIdAndHotels_Id(legalEntityId, hotel.getId())) {
            throw new ConflictException("Постачальник послуг не належить цьому готелю");
        }
        LegalEntityEntity legalEntity = legalEntityRepository.findById(legalEntityId)
                .orElseThrow(() -> new NotFoundException("Юридичну особу не знайдено"));
        if (!legalEntity.isActive()) {
            throw new ConflictException("Постачальник послуг неактивний");
        }
        return legalEntity;
    }

    @Transactional(readOnly = true)
    public FolioResponse getById(Long id) {
        return folioMapper.toResponse(findFolio(id));
    }

    @Transactional(readOnly = true)
    public List<FolioResponse> getAll() {
        return folioRepository.findAll()
                .stream()
                .filter(folio -> hotelAccess.canAccessHotel(folio.getHotel().getId()))
                .map(folioMapper::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<FolioResponse> getByReservationId(Long reservationId) {
        if (!reservationRepository.existsById(reservationId)) {
            throw new NotFoundException(
                    "Reservation with id: " + reservationId + " not found"
            );
        }

        return folioRepository.findAllByReservationId(reservationId)
                .stream()
                .map(folioMapper::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<FolioResponse> getByHotelId(Long hotelId) {
        if (!hotelRepository.existsById(hotelId)) {
            throw new NotFoundException(
                    "Hotel with id: " + hotelId + " not found"
            );
        }

        return folioRepository.findAllByHotelId(hotelId)
                .stream()
                .map(folioMapper::toResponse)
                .toList();
    }


    public FolioResponse attachAccruals(
            Long folioId,
            List<Long> accrualIds
    ) {
        FolioEntity folio = findFolioForUpdate(folioId);
        ensureFolioIsOpen(folio);

        if (accrualIds == null || accrualIds.isEmpty()) {
            throw new ValidationException(
                    "At least one accrual must be selected"
            );
        }

        List<Long> uniqueIds = accrualIds.stream()
                .distinct()
                .sorted()
                .toList();

        List<AccrualEntity> accruals = new java.util.ArrayList<>();

        for (Long accrualId : uniqueIds) {
            AccrualEntity accrual = accrualRepository
                    .findByIdForUpdate(accrualId)
                    .orElseThrow(() -> new NotFoundException(
                            "Accrual with id: " + accrualId + " not found"
                    ));

            accruals.add(accrual);
        }

        for (AccrualEntity accrual : accruals) {
            if (accrual.getFolio() != null) {
                throw new ConflictException(
                        "Accrual " + accrual.getId()
                                + " already belongs to a folio"
                );
            }

            if (!accrual.getHotel().getId().equals(folio.getHotel().getId())) {
                throw new ConflictException(
                        "Accrual " + accrual.getId()
                                + " belongs to another hotel"
                );
            }

            accrual.setFolio(folio);
            folio.getAccruals().add(accrual);
        }

        folio.recalculateTotalAmount();

        return folioMapper.toResponse(folioRepository.save(folio));
    }


    public FolioResponse close(Long id) {
        FolioEntity folio = findFolioForUpdate(id);

        ensureFolioIsOpen(folio);

        int balanceComparison = folio.getBalance().compareTo(BigDecimal.ZERO);

        if (balanceComparison > 0) {
            throw new ConflictException(
                    "Cannot close a folio with an outstanding balance"
            );
        }

        if (balanceComparison < 0) {
            throw new ConflictException(
                    "Cannot close a folio with an overpayment"
            );
        }

        folio.setStatus(FolioStatus.CLOSED);
        folio.setClosedAt(LocalDateTime.now(clock));

        saveStatusHistory(
                folio,
                FolioStatus.CLOSED,
                "Folio closed"
        );

        return folioMapper.toResponse(folioRepository.save(folio));
    }

    public FolioResponse reopen(Long id, String reason) {
        requireAdmin();

        if (reason == null || reason.isBlank()) {
            throw new ValidationException(
                    "Reason is required to reopen a folio"
            );
        }

        FolioEntity folio = findFolioForUpdate(id);

        if (folio.getStatus() != FolioStatus.CLOSED) {
            throw new ConflictException(
                    "Only a closed folio can be reopened"
            );
        }

        folio.setStatus(FolioStatus.OPEN);
        folio.setClosedAt(null);

        saveStatusHistory(
                folio,
                FolioStatus.OPEN,
                reason.trim()
        );

        return folioMapper.toResponse(folioRepository.save(folio));
    }

    public void delete(Long id) {
        FolioEntity folio = findFolioForUpdate(id);

        if (!folio.getPayments().isEmpty()
                || !folio.getAccruals().isEmpty()) {
            throw new ConflictException(
                    "A folio with financial records cannot be deleted"
            );
        }

        folioRepository.delete(folio);
    }

    private void saveStatusHistory(
            FolioEntity folio,
            FolioStatus status,
            String reason
    ) {
        UserEntity user = getCurrentUser();

        FolioStatusHistoryEntity history =
                FolioStatusHistoryEntity.builder()
                        .folio(folio)
                        .status(status)
                        .reason(reason)
                        .changedBy(user.getEmail())
                        .changedAt(LocalDateTime.now(clock))
                        .build();

        folioStatusHistoryRepository.save(history);
    }

    private void requireAdmin() {
        UserEntity user = getCurrentUser();

        if (user.getRole() != Role.ADMIN) {
            throw new ForbiddenException(
                    "Only administrators can reopen a folio"
            );
        }
    }

    private UserEntity getCurrentUser() {
        Authentication authentication =
                SecurityContextHolder.getContext().getAuthentication();

        if (authentication == null
                || !authentication.isAuthenticated()
                || !(authentication.getPrincipal() instanceof UserEntity user)) {
            throw new UnauthorizedException(
                    "Authenticated user not found"
            );
        }

        return user;
    }

    private FolioEntity findFolio(Long id) {
        return folioRepository.findById(id)
                .orElseThrow(() -> new NotFoundException(
                        "Folio with id: " + id + " not found"
                ));
    }

    private FolioEntity findFolioForUpdate(Long id) {
        return folioRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new NotFoundException(
                        "Folio with id: " + id + " not found"
                ));
    }

    private HotelEntity findHotel(Long id) {
        return hotelRepository.findById(id)
                .orElseThrow(() -> new NotFoundException(
                        "Hotel with id: " + id + " not found"
                ));
    }

    private ReservationEntity findReservation(Long id) {
        return reservationRepository.findById(id)
                .orElseThrow(() -> new NotFoundException(
                        "Reservation with id: " + id + " not found"
                ));
    }

    private CustomerEntity findCustomer(Long id) {
        return customerRepository.findById(id)
                .orElseThrow(() -> new NotFoundException(
                        "Customer with id: " + id + " not found"
                ));
    }

    private void validateReservationHotel(
            ReservationEntity reservation,
            HotelEntity hotel
    ) {
        if (reservation == null) {
            return;
        }

        if (!reservation.getRoom().getHotel().getId().equals(hotel.getId())) {
            throw new ValidationException(
                    "Reservation belongs to another hotel"
            );
        }
    }

    private void validateRecipientInReservation(
            CustomerEntity recipient,
            ReservationEntity reservation
    ) {
        if (reservation == null || recipient == null) {
            return;
        }
        if (reservation.getGuests().stream()
                .noneMatch(guest -> guest.getId().equals(recipient.getId()))) {
            throw new ValidationException(
                    "Service recipient must be a profile staying in the selected reservation"
            );
        }
    }

    private void ensureFolioIsOpen(FolioEntity folio) {
        if (folio.getStatus() == FolioStatus.CLOSED) {
            throw new ConflictException(
                    "A closed folio cannot be modified"
            );
        }
    }
}
