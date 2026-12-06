package com.sirius.sirius.service.reservation;

import com.sirius.sirius.dto.HotelGridRepairResponse;
import com.sirius.sirius.dto.HotelGridReservationResponse;
import com.sirius.sirius.dto.HotelGridResponse;
import com.sirius.sirius.dto.HotelGridRoomResponse;
import com.sirius.sirius.exception.ValidationException;
import com.sirius.sirius.store.entity.hotel.RoomEntity;
import com.sirius.sirius.store.entity.hotel.RoomUnavailabilityEntity;
import com.sirius.sirius.store.entity.reservation.ReservationEntity;
import com.sirius.sirius.store.enums.ReservationStatus;
import com.sirius.sirius.store.repository.ReservationRepository;
import com.sirius.sirius.store.repository.RoomRepository;
import com.sirius.sirius.store.repository.RoomUnavailabilityRepository;
import com.sirius.sirius.security.HotelAccessService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional
public class HotelGridService {

    private final RoomRepository roomRepository;
    private final ReservationRepository reservationRepository;
    private final RoomUnavailabilityRepository roomUnavailabilityRepository;
    private final HotelAccessService hotelAccess;
    private final com.sirius.sirius.service.hotel.RoomUnavailabilityService roomUnavailabilityService;

    public HotelGridResponse getGrid(LocalDate startDate, LocalDate endDate) {
        validateDates(startDate, endDate);
        // Keep grid in sync: expire finished repairs and activate due repairs.
        roomUnavailabilityService.completeExpiredRepairs();

        Long hotelId = hotelAccess.currentHotelId();
        List<RoomEntity> rooms = hotelAccess.isAdmin()
                ? roomRepository.findAll()
                : hotelId == null ? List.of() : roomRepository.findAllByHotelId(hotelId);
        rooms = rooms.stream()
                .sorted(Comparator.comparing((RoomEntity r) -> r.getHotel().getId())
                        .thenComparing(RoomEntity::getRoomNumber, Comparator.nullsLast(String::compareToIgnoreCase)))
                .toList();

        List<ReservationEntity> reservations = findReservationsInRange(startDate, endDate, rooms);
        List<RoomUnavailabilityEntity> repairs = findRepairsInRange(startDate, endDate, rooms);

        Map<Long, List<HotelGridReservationResponse>> reservationsByRoomId = reservations.stream()
                .collect(Collectors.groupingBy(r -> r.getRoom().getId(), Collectors.mapping(this::toReservationResponse, Collectors.toList())));
        Map<Long, List<HotelGridRepairResponse>> repairsByRoomId = repairs.stream()
                .collect(Collectors.groupingBy(r -> r.getRoom().getId(), Collectors.mapping(this::toRepairResponse, Collectors.toList())));

        List<HotelGridRoomResponse> roomResponses = rooms.stream()
                .map(room -> toRoomResponse(room,
                        reservationsByRoomId.getOrDefault(room.getId(), List.of()),
                        repairsByRoomId.getOrDefault(room.getId(), List.of())))
                .toList();

        return new HotelGridResponse(startDate, endDate, roomResponses);
    }

    private void validateDates(LocalDate startDate, LocalDate endDate) {
        if (startDate == null) throw new ValidationException("startDate must not be null");
        if (endDate == null) throw new ValidationException("endDate must not be null");
        if (endDate.isBefore(startDate)) throw new ValidationException("endDate must not be before startDate");
    }

    private List<ReservationEntity> findReservationsInRange(LocalDate startDate, LocalDate endDate, List<RoomEntity> rooms) {
        if (rooms.isEmpty()) return List.of();
        LocalDateTime startDateTime = startDate.atStartOfDay();
        LocalDateTime endDateTime = endDate.plusDays(1).atStartOfDay();
        List<ReservationStatus> statuses = List.of(ReservationStatus.RESERVED, ReservationStatus.IN_HOUSE, ReservationStatus.COMPLETED, ReservationStatus.NO_SHOW);

        List<ReservationEntity> result = hotelAccess.isAdmin()
                ? reservationRepository.findAll()
                : (hotelAccess.currentHotelId() == null ? List.of() : reservationRepository.findAllByRoom_Hotel_Id(hotelAccess.currentHotelId()));
        return result.stream()
                .filter(r -> statuses.contains(r.getStatus()))
                .filter(r -> r.getCheckIn().isBefore(endDateTime) && r.getCheckOut().isAfter(startDateTime))
                .sorted(Comparator.comparing(ReservationEntity::getCheckIn))
                .toList();
    }

    private List<RoomUnavailabilityEntity> findRepairsInRange(LocalDate startDate, LocalDate endDate, List<RoomEntity> rooms) {
        if (rooms.isEmpty()) return List.of();
        LocalDateTime startDateTime = startDate.atStartOfDay();
        LocalDateTime endDateTime = endDate.plusDays(1).atStartOfDay();
        if (hotelAccess.isAdmin()) {
            return roomUnavailabilityRepository.findAllByCompletedAtIsNullAndStartAtLessThanAndEndAtGreaterThanOrderByStartAtAsc(endDateTime, startDateTime);
        }
        Long hotelId = hotelAccess.currentHotelId();
        if (hotelId == null) return List.of();
        return roomUnavailabilityRepository.findAllByRoom_Hotel_IdAndCompletedAtIsNullAndStartAtLessThanAndEndAtGreaterThanOrderByStartAtAsc(hotelId, endDateTime, startDateTime);
    }

    private HotelGridRoomResponse toRoomResponse(RoomEntity room, List<HotelGridReservationResponse> reservations, List<HotelGridRepairResponse> repairs) {
        return new HotelGridRoomResponse(
                room.getId(),
                room.getRoomNumber(),
                room.getFloor(),
                room.getStatus(),
                room.isClean(),
                room.getRoomView(),
                room.getHotel().getId(),
                room.getHotel().getHotelName(),
                room.getCategory().getId(),
                room.getCategory().getName(),
                reservations,
                repairs
        );
    }

    private HotelGridReservationResponse toReservationResponse(ReservationEntity reservation) {
        var guest = reservation.getPrimaryGuest();
        String guestFirst = guest != null && guest.getFirstName() != null ? guest.getFirstName() : "";
        String guestLast = guest != null && guest.getLastName() != null ? guest.getLastName() : "";
        String guestName = (!(guestFirst.isBlank() && guestLast.isBlank()))
                ? (guestFirst + " " + guestLast).trim()
                : (reservation.getGuestName() != null ? reservation.getGuestName() : "");
        String guestPhone = (guest != null && guest.getPhoneNumber() != null && !guest.getPhoneNumber().isBlank())
                ? guest.getPhoneNumber()
                : (reservation.getGuestPhone() != null ? reservation.getGuestPhone() : "");

        return new HotelGridReservationResponse(
                reservation.getId(),
                reservation.getConfirmationNumber(),
                reservation.getCheckIn(),
                reservation.getCheckOut(),
                reservation.getStatus(),
                reservation.isRoomLocked(),
                guestFirst,
                guestLast,
                guestPhone,
                guestName
        );
    }

    private HotelGridRepairResponse toRepairResponse(RoomUnavailabilityEntity repair) {
        return new HotelGridRepairResponse(
                repair.getId(),
                repair.getStatus(),
                repair.getStartAt(),
                repair.getEndAt(),
                repair.getReason(),
                repair.getCompletedAt()
        );
    }
}