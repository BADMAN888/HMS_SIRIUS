package com.sirius.sirius.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public final class LedgerDtos {
    private LedgerDtos() {}
    public record AccountRequest(@NotBlank @Size(max = 30) String code,
                                 @NotBlank @Size(max = 255) String name, boolean active) {}
    public record Account(Long id, Long legalEntityId, String code, String name, boolean active) {}
    public record SettingsRequest(@NotNull @Positive Long receivableAccountId,
                                  @NotNull @Positive Long revenueAccountId, @Positive Long taxAccountId,
                                  boolean automaticPosting, LocalDate closedThrough, boolean automaticPayments,
                                  @Positive Long cashAccountId, @Positive Long cardAccountId,
                                  @Positive Long bankAccountId, @Positive Long balanceAccountId, @Positive Long advanceAccountId) {}
    public record Settings(Long legalEntityId, Long receivableAccountId, Long revenueAccountId,
                           Long taxAccountId, boolean automaticPosting, LocalDate closedThrough, boolean automaticPayments,
                           Long cashAccountId, Long cardAccountId, Long bankAccountId, Long balanceAccountId, Long advanceAccountId) {}
    public record LineRequest(@NotNull @Positive Long accountId,
                              @NotNull @DecimalMin("0.00") @Digits(integer = 12, fraction = 2) BigDecimal debit,
                              @NotNull @DecimalMin("0.00") @Digits(integer = 12, fraction = 2) BigDecimal credit) {}
    public record EntryRequest(@NotNull @Positive Long legalEntityId, @NotNull LocalDate entryDate,
                               @NotBlank @Size(max = 500) String description,
                               @NotEmpty @Size(max = 200) List<@Valid LineRequest> lines) {}
    public record Line(Long accountId, String accountCode, BigDecimal debit, BigDecimal credit) {}
    public record Entry(Long id, Long hotelId, Long legalEntityId, LocalDate entryDate, String description,
                        Long documentId, Long paymentId, Long reversalOfId, List<Line> lines) {}
    public record Balance(Long accountId, String code, String name, BigDecimal debit, BigDecimal credit) {}
}
