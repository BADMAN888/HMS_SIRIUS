package com.sirius.sirius.service;

import com.sirius.sirius.store.entity.billing.CustomerEntity;
import jakarta.persistence.CascadeType;
import jakarta.persistence.OneToMany;
import org.junit.jupiter.api.Test;
import java.util.Arrays;
import static org.assertj.core.api.Assertions.assertThat;

class CustomerMappingTest {
    @Test
    void balanceAccountsAreNeverOrphanRemovedOrCascadeDeleted() throws Exception {
        var mapping = CustomerEntity.class.getDeclaredField("balanceAccounts").getAnnotation(OneToMany.class);
        assertThat(mapping.orphanRemoval()).isFalse();
        assertThat(Arrays.asList(mapping.cascade())).doesNotContain(CascadeType.ALL, CascadeType.REMOVE);
    }
}
