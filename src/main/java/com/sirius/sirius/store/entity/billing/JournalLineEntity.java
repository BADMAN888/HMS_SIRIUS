package com.sirius.sirius.store.entity.billing;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;
import java.math.BigDecimal;

@Entity @Table(name = "journal_lines") @Getter @Setter @NoArgsConstructor
public class JournalLineEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "entry_id", nullable = false) private Long entryId;
    @Column(name = "account_id", nullable = false) private Long accountId;
    @Column(nullable = false, precision = 14, scale = 2) private BigDecimal debit;
    @Column(nullable = false, precision = 14, scale = 2) private BigDecimal credit;
}
