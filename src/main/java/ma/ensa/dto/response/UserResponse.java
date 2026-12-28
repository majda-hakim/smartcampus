package ma.ensa.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import ma.ensa.entity.User;

import java.time.LocalDateTime;

/**
 * Vue publique d'un utilisateur : ne contient jamais le mot de passe.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserResponse {

    private Long id;
    private String name;
    private String email;
    /** En minuscules : student | teacher | admin */
    private String role;
    private String studentId;
    private String department;
    private String academicGroup;

    @JsonProperty("is_active")
    private boolean active;

    private boolean emailNotificationsEnabled;

    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public static UserResponse from(User u) {
        return UserResponse.builder()
                .id(u.getId())
                .name(u.getName())
                .email(u.getEmail())
                .role(u.getRole() == null ? null : u.getRole().name().toLowerCase())
                .studentId(u.getStudentId())
                .department(u.getDepartment())
                .academicGroup(u.getAcademicGroup() == null ? null : u.getAcademicGroup().getGroupCode())
                .active(u.isActive())
                .emailNotificationsEnabled(u.isEmailNotificationsEnabled())
                .createdAt(u.getCreatedAt())
                .updatedAt(u.getUpdatedAt())
                .build();
    }
}
