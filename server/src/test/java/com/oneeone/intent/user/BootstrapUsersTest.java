package com.oneeone.intent.user;

import org.junit.jupiter.api.Test;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class BootstrapUsersTest {
    private final UserRepository userRepository = mock(UserRepository.class);
    private final PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
    private final Environment environment = mock(Environment.class);

    @Test
    void skipsCreationWhenNoCredentialsConfigured() {
        BootstrapUsers bootstrapUsers = new BootstrapUsers(
                userRepository, passwordEncoder, environment, "", "", "", "");

        bootstrapUsers.run(null);

        verifyNoInteractions(userRepository);
    }

    @Test
    void rejectsHalfConfiguredAccount() {
        BootstrapUsers bootstrapUsers = new BootstrapUsers(
                userRepository, passwordEncoder, environment, "admin", "", "", "");

        assertThrows(IllegalStateException.class, () -> bootstrapUsers.run(null));
        verifyNoInteractions(userRepository);
    }

    @Test
    void rejectsDemoPasswordInProduction() {
        when(environment.acceptsProfiles(any(Profiles.class))).thenReturn(true);
        BootstrapUsers bootstrapUsers = new BootstrapUsers(
                userRepository, passwordEncoder, environment, "admin", "admin123", "", "");

        assertThrows(IllegalStateException.class, () -> bootstrapUsers.run(null));
        verifyNoInteractions(userRepository);
    }

    @Test
    void rejectsShortPasswordInProduction() {
        when(environment.acceptsProfiles(any(Profiles.class))).thenReturn(true);
        BootstrapUsers bootstrapUsers = new BootstrapUsers(
                userRepository, passwordEncoder, environment, "admin", "short", "", "");

        assertThrows(IllegalStateException.class, () -> bootstrapUsers.run(null));
        verifyNoInteractions(userRepository);
    }

    @Test
    void createsExplicitAccountOutsideProduction() {
        when(environment.acceptsProfiles(any(Profiles.class))).thenReturn(false);
        when(userRepository.existsByUsername("admin")).thenReturn(false);
        when(passwordEncoder.encode("dev-strong-password")).thenReturn("encoded");
        BootstrapUsers bootstrapUsers = new BootstrapUsers(
                userRepository, passwordEncoder, environment,
                "admin", "dev-strong-password", "", "");

        bootstrapUsers.run(null);

        verify(userRepository).save(any(User.class));
    }

    @Test
    void doesNotOverwriteExistingAccount() {
        when(environment.acceptsProfiles(any(Profiles.class))).thenReturn(false);
        when(userRepository.existsByUsername("admin")).thenReturn(true);
        BootstrapUsers bootstrapUsers = new BootstrapUsers(
                userRepository, passwordEncoder, environment,
                "admin", "dev-strong-password", "", "");

        bootstrapUsers.run(null);

        verify(userRepository, never()).save(any(User.class));
    }
}
