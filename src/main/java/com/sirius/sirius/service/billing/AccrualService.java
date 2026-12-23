
package com.sirius.sirius.service.billing;

import com.sirius.sirius.dto.AccrualRequest;
import com.sirius.sirius.dto.AccrualResponse;
import com.sirius.sirius.exception.ConflictException;
import com.sirius.sirius.exception.NotFoundException;
import com.sirius.sirius.exception.ValidationException;
import com.sirius.sirius.exception.ForbiddenException;
import com.sirius.sirius.mappers.AccrualMapper;
import com.sirius.sirius.store.entity.billing.AccrualEntity;
import com.sirius.sirius.store.entity.billing.CustomerEntity;
import com.sirius.sirius.store.entity.billing.FacilityEntity;
import com.sirius.sirius.store.entity.billing.FolioEntity;
import com.sirius.sirius.store.entity.hotel.HotelEntity;
import com.sirius.sirius.store.entity.reservation.ReservationEntity;
import com.sirius.sirius.store.enums.AccrualSource;
import com.sirius.sirius.store.enums.FolioStatus;
import com.sirius.sirius.store.repository.AccrualRepository;
import com.sirius.sirius.store.repository.CustomerRepository;
import com.sirius.sirius.store.repository.FacilityRepository;
import com.sirius.sirius.store.repository.FolioRepository;
import com.sirius.sirius.store.repository.ReservationRepository;
import com.sirius.sirius.store.repository.ServiceComponentRepository;
import com.sirius.sirius.security.HotelAccessService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AccrualService {

    private final AccrualRepository accrualRepository;
    private final FolioRepository folioRepository;
    private final ReservationRepository reservationRepository;
    private final ServiceComponentRepository serviceComponentRepository;
    private final CustomerRepository customerRepository;
    private final FacilityRepository facilityRepository;
    private final FacilityPriceService facilityPriceService;
    private final AccrualMapper accrualMapper;
    private final HotelAccessService hotelAccess;
    private final Clock clock;
    private final AccrualIdempotencyService idempotencyService;
    private final TaxCalculationService taxCalculationService;
    private CompanyFinanceService companyFinance;
    @org.springframework.beans.factory.annotation.Autowired(required = false) public void setCompanyFinance(CompanyFinanceService service) { companyFinance = service; }

    public AccrualResponse getById(Long id) {
        if (!hotelAccess.canAccessAccrual(id)) {
            throw new ForbiddenException("No access to accrual");
        }
        return accrualMapper.toResponse(getAccrual(id));
    }

    public Page<AccrualResponse> getAll(Pageable pageable) {
        Long hotelId = hotelAccess.currentHotelId();
        Page<AccrualEntity> accruals = hotelAccess.isAdmin()
                ? accrualRepository.findAll(pageable)
                : hotelId == null ? Page.empty(pageable) : accrualRepository.findAllByHotelId(hotelId, pageable);
        return accruals.map(accrualMapper::toResponse);
    }

    public Page<AccrualResponse> getByHotelId(Long hotelId, Pageable pageable) {
        if (!hotelAccess.canAccessHotel(hotelId)) {
            throw new ForbiddenException("No access to hotel");
        }
        return accrualRepository.findAllByHotelId(hotelId, pageable).map(accrualMapper::toResponse);
    }

    public List<AccrualResponse> getByFolioId(Long folioId) {
        if (!hotelAccess.canAccessFolio(folioId)) {
            throw new ForbiddenException("No access to folio");
        }
        ensureFolioExists(folioId);

        return accrualRepository.findAllByFolioId(folioId)
                .stream()
                .map(accrualMapper::toResponse)
                .toList();
    }

    @Transactional
    public AccrualResponse create(AccrualRequest request) {
        validateCreateRequest(request);

        FacilityEntity facility = getFacility(request.facilityId());
        HotelEntity hotel = facility.getHotel();
        String requestHash = AccrualIdempotencyService.fingerprint(
                "single", request.facilityId(), request.reservationId(), request.recipientId(),
                request.folioId(), request.serviceDate(), request.quantity());
        List<AccrualEntity> repeated = idempotencyService.findExisting(
                hotel.getId(), request.idempotencyKey(), requestHash);
        if (repeated != null) {
            if (repeated.size() != 1) {
                throw new ConflictException("Idempotency key belongs to a different accrual operation");
            }
            return accrualMapper.toResponse(repeated.getFirst());
        }

        if (!serviceComponentRepository
                .findAllByParentFacilityIdAndActiveTrueOrderBySortOrderAscIdAsc(facility.getId())
                .isEmpty()) {
            throw new ConflictException(
                    "Це пакет послуг. Створіть його через /api/accruals/package, щоб нарахувати складові окремо"
            );
        }

        if (!facility.isActive()) {
            throw new ConflictException(
                    "Неможливо створити нарахування: послуга неактивна"
            );
        }

        ReservationEntity reservation = request.reservationId() == null
                ? null
                : getReservation(request.reservationId());

        CustomerEntity recipient = request.recipientId() == null
                ? null
                : getRecipient(request.recipientId());

        FolioEntity folio = request.folioId() == null
                ? null
                : getFolioForUpdate(request.folioId());

        if (reservation == null && folio != null) {
            reservation = folio.getReservation();
        }

        validateReservationHotel(reservation, hotel);
        validateFolioCompatibility(folio, hotel, reservation);

        if (folio != null) {
            ensureFolioIsOpen(folio);
        }

        BigDecimal unitPrice = facilityPriceService
                .getPriceForDate(facility.getId(), request.serviceDate())
                .price()
                .setScale(2, RoundingMode.HALF_UP);

        BigDecimal quantity = normalizeQuantity(request.quantity());

        BigDecimal amount = unitPrice
                .multiply(quantity)
                .setScale(2, RoundingMode.HALF_UP);

        AccrualEntity accrual = AccrualEntity.builder()
                .hotel(hotel)
                .reservation(reservation)
                .recipient(recipient)
                .folio(folio)
                .facility(facility)
                .source(AccrualSource.MANUAL)
                .name(facility.getName())
                .unitPrice(unitPrice)
                .quantity(quantity)
                .amount(amount)
                .serviceDate(request.serviceDate())
                .accruedAt(LocalDateTime.now(clock))
                .idempotencyKey(request.idempotencyKey())
                .idempotencyHash(requestHash)
                .build();
        taxCalculationService.applyTaxes(accrual, facility, folio == null ? null : folio.getServiceProvider());

        if (companyFinance != null) companyFinance.validateDirect(folio, accrual.getAmount());
        AccrualEntity savedAccrual = accrualRepository.save(accrual);

        if (folio != null) {
            folio.getAccruals().add(savedAccrual);
            folio.recalculateTotalAmount();
            folioRepository.save(folio);
        }

        if (companyFinance != null) companyFinance.routeNew(List.of(savedAccrual));
        return accrualMapper.toResponse(savedAccrual);
    }
    @Transactional
    public void delete(Long id) {
        AccrualEntity accrual = accrualRepository
                .findByIdForUpdate(id)
                .orElseThrow(() -> new NotFoundException(
                        "Нарахування з ID " + id + " не знайдено"
                ));

        if (accrual.getFolio() != null) {
            throw new ConflictException(
                    "Неможливо видалити нарахування, яке вже прив'язане до Folio"
            );
        }

        accrualRepository.delete(accrual);
    }

    @Transactional
    public void cancel(Long id) {
        AccrualEntity original = accrualRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new NotFoundException(
                        "Нарахування з ID " + id + " не знайдено"
                ));
        if (original.isReversed() || original.getReversalOf() != null) {
            throw new ConflictException("Нарахування вже анульоване");
        }

        FolioEntity folio = null;
        if (original.getFolio() != null) {
            folio = folioRepository.findByIdForUpdate(original.getFolio().getId())
                    .orElseThrow(() -> new NotFoundException(
                            "Рахунок не знайдено"
                    ));
            ensureFolioIsOpen(folio);
            BigDecimal projectedTotal = folio.getTotalAmount().subtract(original.getAmount());
            if (projectedTotal.compareTo(folio.getPaidAmount()) < 0) {
                throw new ConflictException(
                        "Неможливо анулювати нарахування: сума рахунку стане меншою за сплачену"
                );
            }
        }

        original.setReversed(true);
        accrualRepository.save(original);
        if (folio != null) {
            folio.recalculateTotalAmount();
            folioRepository.save(folio);
        }
    }

    @Transactional
    public void reactivate(Long id) {
        AccrualEntity accrual = accrualRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new NotFoundException(
                        "Нарахування з ID " + id + " не знайдено"
                ));
        if (!accrual.isReversed() || accrual.getReversalOf() != null) {
            throw new ConflictException("Нарахування не є анульованим");
        }
        if (accrual.getFolio() != null) {
            FolioEntity folio = folioRepository.findByIdForUpdate(accrual.getFolio().getId())
                    .orElseThrow(() -> new NotFoundException("Рахунок не знайдено"));
            ensureFolioIsOpen(folio);
            accrual.setReversed(false);
            accrualRepository.save(accrual);
            folio.recalculateTotalAmount();
            folioRepository.save(folio);
        } else {
            accrual.setReversed(false);
            accrualRepository.save(accrual);
        }
    }

    private BigDecimal normalizeQuantity(BigDecimal quantity) {
        try {
            return quantity.setScale(3, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException exception) {
            throw new ValidationException(
                    "Кількість послуги не може мати більше трьох знаків після коми"
            );
        }
    }

    private void validateCreateRequest(AccrualRequest request) {
        if (request == null) {
            throw new ValidationException(
                    "Дані нарахування повинні бути вказані"
            );
        }

        if (request.quantity() == null
                || request.quantity().compareTo(BigDecimal.ZERO) <= 0) {
            throw new ValidationException(
                    "Кількість послуги повинна бути більшою за нуль"
            );
        }

        if (request.serviceDate() == null) {
            throw new ValidationException(
                    "Дата надання послуги повинна бути вказана"
            );
        }

        if (request.facilityId() == null) {
            throw new ValidationException(
                    "Послуга повинна бути вказана"
            );
        }

        AccrualIdempotencyService.validateKey(request.idempotencyKey());
    }

    private AccrualEntity getAccrual(Long id) {
        return accrualRepository.findById(id)
                .orElseThrow(() -> new NotFoundException(
                        "Нарахування з ID " + id + " не знайдено"
                ));
    }

    private FacilityEntity getFacility(Long id) {
        return facilityRepository.findById(id)
                .orElseThrow(() -> new NotFoundException(
                        "Послугу з ID " + id + " не знайдено"
                ));
    }

    private ReservationEntity getReservation(Long id) {
        return reservationRepository.findById(id)
                .orElseThrow(() -> new NotFoundException(
                        "Бронювання з ID " + id + " не знайдено"
                ));
    }

    private CustomerEntity getRecipient(Long id) {
        return customerRepository.findById(id)
                .orElseThrow(() -> new NotFoundException(
                        "Отримувача з ID " + id + " не знайдено"
                ));
    }

    private FolioEntity getFolioForUpdate(Long id) {
        return folioRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new NotFoundException(
                        "Folio з ID " + id + " не знайдено"
                ));
    }

    private void ensureFolioExists(Long id) {
        if (!folioRepository.existsById(id)) {
            throw new NotFoundException(
                    "Folio з ID " + id + " не знайдено"
            );
        }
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
                    "Бронювання та послуга належать до різних готелів"
            );
        }
    }

    private void validateFolioCompatibility(
            FolioEntity folio,
            HotelEntity hotel,
            ReservationEntity reservation
    ) {
        if (folio == null) {
            return;
        }

        if (!folio.getHotel().getId().equals(hotel.getId())) {
            throw new ValidationException(
                    "Folio та послуга належать до різних готелів"
            );
        }

        if (reservation != null
                && folio.getReservation() != null
                && !folio.getReservation().getId().equals(reservation.getId())) {
            throw new ValidationException(
                    "Folio та бронювання не відповідають одне одному"
            );
        }

        if (reservation != null && folio.getReservation() == null) {
            throw new ValidationException(
                    "Folio не прив'язаний до переданого бронювання"
            );
        }
    }

    private void ensureFolioIsOpen(FolioEntity folio) {
        if (folio.getStatus() == FolioStatus.CLOSED) {
            throw new ConflictException(
                    "Неможливо додати нарахування до закритого Folio"
            );
        }
    }

    public List<AccrualResponse> getUnassignedByHotelId(Long hotelId) {
        if (!hotelAccess.canAccessHotel(hotelId)) {
            throw new ForbiddenException("No access to hotel");
        }
        return accrualRepository.findAllByHotelIdAndFolioIsNull(hotelId)
                .stream()
                .map(accrualMapper::toResponse)
                .toList();
    }

    public List<AccrualResponse> getUnassignedByReservationId(Long reservationId) {
        if (!hotelAccess.canAccessReservation(reservationId)) {
            throw new ForbiddenException("No access to reservation");
        }
        return accrualRepository.findAllByReservationIdAndFolioIsNull(reservationId)
                .stream()
                .map(accrualMapper::toResponse)
                .toList();
    }
}
