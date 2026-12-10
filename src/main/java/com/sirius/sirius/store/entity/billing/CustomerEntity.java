package com.sirius.sirius.store.entity.billing;

import jakarta.persistence.*;
import org.hibernate.annotations.ConcreteProxy;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "customers")
@Inheritance(strategy = InheritanceType.JOINED)
@DiscriminatorColumn(name = "customer_type")
@ConcreteProxy
@Getter
@Setter
@NoArgsConstructor
public abstract class CustomerEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToMany(
            mappedBy = "customer",
            cascade = CascadeType.ALL,
            orphanRemoval = true
    )
    private List<BalanceAccountEntity> balanceAccounts = new ArrayList<>();
}
