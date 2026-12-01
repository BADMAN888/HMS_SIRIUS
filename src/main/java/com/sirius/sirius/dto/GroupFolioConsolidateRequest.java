package com.sirius.sirius.dto;

import jakarta.validation.constraints.NotEmpty;
import java.util.List;

public record GroupFolioConsolidateRequest(
        @NotEmpty List<Long> folioIds,
        List<Long> accrualIds,
        Long targetFolioId
) {}
