package com.sirius.sirius.dto;

import com.sirius.sirius.store.enums.OrganizationalLegalForm;
import com.sirius.sirius.store.enums.Nationality;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record LegalEntityRequest(
        @NotBlank @Size(max = 500) String fullName,
        @NotBlank @Size(max = 255) String shortName,
        @NotBlank @Pattern(regexp = "\\d{8}", message = "ЄДРПОУ повинен містити 8 цифр") String edrpou,
        LocalDate registrationDate,
        @NotNull OrganizationalLegalForm organizationalLegalForm,
        Boolean vatPayer,
        Boolean excisePayer,
        @Size(max = 500) String address,
        Nationality country
) {
    public LegalEntityRequest(
            String fullName,
            String shortName,
            String edrpou,
            LocalDate registrationDate,
            OrganizationalLegalForm organizationalLegalForm
    ) {
        this(fullName, shortName, edrpou, registrationDate, organizationalLegalForm, true, true, null, null);
    }
    public LegalEntityRequest(String fullName, String shortName, String edrpou, LocalDate registrationDate, OrganizationalLegalForm form, Boolean vatPayer, Boolean excisePayer) {
        this(fullName, shortName, edrpou, registrationDate, form, vatPayer, excisePayer, null, null);
    }
}
