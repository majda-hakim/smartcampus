package ma.ensa.service;

import ma.ensa.dto.request.RegisterRequest;
import ma.ensa.entity.AcademicDepartment;
import ma.ensa.entity.AcademicGroup;
import ma.ensa.entity.User;
import ma.ensa.repository.AcademicGroupRepository;
import ma.ensa.repository.UserRepository;
import ma.ensa.security.JwtTokenProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock private UserRepository userRepository;
    @Mock private AcademicGroupRepository academicGroupRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private JwtTokenProvider jwtTokenProvider;
    @Mock private AuthenticationManager authenticationManager;
    @Mock private LoginAttemptService loginAttemptService;

    @Test
    void publicRegistrationCannotAssignTeacherRole() {
        AuthService service = new AuthService(userRepository, academicGroupRepository, passwordEncoder, jwtTokenProvider,
                authenticationManager, loginAttemptService);
        RegisterRequest request = RegisterRequest.builder()
                .name("Enseignant").email("teacher@example.test")
                .password("StrongPass123").role("teacher").build();
        when(userRepository.existsByEmail("teacher@example.test")).thenReturn(false);

        assertThatThrownBy(() -> service.register(request, null))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        ex -> org.assertj.core.api.Assertions.assertThat(ex.getStatusCode().value()).isEqualTo(403));
        verify(userRepository, never()).saveAndFlush(org.mockito.ArgumentMatchers.any(User.class));
    }

    @Test
    void studentRegistrationRequiresAndStoresAnAcademicGroup() {
        AuthService service = new AuthService(userRepository, academicGroupRepository, passwordEncoder,
                jwtTokenProvider, authenticationManager, loginAttemptService);
        AcademicDepartment department = AcademicDepartment.builder().id(1L)
                .name("Mathématiques et Informatique").build();
        AcademicGroup group = AcademicGroup.builder().id(7L).department(department).groupCode("C1").build();
        when(userRepository.existsByEmail("student@example.test")).thenReturn(false);
        when(academicGroupRepository.findById(7L)).thenReturn(java.util.Optional.of(group));
        when(passwordEncoder.encode("StrongPass123")).thenReturn("encoded");
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service.register(RegisterRequest.builder()
                .name("Étudiant").email("student@example.test").password("StrongPass123")
                .academicGroupId(7L).build(), null);

        org.mockito.ArgumentCaptor<User> user = org.mockito.ArgumentCaptor.forClass(User.class);
        verify(userRepository).saveAndFlush(user.capture());
        assertThat(user.getValue().getAcademicGroup()).isEqualTo(group);
        assertThat(user.getValue().getDepartment()).isEqualTo("Mathématiques et Informatique");
    }

    @Test
    void studentRegistrationWithoutGroupIsRejected() {
        AuthService service = new AuthService(userRepository, academicGroupRepository, passwordEncoder,
                jwtTokenProvider, authenticationManager, loginAttemptService);
        when(userRepository.existsByEmail("student@example.test")).thenReturn(false);

        assertThatThrownBy(() -> service.register(RegisterRequest.builder()
                .name("Étudiant").email("student@example.test").password("StrongPass123").build(), null))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        ex -> assertThat(ex.getStatusCode().value()).isEqualTo(400));
        verify(userRepository, never()).saveAndFlush(any(User.class));
    }
}
