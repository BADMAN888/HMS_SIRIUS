package com.sirius.sirius.service.reservation;

import com.sirius.sirius.dto.*;
import com.sirius.sirius.exception.ConflictException;
import com.sirius.sirius.exception.ForbiddenException;
import com.sirius.sirius.exception.NotFoundException;
import com.sirius.sirius.mappers.FolioMapper;
import com.sirius.sirius.mappers.RoomMapper;
import com.sirius.sirius.security.HotelAccessService;
import com.sirius.sirius.store.entity.UserEntity;
import com.sirius.sirius.store.entity.billing.AccrualEntity;
import com.sirius.sirius.store.entity.billing.FolioEntity;
import com.sirius.sirius.store.entity.billing.PaymentEntity;
import com.sirius.sirius.store.entity.billing.CompanyEntity;
import com.sirius.sirius.store.entity.billing.RateEntity;
import com.sirius.sirius.store.entity.hotel.HotelEntity;
import com.sirius.sirius.store.entity.hotel.RoomEntity;
import com.sirius.sirius.store.entity.reservation.GroupBookingEntity;
import com.sirius.sirius.store.entity.reservation.ReservationEntity;
import com.sirius.sirius.store.enums.FacilityType;
import com.sirius.sirius.store.enums.FolioStatus;
import com.sirius.sirius.store.enums.ReservationCancellationReason;
import com.sirius.sirius.store.enums.ReservationStatus;
import com.sirius.sirius.store.enums.Role;
import com.sirius.sirius.store.enums.TaxStatus;
import com.sirius.sirius.store.repository.AccrualRepository;
import com.sirius.sirius.store.repository.CompanyRepository;
import com.sirius.sirius.store.repository.FolioRepository;
import com.sirius.sirius.store.repository.FolioStatusHistoryRepository;
import com.sirius.sirius.store.repository.GroupBookingRepository;
import com.sirius.sirius.store.repository.HotelRepository;
import com.sirius.sirius.store.repository.PaymentRepository;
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
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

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
    private final FolioMapper folioMapper;
    private final AccrualRepository accrualRepository;
    private final PaymentRepository paymentRepository;
    private final FolioStatusHistoryRepository folioStatusHistoryRepository;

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
            group.setManager(requireManager(request.managerId(), hotel.getId()));
        }
        if (request.sourceCompanyId() != null) {
            group.setSourceCompany(requireCompany(request.sourceCompanyId(), hotel.getId()));
        }
        if (request.operatorCompanyId() != null) {
            group.setOperatorCompany(requireOpenOperator(request.operatorCompanyId(), hotel.getId()));
        }
        if (request.rateId() != null) {
            group.setRate(requireRate(request.rateId(), hotel.getId()));
        }
        group = groupRepository.saveAndFlush(group);
        getOrCreateMasterFolio(group);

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
                if (sourceCompanyId != null) requireCompany(sourceCompanyId, request.hotelId());
                if (operatorCompanyId != null) requireCompany(operatorCompanyId, request.hotelId());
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
            group.setManager(requireManager(request.managerId(), group.getHotel().getId()));
        } else {
            group.setManager(null);
        }
        if (request.sourceCompanyId() != null) {
            group.setSourceCompany(requireCompany(request.sourceCompanyId(), group.getHotel().getId()));
        } else {
            group.setSourceCompany(null);
        }
        if (request.operatorCompanyId() != null) {
            group.setOperatorCompany(group.getOperatorCompany() != null && group.getOperatorCompany().getId().equals(request.operatorCompanyId())
                    ? group.getOperatorCompany() : requireOpenOperator(request.operatorCompanyId(), group.getHotel().getId()));
        } else {
            group.setOperatorCompany(null);
        }
        if (request.rateId() != null) {
            group.setRate(requireRate(request.rateId(), group.getHotel().getId()));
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
        for (ReservationEntity reservation : group.getReservations()) {
            if (reservation.getStatus() == ReservationStatus.IN_HOUSE) {
                lifecycleService.checkOut(reservation.getId());
            } else if (reservation.getStatus() == ReservationStatus.RESERVED) {
                lifecycleService.noShow(reservation.getId());
            }
        }
        GroupBookingResponse closed = details(groupRepository.findWithReservationsById(groupId).orElseThrow());
        if (closed.group().balance().compareTo(ZERO) != 0) {
            throw new ConflictException("Неможливо закрити групу з ненульовим балансом: " + closed.group().balance());
        }
        return closed;
    }

    @Transactional(readOnly = true)
    public List<AdminUserResponse> getManagers(Long requestedHotelId) {
        Long hotelId = resolveHotel(requestedHotelId);
        List<UserEntity> users = hotelId == null ? new ArrayList<>()
                : new ArrayList<>(userRepository.findAllByHotel_Id(hotelId));
        if (hotelAccess.isAdmin()) {
            users.addAll(userRepository.findAllByRole(Role.ADMIN));
        }
        return users.stream()
                .filter(u -> u.getRole() != Role.HOUSEKEEPING && u.getRole() != Role.VIEWER)
                .distinct()
                .map(u -> new AdminUserResponse(u.getId(), u.getFullName(), u.getEmail(), u.getRole(), u.getHotel() == null ? null : u.getHotel().getId(), u.isEnabled(), u.getLastLoginAt()))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<RoomResponse> getAvailableRooms(Long requestedHotelId, Long categoryId, LocalDateTime checkIn, LocalDateTime checkOut) {
        Long hotelId = resolveHotel(requestedHotelId);
        if (hotelId == null || !hotelAccess.canAccessHotel(hotelId)) throw new ForbiddenException("No access to hotel");
        if (categoryId == null || !hotelAccess.canAccessCategory(categoryId)) throw new ForbiddenException("No access to category");
        if (checkIn == null || checkOut == null || !checkOut.isAfter(checkIn)) {
            throw new ConflictException("Дата виїзду має бути пізніше дати заїзду");
        }
        List<ReservationStatus> excludedStatuses = List.of(
                ReservationStatus.CANCELLED,
                ReservationStatus.COMPLETED,
                ReservationStatus.NO_SHOW
        );
        return roomRepository.findAllByHotelIdAndCategoryId(hotelId, categoryId).stream()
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
            RoomEntity groupRoom = roomRepository.findById(room.roomId())
                    .orElseThrow(() -> new NotFoundException("Room not found"));
            if (groupRoom.getHotel() == null || !group.getHotel().getId().equals(groupRoom.getHotel().getId())) {
                throw new ForbiddenException("All group rooms must belong to the selected hotel");
            }
            TaxStatus taxStatus = room.taxStatus() != null ? room.taxStatus() : TaxStatus.RESIDENT;
            Long sourceCompanyId = room.sourceCompanyId() != null
                    ? room.sourceCompanyId()
                    : (group.getSourceCompany() != null ? group.getSourceCompany().getId() : null);
            Long operatorCompanyId = room.operatorCompanyId() != null
                    ? room.operatorCompanyId()
                    : (group.getOperatorCompany() != null ? group.getOperatorCompany().getId() : null);
            if (sourceCompanyId != null) requireCompany(sourceCompanyId, group.getHotel().getId());
            if (operatorCompanyId != null) requireCompany(operatorCompanyId, group.getHotel().getId());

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

    public FolioEntity getOrCreateMasterFolio(GroupBookingEntity group) {
        return folioRepository.findFirstByGroupBookingIdOrderByIdAsc(group.getId())
                .orElseGet(() -> {
                    FolioEntity masterFolio = FolioEntity.builder()
                            .hotel(group.getHotel())
                            .groupBooking(group)
                            .recipient(group.getSourceCompany())
                            .payer(group.getSourceCompany())
                            .status(FolioStatus.OPEN)
                            .totalAmount(BigDecimal.ZERO)
                            .paidAmount(BigDecimal.ZERO)
                            .build();
                    return folioRepository.save(masterFolio);
                });
    }

    @Transactional(readOnly = true)
    public List<FolioResponse> getGroupFolios(Long groupId) {
        GroupBookingEntity group = groupRepository.findById(groupId)
                .orElseThrow(() -> new NotFoundException("Групове бронювання не знайдено"));
        if (!hotelAccess.canAccessHotel(group.getHotel().getId())) {
            throw new ForbiddenException("Немає доступу до цієї групи");
        }
        return folioRepository.findAllByGroupBookingId(groupId)
                .stream()
                .map(folioMapper::toResponse)
                .toList();
    }

    public FolioResponse createGroupFolio(Long groupId) {
        GroupBookingEntity group = groupRepository.findById(groupId)
                .orElseThrow(() -> new NotFoundException("Групове бронювання не знайдено"));
        if (!hotelAccess.canAccessHotel(group.getHotel().getId())) {
            throw new ForbiddenException("Немає доступу до цієї групи");
        }
        FolioEntity folio = FolioEntity.builder()
                .hotel(group.getHotel())
                .groupBooking(group)
                .recipient(group.getSourceCompany())
                .payer(group.getSourceCompany())
                .status(FolioStatus.OPEN)
                .totalAmount(BigDecimal.ZERO)
                .paidAmount(BigDecimal.ZERO)
                .build();
        return folioMapper.toResponse(folioRepository.save(folio));
    }

    @Transactional(readOnly = true)
    public List<GroupAccrualItemResponse> getGroupAccruals(Long groupId) {
        GroupBookingEntity group = groupRepository.findWithReservationsById(groupId)
                .orElseThrow(() -> new NotFoundException("Групове бронювання не знайдено"));
        if (!hotelAccess.canAccessHotel(group.getHotel().getId())) {
            throw new ForbiddenException("Немає доступу до цієї групи");
        }

        Set<Long> groupFolioIds = folioRepository.findAllByGroupBookingId(groupId)
                .stream()
                .map(FolioEntity::getId)
                .collect(Collectors.toSet());

        List<Long> reservationIds = group.getReservations().stream()
                .map(ReservationEntity::getId)
                .toList();

        Map<Long, ReservationEntity> resMap = group.getReservations().stream()
                .collect(Collectors.toMap(ReservationEntity::getId, r -> r));

        List<AccrualEntity> allAccruals = new ArrayList<>();
        if (!reservationIds.isEmpty()) {
            allAccruals.addAll(accrualRepository.findAllByReservationIdIn(reservationIds));
        }

        for (Long gfId : groupFolioIds) {
            for (AccrualEntity a : accrualRepository.findAllByFolioId(gfId)) {
                if (!allAccruals.contains(a)) {
                    allAccruals.add(a);
                }
            }
        }

        return allAccruals.stream()
                .sorted(Comparator.comparing(AccrualEntity::getServiceDate, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(AccrualEntity::getId))
                .map(a -> {
                    ReservationEntity r = a.getReservation() != null
                            ? resMap.getOrDefault(a.getReservation().getId(), a.getReservation())
                            : null;
                    String roomNumber = r != null && r.getRoom() != null ? r.getRoom().getRoomNumber() : "—";
                    String guestName = r != null && r.getGuestName() != null ? r.getGuestName()
                            : (r != null && r.getPrimaryGuest() != null
                                ? ((r.getPrimaryGuest().getLastName() != null ? r.getPrimaryGuest().getLastName() : "") + " " +
                                   (r.getPrimaryGuest().getFirstName() != null ? r.getPrimaryGuest().getFirstName() : "")).trim()
                                : "Гість");
                    Long folioId = a.getFolio() != null ? a.getFolio().getId() : null;
                    boolean isGroup = folioId != null && groupFolioIds.contains(folioId);

                    boolean isAccomm = a.isIncludedComponent()
                            || a.getSourceRateComponent() != null
                            || (a.getName() != null && a.getName().toLowerCase().contains("проживан"));

                    boolean isTax = (a.getFacility() != null && a.getFacility().isTouristTax())
                            || (a.getName() != null && a.getName().toLowerCase().contains("туристич"));

                    boolean isMinibar = a.getName() != null && (a.getName().toLowerCase().contains("мінібар") || a.getName().toLowerCase().contains("minibar"));

                    return new GroupAccrualItemResponse(
                            a.getId(),
                            a.getHotel().getId(),
                            r != null ? r.getId() : null,
                            a.getRecipient() != null ? a.getRecipient().getId() : null,
                            roomNumber,
                            guestName,
                            folioId,
                            isGroup,
                            a.getFacility() != null ? a.getFacility().getId() : null,
                            a.getServiceComponent() != null ? a.getServiceComponent().getId() : null,
                            a.getSourceRateComponent() != null ? a.getSourceRateComponent().getId() : null,
                            a.isIncludedComponent(),
                            a.getComponentPriceSource() != null ? a.getComponentPriceSource().name() : null,
                            a.getComponentQuantityBasis() != null ? a.getComponentQuantityBasis().name() : null,
                            a.getComponentMultiplier(),
                            a.getName(),
                            a.getUnitPrice(),
                            a.getQuantity(),
                            a.getAmount(),
                            a.getServiceDate(),
                            a.getAccruedAt(),
                            a.isActive(),
                            isAccomm,
                            isTax,
                            isMinibar
                    );
                })
                .toList();
    }

    public GroupBookingResponse transferAccruals(Long groupId, GroupAccrualTransferRequest request) {
        GroupBookingEntity group = groupRepository.findWithReservationsById(groupId)
                .orElseThrow(() -> new NotFoundException("Групове бронювання не знайдено"));
        if (!hotelAccess.canAccessHotel(group.getHotel().getId())) {
            throw new ForbiddenException("Немає доступу до цієї групи");
        }

        FolioEntity explicitTargetFolio = null;
        if (!request.returnToGuest() && request.targetFolioId() != null) {
            explicitTargetFolio = folioRepository.findByIdForUpdate(request.targetFolioId())
                    .orElseThrow(() -> new NotFoundException("Рахунок не знайдено"));
            if (explicitTargetFolio.getGroupBooking() == null || !explicitTargetFolio.getGroupBooking().getId().equals(groupId)) {
                throw new ConflictException("Вибраний рахунок не належить цій групі");
            }
            if (explicitTargetFolio.getStatus() == FolioStatus.CLOSED) {
                throw new ConflictException("Неможливо перенести нарахування на закритий рахунок");
            }
        }

        Set<FolioEntity> foliosToRecalculate = new HashSet<>();
        Set<FolioEntity> targetFolios = new HashSet<>();

                Set<Long> groupReservationIds = group.getReservations().stream().map(ReservationEntity::getId).collect(Collectors.toSet());
        Set<Long> groupFolioIds = folioRepository.findAllByGroupBookingId(groupId).stream().map(FolioEntity::getId).collect(Collectors.toSet());
        for (Long accrualId : request.accrualIds()) {
            AccrualEntity accrual = accrualRepository.findByIdForUpdate(accrualId)
                    .orElseThrow(() -> new NotFoundException("Accrual " + accrualId + " not found"));
            boolean accrualInGroup = (accrual.getReservation() != null && groupReservationIds.contains(accrual.getReservation().getId()))
                    || (accrual.getFolio() != null && groupFolioIds.contains(accrual.getFolio().getId()));
            if (!hotelAccess.isAdmin() && !accrualInGroup) {
                throw new ForbiddenException("No access to accrual");
            }
            if (accrual.getHotel() == null || !group.getHotel().getId().equals(accrual.getHotel().getId())) {
                throw new ConflictException("Accrual belongs to another hotel");
            }

            if (request.returnToGuest()) {
                if (accrual.getFolio() != null) {
                    FolioEntity oldFolio = accrual.getFolio();
                    oldFolio.getAccruals().remove(accrual);
                    foliosToRecalculate.add(oldFolio);
                }
                if (accrual.getReservation() != null) {
                    FolioEntity resOpenFolio = folioRepository
                            .findFirstByReservationIdAndGroupBookingIsNullAndStatusOrderByIdAsc(
                                    accrual.getReservation().getId(), FolioStatus.OPEN)
                            .orElse(null);
                    if (resOpenFolio != null) {
                        accrual.setFolio(resOpenFolio);
                        if (!resOpenFolio.getAccruals().contains(accrual)) {
                            resOpenFolio.getAccruals().add(accrual);
                        }
                        foliosToRecalculate.add(resOpenFolio);
                        targetFolios.add(resOpenFolio);
                    } else {
                        accrual.setFolio(null);
                    }
                } else {
                    accrual.setFolio(null);
                }
            } else {
                FolioEntity targetFolio = explicitTargetFolio != null
                        ? explicitTargetFolio
                        : resolveGroupPayerFolioForAccrual(group, accrual);

                if (accrual.getFolio() != null && !accrual.getFolio().getId().equals(targetFolio.getId())) {
                    FolioEntity oldFolio = accrual.getFolio();
                    oldFolio.getAccruals().remove(accrual);
                    foliosToRecalculate.add(oldFolio);
                }
                accrual.setFolio(targetFolio);
                if (!targetFolio.getAccruals().contains(accrual)) {
                    targetFolio.getAccruals().add(accrual);
                }
                foliosToRecalculate.add(targetFolio);
                targetFolios.add(targetFolio);
            }
            accrualRepository.save(accrual);
        }

        for (FolioEntity f : foliosToRecalculate) {
            if (!targetFolios.contains(f)
                    && f.getReservation() != null
                    && f.getGroupBooking() != null
                    && f.getGroupBooking().getId().equals(groupId)
                    && f.getAccruals().isEmpty()
                    && f.getPayments().isEmpty()
                    && f.getStatus() == FolioStatus.OPEN) {
                folioStatusHistoryRepository.deleteAllByFolioId(f.getId());
                folioRepository.delete(f);
            } else {
                f.recalculateTotalAmount();
                folioRepository.save(f);
            }
        }

        return details(groupRepository.findWithReservationsById(groupId).orElseThrow());
    }

    private FolioEntity resolveGroupPayerFolioForAccrual(GroupBookingEntity group, AccrualEntity accrual) {
        ReservationEntity reservation = accrual.getReservation();
        if (reservation == null) {
            return getOrCreateMasterFolio(group);
        }
        return folioRepository
                .findFirstByReservationIdAndGroupBookingIdAndStatusOrderByIdAsc(
                        reservation.getId(), group.getId(), FolioStatus.OPEN)
                .orElseGet(() -> folioRepository.save(FolioEntity.builder()
                        .hotel(group.getHotel())
                        .reservation(reservation)
                        .groupBooking(group)
                        .recipient(reservation.getPrimaryGuest())
                        .payer(group.getSourceCompany())
                        .status(FolioStatus.OPEN)
                        .totalAmount(ZERO)
                        .paidAmount(ZERO)
                        .build()));
    }

    public FolioResponse consolidateFolios(Long groupId, GroupFolioConsolidateRequest request) {
        GroupBookingEntity group = groupRepository.findWithReservationsById(groupId)
                .orElseThrow(() -> new NotFoundException("Групове бронювання не знайдено"));
        if (!hotelAccess.canAccessHotel(group.getHotel().getId())) {
            throw new ForbiddenException("Немає доступу до цієї групи");
        }

        Set<Long> groupReservationIds = group.getReservations().stream()
                .map(ReservationEntity::getId)
                .collect(Collectors.toSet());

        List<Long> uniqueIds = request.folioIds().stream().distinct().toList();
        List<FolioEntity> sourceFolios = new ArrayList<>();
        for (Long fid : uniqueIds) {
            FolioEntity folio = folioRepository.findByIdForUpdate(fid)
                    .orElseThrow(() -> new NotFoundException("Рахунок №" + fid + " не знайдено"));
            boolean belongsToGroup = folio.getGroupBooking() != null && folio.getGroupBooking().getId().equals(groupId);
            boolean belongsToGroupRes = folio.getReservation() != null && groupReservationIds.contains(folio.getReservation().getId());
            if (!folio.getHotel().getId().equals(group.getHotel().getId()) || (!belongsToGroup && !belongsToGroupRes)) {
                throw new ConflictException("Рахунок №" + fid + " не належить цій групі або її бронюванням");
            }
            if (folio.getStatus() != FolioStatus.OPEN) {
                throw new ConflictException("Можна об'єднувати лише відкриті рахунки (Рахунок №" + fid + " закрито)");
            }
            sourceFolios.add(folio);
        }

        FolioEntity targetFolio;
        if (request.targetFolioId() != null) {
            targetFolio = folioRepository.findByIdForUpdate(request.targetFolioId())
                    .orElseThrow(() -> new NotFoundException("Цільовий рахунок не знайдено"));
            if (targetFolio.getGroupBooking() == null || !targetFolio.getGroupBooking().getId().equals(groupId)
                    || targetFolio.getReservation() != null) {
                throw new ConflictException("Цільовий рахунок має бути спільним рахунком групи");
            }
            if (targetFolio.getStatus() != FolioStatus.OPEN) {
                throw new ConflictException("Цільовий рахунок групи закритий");
            }
        } else {
            targetFolio = folioRepository.save(FolioEntity.builder()
                    .hotel(group.getHotel())
                    .groupBooking(group)
                    .recipient(group.getSourceCompany())
                    .payer(group.getSourceCompany())
                    .status(FolioStatus.OPEN)
                    .totalAmount(ZERO)
                    .paidAmount(ZERO)
                    .build());
        }

        for (FolioEntity source : sourceFolios) {
            if (source.getId().equals(targetFolio.getId())) {
                continue;
            }
            for (AccrualEntity accrual : new ArrayList<>(source.getAccruals())) {
                accrual.setFolio(targetFolio);
                if (!targetFolio.getAccruals().contains(accrual)) {
                    targetFolio.getAccruals().add(accrual);
                }
                accrualRepository.save(accrual);
            }
            for (PaymentEntity payment : new ArrayList<>(source.getPayments())) {
                payment.setFolio(targetFolio);
                if (!targetFolio.getPayments().contains(payment)) {
                    targetFolio.getPayments().add(payment);
                }
                paymentRepository.save(payment);
            }
            source.getAccruals().clear();
            source.getPayments().clear();
            folioStatusHistoryRepository.deleteAllByFolioId(source.getId());
            folioRepository.delete(source);
        }

        if (request.accrualIds() != null && !request.accrualIds().isEmpty()) {
            for (Long accrualId : request.accrualIds().stream().distinct().toList()) {
                AccrualEntity accrual = accrualRepository.findByIdForUpdate(accrualId)
                        .orElseThrow(() -> new NotFoundException("Нарахування " + accrualId + " не знайдено"));
                if (!accrual.getHotel().getId().equals(group.getHotel().getId())) {
                    throw new ConflictException("Нарахування " + accrualId + " належить іншому готелю");
                }
                if (accrual.getFolio() != null && !accrual.getFolio().getId().equals(targetFolio.getId())) {
                    throw new ConflictException("Нарахування " + accrualId + " вже прив'язане до іншого рахунку");
                }
                accrual.setFolio(targetFolio);
                if (!targetFolio.getAccruals().contains(accrual)) {
                    targetFolio.getAccruals().add(accrual);
                }
                accrualRepository.save(accrual);
            }
        }

        targetFolio.recalculateTotalAmount();
        BigDecimal paidSum = targetFolio.getPayments().stream()
                .map(PaymentEntity::getAmount)
                .filter(amount -> amount != null)
                .reduce(ZERO, BigDecimal::add);
        targetFolio.setPaidAmount(paidSum);

        return folioMapper.toResponse(folioRepository.save(targetFolio));
    }

    private GroupBookingSummaryResponse summary(GroupBookingEntity group, List<GroupBookingReservationResponse> reservations) {
        BigDecimal total = sum(reservations, GroupBookingReservationResponse::totalAmount);
        BigDecimal paid = sum(reservations, GroupBookingReservationResponse::paidAmount);

        List<FolioEntity> groupFolios = folioRepository.findAllByGroupBookingId(group.getId());
        for (FolioEntity gf : groupFolios) {
            if (gf.getReservation() != null) {
                continue;
            }
            total = total.add(gf.getTotalAmount() == null ? ZERO : gf.getTotalAmount());
            paid = paid.add(gf.getPaidAmount() == null ? ZERO : gf.getPaidAmount());
        }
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

    private UserEntity requireManager(Long userId, Long hotelId) {
        UserEntity user = userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("Менеджера групи не знайдено"));
        if (user.getRole() != Role.ADMIN
                && (user.getHotel() == null || !hotelId.equals(user.getHotel().getId()))) {
            throw new ForbiddenException("Менеджер групи має належати вибраному готелю");
        }
        return user;
    }

    private CompanyEntity requireOpenOperator(Long companyId, Long hotelId) {
        var company = requireCompany(companyId, hotelId);
        if (!company.isActive()) throw new ConflictException("Компанія-оператор закрита");
        return company;
    }

    private CompanyEntity requireCompany(Long companyId, Long hotelId) {
        CompanyEntity company = companyRepository.findById(companyId)
                .orElseThrow(() -> new NotFoundException("Компанію групи не знайдено"));
        boolean belongsToHotel = company.getLegalEntity() != null
                && company.getLegalEntity().getHotels() != null
                && company.getLegalEntity().getHotels().stream()
                        .anyMatch(hotel -> hotel != null && hotelId.equals(hotel.getId()));
        if (!belongsToHotel) throw new ForbiddenException("Компанія має належати вибраному готелю");
        return company;
    }

    private RateEntity requireRate(Long rateId, Long hotelId) {
        RateEntity rate = rateRepository.findById(rateId)
                .orElseThrow(() -> new NotFoundException("Тариф групи не знайдено"));
        if (rate.getCategory() == null || rate.getCategory().getHotel() == null
                || !hotelId.equals(rate.getCategory().getHotel().getId())) {
            throw new ForbiddenException("Тариф має належати вибраному готелю");
        }
        return rate;
    }

    private static String clean(String value) { return value == null || value.isBlank() ? null : value.trim(); }
}
