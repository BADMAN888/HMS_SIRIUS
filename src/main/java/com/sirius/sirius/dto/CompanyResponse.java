package com.sirius.sirius.dto;

import com.sirius.sirius.store.enums.OrganizationalLegalForm;

import java.time.LocalDate;
import java.time.LocalDateTime;

public record CompanyResponse(
        Long id,
        Long legalEntityId,
        LegalEntityResponse legalEntity,
        String fullName,
        String shortName,
        String edrpou,
        LocalDate registrationDate,
        OrganizationalLegalForm organizationalLegalForm,
        boolean active,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        String note,
        String createdByName,
        String updatedByName,
        LocalDateTime companyCreatedAt,
        LocalDateTime companyUpdatedAt,
        String name,
        com.sirius.sirius.store.enums.CompanyType companyType,
        String website,
        String defaultLanguage
) {
    public CompanyResponse withLastEditor(String name, LocalDateTime changedAt) {
        return new CompanyResponse(id, legalEntityId, legalEntity, fullName, shortName, edrpou,
                registrationDate, organizationalLegalForm, active, createdAt, updatedAt, note,
                createdByName, name, companyCreatedAt, changedAt, this.name, companyType, website, defaultLanguage);
    }
}
