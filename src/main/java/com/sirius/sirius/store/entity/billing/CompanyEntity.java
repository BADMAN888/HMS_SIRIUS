package com.sirius.sirius.store.entity.billing;

import jakarta.persistence.*;
import com.sirius.sirius.store.entity.UserEntity;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;


@Entity
@Table(name = "companies")
@DiscriminatorValue("COMPANY")
@Getter
@Setter
@NoArgsConstructor
public class CompanyEntity extends CustomerEntity {

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "legal_entity_id", nullable = false, unique = true)
    private LegalEntityEntity legalEntity;

    @Column(nullable = false)
    private boolean active = true;

    @Column(length = 255) private String name;
    @Enumerated(EnumType.STRING) @Column(name = "company_type", nullable = false, length = 32)
    private com.sirius.sirius.store.enums.CompanyType companyType = com.sirius.sirius.store.enums.CompanyType.OTHER;
    @Column(length = 500) private String website;
    @Column(name = "default_language", length = 35) private String defaultLanguage;

    @Column(columnDefinition = "TEXT") private String note;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "created_by") private UserEntity createdBy;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "updated_by") private UserEntity updatedBy;
    @Column(name = "created_at", updatable = false) private LocalDateTime createdAt;
    @Column(name = "updated_at") private LocalDateTime updatedAt;

}
