package com.sirius.sirius.service.hotel;

import com.sirius.sirius.dto.RoomUnavailabilityRequest;
import com.sirius.sirius.dto.RoomUnavailabilityResponse;
import com.sirius.sirius.dto.RoomUnavailabilityBatchRequest;
import com.sirius.sirius.exception.ConflictException;
import com.sirius.sirius.exception.ForbiddenException;
import com.sirius.sirius.exception.NotFoundException;
import com.sirius.sirius.exception.ValidationException;
import com.sirius.sirius.store.entity.hotel.RoomEntity;
import com.sirius.sirius.store.entity.hotel.RoomUnavailabilityEntity;
import com.sirius.sirius.store.enums.RoomStatus;
import com.sirius.sirius.store.enums.ReservationStatus;
import com.sirius.sirius.store.repository.RoomRepository;
import com.sirius.sirius.store.repository.ReservationRepository;
import com.sirius.sirius.store.repository.RoomUnavailabilityRepository;
import com.sirius.sirius.security.HotelAccessService;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.Clock;
import java.util.List;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Comparator;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RoomUnavailabilityService {

    private final RoomRepository roomRepository;
    private final ReservationRepository reservationRepository;
    private final RoomUnavailabilityRepository roomUnavailabilityRepository;
    private final HotelAccessService hotelAccess;
    private final Clock clock;

    @Transactional
    public RoomUnavailabilityResponse create(
            RoomUnavailabilityRequest request
    ) {
        return toResponse(createEntity(request));
    }

    @Transactional
    public List<RoomUnavailabilityResponse> createBatch(RoomUnavailabilityBatchRequest request) {
        List<Long> roomIds = request.roomIds() == null ? List.of() : request.roomIds().stream().filter(id -> id != null && id > 0).distinct().toList();
        if (roomIds.isEmpty()) {
            throw new ValidationException("At least one roomId is required");
        }
        List<RoomUnavailabilityResponse> result = new ArrayList<>();
        for (Long roomId : roomIds) {
            result.add(toResponse(createEntity(new RoomUnavailabilityRequest(
                    roomId, request.status(), request.startAt(), request.endAt(), request.reason()
            ))));
        }
        return result;
    }

    public List<RoomUnavailabilityResponse> getByRoomId(Long roomId) {
        RoomEntity room = getRoomOrThrow(roomId);
        requireAccess(room);
        completeExpiredForRoom(room);

        return roomUnavailabilityRepository
                .findAllByRoomIdOrderByStartAtDesc(roomId)
                .stream()
                .map(this::toResponse)
                .toList();
    }
    public List<RoomUnavailabilityResponse> getByHotelAndPeriod(Long hotelId, LocalDateTime startAt, LocalDateTime endAt) {
        if (!hotelAccess.canAccessHotel(hotelId)) throw new ForbiddenException("No access to hotel");
        if (startAt == null || endAt == null || !startAt.isBefore(endAt)) {
            throw new ValidationException("startAt must be before endAt");
        }
        completeExpiredRepairs();
        return roomUnavailabilityRepository
                .findAllByRoom_Hotel_IdAndStartAtLessThanAndEndAtGreaterThanOrderByStartAtAsc(hotelId, endAt, startAt)
                .stream().map(this::toResponse).toList();
    }

    @Transactional
    public RoomUnavailabilityResponse finishEarly(Long id) {
        return completeNow(id);
    }

    @Transactional
    public RoomUnavailabilityResponse update(Long id, com.sirius.sirius.dto.RoomUnavailabilityUpdateRequest request) {
        RoomUnavailabilityEntity entity = roomUnavailabilityRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Room unavailability with id: " + id + " not found"));
        requireAccess(entity.getRoom());
        if (entity.getCompletedAt() != null) {
            throw new ConflictException("Completed repair period cannot be edited");
        }
        validateDates(request.startAt(), request.endAt());

        // overlap check excluding self
        List<RoomUnavailabilityEntity> overlapping = roomUnavailabilityRepository.findOverlappingPeriods(entity.getRoom().getId(), request.startAt(), request.endAt())
                .stream().filter(u -> !u.getId().equals(id)).toList();
        if (!overlapping.isEmpty()) {
            throw new ConflictException("Room already has an active repair period in this range");
        }

        boolean hasBlockingReservations = reservationRepository.existsOverlappingReservation(
                entity.getRoom().getId(), request.startAt(), request.endAt(),
                List.of(ReservationStatus.CANCELLED, ReservationStatus.NO_SHOW));
        if (hasBlockingReservations) {
            throw new ConflictException("Room is occupied by reservation in this period");
        }

        entity.setStartAt(request.startAt());
        entity.setEndAt(request.endAt());
        entity.setReason(request.reason().trim());
        roomUnavailabilityRepository.save(entity);

        // keep room status in sync for active-now case
        LocalDateTime now = LocalDateTime.now(clock);
        RoomEntity room = entity.getRoom();
        boolean activeNow = !request.startAt().isAfter(now) && request.endAt().isAfter(now);
        if (activeNow && (room.getStatus() == RoomStatus.AVAILABLE || room.getStatus() == RoomStatus.DIRTY)) {
            room.setStatus(RoomStatus.CLEANING);
            room.setClean(false);
            roomRepository.save(room);
        }
        // if moved fully to future and room is CLEANING only because of this repair, leave as-is (safe) - scheduler/create logic handles activation.
        return toResponse(entity);
    }

    @Transactional
    public RoomUnavailabilityResponse completeNow(Long id) {
        RoomUnavailabilityEntity entity = roomUnavailabilityRepository
                .findById(id)
                .orElseThrow(() ->
                        new NotFoundException(
                                "Room unavailability with id: " + id
                                        + " not found"
                        )
                );
        requireAccess(entity.getRoom());

        if (entity.getCompletedAt() != null) {
            throw new ConflictException(
                    "This repair period is already completed"
            );
        }

        RoomEntity room = entity.getRoom();

        if (room.getStatus() != RoomStatus.CLEANING) {
            throw new ConflictException(
                    "Only rooms in CLEANING status can be completed manually"
            );
        }

        entity.setCompletedAt(LocalDateTime.now(clock));
        room.setStatus(RoomStatus.DIRTY);
        room.setClean(false);

        roomRepository.save(room);

        return toResponse(
                roomUnavailabilityRepository.save(entity)
        );
    }

    @Transactional
    public void completeExpiredRepairs() {
        LocalDateTime now = LocalDateTime.now(clock);

        List<RoomUnavailabilityEntity> expired =
                roomUnavailabilityRepository.findDueForCompletion(now);

        for (RoomUnavailabilityEntity entity : expired) {
            entity.setCompletedAt(now);

            RoomEntity room = entity.getRoom();
            if (room.getStatus() == RoomStatus.CLEANING) {
                room.setStatus(RoomStatus.DIRTY);
                room.setClean(false);
                roomRepository.save(room);
            }

            roomUnavailabilityRepository.save(entity);
        }

        // Activate repairs that have started (handles future-scheduled repairs).
        List<RoomUnavailabilityEntity> activeNow = roomUnavailabilityRepository
                .findAllByCompletedAtIsNullAndStartAtLessThanAndEndAtGreaterThanOrderByStartAtAsc(now, now);
        for (RoomUnavailabilityEntity entity : activeNow) {
            RoomEntity room = entity.getRoom();
            if (room.getStatus() == RoomStatus.AVAILABLE || room.getStatus() == RoomStatus.DIRTY) {
                room.setStatus(RoomStatus.CLEANING);
                room.setClean(false);
                roomRepository.save(room);
            }
        }
    }

    @Scheduled(fixedDelay = 60000)
    @Transactional
    public void completeExpiredRepairsScheduled() {
        completeExpiredRepairs();
    }

    private void completeExpiredForRoom(RoomEntity room) {
        LocalDateTime now = LocalDateTime.now(clock);
        roomUnavailabilityRepository.findAllByRoomIdOrderByStartAtDesc(room.getId()).stream()
                .filter(entity -> entity.getCompletedAt() == null && !entity.getEndAt().isAfter(now))
                .forEach(entity -> {
                    entity.setCompletedAt(now);
                    if (room.getStatus() == RoomStatus.CLEANING) {
                        room.setStatus(RoomStatus.DIRTY);
                        room.setClean(false);
                        roomRepository.save(room);
                    }
                    roomUnavailabilityRepository.save(entity);
                });
    }

    private RoomUnavailabilityEntity createEntity(RoomUnavailabilityRequest request) {
        validateDates(request.startAt(), request.endAt());

        RoomEntity room = getRoomOrThrow(request.roomId());
        requireAccess(room);

        List<RoomUnavailabilityEntity> overlapping =
                roomUnavailabilityRepository.findOverlappingPeriods(
                        room.getId(),
                        request.startAt(),
                        request.endAt()
                );

        if (!overlapping.isEmpty()) {
            throw new ConflictException(
                    "Room already has an active repair period in this range"
            );
        }

        boolean hasBlockingReservations =
                reservationRepository.existsOverlappingReservation(
                        room.getId(),
                        request.startAt(),
                        request.endAt(),
                        List.of(ReservationStatus.CANCELLED, ReservationStatus.NO_SHOW)
                );

        if (hasBlockingReservations) {
            throw new ConflictException(
                    "Room is occupied by reservation in this period"
            );
        }

        RoomUnavailabilityEntity entity = new RoomUnavailabilityEntity();
        entity.setRoom(room);
        entity.setStatus(request.status());
        entity.setStartAt(request.startAt());
        entity.setEndAt(request.endAt());
        entity.setReason(request.reason().trim());
        entity.setCreatedAt(LocalDateTime.now(clock));

        RoomUnavailabilityEntity saved = roomUnavailabilityRepository.save(entity);

        // Only reflect repair in room status when it is active now.
        LocalDateTime now = LocalDateTime.now(clock);
        boolean activeNow = !request.startAt().isAfter(now) && request.endAt().isAfter(now);
        if (activeNow && (room.getStatus() == RoomStatus.AVAILABLE || room.getStatus() == RoomStatus.DIRTY)) {
            room.setStatus(RoomStatus.CLEANING);
            room.setClean(false);
            roomRepository.save(room);
        }

        return saved;
    }


    private void validateDates(LocalDateTime startAt, LocalDateTime endAt) {
        if (startAt == null || endAt == null) {
            throw new ValidationException("startAt and endAt are required");
        }

        if (!startAt.isBefore(endAt)) {
            throw new ValidationException("startAt must be before endAt");
        }
    }

    private RoomEntity getRoomOrThrow(Long roomId) {
        return roomRepository.findById(roomId)
                .orElseThrow(() ->
                        new NotFoundException(
                                "Room with id: " + roomId + " not found"
                        )
                );
    }

    private void requireAccess(RoomEntity room) {
        if (!hotelAccess.canAccessHotel(room.getHotel().getId())) {
            throw new ForbiddenException("No access to hotel");
        }
    }

    private RoomUnavailabilityResponse toResponse(RoomUnavailabilityEntity entity) {
        return new RoomUnavailabilityResponse(
                entity.getId(),
                entity.getRoom().getId(),
                entity.getRoom().getRoomNumber(),
                entity.getStatus(),
                entity.getStartAt(),
                entity.getEndAt(),
                entity.getReason(),
                entity.getCreatedAt(),
                entity.getCompletedAt()
        );
    }
}







