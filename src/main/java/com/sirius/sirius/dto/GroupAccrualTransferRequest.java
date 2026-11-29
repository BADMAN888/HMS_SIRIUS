package com.sirius.sirius.dto;

import jakarta.validation.constraints.NotEmpty;
import java.util.List;

public record GroupAccrualTransferRequest(
        @NotEmpty List<Long> accrualIds,
        Long targetFolioId,
        boolean returnToGuest
) {}
