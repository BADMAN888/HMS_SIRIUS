package com.sirius.sirius.dto;

import jakarta.validation.constraints.NotNull;

public record AdminUserEnabledRequest(@NotNull Boolean enabled) {
}
