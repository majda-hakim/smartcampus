package ma.ensa.security;

import lombok.RequiredArgsConstructor;
import ma.ensa.entity.User;
import ma.ensa.repository.UserRepository;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Service
@RequiredArgsConstructor
public class UserDetailsServiceImpl implements UserDetailsService {

    private final UserRepository userRepository;

    /** Utilisé par l'AuthenticationManager lors de la connexion (email = username). */
    @Override
    @Transactional(readOnly = true)
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
        String normalized = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
        return userRepository.findByEmailAndIsActiveTrue(normalized)
                .orElseThrow(() -> new UsernameNotFoundException("Utilisateur introuvable"));
    }

    /**
     * Utilisé par le filtre JWT : recherche par identifiant afin de refuser
     * un token dont le compte a été désactivé ou supprimé après son émission.
     */
    @Transactional(readOnly = true)
    public User loadUserById(Long id) {
        return userRepository.findByIdAndIsActiveTrue(id)
                .orElseThrow(() -> new UsernameNotFoundException("Utilisateur introuvable"));
    }
}
