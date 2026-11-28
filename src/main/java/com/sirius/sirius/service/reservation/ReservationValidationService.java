package com.sirius.sirius.service.reservation;

import com.sirius.sirius.exception.ConflictException;
import com.sirius.sirius.exception.NotFoundException;
import com.sirius.sirius.exception.ValidationException;
import com.sirius.sirius.dto.ReservationRequest;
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

    public RateEntity findRate(Long rateId) {
        if (rateId == null) {
            throw new ValidationException("Rate id must be specified");
        }

        return rateRepository.findById(rateId)
                .orElseThrow(() ->
                        new NotFoundException(
                                "Rate with id: " + rateId + " not found"
                        )
                );
    }

    public RoomCategoryEntity findPaymentCategory(Long categoryId) {
        if (categoryId == null) {
            throw new ValidationException(
                    "Payment category id must be specified"
            );
        }

        return roomCategoryRepository.findById(categoryId)
                .orElseThrow(() ->
                        new NotFoundException(
                                "Payment category with id: "
                                        + categoryId
                                        + " not found"
                        )
                );
    }

    public CompanyEntity findCompany(Long companyId) {
        if (companyId == null) {
            return null;
        }

        return companyRepository.findById(companyId)
                .orElseThrow(() ->
                        new NotFoundException(
                                "Company with id: " + companyId + " not found"
                        )
                );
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
