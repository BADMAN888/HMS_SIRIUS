package com.sirius.sirius.store.entity.billing;

import com.sirius.sirius.store.entity.UserEntity;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDateTime;

@Entity @Table(name = "company_history") @Getter @Setter
public class CompanyHistoryEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "company_id") private CompanyEntity company;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "user_id") private UserEntity user;
    @Column(name = "user_name", nullable = false, length = 150) private String userName;
    @Column(name = "field", nullable = false, length = 100) private String field;
    @Column(name = "old_value", columnDefinition = "TEXT") private String oldValue;
    @Column(name = "new_value", columnDefinition = "TEXT") private String newValue;
    @Column(name = "changed_at", nullable = false) private LocalDateTime changedAt;
}
