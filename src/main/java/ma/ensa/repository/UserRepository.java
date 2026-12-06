package ma.ensa.repository;

import ma.ensa.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * Accès aux utilisateurs.
 * Les emails sont stockés en minuscules : les recherches se font donc
 * toujours avec un email normalisé (voir AuthService).
 */
@Repository
public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmail(String email);

    Optional<User> findByEmailAndIsActiveTrue(String email);

    Optional<User> findByIdAndIsActiveTrue(Long id);

    boolean existsByEmail(String email);

    List<User> findAllByOrderByCreatedAtDesc();
}
