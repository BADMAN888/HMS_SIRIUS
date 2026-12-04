package com.sirius.sirius.dto;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.List;

public record HotelResponse(
        Long id,
        String hotelName,
        String description,
        String address,
        String email,
        String phone,
        LocalTime checkInTime,
        LocalTime checkOutTime,
        LocalTime earlyCheckInTime,
        LocalTime lateCheckOutTime,
        BigDecimal earlyCheckInFeePercent,
        BigDecimal lateCheckOutFeePercent,
        Integer childFreeMaxAge,
        Integer childMaxAge,
        BigDecimal vatPercent,
        BigDecimal touristTaxResidentRate,
        BigDecimal touristTaxNonResidentRate,
        List<LegalEntityResponse> legalEntities
) {
    public HotelResponse(
            Long id,
            String hotelName,
            String description,
            String address,
            String email,
            String phone,
            LocalTime checkInTime,
            LocalTime checkOutTime,
            LocalTime earlyCheckInTime,
            LocalTime lateCheckOutTime,
            List<LegalEntityResponse> legalEntities
    ) {
        this(
                id,
                hotelName,
                description,
                address,
                email,
                phone,
                checkInTime,
                checkOutTime,
                earlyCheckInTime,
                lateCheckOutTime,
                new BigDecimal("50.00"),
                new BigDecimal("50.00"),
                6,
                14,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                legalEntities
        );
    }
}
