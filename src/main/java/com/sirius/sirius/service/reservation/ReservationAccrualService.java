package com.sirius.sirius.service.reservation;

import com.sirius.sirius.exception.ConflictException;
import com.sirius.sirius.exception.NotFoundException;
import com.sirius.sirius.exception.ValidationException;
import com.sirius.sirius.dto.ReservationRequest;
import com.sirius.sirius.dto.RateQuoteItem;
import com.sirius.sirius.dto.RateQuoteResponse;
import com.sirius.sirius.service.billing.FacilityPriceService;
import com.sirius.sirius.service.billing.PriceService;
import com.sirius.sirius.service.billing.TaxCalculationService;
import com.sirius.sirius.service.billing.TouristTaxRuleService;
import com.sirius.sirius.store.entity.billing.AccrualEntity;
import com.sirius.sirius.store.entity.billing.FacilityEntity;
import com.sirius.sirius.store.entity.billing.PriceListEntity;
import com.sirius.sirius.store.entity.billing.PriceListItemEntity;
import com.sirius.sirius.store.entity.billing.RatePriceListEntity;
import com.sirius.sirius.store.entity.billing.ServiceComponentEntity;
import com.sirius.sirius.store.entity.billing.RateEntity;
import com.sirius.sirius.store.entity.hotel.RoomEntity;
import com.sirius.sirius.store.entity.reservation.ReservationEntity;
import com.sirius.sirius.store.enums.AccrualSource;
import com.sirius.sirius.store.enums.ComponentPriceSource;
import com.sirius.sirius.store.enums.ComponentQuantityBasis;
import com.sirius.sirius.store.enums.FacilityType;
import com.sirius.sirius.store.enums.TaxStatus;
import com.sirius.sirius.store.repository.AccrualRepository;
import com.sirius.sirius.store.repository.FacilityRepository;
import com.sirius.sirius.store.repository.PriceListItemRepository;
import com.sirius.sirius.store.repository.RatePriceListRepository;
import com.sirius.sirius.store.repository.ReservationRepository;
import com.sirius.sirius.store.repository.ServiceComponentRepository;
import com.sirius.sirius.store.repository.RateRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

@Service
@Transactional
public class ReservationAccrualService {

    private static final BigDecimal ONE_NIGHT =
            BigDecimal.ONE.setScale(3, RoundingMode.UNNECESSARY);

    private final ReservationRepository reservationRepository;
    private final AccrualRepository accrualRepository;
    private final FacilityRepository facilityRepository;
    private final PriceService priceService;
    private final FacilityPriceService facilityPriceService;
    private final ServiceComponentRepository serviceComponentRepository;
    private final RateRepository rateRepository;
    private final Clock clock;
    private final RatePriceListRepository ratePriceListRepository;
    private final PriceListItemRepository priceListItemRepository;
    private TaxCalculationService taxCalculationService = new TaxCalculationService();
    private TouristTaxRuleService touristTaxRules;
    private com.sirius.sirius.service.billing.CompanyFinanceService companyFinance;
    @Autowired(required = false) public void setCompanyFinance(com.sirius.sirius.service.billing.CompanyFinanceService service) { companyFinance = service; }

    @Autowired(required = false)
    public void setTouristTaxRules(TouristTaxRuleService touristTaxRules) {
        this.touristTaxRules = touristTaxRules;
    }

    @Autowired(required = false)
    public void setTaxCalculationService(TaxCalculationService taxCalculationService) {
        if (taxCalculationService != null) {
            this.taxCalculationService = taxCalculationService;
        }
    }

    public ReservationAccrualService(
            ReservationRepository reservationRepository,
            AccrualRepository accrualRepository,
            FacilityRepository facilityRepository,
            PriceService priceService,
            FacilityPriceService facilityPriceService,
            ServiceComponentRepository serviceComponentRepository,
            RateRepository rateRepository,
            Clock clock
    ) {
        this(
                reservationRepository,
                accrualRepository,
                facilityRepository,
                priceService,
                facilityPriceService,
                serviceComponentRepository,
                rateRepository,
                clock,
                null,
                null
        );
    }

    @Autowired
    public ReservationAccrualService(
            ReservationRepository reservationRepository,
            AccrualRepository accrualRepository,
            FacilityRepository facilityRepository,
            PriceService priceService,
            FacilityPriceService facilityPriceService,
            ServiceComponentRepository serviceComponentRepository,
            RateRepository rateRepository,
            Clock clock,
            RatePriceListRepository ratePriceListRepository,
            PriceListItemRepository priceListItemRepository
    ) {
        this.reservationRepository = reservationRepository;
        this.accrualRepository = accrualRepository;
        this.facilityRepository = facilityRepository;
        this.priceService = priceService;
        this.facilityPriceService = facilityPriceService;
        this.serviceComponentRepository = serviceComponentRepository;
        this.rateRepository = rateRepository;
        this.clock = clock;
        this.ratePriceListRepository = ratePriceListRepository;
        this.priceListItemRepository = priceListItemRepository;
    }

    @Transactional(readOnly = true)
    public RateQuoteResponse quote(
            Long rateId,
            LocalDate checkIn,
            LocalDate checkOut,
            int adults,
            int children
    ) {
        return quote(rateId, checkIn, checkOut, adults, children, TaxStatus.RESIDENT);
    }

    @Transactional(readOnly = true)
    public RateQuoteResponse quote(Long rateId, LocalDate checkIn, LocalDate checkOut,
                                   int adults, int children, TaxStatus taxStatus) {
        if (checkIn == null || checkOut == null || !checkOut.isAfter(checkIn)
                || ChronoUnit.DAYS.between(checkIn, checkOut) > 366 || adults < 1 || children < 0) {
            throw new ValidationException("Вкажіть коректний період і кількість гостей для розрахунку тарифу");
        }
        RateEntity rate = rateRepository.findById(rateId)
                .orElseThrow(() -> new NotFoundException("Тариф не знайдено: " + rateId));
        RoomEntity room = new RoomEntity();
        room.setHotel(rate.getCategory().getHotel());
        ReservationEntity estimate = new ReservationEntity();
        estimate.setRate(rate);
        estimate.setRoom(room);
        estimate.setCheckIn(checkIn.atStartOfDay());
        estimate.setCheckOut(checkOut.atStartOfDay());
        estimate.setAdults(adults);
        estimate.setChildren(children);
        estimate.setTaxStatus(taxStatus);
        List<ServiceComponentEntity> components = serviceComponentRepository
                .findAllByRateIdAndActiveTrueOrderBySortOrderAscIdAsc(rateId);
        if (components.isEmpty()) {
            throw new ConflictException("У тарифі не налаштовано складових для розрахунку");
        }
        List<AccrualEntity> lines = createComponentAccruals(estimate, checkIn, components, new HashMap<>());
        if (lines.isEmpty()) {
            throw new ConflictException("У тарифі немає включених складових для нарахування");
        }
        List<RateQuoteItem> items = lines.stream()
                .map(line -> new RateQuoteItem(
                        line.getFacility() == null ? null : line.getFacility().getId(),
                        line.getName(),
                        line.getServiceDate(),
                        line.getUnitPrice(),
                        line.getQuantity(),
                        line.getAmount(),
                        line.isIncludedComponent(),
                        line.getServiceComponent() == null ? null : line.getServiceComponent().getId()
                )).toList();
        BigDecimal total = lines.stream().map(AccrualEntity::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, RoundingMode.HALF_UP);
        return new RateQuoteResponse(rate.getId(), rate.getCurrency(),
                Math.toIntExact(ChronoUnit.DAYS.between(checkIn, checkOut)), total, items);
    }

    public void create(ReservationEntity reservation, ReservationRequest request) {
        ReservationEntity lockedReservation = lockReservation(reservation);

        validateReservation(lockedReservation);

        boolean alreadyCreated = accrualRepository
                .findAllByReservationId(lockedReservation.getId())
                .stream()
                .anyMatch(this::isCurrentAutomaticAccrual);

        if (alreadyCreated) {
            throw new ConflictException(
                    "Automatic reservation accruals already exist"
            );
        }

        createAccruals(
                lockedReservation,
                lockedReservation.getCheckIn().toLocalDate()
        );
        addEarlyLateCharges(lockedReservation, request);
    }

    public void addEarlyLateCharges(
            ReservationEntity reservation,
            ReservationRequest request
    ) {
        if (request == null) {
            return;
        }
        Set<String> activeChargeNames = new HashSet<>();
        for (AccrualEntity accrual : accrualRepository.findAllByReservationId(reservation.getId())) {
            if (accrual.isActive()) {
                activeChargeNames.add(accrual.getName());
            }
        }
        if (request.earlyCheckInAccepted()) {
            addSupplementalCharge(
                    reservation,
                    FacilityType.EARLY_CHECK_IN,
                    reservation.getCheckIn().toLocalDate(),
                    activeChargeNames
            );
        }
        if (request.lateCheckOutAccepted()) {
            addSupplementalCharge(
                    reservation,
                    FacilityType.LATE_CHECK_OUT,
                    reservation.getCheckOut().toLocalDate(),
                    activeChargeNames
            );
        }
        if (request.earlyExtraNightAccepted()) {
            addExtraAccommodationNight(reservation, reservation.getCheckIn().toLocalDate().minusDays(1),
                    "Додаткова ніч перед заїздом", activeChargeNames);
        }
        if (request.lateExtraNightAccepted()) {
            addExtraAccommodationNight(reservation, reservation.getCheckOut().toLocalDate(),
                    "Додаткова ніч після виїзду", activeChargeNames);
        }
    }

    private void addExtraAccommodationNight(
            ReservationEntity reservation,
            LocalDate serviceDate,
            String name,
            Set<String> activeChargeNames
    ) {
        if (activeChargeNames.contains(name)) return;
        lodgingComponent(reservation);
        List<AccrualEntity> rows = new ArrayList<>();
        Map<Long, List<ServiceComponentEntity>> children = new HashMap<>();
        for (ServiceComponentEntity component : serviceComponentRepository
                .findAllByRateIdAndActiveTrueOrderBySortOrderAscIdAsc(reservation.getRate().getId())) {
            if (ComponentQuantityCalculator.isNightly(component.getQuantityBasis())) {
                expandComponent(reservation, component, component, serviceDate, serviceDate, BigDecimal.ONE,
                        reservation.getAdults() + reservation.getChildren(), new HashSet<>(),
                        LocalDateTime.now(clock), rows, children);
            }
        }
        for (AccrualEntity row : rows) {
            row.setName(row.getFacility().getType() == FacilityType.ACCOMMODATION
                    || row.getSourceRateComponent().getPriceSource() == ComponentPriceSource.RATE_PRICE
                    ? name : name + " — " + row.getName());
        }
        accrualRepository.saveAll(rows);
        if (companyFinance != null) companyFinance.routeNew(rows);
        activeChargeNames.add(name);
    }

    private void addSupplementalCharge(
            ReservationEntity reservation,
            FacilityType type,
            LocalDate date,
            Set<String> activeChargeNames
    ) {
        String name = type == FacilityType.EARLY_CHECK_IN
                ? "Ранній заїзд"
                : "Пізній виїзд";
        if (activeChargeNames.contains(name)) {
            return;
        }
        FacilityEntity facility = facilityRepository
                .findByHotelIdAndTypeAndActiveTrue(
                        reservation.getRoom().getHotel().getId(),
                        type
                )
                .orElseThrow(() -> new ConflictException("Налаштуйте послугу додаткового заїзду або виїзду"));
        LocalDate accommodationDate = type == FacilityType.LATE_CHECK_OUT
                ? date.minusDays(1)
                : date;
        BigDecimal nightly = resolveComponentPrice(reservation, lodgingComponent(reservation), accommodationDate)
                .orElseThrow(() -> new ConflictException("Не задано ціну проживання"))
                .setScale(2, RoundingMode.HALF_UP);
        BigDecimal percent = type == FacilityType.EARLY_CHECK_IN
                ? reservation.getRoom().getHotel().getEarlyCheckInFeePercent()
                : reservation.getRoom().getHotel().getLateCheckOutFeePercent();
        BigDecimal price = nightly.multiply(percent == null ? BigDecimal.ZERO : percent)
                .divide(BigDecimal.valueOf(100), 4, RoundingMode.HALF_UP)
                .setScale(2, RoundingMode.HALF_UP);
        AccrualEntity accrual = AccrualEntity.builder()
                .hotel(reservation.getRoom().getHotel()).reservation(reservation).facility(facility)
                .source(AccrualSource.AUTOMATIC).name(name)
                .unitPrice(price).quantity(ONE_NIGHT).amount(price).serviceDate(date)
                .accruedAt(LocalDateTime.now(clock)).build();
        taxCalculationService.applyTaxes(accrual, facility, null);
        accrualRepository.save(accrual);
        if (companyFinance != null) companyFinance.routeNew(List.of(accrual));
        activeChargeNames.add(name);
    }

    private ServiceComponentEntity lodgingComponent(ReservationEntity reservation) {
        return serviceComponentRepository.findAllByRateIdAndActiveTrueOrderBySortOrderAscIdAsc(reservation.getRate().getId())
                .stream().filter(c -> c.getFacility().getType() == FacilityType.ACCOMMODATION
                        || c.getPriceSource() == ComponentPriceSource.RATE_PRICE).findFirst()
                .orElseThrow(() -> new ConflictException("Додайте до тарифу послугу типу «Проживання»"));
    }

    public void createFromDate(
            ReservationEntity reservation,
            LocalDate startDate
    ) {
        if (startDate == null) {
            throw new ValidationException(
                    "Accrual start date must be specified"
            );
        }

        ReservationEntity lockedReservation = lockReservation(reservation);

        validateReservation(lockedReservation);

        LocalDate effectiveStartDate = startDate.isAfter(
                lockedReservation.getCheckIn().toLocalDate()
        )
                ? startDate
                : lockedReservation.getCheckIn().toLocalDate();

        LocalDate checkOut = lockedReservation.getCheckOut().toLocalDate();

        if (!effectiveStartDate.isBefore(checkOut)) {
            return;
        }

        boolean alreadyCreated = accrualRepository
                .findAllByReservationId(lockedReservation.getId())
                .stream()
                .filter(this::isCurrentAutomaticAccrual)
                .anyMatch(accrual ->
                        !accrual.getServiceDate().isBefore(effectiveStartDate)
                );

        if (alreadyCreated) {
            throw new ConflictException(
                    "Automatic reservation accruals already exist "
                            + "for the requested period"
            );
        }

        createAccruals(lockedReservation, effectiveStartDate);
    }

    private ReservationEntity lockReservation(
            ReservationEntity reservation
    ) {
        if (reservation == null || reservation.getId() == null) {
            throw new ValidationException(
                    "Reservation must be saved before accrual creation"
            );
        }

        return reservationRepository
                .findByIdForUpdate(reservation.getId())
                .orElseThrow(() ->
                        new NotFoundException(
                                "Reservation not found: " + reservation.getId()
                        )
                );
    }

    private void createAccruals(
            ReservationEntity reservation,
            LocalDate startDate
    ) {
        List<AccrualEntity> accruals = new ArrayList<>();
        Map<Long, List<ServiceComponentEntity>> childrenByFacility = new HashMap<>();

        List<ServiceComponentEntity> rateComponents = serviceComponentRepository
                .findAllByRateIdAndActiveTrueOrderBySortOrderAscIdAsc(reservation.getRate().getId());
        if (rateComponents.isEmpty()) {
            throw new ConflictException("У тарифі не налаштовано складових для нарахування");
        }
        accruals.addAll(createComponentAccruals(reservation, startDate, rateComponents, childrenByFacility));
        if (accruals.isEmpty()) {
            throw new ConflictException("У тарифі немає оплачуваних складових для нарахування");
        }

        if (!accruals.isEmpty()) {
            accrualRepository.saveAll(accruals);
            if (companyFinance != null) companyFinance.routeNew(accruals);
        }
    }

    private List<AccrualEntity> createComponentAccruals(
            ReservationEntity reservation,
            LocalDate startDate,
            List<ServiceComponentEntity> components,
            Map<Long, List<ServiceComponentEntity>> childrenByFacility
    ) {
        List<AccrualEntity> accruals = new ArrayList<>();
        LocalDate checkOut = reservation.getCheckOut().toLocalDate();
        int guests = reservation.getAdults() + reservation.getChildren();
        LocalDateTime accruedAt = LocalDateTime.now(clock);
        for (ServiceComponentEntity component : components) {
            for (LocalDate date = startDate; date.isBefore(checkOut); date = date.plusDays(1)) {
                expandComponent(reservation, component, component, date, reservation.getCheckIn().toLocalDate(), BigDecimal.ONE,
                        guests, new HashSet<>(), accruedAt, accruals, childrenByFacility);
            }
        }
        if (touristTaxRules != null) accruals.addAll(touristTaxRules.calculate(reservation, startDate, accruals));
        return accruals;
    }

    private void expandComponent(
            ReservationEntity reservation,
            ServiceComponentEntity component,
            ServiceComponentEntity sourceRateComponent,
            LocalDate date,
            LocalDate firstDate,
            BigDecimal parentQuantity,
            int guests,
            Set<Long> path,
            LocalDateTime accruedAt,
            List<AccrualEntity> accruals,
            Map<Long, List<ServiceComponentEntity>> childrenByFacility
    ) {
        if (!ComponentQuantityCalculator.isNightly(component.getQuantityBasis()) && !date.equals(firstDate)) return;
        FacilityEntity facility = component.getFacility();
        if (facility.isTouristTax()) {
            TaxStatus status = reservation.getTaxStatus() == null ? TaxStatus.RESIDENT : reservation.getTaxStatus();
            if (status == TaxStatus.EXEMPT || facility.getTaxStatus() != status) return;
        }
        Long facilityId = component.getFacility().getId();
        if (!path.add(facilityId)) {
            throw new ConflictException("Цикл в складі пакетної послуги: " + facilityId);
        }

        BigDecimal packageQuantity = componentQuantity(
                component, reservation, parentQuantity
        );
        List<ServiceComponentEntity> children = childrenByFacility.computeIfAbsent(
                facilityId,
                serviceComponentRepository::findAllByParentFacilityIdAndActiveTrueOrderBySortOrderAscIdAsc
        );

        if (!children.isEmpty()) {
            for (ServiceComponentEntity child : children) {
                expandComponent(reservation, child, sourceRateComponent, date, firstDate, packageQuantity,
                        guests, new HashSet<>(path), accruedAt, accruals, childrenByFacility);
            }
        } else {
            if (packageQuantity.signum() <= 0) {
                return;
            }
            Optional<BigDecimal> unitPriceOpt = resolveComponentPrice(reservation, component, date);
            if (unitPriceOpt.isEmpty()) {
                return;
            }
            BigDecimal unitPrice = unitPriceOpt.get();
            BigDecimal quantity = packageQuantity.setScale(3, RoundingMode.HALF_UP);
            BigDecimal amount = unitPrice.multiply(quantity).setScale(2, RoundingMode.HALF_UP);
            AccrualEntity accrual = AccrualEntity.builder()
                    .hotel(reservation.getRoom().getHotel())
                    .reservation(reservation)
                    .facility(component.getFacility())
                    .serviceComponent(component)
                    .sourceRateComponent(sourceRateComponent)
                    .includedComponent(component.isIncluded())
                    .componentPriceSource(component.getPriceSource())
                    .componentQuantityBasis(component.getQuantityBasis())
                    .componentMultiplier(component.getMultiplier())
                    .source(AccrualSource.AUTOMATIC)
                    .name(component.getFacility().getName())
                    .unitPrice(unitPrice)
                    .quantity(quantity)
                    .amount(amount)
                    .serviceDate(date)
                    .accruedAt(accruedAt)
                    .build();
            taxCalculationService.applyTaxes(accrual, component.getFacility(), null);
            accruals.add(accrual);
        }
    }

    private BigDecimal componentQuantity(
            ServiceComponentEntity component,
            ReservationEntity reservation,
            BigDecimal parentQuantity
    ) {
        return ComponentQuantityCalculator.quantity(component.getQuantityBasis(), component.getMultiplier(),
                reservation.getAdults(), reservation.getChildren(), parentQuantity);
    }

    private Optional<BigDecimal> resolveComponentPrice(
            ReservationEntity reservation,
            ServiceComponentEntity component,
            LocalDate date
    ) {
        if (component.getPriceSource() == ComponentPriceSource.LEGACY_FACILITY_PRICE) {
            return Optional.of(facilityPriceService.getPriceForDate(component.getFacility().getId(), date).price());
        }
        if (ratePriceListRepository != null && priceListItemRepository != null) {
            Optional<RatePriceListEntity> activeOpt = com.sirius.sirius.service.billing.PriceListService.pickBestAssignment(
                    ratePriceListRepository.findApplicablePriceLists(reservation.getRate().getId(), date), date
            );
            if (activeOpt.isPresent()) {
                PriceListEntity priceList = activeOpt.get().getPriceList();
                return switch (component.getPriceSource()) {
                    case RATE_PRICE -> Optional.of(priceList.getBasePrice());
                    case FACILITY_PRICE -> {
                        Optional<BigDecimal> price = priceListItemRepository
                                .findByPriceListIdAndFacilityId(priceList.getId(), component.getFacility().getId())
                                .map(PriceListItemEntity::getPrice);
                        if (price.isEmpty() && (component.getFacility().isTouristTax()
                                || component.getFacility().getType() == FacilityType.ACCOMMODATION)) {
                            throw new ConflictException("У прайскуранті не задано ціну послуги «" + component.getFacility().getName() + "»");
                        }
                        yield price;
                    }
                    case LEGACY_FACILITY_PRICE -> throw new IllegalStateException("Legacy price already resolved");
                    case NONE -> throw new ConflictException("У складової без ціни не налаштовано дочірніх послуг");
                };
            }
        }
        if (component.getFacility().isTouristTax()) {
            throw new ConflictException("Для туристичного збору призначте прайскурант на дату " + date);
        }
        if (component.getFacility().getType() == FacilityType.ACCOMMODATION) {
            return Optional.of(priceService.getPriceAmountForDate(reservation.getRate().getId(), date));
        }
        return Optional.of(componentPrice(reservation, component, date));
    }

    private BigDecimal componentPrice(
            ReservationEntity reservation,
            ServiceComponentEntity component,
            LocalDate date
    ) {
        return switch (component.getPriceSource()) {
            case RATE_PRICE -> priceService.getPriceAmountForDate(reservation.getRate().getId(), date);
            case FACILITY_PRICE -> facilityPriceService
                    .getPriceForDate(component.getFacility().getId(), date).price();
            case LEGACY_FACILITY_PRICE -> facilityPriceService
                    .getPriceForDate(component.getFacility().getId(), date).price();
            case NONE -> throw new ConflictException("У складової без ціни не налаштовано дочірніх послуг");
        };
    }

    private boolean isCurrentAutomaticAccrual(
            AccrualEntity accrual
    ) {
        if (accrual.isReversed() || accrual.getReversalOf() != null) {
            return false;
        }

        if (accrual.getSource() == AccrualSource.AUTOMATIC) {
            return true;
        }

        if (accrual.getSource() == AccrualSource.MANUAL) {
            return false;
        }

        FacilityEntity facility = accrual.getFacility();

        return facility == null
                || facility.isTouristTax();
    }

    private void validateReservation(ReservationEntity reservation) {
        if (reservation.getRoom() == null
                || reservation.getRoom().getHotel() == null
                || reservation.getRoom().getHotel().getId() == null) {
            throw new ValidationException(
                    "Reservation room and hotel must be specified"
            );
        }

        if (reservation.getRate() == null
                || reservation.getRate().getId() == null) {
            throw new ValidationException(
                    "Reservation rate must be specified"
            );
        }

        if (reservation.getCheckIn() == null
                || reservation.getCheckOut() == null) {
            throw new ValidationException(
                    "Reservation check-in and check-out must be specified"
            );
        }

        if (reservation.getAdults() == null
                || reservation.getChildren() == null) {
            throw new ValidationException(
                    "Reservation guest count must be specified"
            );
        }

        if (reservation.getAdults() + reservation.getChildren() <= 0) {
            throw new ValidationException(
                    "Reservation must have at least one guest"
            );
        }

        if (!reservation.getCheckOut().isAfter(
                reservation.getCheckIn()
        )) {
            throw new ValidationException(
                    "Check-out must be after check-in"
            );
        }
    }
}
