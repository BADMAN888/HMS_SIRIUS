package com.sirius.sirius.service.billing;

import com.sirius.sirius.dto.*;
import com.sirius.sirius.exception.ConflictException;
import com.sirius.sirius.exception.NotFoundException;
import com.sirius.sirius.exception.ValidationException;
import com.sirius.sirius.security.HotelAccessService;
import com.sirius.sirius.store.entity.billing.*;
import com.sirius.sirius.store.entity.hotel.HotelEntity;
import com.sirius.sirius.store.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional
public class PriceListService {

    private static final String ALL_DAYS = "1,2,3,4,5,6,7";

    private final PriceListRepository priceListRepository;
    private final PriceListItemRepository priceListItemRepository;
    private final RatePriceListRepository ratePriceListRepository;
    private final PriceRepository priceRepository;
    private final HotelRepository hotelRepository;
    private final FacilityRepository facilityRepository;
    private final RateRepository rateRepository;
    private final HotelAccessService hotelAccess;

    @Transactional(readOnly = true)
    public List<PriceListResponse> getAllByHotel(Long hotelId) {
        requireHotelAccess(hotelId);
        return priceListRepository.findAllByHotelIdOrderByNameAsc(hotelId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public PriceListResponse getById(Long id) {
        return toResponse(findPriceList(id));
    }

    public PriceListResponse create(PriceListRequest request) {
        requireHotelAccess(request.hotelId());
        HotelEntity hotel = hotelRepository.findById(request.hotelId())
                .orElseThrow(() -> new NotFoundException("╨У╨╛╤В╨╡╨╗╤М ╨╜╨╡ ╨╖╨╜╨░╨╣╨┤╨╡╨╜╨╛: " + request.hotelId()));

        String normalizedName = request.name().trim();
        if (priceListRepository.existsByHotelIdAndName(hotel.getId(), normalizedName)) {
            throw new ConflictException("╨Я╤А╨░╨╣╤Б╨║╤Г╤А╨░╨╜╤В ╨╖ ╨╜╨░╨╖╨▓╨╛╤О ┬л" + normalizedName + "┬╗ ╨▓╨╢╨╡ ╤Ц╤Б╨╜╤Г╤Ф ╤Г ╤Ж╤М╨╛╨╝╤Г ╨│╨╛╤В╨╡╨╗╤Ц");
        }

        PriceListEntity entity = PriceListEntity.builder()
                .hotel(hotel)
                .name(normalizedName)
                .description(request.description() == null ? null : request.description().trim())
                .currency(request.currency().trim().toUpperCase())
                .basePrice(request.basePrice().setScale(2, RoundingMode.HALF_UP))
                .active(request.active())
                .build();

        return toResponse(priceListRepository.save(entity));
    }

    public PriceListResponse update(Long id, PriceListRequest request) {
        PriceListEntity entity = findPriceList(id);
        requireHotelAccess(request.hotelId());

        if (!entity.getHotel().getId().equals(request.hotelId())) {
            throw new ValidationException("╨Э╨╡ ╨╝╨╛╨╢╨╜╨░ ╨╖╨╝╤Ц╨╜╨╕╤В╨╕ ╨│╨╛╤В╨╡╨╗╤М ╨┐╤А╨░╨╣╤Б╨║╤Г╤А╨░╨╜╤В╨░");
        }

        String normalizedName = request.name().trim();
        if (priceListRepository.existsByHotelIdAndNameAndIdNot(entity.getHotel().getId(), normalizedName, id)) {
            throw new ConflictException("╨Я╤А╨░╨╣╤Б╨║╤Г╤А╨░╨╜╤В ╨╖ ╨╜╨░╨╖╨▓╨╛╤О ┬л" + normalizedName + "┬╗ ╨▓╨╢╨╡ ╤Ц╤Б╨╜╤Г╤Ф ╤Г ╤Ж╤М╨╛╨╝╤Г ╨│╨╛╤В╨╡╨╗╤Ц");
        }

        entity.setName(normalizedName);
        entity.setDescription(request.description() == null ? null : request.description().trim());
        entity.setCurrency(request.currency().trim().toUpperCase());
        entity.setBasePrice(request.basePrice().setScale(2, RoundingMode.HALF_UP));
        entity.setActive(request.active());

        return toResponse(priceListRepository.save(entity));
    }

    public void deactivate(Long id) {
        PriceListEntity entity = findPriceList(id);
        entity.setActive(false);
    }

    public PriceListResponse clonePriceList(Long id, ClonePriceListRequest request) {
        PriceListEntity source = findPriceList(id);
        String newName = request.name().trim();
        if (priceListRepository.existsByHotelIdAndName(source.getHotel().getId(), newName)) {
            throw new ConflictException("╨Я╤А╨░╨╣╤Б╨║╤Г╤А╨░╨╜╤В ╨╖ ╨╜╨░╨╖╨▓╨╛╤О ┬л" + newName + "┬╗ ╨▓╨╢╨╡ ╤Ц╤Б╨╜╤Г╤Ф ╤Г ╤Ж╤М╨╛╨╝╤Г ╨│╨╛╤В╨╡╨╗╤Ц");
        }

        BigDecimal newBase = adjustAmount(
                source.getBasePrice(),
                request.percentDelta(),
                request.fixedDelta(),
                request.roundTo(),
                new BigDecimal("0.01")
        );

        PriceListEntity cloned = priceListRepository.save(PriceListEntity.builder()
                .hotel(source.getHotel())
                .name(newName)
                .description(source.getDescription())
                .currency(source.getCurrency())
                .basePrice(newBase)
                .active(true)
                .build());

        List<PriceListItemEntity> sourceItems = priceListItemRepository.findAllByPriceListIdOrderByIdAsc(source.getId());
        for (PriceListItemEntity item : sourceItems) {
            BigDecimal adjustedItemPrice = adjustAmount(
                    item.getPrice(),
                    request.percentDelta(),
                    request.fixedDelta(),
                    request.roundTo(),
                    BigDecimal.ZERO
            );
            priceListItemRepository.save(PriceListItemEntity.builder()
                    .priceList(cloned)
                    .facility(item.getFacility())
                    .price(adjustedItemPrice)
                    .build());
        }

        return toResponse(cloned);
    }

    public PriceListResponse adjustPrices(Long id, AdjustPriceListRequest request) {
        PriceListEntity entity = findPriceList(id);
        if (!request.includeBasePrice() && !request.includeItems()) {
            throw new ValidationException("╨Ю╨▒╨╡╤А╤Ц╤В╤М ╤Е╨╛╤З╨░ ╨▒ ╨▒╨░╨╖╨╛╨▓╤Г ╤Ж╤Ц╨╜╤Г ╨░╨▒╨╛ ╨┐╨╛╤Б╨╗╤Г╨│╨╕ ╨┤╨╗╤П ╨║╨╛╤А╨╕╨│╤Г╨▓╨░╨╜╨╜╤П");
        }

        if (request.includeBasePrice()) {
            entity.setBasePrice(adjustAmount(
                    entity.getBasePrice(),
                    request.percentDelta(),
                    request.fixedDelta(),
                    request.roundTo(),
                    new BigDecimal("0.01")
            ));
            priceListRepository.save(entity);
        }

        if (request.includeItems()) {
            List<PriceListItemEntity> items = priceListItemRepository.findAllByPriceListIdOrderByIdAsc(entity.getId());
            for (PriceListItemEntity item : items) {
                item.setPrice(adjustAmount(
                        item.getPrice(),
                        request.percentDelta(),
                        request.fixedDelta(),
                        request.roundTo(),
                        BigDecimal.ZERO
                ));
            }
            priceListItemRepository.saveAll(items);
        }

        return toResponse(entity);
    }

    public PriceListItemResponse upsertItem(Long priceListId, PriceListItemRequest request) {
        PriceListEntity priceList = findPriceList(priceListId);
        FacilityEntity facility = facilityRepository.findById(request.facilityId())
                .orElseThrow(() -> new NotFoundException("╨Я╨╛╤Б╨╗╤Г╨│╤Г ╨╜╨╡ ╨╖╨╜╨░╨╣╨┤╨╡╨╜╨╛: " + request.facilityId()));

        if (!facility.getHotel().getId().equals(priceList.getHotel().getId())) {
            throw new ValidationException("╨Я╨╛╤Б╨╗╤Г╨│╨░ ╨╜╨░╨╗╨╡╨╢╨╕╤В╤М ╤Ц╨╜╤И╨╛╨╝╤Г ╨│╨╛╤В╨╡╨╗╤О");
        }
        if (!facility.isActive()) {
            throw new ConflictException("╨Э╨╡╨╝╨╛╨╢╨╗╨╕╨▓╨╛ ╨┤╨╛╨┤╨░╤В╨╕ ╨╜╨╡╨░╨║╤В╨╕╨▓╨╜╤Г ╨┐╨╛╤Б╨╗╤Г╨│╤Г ╨┤╨╛ ╨┐╤А╨░╨╣╤Б╨║╤Г╤А╨░╨╜╤В╨░");
        }

        BigDecimal normalizedPrice = request.price().setScale(2, RoundingMode.HALF_UP);
        PriceListItemEntity item = priceListItemRepository
                .findByPriceListIdAndFacilityId(priceListId, facility.getId())
                .orElseGet(() -> PriceListItemEntity.builder()
                        .priceList(priceList)
                        .facility(facility)
                        .build());
        item.setPrice(normalizedPrice);

        return toItemResponse(priceListItemRepository.save(item));
    }

    public void removeItem(Long priceListId, Long facilityId) {
        findPriceList(priceListId);
        priceListItemRepository.deleteByPriceListIdAndFacilityId(priceListId, facilityId);
    }

    @Transactional(readOnly = true)
    public List<RatePriceListResponse> getRateAssignments(Long rateId) {
        findRate(rateId);
        return ratePriceListRepository.findAllByRateIdOrderByValidFromDesc(rateId)
                .stream()
                .map(this::toRateAssignmentResponse)
                .toList();
    }

    public RatePriceListResponse assignToRate(Long rateId, RatePriceListRequest request) {
        RateEntity rate = findRate(rateId);
        PriceListEntity priceList = findPriceList(request.priceListId());

        Long rateHotelId = rate.getCategory().getHotel().getId();
        if (!priceList.getHotel().getId().equals(rateHotelId)) {
            throw new ValidationException("╨Я╤А╨░╨╣╤Б╨║╤Г╤А╨░╨╜╤В ╤Ц ╤В╨░╤А╨╕╤Д ╨╜╨░╨╗╨╡╨╢╨░╤В╤М ╤А╤Ц╨╖╨╜╨╕╨╝ ╨│╨╛╤В╨╡╨╗╤П╨╝");
        }
        if (!priceList.isActive()) {
            throw new ConflictException("╨Э╨╡╨╝╨╛╨╢╨╗╨╕╨▓╨╛ ╨┐╤А╨╕╨▓тАЩ╤П╨╖╨░╤В╨╕ ╨╜╨╡╨░╨║╤В╨╕╨▓╨╜╨╕╨╣ ╨┐╤А╨░╨╣╤Б╨║╤Г╤А╨░╨╜╤В ╨┤╨╛ ╤В╨░╤А╨╕╤Д╤Г");
        }
        if (request.validTo() != null && request.validTo().isBefore(request.validFrom())) {
            throw new ValidationException("╨Ф╨░╤В╨░ ╨╖╨░╨▓╨╡╤А╤И╨╡╨╜╨╜╤П ╨╜╨╡ ╨╝╨╛╨╢╨╡ ╨▒╤Г╤В╨╕ ╤А╨░╨╜╤Ц╤И╨╡ ╨┤╨░╤В╨╕ ╨┐╨╛╤З╨░╤В╨║╤Г");
        }

        int priority = request.priority() == null ? 0 : request.priority();
        Set<Integer> requestedDays = normalizeDays(request.daysOfWeek());
        String daysString = formatDays(requestedDays);

        List<RatePriceListEntity> existing = ratePriceListRepository.findAllByRateIdOrderByValidFromDesc(rateId);
        for (RatePriceListEntity other : existing) {
            if (other.getPriority() != priority) {
                continue;
            }
            if (!datesOverlap(other.getValidFrom(), other.getValidTo(), request.validFrom(), request.validTo())) {
                continue;
            }
            Set<Integer> otherDays = parseDays(other.getDaysOfWeek());
            if (!Collections.disjoint(requestedDays, otherDays)) {
                throw new ConflictException(
                        "╨Я╨╡╤А╤Ц╨╛╨┤ ╨┤╤Ц╤Ч ╤В╨░ ╨┤╨╜╤Ц ╤В╨╕╨╢╨╜╤П ╨┐╨╡╤А╨╡╤В╨╕╨╜╨░╤О╤В╤М╤Б╤П ╨╖ ╤Г╨╢╨╡ ╨┐╤А╨╕╨╖╨╜╨░╤З╨╡╨╜╨╕╨╝ ╨┐╤А╨░╨╣╤Б╨║╤Г╤А╨░╨╜╤В╨╛╨╝ ╨╖ ╤В╨░╨║╨╕╨╝ ╤Б╨░╨╝╨╕╨╝ ╨┐╤А╤Ц╨╛╤А╨╕╤В╨╡╤В╨╛╨╝"
                );
            }
        }

        RatePriceListEntity saved = ratePriceListRepository.save(RatePriceListEntity.builder()
                .rate(rate)
                .priceList(priceList)
                .validFrom(request.validFrom())
                .validTo(request.validTo())
                .priority(priority)
                .daysOfWeek(daysString)
                .build());

        return toRateAssignmentResponse(saved);
    }

    public void removeRateAssignment(Long rateId, Long assignmentId) {
        findRate(rateId);
        RatePriceListEntity entity = ratePriceListRepository.findById(assignmentId)
                .orElseThrow(() -> new NotFoundException("╨Я╤А╨╕╨▓тАЩ╤П╨╖╨║╤Г ╨┐╤А╨░╨╣╤Б╨║╤Г╤А╨░╨╜╤В╨░ ╨╜╨╡ ╨╖╨╜╨░╨╣╨┤╨╡╨╜╨╛: " + assignmentId));
        if (!entity.getRate().getId().equals(rateId)) {
            throw new ValidationException("╨Я╤А╨╕╨▓тАЩ╤П╨╖╨║╨░ ╨╜╨╡ ╨╜╨░╨╗╨╡╨╢╨╕╤В╤М ╨▓╨║╨░╨╖╨░╨╜╨╛╨╝╤Г ╤В╨░╤А╨╕╤Д╤Г");
        }
        ratePriceListRepository.delete(entity);
    }

    @Transactional(readOnly = true)
    public RateCalendarResponse getCalendar(Long hotelId, LocalDate from, LocalDate to) {
        requireHotelAccess(hotelId);
        if (from == null || to == null || to.isBefore(from)) {
            throw new ValidationException("╨Т╨║╨░╨╢╤Ц╤В╤М ╨║╨╛╤А╨╡╨║╤В╨╜╨╕╨╣ ╨┤╤Ц╨░╨┐╨░╨╖╨╛╨╜ ╨┤╨░╤В ╨║╨░╨╗╨╡╨╜╨┤╨░╤А╤П");
        }
        long days = ChronoUnit.DAYS.between(from, to) + 1;
        if (days > 93) {
            throw new ValidationException("╨Я╨╡╤А╤Ц╨╛╨┤ ╨║╨░╨╗╨╡╨╜╨┤╨░╤А╤П ╨╜╨╡ ╨╝╨╛╨╢╨╡ ╨┐╨╡╤А╨╡╨▓╨╕╤Й╤Г╨▓╨░╤В╨╕ 93 ╨┤╨╜╤Ц");
        }

        List<LocalDate> dates = new ArrayList<>();
        for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
            dates.add(d);
        }

        List<RateEntity> hotelRates = rateRepository.findAllByCategory_Hotel_Id(hotelId);
        if (hotelRates.isEmpty()) {
            return new RateCalendarResponse(from, to, dates, List.of());
        }

        List<Long> rateIds = hotelRates.stream().map(RateEntity::getId).toList();
        Map<Long, List<RatePriceListEntity>> assignmentsByRate = ratePriceListRepository
                .findApplicableForRatesInRange(rateIds, from, to)
                .stream()
                .collect(Collectors.groupingBy(rpl -> rpl.getRate().getId()));

        List<RateCalendarResponse.RateCalendarRow> rows = new ArrayList<>();
        for (RateEntity rate : hotelRates) {
            List<RatePriceListEntity> rateAssignments = assignmentsByRate.getOrDefault(rate.getId(), List.of());
            List<PriceEntity> fallbackPrices = priceRepository.findAllByRateIdOrderByValidFromDesc(rate.getId());

            int gapDays = 0;
            List<RateCalendarResponse.RateCalendarCell> cells = new ArrayList<>();
            for (LocalDate date : dates) {
                Optional<RatePriceListEntity> match = rateAssignments.stream()
                        .filter(a -> !a.getValidFrom().isAfter(date)
                                && (a.getValidTo() == null || !a.getValidTo().isBefore(date))
                                && matchesDayOfWeek(a.getDaysOfWeek(), date.getDayOfWeek()))
                        .findFirst();

                if (match.isPresent()) {
                    RatePriceListEntity rpl = match.get();
                    PriceListEntity pl = rpl.getPriceList();
                    cells.add(new RateCalendarResponse.RateCalendarCell(
                            date,
                            pl.getId(),
                            pl.getName(),
                            pl.getBasePrice(),
                            rpl.getPriority(),
                            false
                    ));
                } else {
                    Optional<PriceEntity> fallback = fallbackPrices.stream()
                            .filter(p -> !p.getValidFrom().isAfter(date)
                                    && (p.getValidTo() == null || !p.getValidTo().isBefore(date)))
                            .findFirst();
                    if (fallback.isPresent()) {
                        cells.add(new RateCalendarResponse.RateCalendarCell(
                                date,
                                null,
                                "╨а╨╡╨╖╨╡╤А╨▓╨╜╨░ ╤Ж╤Ц╨╜╨░",
                                fallback.get().getPrice(),
                                -1,
                                true
                        ));
                    } else {
                        gapDays++;
                        cells.add(new RateCalendarResponse.RateCalendarCell(
                                date,
                                null,
                                null,
                                null,
                                0,
                                false
                        ));
                    }
                }
            }

            rows.add(new RateCalendarResponse.RateCalendarRow(
                    rate.getId(),
                    rate.getName(),
                    rate.getCategory().getId(),
                    rate.getCategory().getName(),
                    rate.getCurrency(),
                    rate.isActive(),
                    gapDays,
                    cells
            ));
        }

        return new RateCalendarResponse(from, to, dates, rows);
    }

    public static Optional<RatePriceListEntity> pickBestAssignment(
            List<RatePriceListEntity> candidates,
            LocalDate date
    ) {
        if (candidates == null || candidates.isEmpty() || date == null) {
            return Optional.empty();
        }
        DayOfWeek day = date.getDayOfWeek();
        return candidates.stream()
                .filter(c -> matchesDayOfWeek(c.getDaysOfWeek(), day))
                .findFirst();
    }

    public static boolean matchesDayOfWeek(String daysOfWeek, DayOfWeek day) {
        if (daysOfWeek == null || daysOfWeek.isBlank()) {
            return true;
        }
        String target = String.valueOf(day.getValue());
        for (String part : daysOfWeek.split(",")) {
            if (part.trim().equals(target)) {
                return true;
            }
        }
        return false;
    }

    private BigDecimal adjustAmount(
            BigDecimal current,
            BigDecimal percentDelta,
            BigDecimal fixedDelta,
            Integer roundTo,
            BigDecimal minValue
    ) {
        BigDecimal result = current;
        if (percentDelta != null && percentDelta.compareTo(BigDecimal.ZERO) != 0) {
            BigDecimal factor = BigDecimal.ONE.add(
                    percentDelta.divide(new BigDecimal("100"), 6, RoundingMode.HALF_UP)
            );
            result = result.multiply(factor);
        }
        if (fixedDelta != null && fixedDelta.compareTo(BigDecimal.ZERO) != 0) {
            result = result.add(fixedDelta);
        }
        if (roundTo != null && roundTo > 0) {
            BigDecimal step = BigDecimal.valueOf(roundTo);
            result = result.divide(step, 0, RoundingMode.HALF_UP).multiply(step);
        }
        result = result.setScale(2, RoundingMode.HALF_UP);
        if (result.compareTo(minValue) < 0) {
            throw new ValidationException("Adjusted price " + result + " is below minimum allowed " + minValue);
        }
        return result;
    }

    private boolean isPriceListNameConstraint(org.springframework.dao.DataIntegrityViolationException ex) {
        Throwable cause = ex;
        while (cause != null) {
            if (cause instanceof org.hibernate.exception.ConstraintViolationException cve
                    && "uk_price_list_hotel_name".equalsIgnoreCase(cve.getConstraintName())) {
                return true;
            }
            if (cause instanceof java.sql.SQLException sqlEx
                    && "23505".equals(sqlEx.getSQLState())
                    && String.valueOf(sqlEx.getMessage()).contains("uk_price_list_hotel_name")) {
                return true;
            }
            cause = cause.getCause();
        }
        return false;
    }

    private boolean datesOverlap(LocalDate aFrom, LocalDate aTo, LocalDate bFrom, LocalDate bTo) {
        boolean aEndsBeforeB = aTo != null && aTo.isBefore(bFrom);
        boolean bEndsBeforeA = bTo != null && bTo.isBefore(aFrom);
        return !aEndsBeforeB && !bEndsBeforeA;
    }

    private Set<Integer> normalizeDays(List<Integer> days) {
        if (days == null || days.isEmpty()) {
            return Set.of(1, 2, 3, 4, 5, 6, 7);
        }
        Set<Integer> result = new TreeSet<>();
        for (Integer d : days) {
            if (d == null || d < 1 || d > 7) {
                throw new ValidationException("╨Ф╨╡╨╜╤М ╤В╨╕╨╢╨╜╤П ╨┐╨╛╨▓╨╕╨╜╨╡╨╜ ╨▒╤Г╤В╨╕ ╨▓╤Ц╨┤ 1 (╨Я╨╜) ╨┤╨╛ 7 (╨Э╨┤)");
            }
            result.add(d);
        }
        return result;
    }

    private String formatDays(Set<Integer> days) {
        return days.stream().map(String::valueOf).collect(Collectors.joining(","));
    }

    private Set<Integer> parseDays(String daysOfWeek) {
        if (daysOfWeek == null || daysOfWeek.isBlank()) {
            return Set.of(1, 2, 3, 4, 5, 6, 7);
        }
        Set<Integer> result = new TreeSet<>();
        for (String part : daysOfWeek.split(",")) {
            String trimmed = part.trim();
            if (!trimmed.isEmpty()) {
                result.add(Integer.parseInt(trimmed));
            }
        }
        return result;
    }

    private PriceListEntity findPriceList(Long id) {
        PriceListEntity entity = priceListRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("╨Я╤А╨░╨╣╤Б╨║╤Г╤А╨░╨╜╤В ╨╜╨╡ ╨╖╨╜╨░╨╣╨┤╨╡╨╜╨╛: " + id));
        requireHotelAccess(entity.getHotel().getId());
        return entity;
    }

    private RateEntity findRate(Long rateId) {
        RateEntity rate = rateRepository.findById(rateId)
                .orElseThrow(() -> new NotFoundException("╨в╨░╤А╨╕╤Д ╨╜╨╡ ╨╖╨╜╨░╨╣╨┤╨╡╨╜╨╛: " + rateId));
        requireHotelAccess(rate.getCategory().getHotel().getId());
        return rate;
    }

    private void requireHotelAccess(Long hotelId) {
        if (!hotelAccess.canAccessHotel(hotelId)) {
            throw new com.sirius.sirius.exception.ForbiddenException("╨Э╨╡╨╝╨░╤Ф ╨┤╨╛╤Б╤В╤Г╨┐╤Г ╨┤╨╛ ╨│╨╛╤В╨╡╨╗╤О: " + hotelId);
        }
    }

    private PriceListResponse toResponse(PriceListEntity entity) {
        List<PriceListItemResponse> items = priceListItemRepository
                .findAllByPriceListIdOrderByIdAsc(entity.getId())
                .stream()
                .map(this::toItemResponse)
                .toList();
        return new PriceListResponse(
                entity.getId(),
                entity.getHotel().getId(),
                entity.getName(),
                entity.getDescription(),
                entity.getCurrency(),
                entity.getBasePrice(),
                entity.isActive(),
                items.size(),
                items
        );
    }

    private PriceListItemResponse toItemResponse(PriceListItemEntity item) {
        FacilityEntity f = item.getFacility();
        return new PriceListItemResponse(
                item.getId(),
                item.getPriceList().getId(),
                f.getId(),
                f.getName(),
                f.getUnit(),
                f.getType(),
                item.getPrice()
        );
    }

    private RatePriceListResponse toRateAssignmentResponse(RatePriceListEntity assignment) {
        PriceListEntity pl = assignment.getPriceList();
        int itemCount = Math.toIntExact(priceListItemRepository.countByPriceListId(pl.getId()));
        List<Integer> days = new ArrayList<>(parseDays(
                assignment.getDaysOfWeek() == null ? ALL_DAYS : assignment.getDaysOfWeek()
        ));
        return new RatePriceListResponse(
                assignment.getId(),
                assignment.getRate().getId(),
                pl.getId(),
                pl.getName(),
                pl.getCurrency(),
                pl.getBasePrice(),
                itemCount,
                assignment.getValidFrom(),
                assignment.getValidTo(),
                assignment.getPriority(),
                days
        );
    }
}
