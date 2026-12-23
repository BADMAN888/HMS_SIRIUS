package com.sirius.sirius.dto;

import jakarta.validation.constraints.*;

public final class CompanyDirectoryDtos {
    private CompanyDirectoryDtos() {}
    public record ContactRequest(@Positive Long profileId, @Size(max=50) String firstName,
            @Size(max=50) String lastName, @Size(max=255) String position,
            @Pattern(regexp="^\\+?[0-9]{7,15}$") String phone, @Email @Size(max=100) String email,
            boolean primaryContact, boolean active) {}
    public record Contact(Long id, Long profileId, Long hotelId, String firstName, String lastName, String position,
            String phone, String email, boolean primaryContact, boolean active) {}
}
