package com.sirius.sirius.service.billing;

import com.sirius.sirius.dto.AccrualResponse;
import com.sirius.sirius.dto.PackageAccrualRequest;
import com.sirius.sirius.exception.ConflictException;
import com.sirius.sirius.exception.NotFoundException;
import com.sirius.sirius.exception.ValidationException;
import com.sirius.sirius.mappers.AccrualMapper;
import com.sirius.sirius.store.entity.billing.AccrualEntity;
import com.sirius.sirius.store.entity.billing.FacilityEntity;
import com.sirius.sirius.store.entity.billing.FolioEntity;
import com.sirius.sirius.store.entity.billing.CustomerEntity;
import com.sirius.sirius.store.entity.billing.ServiceComponentEntity;
import com.sirius.sirius.store.entity.reservation.ReservationEntity;
import com.sirius.sirius.store.enums.AccrualSource;
import com.sirius.sirius.store.enums.ComponentPriceSource;
import com.sirius.sirius.store.enums.ComponentQuantityBasis;
import com.sirius.sirius.store.enums.FolioStatus;
import com.sirius.sirius.service.reservation.ComponentQuantityCalculator;
import com.sirius.sirius.store.repository.AccrualRepository;
import com.sirius.sirius.store.repository.FacilityRepository;
import com.sirius.sirius.store.repository.FolioRepository;
import com.sirius.sirius.store.repository.CustomerRepository;
import com.sirius.sirius.store.repository.ReservationRepository;
import com.sirius.sirius.store.repository.ServiceComponentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Transactional
public class FacilityPackageAccrualService {

    private final FacilityRepository facilityRepository;
    private final ServiceComponentRepository componentRepository;
    private final ReservationRepository reservationRepository;
    private final FolioRepository folioRepository;
    private final CustomerRepository customerRepository;
    private final AccrualRepository accrualRepository;
    private CompanyFinanceService companyFinance;
    @org.springframework.beans.factory.annotation.Autowired(required = false) public void setCompanyFinance(CompanyFinanceService service) { companyFinance = service; }
    private final FacilityPriceService facilityPriceService;
    private final AccrualMapper accrualMapper;
    private final Clock clock;
    private final AccrualIdempotencyService idempotencyService;
    private final TaxCalculationService taxCalculationService;

    public List<AccrualResponse> create(PackageAccrualRequest request) {
        if (request == null || request.serviceDate() == null || request.quantity() == null
                || request.quantity().signum() <= 0) {
            throw new ValidationException("Потрібно вказати дату, послугу та додатну кількість пакета");
        }
        AccrualIdempotencyService.validateKey(request.idempotencyKey());
        FacilityEntity packageFacility = facilityRepository.findById(request.facilityId())
                .orElseThrow(() -> new NotFoundException("Пакет послуг не знайдено"));
        Long hotelId = packageFacility.getHotel().getId();
        String requestHash = AccrualIdempotencyService.fingerprint(
                "package", request.facilityId(), request.reservationId(), request.recipientId(),
                request.folioId(), request.serviceDate(), request.quantity(), request.guestCount());
        List<AccrualEntity> repeated = idempotencyService.findExisting(
                hotelId, request.idempotencyKey(), requestHash);
        if (repeated != null) return repeated.stream().map(accrualMapper::toResponse).toList();

        if (!packageFacility.isActive()) throw new ConflictException("Пакет послуг неактивний");
        List<ServiceComponentEntity> roots = componentRepository
                .findAllByParentFacilityIdAndActiveTrueOrderBySortOrderAscIdAsc(packageFacility.getId());
        if (roots.isEmpty()) throw new ValidationException("У пакета не налаштовано складових послуг");

        ReservationEntity reservation = request.reservationId() == null ? null
                : reservationRepository.findById(request.reservationId())
                .orElseThrow(() -> new NotFoundException("Бронювання не знайдено"));
        FolioEntity folio = request.folioId() == null ? null
                : folioRepository.findByIdForUpdate(request.folioId())
                .orElseThrow(() -> new NotFoundException("Folio не знайдено"));
        if (reservation == null && folio != null) reservation = folio.getReservation();
        if (folio != null && folio.getStatus() != FolioStatus.OPEN) {
            throw new ConflictException("До закритого Folio неможливо додати нарахування");
        }
        if (reservation != null && !reservation.getRoom().getHotel().getId().equals(hotelId)) {
            throw new ValidationException("Пакет і бронювання належать до різних готелів");
        }
        if (reservation != null && (request.serviceDate().isBefore(reservation.getCheckIn().toLocalDate())
                || !request.serviceDate().isBefore(reservation.getCheckOut().toLocalDate()))) {
            throw new ValidationException("Дата послуги має входити до періоду проживання");
        }
        if (folio != null && !folio.getHotel().getId().equals(hotelId)) {
            throw new ValidationException("Пакет і Folio належать до різних готелів");
        }
        if (reservation != null && folio != null) {
            if (folio.getReservation() == null
                    || !folio.getReservation().getId().equals(reservation.getId())) {
                throw new ValidationException("Folio та бронювання не відповідають одне одному");
            }
        }
        CustomerEntity recipient = request.recipientId() == null ? null
                : customerRepository.findById(request.recipientId())
                .orElseThrow(() -> new NotFoundException("Отримувача не знайдено"));

        int guests = request.guestCount() != null ? request.guestCount()
                : reservation == null ? 0 : reservation.getAdults() + reservation.getChildren();
        LocalDateTime accruedAt = LocalDateTime.now(clock);
        List<AccrualEntity> rows = new ArrayList<>();
        Map<Long, List<ServiceComponentEntity>> childrenByFacility = new HashMap<>();
        for (ServiceComponentEntity root : roots) {
            expand(root, request, reservation, recipient, folio, guests, request.quantity(),
                    new HashSet<>(), accruedAt, rows, childrenByFacility);
        }
        if (rows.isEmpty()) throw new ValidationException("Пакет не містить оплачуваних складових");
        rows.forEach(row -> {
            row.setIdempotencyKey(request.idempotencyKey());
            row.setIdempotencyHash(requestHash);
        });
        if (companyFinance != null) companyFinance.validateDirect(folio, rows.stream().map(AccrualEntity::getAmount).reduce(java.math.BigDecimal.ZERO, java.math.BigDecimal::add));
        List<AccrualEntity> saved = accrualRepository.saveAll(rows);
        if (folio != null) {
            for (AccrualEntity accrual : saved) {
                accrual.setFolio(folio);
                folio.getAccruals().add(accrual);
            }
            folio.recalculateTotalAmount();
            folioRepository.save(folio);
        }
        if (companyFinance != null) companyFinance.routeNew(saved);
        return saved.stream().map(accrualMapper::toResponse).toList();
    }

    private void expand(
            ServiceComponentEntity component,
            PackageAccrualRequest request,
            ReservationEntity reservation,
            CustomerEntity recipient,
            FolioEntity folio,
            int guests,
            BigDecimal parentQuantity,
            Set<Long> path,
            LocalDateTime accruedAt,
            List<AccrualEntity> rows,
            Map<Long, List<ServiceComponentEntity>> childrenByFacility
    ) {
        Long facilityId = component.getFacility().getId();
        if (!path.add(facilityId)) throw new ConflictException("Виявлено цикл у пакеті послуг");
        BigDecimal quantity = componentQuantity(component, parentQuantity, guests, reservation);
        List<ServiceComponentEntity> children = childrenByFacility.computeIfAbsent(
                facilityId,
                componentRepository::findAllByParentFacilityIdAndActiveTrueOrderBySortOrderAscIdAsc
        );
        if (!children.isEmpty()) {
            for (ServiceComponentEntity child : children) {
                expand(child, request, reservation, recipient, folio, guests, quantity,
                        new HashSet<>(path), accruedAt, rows, childrenByFacility);
            }
            return;
        }
        if (quantity.signum() <= 0) return;
        if (component.getPriceSource() != ComponentPriceSource.FACILITY_PRICE) {
            throw new ValidationException("Ручний пакет повинен мати ціну послуги для кожної складової");
        }
        BigDecimal unitPrice = facilityPriceService
                .getPriceForDate(facilityId, request.serviceDate()).price()
                .setScale(2, RoundingMode.HALF_UP);
        BigDecimal normalizedQuantity = quantity.setScale(3, RoundingMode.HALF_UP);
        BigDecimal amount = unitPrice.multiply(normalizedQuantity).setScale(2, RoundingMode.HALF_UP);
        AccrualEntity accrual = AccrualEntity.builder()
                .hotel(component.getFacility().getHotel())
                .reservation(reservation)
                .recipient(recipient)
                .folio(folio)
                .facility(component.getFacility())
                .serviceComponent(component)
                .includedComponent(component.isIncluded())
                .componentPriceSource(component.getPriceSource())
                .componentQuantityBasis(component.getQuantityBasis())
                .componentMultiplier(component.getMultiplier())
                .source(AccrualSource.MANUAL)
                .name(component.getFacility().getName())
                .unitPrice(unitPrice)
                .quantity(normalizedQuantity)
                .amount(amount)
                .serviceDate(request.serviceDate())
                .accruedAt(accruedAt)
                .build();
        taxCalculationService.applyTaxes(
                accrual,
                component.getFacility(),
                folio == null ? null : folio.getServiceProvider()
        );
        rows.add(accrual);
    }

    private BigDecimal componentQuantity(
            ServiceComponentEntity component,
            BigDecimal parentQuantity,
            int guests,
            ReservationEntity reservation
    ) {
        ComponentQuantityBasis basis = component.getQuantityBasis();
        if (reservation == null && (basis == ComponentQuantityBasis.ADULTS || basis == ComponentQuantityBasis.CHILDREN
                || basis == ComponentQuantityBasis.ADULT_NIGHTS || basis == ComponentQuantityBasis.CHILD_NIGHTS)) {
            throw new ValidationException("Для правила дорослих або дітей потрібне бронювання");
        }
        int adults = reservation == null ? guests : reservation.getAdults();
        int children = reservation == null ? 0 : reservation.getChildren();
        if (basis == ComponentQuantityBasis.GUESTS || basis == ComponentQuantityBasis.GUEST_NIGHTS
                || basis == ComponentQuantityBasis.PER_GUEST || basis == ComponentQuantityBasis.PER_GUEST_PER_NIGHT) {
            adults = guests;
            children = 0;
        }
        return ComponentQuantityCalculator.quantity(basis, component.getMultiplier(), adults, children, parentQuantity)
                .multiply(basis == ComponentQuantityBasis.PARENT_MULTIPLIER ? BigDecimal.ONE : parentQuantity);
    }
}
