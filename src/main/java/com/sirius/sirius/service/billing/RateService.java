package com.sirius.sirius.service.billing;

import com.sirius.sirius.dto.RateRequest;
import com.sirius.sirius.dto.RateResponse;
import com.sirius.sirius.exception.NotFoundException;
import com.sirius.sirius.exception.ConflictException;
import com.sirius.sirius.mappers.RateMapper;
import com.sirius.sirius.store.entity.billing.RateEntity;
import com.sirius.sirius.store.entity.hotel.RoomCategoryEntity;
import com.sirius.sirius.store.repository.RateRepository;
import com.sirius.sirius.store.repository.RoomCategoryRepository;
import com.sirius.sirius.security.HotelAccessService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional
public class RateService {

    private final RateRepository rateRepository;
    private final RoomCategoryRepository roomCategoryRepository;
    private final RateMapper rateMapper;
    private final PriceService priceService;
    private final HotelAccessService hotelAccess;

    public RateResponse create(RateRequest request) {
        RoomCategoryEntity category =
                findCategoryById(request.categoryId());
        requireHotelAccess(category.getHotel().getId());

        if (rateRepository.existsByCategory_IdAndName(category.getId(), request.name())) {
            throw new ConflictException("Rate with name: " + request.name() + " already exists in this category");
        }

        RateEntity entity = rateMapper.toEntity(request);
        entity.setCategory(category);

        return toResponse(rateRepository.save(entity));
    }

    @Transactional(readOnly = true)
    public RateResponse getById(Long id) {
        return toResponse(findById(id));
    }

    @Transactional(readOnly = true)
    public List<RateResponse> getAll() {
        List<RateEntity> rates = hotelAccess.isAdmin()
                ? rateRepository.findAll()
                : hotelAccess.currentHotelId() == null ? List.of()
                : rateRepository.findAllByCategory_Hotel_Id(hotelAccess.currentHotelId());
        return rates
                .stream()
                .map(this::toResponse)
                .toList();
    }

    public RateResponse update(Long id, RateRequest request) {
        RateEntity entity = findById(id);

        RoomCategoryEntity category =
                findCategoryById(request.categoryId());
        requireHotelAccess(category.getHotel().getId());

        if (rateRepository.existsByCategory_IdAndNameAndIdNot(category.getId(), request.name(), id)) {
            throw new ConflictException("Rate with name: " + request.name() + " already exists in this category");
        }

        rateMapper.updateEntity(request, entity);
        entity.setCategory(category);

        return toResponse(entity);
    }

    public void delete(Long id) {
        RateEntity entity = findById(id);
        entity.setActive(false);
    }

    private RateResponse toResponse(RateEntity entity) {
        RateResponse response = rateMapper.toResponse(entity);

        return new RateResponse(
                response.id(),
                response.name(),
                response.description(),
                response.currency(),
                response.categoryId(),
                priceService.getCurrentPrice(entity.getId())
                        .orElse(null),
                response.active()
        );
    }

    private RateEntity findById(Long id) {
        RateEntity rate = rateRepository.findById(id)
                .orElseThrow(() ->
                        new NotFoundException(
                                "Rate with id: " + id + " not found"
                        )
                );
        requireHotelAccess(rate.getCategory().getHotel().getId());
        return rate;
    }

    private RoomCategoryEntity findCategoryById(Long id) {
        return roomCategoryRepository.findById(id)
                .orElseThrow(() ->
                        new NotFoundException(
                                "Room category with id: " + id + " not found"
                        )
                );
    }

    private void requireHotelAccess(Long hotelId) {
        if (!hotelAccess.canAccessHotel(hotelId)) {
            throw new com.sirius.sirius.exception.ForbiddenException("No access to hotel");
        }
    }
}
