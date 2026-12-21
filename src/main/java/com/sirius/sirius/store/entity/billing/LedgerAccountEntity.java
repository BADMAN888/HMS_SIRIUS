package com.sirius.sirius.store.entity.billing;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;

@Entity @Table(name = "ledger_accounts", uniqueConstraints =
        @UniqueConstraint(name = "uk_ledger_account_code", columnNames = {"legal_entity_id", "code"}))
@Getter @Setter @NoArgsConstructor
public class LedgerAccountEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "legal_entity_id", nullable = false) private Long legalEntityId;
    @Column(nullable = false, length = 30) private String code;
    @Column(nullable = false, length = 255) private String name;
    @Column(nullable = false) private boolean active = true;
}
