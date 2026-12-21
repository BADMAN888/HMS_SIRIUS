package com.sirius.sirius.store.entity.billing;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;
import java.time.LocalDate;

@Entity @Table(name = "ledger_settings") @Getter @Setter @NoArgsConstructor
public class LedgerSettingsEntity {
    @Id @Column(name = "legal_entity_id") private Long legalEntityId;
    @Column(name = "receivable_account_id", nullable = false) private Long receivableAccountId;
    @Column(name = "revenue_account_id", nullable = false) private Long revenueAccountId;
    @Column(name = "tax_account_id") private Long taxAccountId;
    @Column(name = "automatic_posting", nullable = false) private boolean automaticPosting;
    @Column(name = "closed_through") private LocalDate closedThrough;
    @Column(name = "automatic_payments", nullable = false) private boolean automaticPayments;
    @Column(name = "cash_account_id") private Long cashAccountId;
    @Column(name = "card_account_id") private Long cardAccountId;
    @Column(name = "bank_account_id") private Long bankAccountId;
    @Column(name = "balance_account_id") private Long balanceAccountId;
    @Column(name = "advance_account_id") private Long advanceAccountId;
}
