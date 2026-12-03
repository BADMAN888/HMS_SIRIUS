package com.sirius.sirius.service.hotel;

import com.sirius.sirius.dto.RoomCategoryRequest;
import com.sirius.sirius.dto.RoomCategoryResponse;
import com.sirius.sirius.exception.ConflictException;
import com.sirius.sirius.exception.ForbiddenException;
import com.sirius.sirius.exception.NotFoundException;
import com.sirius.sirius.mappers.RoomCategoryMapper;
import com.sirius.sirius.store.entity.hotel.HotelEntity;
import com.sirius.sirius.store.entity.hotel.RoomCategoryEntity;
import com.sirius.sirius.store.repository.HotelRepository;
import com.sirius.sirius.store.repository.RoomCategoryRepository;
import com.sirius.sirius.security.HotelAccessService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RoomCategoryService {

    private final RoomCategoryRepository roomCategoryRepository;
    private final HotelRepository hotelRepository;
    private final RoomCategoryMapper roomCategoryMapper;
    private final HotelAccessService hotelAccess;

    public RoomCategoryResponse getById(Long id) {
        RoomCategoryEntity category = roomCategoryRepository.findById(id)
                .orElseThrow(() ->
                        new NotFoundException(
                                "Room category with id: " + id + " not found"
                        )
                );
        requireHotelAccess(category.getHotel().getId());

        return roomCategoryMapper.toResponse(category);
    }

    public List<RoomCategoryResponse> getAll() {
        Long hotelId = hotelAccess.currentHotelId();
        List<RoomCategoryEntity> categories = hotelAccess.isAdmin()
                ? roomCategoryRepository.findAll()
                : hotelId == null ? List.of() : roomCategoryRepository.findAllByHotelId(hotelId);
        return categories.stream()
                .map(roomCategoryMapper::toResponse)
                .toList();
    }

    public List<RoomCategoryResponse> getAllByHotelId(Long hotelId) {
        if (!hotelAccess.canAccessHotel(hotelId)) {
            throw new ForbiddenException("No access to hotel");
        }
        if (!hotelRepository.existsById(hotelId)) {
            throw new NotFoundException(
                    "Hotel with id: " + hotelId + " not found"
            );
        }

        return roomCategoryRepository.findAllByHotelId(hotelId)
                .stream()
                .map(roomCategoryMapper::toResponse)
                .toList();
    }

    @Transactional
    public RoomCategoryResponse create(RoomCategoryRequest request) {
        HotelEntity hotel = hotelRepository.findById(request.hotelId())
                .orElseThrow(() ->
                        new NotFoundException(
                                "Hotel with id: " + request.hotelId() + " not found"
                        )
                );
        requireHotelAccess(hotel.getId());

        if (roomCategoryRepository.existsByNameAndHotelId(
                request.name(),
                request.hotelId()
        )) {
            throw new ConflictException(
                    "Room category with name: " + request.name()
                            + " already exists in this hotel"
            );
        }

        RoomCategoryEntity category = roomCategoryMapper.toEntity(request);
        category.setHotel(hotel);

        RoomCategoryEntity savedCategory =
                roomCategoryRepository.save(category);

        return roomCategoryMapper.toResponse(savedCategory);
    }

    @Transactional
    public RoomCategoryResponse update(
            Long id,
            RoomCategoryRequest request
    ) {
        RoomCategoryEntity category = roomCategoryRepository.findById(id)
                .orElseThrow(() ->
                        new NotFoundException(
                                "Room category with id: " + id + " not found"
                        )
                );
        requireHotelAccess(category.getHotel().getId());

        HotelEntity hotel = hotelRepository.findById(request.hotelId())
                .orElseThrow(() ->
                        new NotFoundException(
                                "Hotel with id: " + request.hotelId() + " not found"
                        )
                );
        requireHotelAccess(hotel.getId());

        if ((!category.getName().equals(request.name())
                || !category.getHotel().getId().equals(request.hotelId()))
                && roomCategoryRepository.existsByNameAndHotelId(
                request.name(),
                request.hotelId()
        )) {
            throw new ConflictException(
                    "Room category with name: " + request.name()
                            + " already exists in this hotel"
            );
        }

        category.setName(request.name());
        category.setDescription(request.description());
        category.setCountOfBeds(request.countOfBeds());
        category.setHotel(hotel);

        RoomCategoryEntity updatedCategory =
                roomCategoryRepository.save(category);

        return roomCategoryMapper.toResponse(updatedCategory);
    }

    @Transactional
    public void delete(Long id) {
        RoomCategoryEntity category = roomCategoryRepository.findById(id)
                .orElseThrow(() ->
                        new NotFoundException(
                                "Room category with id: " + id + " not found"
                        )
                );
        requireHotelAccess(category.getHotel().getId());

        roomCategoryRepository.delete(category);
    }

    private void requireHotelAccess(Long hotelId) {
        if (!hotelAccess.canAccessHotel(hotelId)) {
            throw new ForbiddenException("No access to hotel");
        }
    }
}
