package com.sirius.sirius.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;

public record FolioConsolidateRequest(
        @NotNull Long reservationId,
        @NotEmpty List<Long> folioIds,
        List<Long> accrualIds,
        Long targetFolioId,
        Long recipientId,
        Long payerId,
        Long serviceProviderId
) {}
