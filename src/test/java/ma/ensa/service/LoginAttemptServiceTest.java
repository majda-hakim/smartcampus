package ma.ensa.service;

import ma.ensa.entity.User;
import ma.ensa.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LoginAttemptServiceTest {

    @Mock private UserRepository userRepository;
    @InjectMocks private LoginAttemptService service;

    @Test
    void thirdFailureLocksTheAccountForConfiguredPeriod() {
        User user = User.builder().id(7L).failedLoginAttempts(2).build();
        when(userRepository.findByEmailForUpdate("user@example.test")).thenReturn(Optional.of(user));

        boolean locked = service.recordFailure("user@example.test");

        assertThat(locked).isTrue();
        assertThat(user.getFailedLoginAttempts()).isEqualTo(3);
        assertThat(user.getLockedUntil()).isAfter(Instant.now());
        verify(userRepository).save(user);
    }

    @Test
    void expiredLockStartsANewAttemptWindow() {
        User user = User.builder().id(7L).failedLoginAttempts(3)
                .lockedUntil(Instant.now().minusSeconds(1)).build();
        when(userRepository.findByEmailForUpdate("user@example.test")).thenReturn(Optional.of(user));

        boolean locked = service.recordFailure("user@example.test");

        assertThat(locked).isFalse();
        assertThat(user.getFailedLoginAttempts()).isEqualTo(1);
        assertThat(user.getLockedUntil()).isNull();
    }
}
