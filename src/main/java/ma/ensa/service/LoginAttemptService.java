package ma.ensa.service;

import lombok.RequiredArgsConstructor;
import ma.ensa.entity.User;
import ma.ensa.repository.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;

@Service
@RequiredArgsConstructor
public class LoginAttemptService {

    private final UserRepository userRepository;

    @Value("${app.auth.max-failed-attempts:3}")
    private int maxFailedAttempts = 3;

    @Value("${app.auth.lock-duration:PT15M}")
    private Duration lockDuration = Duration.ofMinutes(15);

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean recordFailure(String email) {
        return userRepository.findByEmailForUpdate(email)
                .map(user -> {
                    Instant now = Instant.now();
                    if (user.getLockedUntil() != null && !user.getLockedUntil().isAfter(now)) {
                        user.setFailedLoginAttempts(0);
                        user.setLockedUntil(null);
                    }
                    int attempts = user.getFailedLoginAttempts() + 1;
                    user.setFailedLoginAttempts(attempts);
                    if (attempts >= maxFailedAttempts) {
                        user.setLockedUntil(now.plus(lockDuration));
                        userRepository.save(user);
                        return true;
                    }
                    userRepository.save(user);
                    return false;
                })
                .orElse(false);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void reset(String email) {
        userRepository.findByEmailForUpdate(email).ifPresent(user -> {
            user.setFailedLoginAttempts(0);
            user.setLockedUntil(null);
            userRepository.save(user);
        });
    }
}
