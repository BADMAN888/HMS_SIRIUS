package com.sirius.sirius.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.util.List;

public record BulkPriceListItemsRequest(
        @NotNull List<@Valid PriceListItemRequest> items
) {
}
