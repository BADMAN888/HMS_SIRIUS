package com.sirius.sirius.service.reservation;

import com.sirius.sirius.exception.ConflictException;
import com.sirius.sirius.exception.ForbiddenException;
import com.sirius.sirius.exception.NotFoundException;
import com.sirius.sirius.exception.ValidationException;
import com.sirius.sirius.dto.ReservationRequest;
import com.sirius.sirius.security.HotelAccessService;
import com.sirius.sirius.store.entity.billing.CompanyEntity;
import com.sirius.sirius.store.entity.billing.RateEntity;
import com.sirius.sirius.store.entity.hotel.RoomCategoryEntity;
import com.sirius.sirius.store.entity.reservation.ReservationEntity;
import com.sirius.sirius.store.enums.ReservationStatus;
import com.sirius.sirius.store.repository.CompanyRepository;
import com.sirius.sirius.store.repository.RateRepository;
import com.sirius.sirius.store.repository.RoomCategoryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class ReservationValidationService {

    private final RateRepository rateRepository;
    private final RoomCategoryRepository roomCategoryRepository;
    private final CompanyRepository companyRepository;
    private final HotelAccessService hotelAccess;

    public RateEntity findRate(Long rateId) {
        if (rateId == null) {
            throw new ValidationException("Rate id must be specified");
        }
        RateEntity rate = rateRepository.findById(rateId)
                .orElseThrow(() ->
                        new NotFoundException(
                                "Rate with id: " + rateId + " not found"
                        )
                );
        if (rate.getCategory() == null || rate.getCategory().getHotel() == null
                || !hotelAccess.canAccessHotel(rate.getCategory().getHotel().getId())) {
            throw new ForbiddenException("No access to rate");
        }
        return rate;
    }

    public RoomCategoryEntity findPaymentCategory(Long categoryId) {
        if (categoryId == null) {
            throw new ValidationException(
                    "Payment category id must be specified"
            );
        }
        RoomCategoryEntity category = roomCategoryRepository.findById(categoryId)
                .orElseThrow(() ->
                        new NotFoundException(
                                "Payment category with id: "
                                        + categoryId
                                        + " not found"
                        )
                );
        if (category.getHotel() == null || !hotelAccess.canAccessHotel(category.getHotel().getId())) {
            throw new ForbiddenException("No access to payment category");
        }
        return category;
    }

    public CompanyEntity findCompany(Long companyId) {
        if (companyId == null) {
            return null;
        }
        CompanyEntity company = companyRepository.findById(companyId)
                .orElseThrow(() ->
                        new NotFoundException(
                                "Company with id: " + companyId + " not found"
                        )
                );
        if (company.getLegalEntity() != null && company.getLegalEntity().getHotels() != null
                && !company.getLegalEntity().getHotels().isEmpty()
                && company.getLegalEntity().getHotels().stream().noneMatch(h -> hotelAccess.canAccessHotel(h.getId()))) {
            throw new ForbiddenException("No access to company");
        }
        return company;
    }

    public void validatePaymentCategory(
            Long hotelId,
            RoomCategoryEntity paymentCategory
    ) {
        if (hotelId == null
                || paymentCategory == null
                || paymentCategory.getHotel() == null
                || paymentCategory.getHotel().getId() == null) {
            throw new ValidationException(
                    "Room and payment category must belong to a hotel"
            );
        }

        if (!hotelId.equals(paymentCategory.getHotel().getId())) {
            throw new ValidationException(
                    "Payment category must belong to the same hotel as the selected room"
            );
        }
    }

    public void validateUpdateStatus(
            ReservationEntity reservation,
            ReservationRequest request
    ) {
        if (reservation == null) {
            throw new ValidationException(
                    "Reservation must be specified"
            );
        }

        if (reservation.getStatus() == ReservationStatus.IN_HOUSE) {
            if (!reservation.getCheckIn().equals(request.checkIn())) {
                throw new ConflictException(
                        "Check-in cannot be changed while the reservation is in house"
                );
            }
            if (!reservation.getCheckOut().toLocalDate().equals(request.checkOut().toLocalDate())
                    && !request.lateExtraNightAccepted()) {
                throw new ConflictException(
                        "Check-out date cannot be changed while the reservation is in house"
                );
            }
            return;
        }

        if (reservation.getStatus() != ReservationStatus.RESERVED) {
            throw new ConflictException(
                    "Reservation cannot be updated in status: "
                            + reservation.getStatus()
            );
        }
    }
}
