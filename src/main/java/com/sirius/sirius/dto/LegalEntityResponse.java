package com.sirius.sirius.dto;

import com.sirius.sirius.store.enums.OrganizationalLegalForm;

import com.sirius.sirius.store.enums.Nationality;
import java.time.LocalDate;
import java.time.LocalDateTime;

public record LegalEntityResponse(
        Long id,
        String fullName,
        String shortName,
        String edrpou,
        LocalDate registrationDate,
        OrganizationalLegalForm organizationalLegalForm,
        boolean active,
        boolean vatPayer,
        boolean excisePayer,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        String address,
        Nationality country
) {
}
