package com.sirius.sirius.service.reservation;

import com.sirius.sirius.dto.*;
import com.sirius.sirius.exception.ConflictException;
import com.sirius.sirius.exception.ForbiddenException;
import com.sirius.sirius.exception.NotFoundException;
import com.sirius.sirius.mappers.RoomMapper;
import com.sirius.sirius.security.HotelAccessService;
import com.sirius.sirius.store.entity.UserEntity;
import com.sirius.sirius.store.entity.hotel.HotelEntity;
import com.sirius.sirius.store.entity.hotel.RoomEntity;
import com.sirius.sirius.store.entity.reservation.GroupBookingEntity;
import com.sirius.sirius.store.entity.reservation.ReservationEntity;
import com.sirius.sirius.store.enums.ReservationCancellationReason;
import com.sirius.sirius.store.enums.ReservationStatus;
import com.sirius.sirius.store.enums.RoomStatus;
import com.sirius.sirius.store.enums.TaxStatus;
import com.sirius.sirius.store.repository.CompanyRepository;
import com.sirius.sirius.store.repository.FolioRepository;
import com.sirius.sirius.store.repository.GroupBookingRepository;
import com.sirius.sirius.store.repository.HotelRepository;
import com.sirius.sirius.store.repository.ProfileRepository;
import com.sirius.sirius.store.repository.RateRepository;
import com.sirius.sirius.store.repository.ReservationRepository;
import com.sirius.sirius.store.repository.RoomRepository;
import com.sirius.sirius.store.repository.RoomUnavailabilityRepository;
import com.sirius.sirius.store.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional
public class GroupBookingService {
    private static final BigDecimal ZERO = BigDecimal.ZERO;

    private final GroupBookingRepository groupRepository;
    private final HotelRepository hotelRepository;
    private final ReservationRepository reservationRepository;
    private final ProfileRepository profileRepository;
    private final FolioRepository folioRepository;
    private final ReservationService reservationService;
    private final ReservationLifecycleService lifecycleService;
    private final ReservationCommentService commentService;
    private final HotelAccessService hotelAccess;
    private final UserRepository userRepository;
    private final CompanyRepository companyRepository;
    private final RateRepository rateRepository;
    private final RoomRepository roomRepository;
    private final RoomUnavailabilityRepository roomUnavailabilityRepository;
    private final RoomMapper roomMapper;

    public GroupBookingResponse create(GroupBookingCreateRequest request) {
        if (!hotelAccess.canAccessHotel(request.hotelId())) throw new ForbiddenException("Немає доступу до вибраного готелю");
        if (!request.checkOut().isAfter(request.checkIn())) throw new ConflictException("Дата виїзду має бути пізніше дати заїзду");

        HotelEntity hotel = hotelRepository.findById(request.hotelId())
                .orElseThrow(() -> new NotFoundException("Готель не знайдено"));
        GroupBookingEntity group = new GroupBookingEntity();
        group.setHotel(hotel);
        group.setReference("GRP-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        group.setGroupName(request.groupName().trim());
        group.setOrganizerName(clean(request.organizerName()));
        group.setContactPhone(clean(request.contactPhone()));
        group.setContactEmail(clean(request.contactEmail()));
        group.setCheckIn(request.checkIn());
        group.setCheckOut(request.checkOut());
        group.setNotes(clean(request.notes()));
        group.setAdults(request.adults());
        group.setChildren(request.children());
        if (request.managerId() != null) {
            group.setManager(userRepository.findById(request.managerId()).orElse(null));
        }
        if (request.sourceCompanyId() != null) {
            group.setSourceCompany(companyRepository.findById(request.sourceCompanyId()).orElse(null));
        }
        if (request.operatorCompanyId() != null) {
            group.setOperatorCompany(companyRepository.findById(request.operatorCompanyId()).orElse(null));
        }
        if (request.rateId() != null) {
            group.setRate(rateRepository.findById(request.rateId()).orElse(null));
        }
        group = groupRepository.saveAndFlush(group);

        if (request.reservations() != null && !request.reservations().isEmpty()) {
            Set<String> roomPeriodKeys = new HashSet<>();
            for (GroupBookingRoomRequest room : request.reservations()) {
                LocalDateTime roomCheckIn = room.checkIn() != null ? room.checkIn() : request.checkIn();
                LocalDateTime roomCheckOut = room.checkOut() != null ? room.checkOut() : request.checkOut();
                if (!roomCheckOut.isAfter(roomCheckIn)) {
                    throw new ConflictException("Дата виїзду має бути пізніше дати заїзду");
                }
                String periodKey = room.roomId() + ":" + roomCheckIn + ":" + roomCheckOut;
                if (!roomPeriodKeys.add(periodKey)) {
                    throw new ConflictException("У групі не можна двічі обрати один номер на той самий період");
                }
                Set<Long> guestIds = room.guestIds() == null ? Set.of() : room.guestIds();
                if (room.primaryGuestId() != null && !guestIds.contains(room.primaryGuestId())) {
                    throw new ConflictException("Основний гість має бути серед гостей бронювання");
                }
                if (guestIds.stream().anyMatch(id -> !profileRepository.existsByIdAndHotelId(id, request.hotelId()))) {
                    throw new ForbiddenException("Профайли гостей мають належати вибраному готелю");
                }
                TaxStatus taxStatus = room.taxStatus() != null
                        ? room.taxStatus()
                        : (request.taxStatus() != null ? request.taxStatus() : TaxStatus.RESIDENT);
                Long sourceCompanyId = room.sourceCompanyId() != null ? room.sourceCompanyId() : request.sourceCompanyId();
                Long operatorCompanyId = room.operatorCompanyId() != null ? room.operatorCompanyId() : request.operatorCompanyId();
                String bookingSource = clean(room.bookingSource()) != null ? clean(room.bookingSource()) : clean(request.bookingSource());

                ReservationRequest reservationRequest = new ReservationRequest(
                        room.roomId(), room.rateId(), room.paymentCategoryId(), room.primaryGuestId(), room.roomLocked(),
                        guestIds, roomCheckIn, roomCheckOut, room.adults(), room.children(),
                        taxStatus, request.externalBookingNumber(), bookingSource,
                        sourceCompanyId, operatorCompanyId, room.guestName(), null, null,
                        false, false, false, false);
                ReservationResponse created = reservationService.create(reservationRequest);
                if (created.room().hotelId() == null || !created.room().hotelId().equals(request.hotelId())) {
                    throw new ForbiddenException("Усі номери групи мають належати вибраному готелю");
                }
                if (room.comment() != null && !room.comment().isBlank()) {
                    commentService.create(created.id(), new ReservationCommentRequest(room.comment().trim()));
                }
                ReservationEntity entity = reservationRepository.findById(created.id())
                        .orElseThrow(() -> new NotFoundException("Створене бронювання не знайдено"));
                entity.setGroupBooking(group);
            }
        }
        return details(groupRepository.findWithReservationsById(group.getId()).orElseThrow());
    }

    public GroupBookingResponse update(Long groupId, GroupBookingUpdateRequest request) {
        GroupBookingEntity group = groupRepository.findWithReservationsById(groupId)
                .orElseThrow(() -> new NotFoundException("Групове бронювання не знайдено"));
        if (!hotelAccess.canAccessHotel(group.getHotel().getId())) {
            throw new ForbiddenException("Немає доступу до групи цього готелю");
        }
        group.setGroupName(request.groupName().trim());
        group.setOrganizerName(clean(request.organizerName()));
        group.setContactPhone(clean(request.contactPhone()));
        group.setContactEmail(clean(request.contactEmail()));
        group.setNotes(clean(request.notes()));
        if (request.checkIn() != null) group.setCheckIn(request.checkIn());
        if (request.checkOut() != null) group.setCheckOut(request.checkOut());
        group.setAdults(request.adults());
        group.setChildren(request.children());
        if (request.managerId() != null) {
            group.setManager(userRepository.findById(request.managerId()).orElse(null));
        } else {
            group.setManager(null);
        }
        if (request.sourceCompanyId() != null) {
            group.setSourceCompany(companyRepository.findById(request.sourceCompanyId()).orElse(null));
        } else {
            group.setSourceCompany(null);
        }
        if (request.operatorCompanyId() != null) {
            group.setOperatorCompany(companyRepository.findById(request.operatorCompanyId()).orElse(null));
        } else {
            group.setOperatorCompany(null);
        }
        if (request.rateId() != null) {
            group.setRate(rateRepository.findById(request.rateId()).orElse(null));
        } else {
            group.setRate(null);
        }
        groupRepository.save(group);
        return details(groupRepository.findWithReservationsById(groupId).orElseThrow());
    }

    public GroupBookingResponse cancel(Long groupId, String reason) {
        GroupBookingEntity group = groupRepository.findWithReservationsById(groupId)
                .orElseThrow(() -> new NotFoundException("Групове бронювання не знайдено"));
        if (!hotelAccess.canAccessHotel(group.getHotel().getId())) {
            throw new ForbiddenException("Немає доступу до групи цього готелю");
        }
        for (ReservationEntity reservation : group.getReservations()) {
            if (reservation.getStatus() != ReservationStatus.CANCELLED && reservation.getStatus() != ReservationStatus.COMPLETED) {
                lifecycleService.cancel(reservation.getId(), ReservationCancellationReason.GUEST_REQUEST);
            }
        }
        return details(groupRepository.findWithReservationsById(groupId).orElseThrow());
    }

    public GroupBookingResponse close(Long groupId) {
        GroupBookingEntity group = groupRepository.findWithReservationsById(groupId)
                .orElseThrow(() -> new NotFoundException("Групове бронювання не знайдено"));
        if (!hotelAccess.canAccessHotel(group.getHotel().getId())) {
            throw new ForbiddenException("Немає доступу до групи цього готелю");
        }
        GroupBookingResponse current = details(group);
        if (current.group().balance().compareTo(ZERO) != 0) {
            throw new ConflictException("Неможливо закрити групу з ненульовим балансом: " + current.group().balance());
        }
        for (ReservationEntity reservation : group.getReservations()) {
            if (reservation.getStatus() == ReservationStatus.IN_HOUSE) {
                lifecycleService.checkOut(reservation.getId());
            } else if (reservation.getStatus() == ReservationStatus.RESERVED) {
                reservation.setStatus(ReservationStatus.COMPLETED);
                reservationRepository.save(reservation);
            }
        }
        return details(groupRepository.findWithReservationsById(groupId).orElseThrow());
    }

    @Transactional(readOnly = true)
    public List<AdminUserResponse> getManagers(Long requestedHotelId) {
        Long hotelId = resolveHotel(requestedHotelId);
        List<UserEntity> users = userRepository.findAll();
        return users.stream()
                .filter(u -> u.getHotel() == null || u.getHotel().getId().equals(hotelId))
                .map(u -> new AdminUserResponse(u.getId(), u.getFullName(), u.getEmail(), u.getRole(), u.getHotel() == null ? null : u.getHotel().getId()))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<RoomResponse> getAvailableRooms(Long requestedHotelId, Long categoryId, LocalDateTime checkIn, LocalDateTime checkOut) {
        Long hotelId = resolveHotel(requestedHotelId);
        if (checkIn == null || checkOut == null || !checkOut.isAfter(checkIn)) {
            throw new ConflictException("Дата виїзду має бути пізніше дати заїзду");
        }
        List<ReservationStatus> excludedStatuses = List.of(
                ReservationStatus.CANCELLED,
                ReservationStatus.COMPLETED,
                ReservationStatus.NO_SHOW
        );
        return roomRepository.findAllByCategoryIdAndStatus(categoryId, RoomStatus.AVAILABLE).stream()
                .filter(room -> room.getHotel() != null && room.getHotel().getId().equals(hotelId))
                .filter(room -> !roomUnavailabilityRepository.existsByRoom_IdAndStartAtLessThanAndEndAtGreaterThan(room.getId(), checkOut, checkIn))
                .filter(room -> !reservationRepository.existsOverlappingReservation(room.getId(), checkIn, checkOut, excludedStatuses))
                .sorted(Comparator.comparing(RoomEntity::getRoomNumber, Comparator.nullsLast(String::compareTo)))
                .map(roomMapper::toResponse)
                .toList();
    }

    public GroupBookingResponse addReservations(Long groupId, GroupBookingAddReservationsRequest request) {
        GroupBookingEntity group = groupRepository.findWithReservationsById(groupId)
                .orElseThrow(() -> new NotFoundException("Групове бронювання не знайдено"));
        if (!hotelAccess.canAccessHotel(group.getHotel().getId())) {
            throw new ForbiddenException("Немає доступу до групи цього готелю");
        }

        Set<String> roomPeriodKeys = new HashSet<>();
        for (GroupBookingRoomAddRequest room : request.reservations()) {
            if (!room.checkOut().isAfter(room.checkIn())) {
                throw new ConflictException("Дата виїзду має бути пізніше дати заїзду");
            }
            String periodKey = room.roomId() + ":" + room.checkIn() + ":" + room.checkOut();
            if (!roomPeriodKeys.add(periodKey)) {
                throw new ConflictException("У запиті повторюється номер на той самий період");
            }
            Set<Long> guestIds = room.guestIds() == null ? Set.of() : room.guestIds();
            if (room.primaryGuestId() != null && !guestIds.contains(room.primaryGuestId())) {
                throw new ConflictException("Основний гість має бути серед гостей бронювання");
            }
            if (guestIds.stream().anyMatch(id -> !profileRepository.existsByIdAndHotelId(id, group.getHotel().getId()))) {
                throw new ForbiddenException("Профайли гостей мають належати вибраному готелю");
            }
            TaxStatus taxStatus = room.taxStatus() != null ? room.taxStatus() : TaxStatus.RESIDENT;
            Long sourceCompanyId = room.sourceCompanyId() != null
                    ? room.sourceCompanyId()
                    : (group.getSourceCompany() != null ? group.getSourceCompany().getId() : null);
            Long operatorCompanyId = room.operatorCompanyId() != null
                    ? room.operatorCompanyId()
                    : (group.getOperatorCompany() != null ? group.getOperatorCompany().getId() : null);

            ReservationRequest reservationRequest = new ReservationRequest(
                    room.roomId(), room.rateId(), room.paymentCategoryId(), room.primaryGuestId(), room.roomLocked(),
                    guestIds, room.checkIn(), room.checkOut(), room.adults(), room.children(),
                    taxStatus, null, clean(room.bookingSource()),
                    sourceCompanyId, operatorCompanyId,
                    room.guestName(), null, null, false, false, false, false);
            ReservationResponse created = reservationService.create(reservationRequest);
            if (created.room().hotelId() == null || !created.room().hotelId().equals(group.getHotel().getId())) {
                throw new ForbiddenException("Усі номери групи мають належати вибраному готелю");
            }
            if (room.comment() != null && !room.comment().isBlank()) {
                commentService.create(created.id(), new ReservationCommentRequest(room.comment().trim()));
            }
            ReservationEntity entity = reservationRepository.findById(created.id())
                    .orElseThrow(() -> new NotFoundException("Створене бронювання не знайдено"));
            entity.setGroupBooking(group);
            group.getReservations().add(entity);
        }

        LocalDateTime firstCheckIn = group.getReservations().stream()
                .map(ReservationEntity::getCheckIn).min(LocalDateTime::compareTo).orElse(group.getCheckIn());
        LocalDateTime lastCheckOut = group.getReservations().stream()
                .map(ReservationEntity::getCheckOut).max(LocalDateTime::compareTo).orElse(group.getCheckOut());
        group.setCheckIn(firstCheckIn);
        group.setCheckOut(lastCheckOut);
        groupRepository.save(group);
        return details(groupRepository.findWithReservationsById(groupId).orElseThrow());
    }

    @Transactional(readOnly = true)
    public GroupBookingPageResponse search(Long requestedHotelId, String query, LocalDate from, LocalDate to, boolean ended, int page, int size) {
        Long hotelId = resolveHotel(requestedHotelId);
        if (from != null && to != null && to.isBefore(from)) throw new ConflictException("Перевірте період пошуку");
        LocalDateTime fromDate = from == null ? LocalDate.of(1, 1, 1).atStartOfDay() : from.atStartOfDay();
        LocalDateTime toDate = to == null
                ? LocalDate.of(9999, 12, 31).atTime(23, 59, 59, 999_999_999)
                : to.plusDays(1).atStartOfDay();
        int safePage = Math.max(0, page), safeSize = Math.min(20, Math.max(1, size));
        var result = groupRepository.search(hotelId, query == null ? "" : query.trim(), fromDate, toDate, ended,
                List.of(ReservationStatus.RESERVED, ReservationStatus.IN_HOUSE), ReservationStatus.COMPLETED,
                PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.DESC, "checkIn").and(Sort.by(Sort.Direction.DESC, "id"))));
        List<Long> groupIds = result.getContent().stream().map(GroupBookingEntity::getId).toList();
        List<ReservationEntity> reservations = groupIds.isEmpty() ? List.of() : reservationRepository.findAllByGroupBooking_IdIn(groupIds);
        List<Long> reservationIds = reservations.stream().map(ReservationEntity::getId).toList();
        List<com.sirius.sirius.store.entity.billing.FolioEntity> folios = reservationIds.isEmpty() ? List.of() : folioRepository.findAllByReservationIdIn(reservationIds);
        var reservationGroups = reservations.stream().collect(java.util.stream.Collectors.groupingBy(item -> item.getGroupBooking().getId()));
        var folioGroups = folios.stream().filter(item -> item.getReservation() != null)
                .collect(java.util.stream.Collectors.groupingBy(item -> item.getReservation().getId()));
        List<GroupBookingSummaryResponse> content = result.getContent().stream().map(group -> {
            List<ReservationEntity> groupReservations = reservationGroups.getOrDefault(group.getId(), List.of());
            BigDecimal total = ZERO, paid = ZERO;
            int guests = 0;
            boolean allCancelled = !groupReservations.isEmpty();
            boolean allComplete = !groupReservations.isEmpty();
            boolean inHouse = false, partial = false;
            for (ReservationEntity reservation : groupReservations) {
                guests += reservation.getAdults() + reservation.getChildren();
                allCancelled &= reservation.getStatus() == ReservationStatus.CANCELLED || reservation.getStatus() == ReservationStatus.NO_SHOW;
                allComplete &= reservation.getStatus() == ReservationStatus.COMPLETED || reservation.getStatus() == ReservationStatus.CANCELLED || reservation.getStatus() == ReservationStatus.NO_SHOW;
                inHouse |= reservation.getStatus() == ReservationStatus.IN_HOUSE;
                partial |= reservation.getStatus() == ReservationStatus.COMPLETED || reservation.getStatus() == ReservationStatus.CANCELLED || reservation.getStatus() == ReservationStatus.NO_SHOW;
                for (var folio : folioGroups.getOrDefault(reservation.getId(), List.of())) {
                    total = total.add(folio.getTotalAmount() == null ? ZERO : folio.getTotalAmount());
                    paid = paid.add(folio.getPaidAmount() == null ? ZERO : folio.getPaidAmount());
                }
            }
            String status = allCancelled ? "CANCELLED" : inHouse ? "IN_HOUSE" : allComplete ? "COMPLETED" : partial ? "PARTIAL" : "CONFIRMED";
            return new GroupBookingSummaryResponse(group.getId(), group.getReference(), group.getGroupName(), group.getOrganizerName(),
                    group.getContactPhone(), group.getContactEmail(), group.getCheckIn(), group.getCheckOut(), status,
                    groupReservations.size(), guests, total, paid, total.subtract(paid),
                    group.getHotel().getId(), group.getHotel().getHotelName(),
                    group.getManager() != null ? group.getManager().getId() : null,
                    group.getManager() != null ? group.getManager().getFullName() : null,
                    group.getSourceCompany() != null ? group.getSourceCompany().getId() : null,
                    group.getOperatorCompany() != null ? group.getOperatorCompany().getId() : null,
                    group.getRate() != null ? group.getRate().getId() : null,
                    group.getAdults(), group.getChildren());
        }).toList();
        return new GroupBookingPageResponse(content, result.getNumber(), result.getSize(), result.getTotalElements(), result.getTotalPages());
    }

    @Transactional(readOnly = true)
    public GroupBookingResponse get(Long id) {
        GroupBookingEntity group = groupRepository.findWithReservationsById(id)
                .orElseThrow(() -> new NotFoundException("Групове бронювання не знайдено"));
        if (!hotelAccess.canAccessHotel(group.getHotel().getId())) throw new ForbiddenException("Немає доступу до групи цього готелю");
        return details(group);
    }

    private Long resolveHotel(Long requestedHotelId) {
        if (hotelAccess.isAdmin()) return requestedHotelId;
        Long hotelId = hotelAccess.currentHotelId();
        if (hotelId == null || requestedHotelId != null && !requestedHotelId.equals(hotelId)) throw new ForbiddenException("Немає доступу до груп цього готелю");
        return hotelId;
    }

    private GroupBookingResponse details(GroupBookingEntity group) {
        List<GroupBookingReservationResponse> reservations = group.getReservations().stream()
                .map(this::reservationSummary).toList();
        return new GroupBookingResponse(summary(group, reservations), group.getNotes(), reservations);
    }

    private GroupBookingSummaryResponse summary(GroupBookingEntity group, List<GroupBookingReservationResponse> reservations) {
        BigDecimal total = sum(reservations, GroupBookingReservationResponse::totalAmount);
        BigDecimal paid = sum(reservations, GroupBookingReservationResponse::paidAmount);
        int guests = reservations.stream().mapToInt(item -> item.reservation().adults() + item.reservation().children()).sum();
        boolean allCancelled = !reservations.isEmpty() && reservations.stream().allMatch(item -> item.reservation().status() == ReservationStatus.CANCELLED || item.reservation().status() == ReservationStatus.NO_SHOW);
        boolean allComplete = !reservations.isEmpty() && reservations.stream().allMatch(item -> item.reservation().status() == ReservationStatus.COMPLETED || item.reservation().status() == ReservationStatus.CANCELLED || item.reservation().status() == ReservationStatus.NO_SHOW);
        boolean inHouse = reservations.stream().anyMatch(item -> item.reservation().status() == ReservationStatus.IN_HOUSE);
        boolean partial = reservations.stream().anyMatch(item -> item.reservation().status() == ReservationStatus.COMPLETED || item.reservation().status() == ReservationStatus.CANCELLED || item.reservation().status() == ReservationStatus.NO_SHOW);
        String status = allCancelled ? "CANCELLED" : inHouse ? "IN_HOUSE" : allComplete ? "COMPLETED" : partial ? "PARTIAL" : "CONFIRMED";
        return new GroupBookingSummaryResponse(group.getId(), group.getReference(), group.getGroupName(), group.getOrganizerName(),
                group.getContactPhone(), group.getContactEmail(), group.getCheckIn(), group.getCheckOut(), status,
                reservations.size(), guests, total, paid, total.subtract(paid),
                group.getHotel().getId(), group.getHotel().getHotelName(),
                group.getManager() != null ? group.getManager().getId() : null,
                group.getManager() != null ? group.getManager().getFullName() : null,
                group.getSourceCompany() != null ? group.getSourceCompany().getId() : null,
                group.getOperatorCompany() != null ? group.getOperatorCompany().getId() : null,
                group.getRate() != null ? group.getRate().getId() : null,
                group.getAdults(), group.getChildren());
    }

    private GroupBookingReservationResponse reservationSummary(ReservationEntity entity) {
        ReservationResponse reservation = reservationService.getById(entity.getId());
        BigDecimal total = ZERO, paid = ZERO;
        for (var folio : folioRepository.findAllByReservationId(entity.getId())) {
            total = total.add(folio.getTotalAmount() == null ? ZERO : folio.getTotalAmount());
            paid = paid.add(folio.getPaidAmount() == null ? ZERO : folio.getPaidAmount());
        }
        return new GroupBookingReservationResponse(reservation, total, paid, total.subtract(paid));
    }

    private static BigDecimal sum(List<GroupBookingReservationResponse> reservations,
            java.util.function.Function<GroupBookingReservationResponse, BigDecimal> value) {
        return reservations.stream().map(value).reduce(ZERO, BigDecimal::add);
    }

    private static String clean(String value) { return value == null || value.isBlank() ? null : value.trim(); }
}
