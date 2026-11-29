package com.sirius.sirius.service.reservation;

import com.sirius.sirius.dto.HotelGridReservationResponse;
import com.sirius.sirius.dto.HotelGridResponse;
import com.sirius.sirius.dto.HotelGridRoomResponse;
import com.sirius.sirius.exception.ValidationException;
import com.sirius.sirius.store.entity.hotel.RoomEntity;
import com.sirius.sirius.store.entity.reservation.ReservationEntity;
import com.sirius.sirius.store.enums.ReservationStatus;
import com.sirius.sirius.store.repository.ReservationRepository;
import com.sirius.sirius.store.repository.RoomRepository;
import com.sirius.sirius.security.HotelAccessService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class HotelGridService {

    private final RoomRepository roomRepository;
    private final ReservationRepository reservationRepository;
    private final HotelAccessService hotelAccess;

    public HotelGridResponse getGrid(
            LocalDate startDate,
            LocalDate endDate
    ) {
        if (startDate == null || endDate == null) {
            throw new ValidationException(
                    "Start date and end date are required"
            );
        }

        if (!startDate.isBefore(endDate)) {
            throw new ValidationException(
                    "Start date must be before end date"
            );
        }

        LocalDateTime start = startDate.atStartOfDay();
        LocalDateTime end = endDate.atStartOfDay();

        Long hotelId = hotelAccess.currentHotelId();
        List<RoomEntity> rooms = hotelAccess.isAdmin()
                ? roomRepository.findAll()
                : hotelId == null ? List.of() : roomRepository.findAllByHotelId(hotelId);

        List<ReservationStatus> excludedStatuses = List.of(ReservationStatus.CANCELLED, ReservationStatus.NO_SHOW);
        List<ReservationEntity> reservations = hotelAccess.isAdmin()
                ? reservationRepository.findAllByCheckInLessThanAndCheckOutGreaterThan(end, start).stream()
                        .filter(reservation -> !excludedStatuses.contains(reservation.getStatus())).toList()
                : hotelId == null ? List.of()
                        : reservationRepository.findAllByRoom_Hotel_IdAndCheckInLessThanAndCheckOutGreaterThanAndStatusNotIn(
                                hotelId, end, start, excludedStatuses);

        Map<Long, List<ReservationEntity>> reservationsByRoom =
                reservations.stream()
                        .collect(Collectors.groupingBy(
                                reservation ->
                                        reservation.getRoom().getId()
                        ));

        List<HotelGridRoomResponse> roomResponses =
                rooms.stream()
                        .map(room -> toRoomResponse(
                                room,
                                reservationsByRoom.getOrDefault(
                                        room.getId(),
                                        List.of()
                                )
                        ))
                        .toList();

        return new HotelGridResponse(
                startDate,
                endDate,
                roomResponses
        );
    }

    private HotelGridRoomResponse toRoomResponse(
            RoomEntity room,
            List<ReservationEntity> reservations
    ) {
        List<HotelGridReservationResponse> reservationResponses =
                reservations.stream()
                        .map(this::toReservationResponse)
                        .toList();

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
                reservationResponses
        );
    }

    private HotelGridReservationResponse toReservationResponse(
            ReservationEntity reservation
    ) {
        return new HotelGridReservationResponse(
                reservation.getId(),
                reservation.getConfirmationNumber(),
                reservation.getCheckIn(),
                reservation.getCheckOut(),
                reservation.getStatus(),
                reservation.isRoomLocked(),
                reservation.getPrimaryGuest() != null ? reservation.getPrimaryGuest().getFirstName() : null,
                reservation.getPrimaryGuest() != null ? reservation.getPrimaryGuest().getLastName() : null,
                reservation.getGuestPhone() != null
                        ? reservation.getGuestPhone()
                        : reservation.getPrimaryGuest() != null
                                ? reservation.getPrimaryGuest().getPhoneNumber()
                                : null,
                reservation.getGuestName()
        );
    }
}
