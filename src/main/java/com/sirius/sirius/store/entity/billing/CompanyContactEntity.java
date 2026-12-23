package com.sirius.sirius.store.entity.billing;

import com.sirius.sirius.store.entity.reservation.ProfileEntity;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity @Table(name = "company_contacts") @Getter @Setter
public class CompanyContactEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "company_id") private CompanyEntity company;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "profile_id") private ProfileEntity profile;
    @Column(length = 255) private String position;
    @Column(name = "primary_contact", nullable = false) private boolean primaryContact;
    @Column(nullable = false) private boolean active = true;
}
