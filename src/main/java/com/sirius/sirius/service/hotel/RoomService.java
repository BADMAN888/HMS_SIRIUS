package com.sirius.sirius.service.hotel;

import com.sirius.sirius.dto.RoomRequest;
import com.sirius.sirius.dto.RoomResponse;
import com.sirius.sirius.dto.RoomCleanlinessRequest;
import com.sirius.sirius.dto.RoomStatusRequest;
import com.sirius.sirius.exception.ConflictException;
import com.sirius.sirius.exception.NotFoundException;
import com.sirius.sirius.mappers.RoomMapper;
import com.sirius.sirius.store.entity.hotel.HotelEntity;
import com.sirius.sirius.store.entity.hotel.RoomCategoryEntity;
import com.sirius.sirius.store.entity.hotel.RoomEntity;
import com.sirius.sirius.store.enums.RoomStatus;
import com.sirius.sirius.store.repository.HotelRepository;
import com.sirius.sirius.store.repository.RoomCategoryRepository;
import com.sirius.sirius.store.repository.RoomRepository;
import com.sirius.sirius.security.HotelAccessService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RoomService {

    private final RoomRepository roomRepository;
    private final HotelRepository hotelRepository;
    private final RoomCategoryRepository roomCategoryRepository;
    private final RoomMapper roomMapper;
    private final HotelAccessService hotelAccess;

    public RoomResponse getById(Long id) {
        RoomEntity room = roomRepository.findById(id)
                .orElseThrow(() ->
                        new NotFoundException(
                                "Room with id: " + id + " not found"
                        )
                );
        requireAccess(room);

        return roomMapper.toResponse(room);
    }

    public List<RoomResponse> getAll() {
        Long hotelId = hotelAccess.currentHotelId();
        List<RoomEntity> rooms = hotelAccess.isAdmin()
                ? roomRepository.findAll()
                : hotelId == null ? List.of() : roomRepository.findAllByHotelId(hotelId);
        return rooms.stream()
                .map(roomMapper::toResponse)
                .toList();
    }

    public List<RoomResponse> getAllByHotelId(Long hotelId) {
        if (!hotelAccess.canAccessHotel(hotelId)) {
            throw new com.sirius.sirius.exception.ForbiddenException("No access to hotel");
        }
        if (!hotelRepository.existsById(hotelId)) {
            throw new NotFoundException(
                    "Hotel with id: " + hotelId + " not found"
            );
        }

        return roomRepository.findAllByHotelId(hotelId)
                .stream()
                .map(roomMapper::toResponse)
                .toList();
    }

    public List<RoomResponse> getAllByCategoryId(Long categoryId) {
        if (!roomCategoryRepository.existsById(categoryId)) {
            throw new NotFoundException(
                    "Room category with id: " + categoryId + " not found"
            );
        }

        return roomRepository.findAllByCategoryId(categoryId)
                .stream()
                .filter(room -> hotelAccess.canAccessHotel(room.getHotel().getId()))
                .map(roomMapper::toResponse)
                .toList();
    }

    public List<RoomResponse> getAllByStatus(
            Long hotelId,
            RoomStatus status
    ) {
        requireHotelAccess(hotelId);
        if (!hotelRepository.existsById(hotelId)) {
            throw new NotFoundException(
                    "Hotel with id: " + hotelId + " not found"
            );
        }

        return roomRepository.findAllByHotelIdAndStatus(hotelId, status)
                .stream()
                .map(roomMapper::toResponse)
                .toList();
    }

    @Transactional
    public RoomResponse create(RoomRequest request) {
        HotelEntity hotel = hotelRepository.findById(request.hotelId())
                .orElseThrow(() ->
                        new NotFoundException(
                                "Hotel with id: " + request.hotelId()
                                        + " not found"
                        )
                );

        RoomCategoryEntity category =
                roomCategoryRepository.findById(request.categoryId())
                        .orElseThrow(() ->
                                new NotFoundException(
                                        "Room category with id: "
                                                + request.categoryId()
                                                + " not found"
                                )
                        );

        requireHotelAccess(hotel.getId());
        requireCategoryInHotel(category, hotel.getId());

        if (roomRepository.existsByRoomNumberAndHotelId(
                request.roomNumber(),
                request.hotelId()
        )) {
            throw new ConflictException(
                    "Room with number: " + request.roomNumber()
                            + " already exists in this hotel"
            );
        }

        RoomEntity room = roomMapper.toEntity(request);
        room.setHotel(hotel);
        room.setCategory(category);
        setCleanlinessFromStatus(room, request.status());

        RoomEntity savedRoom = roomRepository.save(room);

        return roomMapper.toResponse(savedRoom);
    }

    @Transactional
    public RoomResponse update(Long id, RoomRequest request) {
        RoomEntity room = roomRepository.findById(id)
                .orElseThrow(() ->
                        new NotFoundException(
                                "Room with id: " + id + " not found"
                        )
                );
        requireAccess(room);

        HotelEntity hotel = hotelRepository.findById(request.hotelId())
                .orElseThrow(() ->
                        new NotFoundException(
                                "Hotel with id: " + request.hotelId()
                                        + " not found"
                        )
                );

        RoomCategoryEntity category =
                roomCategoryRepository.findById(request.categoryId())
                        .orElseThrow(() ->
                                new NotFoundException(
                                        "Room category with id: "
                                                + request.categoryId()
                                                + " not found"
                                )
                        );

        requireHotelAccess(hotel.getId());
        requireCategoryInHotel(category, hotel.getId());

        if ((!room.getRoomNumber().equals(request.roomNumber())
                || !room.getHotel().getId().equals(request.hotelId()))
                && roomRepository.existsByRoomNumberAndHotelId(
                request.roomNumber(),
                request.hotelId()
        )) {
            throw new ConflictException(
                    "Room with number: " + request.roomNumber()
                            + " already exists in this hotel"
            );
        }

        roomMapper.updateEntity(request, room);
        room.setHotel(hotel);
        room.setCategory(category);
        setCleanlinessFromStatus(room, request.status());

        RoomEntity updatedRoom = roomRepository.save(room);

        return roomMapper.toResponse(updatedRoom);
    }

    @Transactional
    public void delete(Long id) {
        RoomEntity room = roomRepository.findById(id)
                .orElseThrow(() ->
                        new NotFoundException(
                                "Room with id: " + id + " not found"
                        )
                );
        requireAccess(room);

        roomRepository.delete(room);
    }

    @Transactional
    public RoomResponse updateStatus(
            Long id,
            RoomStatusRequest request
    ) {
        RoomEntity room = roomRepository.findById(id)
                .orElseThrow(() ->
                        new NotFoundException(
                                "Room with id: " + id + " not found"
                        )
                );
        requireAccess(room);

        room.setStatus(request.status());
        setCleanlinessFromStatus(room, request.status());

        RoomEntity updatedRoom = roomRepository.save(room);

        return roomMapper.toResponse(updatedRoom);
    }

    @Transactional
    public RoomResponse updateCleanliness(Long id, RoomCleanlinessRequest request) {
        RoomEntity room = roomRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Room with id: " + id + " not found"));
        requireAccess(room);
        room.setClean(request.clean());
        return roomMapper.toResponse(roomRepository.save(room));
    }

    private void setCleanlinessFromStatus(RoomEntity room, RoomStatus status) {
        if (status == RoomStatus.DIRTY || status == RoomStatus.CLEANING) {
            room.setClean(false);
        } else if (status == RoomStatus.AVAILABLE) {
            room.setClean(true);
        }
    }

    private void requireAccess(RoomEntity room) {
        requireHotelAccess(room.getHotel().getId());
    }

    private void requireHotelAccess(Long hotelId) {
        if (!hotelAccess.canAccessHotel(hotelId)) {
            throw new com.sirius.sirius.exception.ForbiddenException("No access to hotel");
        }
    }

    private void requireCategoryInHotel(RoomCategoryEntity category, Long hotelId) {
        if (!category.getHotel().getId().equals(hotelId)) {
            throw new com.sirius.sirius.exception.ValidationException("Room category must belong to the selected hotel");
        }
    }

    public RoomResponse getAvailableRooms(Long id, RoomStatus status) {
        RoomEntity room = roomRepository.findByIdAndStatus(id, status)
                .orElseThrow(() ->
                        new NotFoundException(
                                "Room with id: " + id + " not found"
                        )
                );

        if (!hotelAccess.canAccessHotel(room.getHotel().getId())) {
            throw new com.sirius.sirius.exception.ForbiddenException("Немає доступу до готелю цього номера");
        }

        return roomMapper.toResponse(room);
    }

    public List<RoomResponse> getAllByCategoryIdAndStatus(
            Long categoryId,
            RoomStatus status
    ) {
        if (!roomCategoryRepository.existsById(categoryId)) {
            throw new NotFoundException(
                    "Room category with id: " + categoryId + " not found"
            );
        }

        return roomRepository.findAllByCategoryIdAndStatus(
                        categoryId,
                        status
                )
                .stream()
                .filter(room -> hotelAccess.canAccessHotel(room.getHotel().getId()))
                .map(roomMapper::toResponse)
                .toList();
    }
}
