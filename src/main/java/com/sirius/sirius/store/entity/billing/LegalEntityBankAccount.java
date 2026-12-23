package com.sirius.sirius.store.entity.billing;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "legal_entity_bank_accounts", uniqueConstraints =
        @UniqueConstraint(name = "uk_legal_entity_bank_iban", columnNames = {"legal_entity_id", "iban"}))
@Getter
@Setter
@NoArgsConstructor
public class LegalEntityBankAccount {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "legal_entity_id", nullable = false)
    private LegalEntityEntity legalEntity;

    @Column(nullable = false, length = 34)
    private String iban;

    @Column(name = "bank_name", nullable = false, length = 255)
    private String bankName;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(length = 11) private String swift;
    @Column(name = "account_name", length = 255) private String accountName;
    @Column(name = "is_primary", nullable = false) private boolean primary;

    @Column(nullable = false)
    private boolean active = true;
}
