package com.sirius.sirius.config;

import com.sirius.sirius.store.entity.UserEntity;
import com.sirius.sirius.store.enums.Role;
import com.sirius.sirius.store.repository.UserRepository;
import com.sirius.sirius.util.PostgresAdvisoryLock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BootstrapAdminInitializerTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private PostgresAdvisoryLock advisoryLock;

    private BootstrapAdminInitializer initializer;

    @BeforeEach
    void setUp() {
        initializer = new BootstrapAdminInitializer(userRepository, passwordEncoder, advisoryLock);
    }

    @Test
    void emptyParamsDoNothingWhenAdminExists() {
        when(userRepository.existsByRole(Role.ADMIN)).thenReturn(true);

        initializer.run(new DefaultApplicationArguments());

        verify(userRepository, never()).save(any());
    }

    @Test
    void emptyParamsWarnPathDoesNotCreateWhenNoAdmin() {
        when(userRepository.existsByRole(Role.ADMIN)).thenReturn(false);

        initializer.run(new DefaultApplicationArguments());

        verify(userRepository, never()).save(any());
    }

    @Test
    void onlyOneFieldConfiguredFails() {
        ReflectionTestUtils.setField(initializer, "email", "admin@test.local");
        ReflectionTestUtils.setField(initializer, "password", "");

        assertThatThrownBy(() -> initializer.run(new DefaultApplicationArguments()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("requires both email and password");
        verify(userRepository, never()).save(any());
    }

    @Test
    void shortPasswordFails() {
        ReflectionTestUtils.setField(initializer, "email", "admin@test.local");
        ReflectionTestUtils.setField(initializer, "password", "short");

        assertThatThrownBy(() -> initializer.run(new DefaultApplicationArguments()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("at least 12 characters");
        verify(userRepository, never()).save(any());
    }

    @Test
    void sameEmailExistingAdminIsIdempotent() {
        ReflectionTestUtils.setField(initializer, "email", "Admin@Test.Local");
        ReflectionTestUtils.setField(initializer, "password", "long-enough-password");
        UserEntity existing = new UserEntity();
        existing.setEmail("admin@test.local");
        existing.setRole(Role.ADMIN);
        when(userRepository.existsByRole(Role.ADMIN)).thenReturn(true);
        when(userRepository.findByEmailIgnoreCase("admin@test.local")).thenReturn(Optional.of(existing));

        initializer.run(new DefaultApplicationArguments());

        verify(userRepository, never()).save(any());
    }

    @Test
    void anotherAdminExistsDoesNotCreateSecond() {
        ReflectionTestUtils.setField(initializer, "email", "new-admin@test.local");
        ReflectionTestUtils.setField(initializer, "password", "long-enough-password");
        when(userRepository.existsByRole(Role.ADMIN)).thenReturn(true);
        when(userRepository.findByEmailIgnoreCase("new-admin@test.local")).thenReturn(Optional.empty());

        initializer.run(new DefaultApplicationArguments());

        verify(userRepository, never()).save(any());
    }

    @Test
    void sameEmailUsedByNonAdminWhenAdminExistsFails() {
        ReflectionTestUtils.setField(initializer, "email", "user@test.local");
        ReflectionTestUtils.setField(initializer, "password", "long-enough-password");
        UserEntity existing = new UserEntity();
        existing.setEmail("user@test.local");
        existing.setRole(Role.RECEPTIONIST);
        when(userRepository.existsByRole(Role.ADMIN)).thenReturn(true);
        when(userRepository.findByEmailIgnoreCase("user@test.local")).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> initializer.run(new DefaultApplicationArguments()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("non-admin");
        verify(userRepository, never()).save(any());
    }

    @Test
    void createsAdminWhenNoneExists() {
        ReflectionTestUtils.setField(initializer, "email", " Admin@Test.Local ");
        ReflectionTestUtils.setField(initializer, "password", "long-enough-password");
        when(userRepository.existsByRole(Role.ADMIN)).thenReturn(false);
        when(userRepository.findByEmailIgnoreCase("admin@test.local")).thenReturn(Optional.empty());
        when(passwordEncoder.encode("long-enough-password")).thenReturn("ENC");

        initializer.run(new DefaultApplicationArguments());

        ArgumentCaptor<UserEntity> captor = ArgumentCaptor.forClass(UserEntity.class);
        verify(userRepository).save(captor.capture());
        UserEntity saved = captor.getValue();
        assertThat(saved.getEmail()).isEqualTo("admin@test.local");
        assertThat(saved.getFullName()).isEqualTo("admin@test.local");
        assertThat(saved.getPassword()).isEqualTo("ENC");
        assertThat(saved.getRole()).isEqualTo(Role.ADMIN);
        verify(advisoryLock).lock("bootstrap-initial-admin");
    }

    @Test
    void acquiresCrossInstanceLockBeforeCheckingAdminState() {
        ReflectionTestUtils.setField(initializer, "email", "admin@test.local");
        ReflectionTestUtils.setField(initializer, "password", "long-enough-password");
        when(userRepository.existsByRole(Role.ADMIN)).thenReturn(true);
        when(userRepository.findByEmailIgnoreCase("admin@test.local")).thenReturn(Optional.empty());

        initializer.run(new DefaultApplicationArguments());

        var order = inOrder(advisoryLock, userRepository);
        order.verify(advisoryLock).lock("bootstrap-initial-admin");
        order.verify(userRepository).existsByRole(Role.ADMIN);
        verify(userRepository, never()).save(any());
    }

    @Test
    void emailUsedByExistingAccountWhenNoAdminFails() {
        ReflectionTestUtils.setField(initializer, "email", "user@test.local");
        ReflectionTestUtils.setField(initializer, "password", "long-enough-password");
        when(userRepository.existsByRole(Role.ADMIN)).thenReturn(false);
        when(userRepository.findByEmailIgnoreCase("user@test.local")).thenReturn(Optional.of(new UserEntity()));

        assertThatThrownBy(() -> initializer.run(new DefaultApplicationArguments()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("already used");
        verify(userRepository, never()).save(any());
    }

    @Test
    void repeatedRunIsIdempotent() {
        ReflectionTestUtils.setField(initializer, "email", "admin@test.local");
        ReflectionTestUtils.setField(initializer, "password", "long-enough-password");
        when(passwordEncoder.encode("long-enough-password")).thenReturn("ENC");
        when(userRepository.existsByRole(Role.ADMIN)).thenReturn(false, true);
        UserEntity created = new UserEntity();
        created.setEmail("admin@test.local");
        created.setRole(Role.ADMIN);
        when(userRepository.findByEmailIgnoreCase("admin@test.local")).thenReturn(Optional.empty(), Optional.of(created));

        initializer.run(new DefaultApplicationArguments());
        initializer.run(new DefaultApplicationArguments());

        verify(userRepository, times(1)).save(any(UserEntity.class));
    }
}
