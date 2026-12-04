package com.sirius.sirius.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalTime;

public record HotelRequest(

        @NotBlank
        @Size(max = 50)
        String hotelName,

        @Size(max = 100)
        String description,

        @Size(max = 30)
        String phone,

        @Email
        @Size(max = 50)
        String email,

        @Size(max = 100)
        String address,

        LocalTime checkInTime,

        LocalTime earlyCheckInTime,

        LocalTime checkOutTime,

        LocalTime lateCheckOutTime,

        @DecimalMin("0.00")
        @DecimalMax("200.00")
        BigDecimal earlyCheckInFeePercent,

        @DecimalMin("0.00")
        @DecimalMax("200.00")
        BigDecimal lateCheckOutFeePercent,

        @Min(0)
        @Max(18)
        Integer childFreeMaxAge,

        @Min(0)
        @Max(18)
        Integer childMaxAge,

        @DecimalMin("0.00")
        @DecimalMax("100.00")
        BigDecimal vatPercent,

        @DecimalMin("0.00")
        BigDecimal touristTaxResidentRate,

        @DecimalMin("0.00")
        BigDecimal touristTaxNonResidentRate
) {
    public HotelRequest {
        earlyCheckInFeePercent = earlyCheckInFeePercent == null ? new BigDecimal("50.00") : earlyCheckInFeePercent;
        lateCheckOutFeePercent = lateCheckOutFeePercent == null ? new BigDecimal("50.00") : lateCheckOutFeePercent;
        childFreeMaxAge = childFreeMaxAge == null ? 6 : childFreeMaxAge;
        childMaxAge = childMaxAge == null ? 14 : childMaxAge;
        vatPercent = vatPercent == null ? BigDecimal.ZERO : vatPercent;
        touristTaxResidentRate = touristTaxResidentRate == null ? BigDecimal.ZERO : touristTaxResidentRate;
        touristTaxNonResidentRate = touristTaxNonResidentRate == null ? BigDecimal.ZERO : touristTaxNonResidentRate;
    }

    public HotelRequest(
            String hotelName,
            String description,
            String phone,
            String email,
            String address,
            LocalTime checkInTime,
            LocalTime earlyCheckInTime,
            LocalTime checkOutTime,
            LocalTime lateCheckOutTime
    ) {
        this(
                hotelName,
                description,
                phone,
                email,
                address,
                checkInTime,
                earlyCheckInTime,
                checkOutTime,
                lateCheckOutTime,
                null,
                null,
                null,
                null,
                null,
                null,
                null
        );
    }
}
