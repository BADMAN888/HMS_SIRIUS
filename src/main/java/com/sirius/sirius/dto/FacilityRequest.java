
package com.sirius.sirius.dto;

import com.sirius.sirius.store.enums.FacilityType;
import com.sirius.sirius.store.enums.TaxStatus;
import com.sirius.sirius.store.enums.ServiceCategory;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.util.Set;

public record FacilityRequest(

        @NotNull
        @Positive
        Long hotelId,

        @NotBlank
        @Size(max = 255)
        String name,

        @Size(max = 1000)
        String description,

        @NotBlank
        @Size(max = 30)
        String unit,

        boolean active,

        @NotNull
        FacilityType type,

        TaxStatus taxStatus,
        ServiceCategory category,
        Set<Long> taxRateIds
) {
    public FacilityRequest(Long hotelId, String name, String description, String unit, boolean active,
                           FacilityType type, TaxStatus taxStatus) {
        this(hotelId, name, description, unit, active, type, taxStatus, null, null);
    }

    public FacilityRequest(Long hotelId, String name, String description, String unit, boolean active,
                           FacilityType type, TaxStatus taxStatus, ServiceCategory category) {
        this(hotelId, name, description, unit, active, type, taxStatus, category, null);
    }
}
