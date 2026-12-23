package com.sirius.sirius.store.entity.billing;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDateTime;

@Entity @Table(name = "company_accrual_transfers") @Getter @Setter
public class CompanyTransferEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "accrual_id") private AccrualEntity accrual;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "company_id") private CompanyEntity company;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "from_folio_id") private FolioEntity fromFolio;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "to_folio_id") private FolioEntity toFolio;
    @Column(name = "transferred_at", nullable = false) private LocalDateTime transferredAt;
    @Column(nullable = false) private boolean automatic;
    @Column(nullable = false) private boolean returned;
}
