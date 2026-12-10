package com.sirius.sirius.integration;

import com.sirius.sirius.store.entity.billing.CustomerEntity;
import com.sirius.sirius.store.entity.reservation.ProfileEntity;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

class ProfileEntityProxyIntegrationTest extends IntegrationTestBase {

    @Autowired
    private EntityManager entityManager;

    @Test
    @Transactional
    void baseCustomerReferenceKeepsConcreteProfileProxyIdentityAndHashCode() {
        Long hotelId = hotel("ProxyTest");
        Long profileId = customerProfile(hotelId, "ProxyGuest");
        entityManager.clear();

        CustomerEntity customerReference = entityManager.getReference(CustomerEntity.class, profileId);
        int initialHashCode = customerReference.hashCode();

        assertThat(customerReference).isInstanceOf(ProfileEntity.class);

        ProfileEntity profile = entityManager.find(ProfileEntity.class, profileId);

        assertThat(profile).isSameAs(customerReference);
        assertThat(customerReference.equals(profile)).isTrue();
        assertThat(profile.equals(customerReference)).isTrue();
        assertThat(profile.hashCode()).isEqualTo(initialHashCode);
    }
}
