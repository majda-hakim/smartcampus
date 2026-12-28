package ma.ensa.dto.request;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

@Data
public class UpdateUserRequest {
    @Pattern(regexp = "^(?i)(student|teacher|faculty|admin)$")
    private String role;

    @JsonProperty("is_active")
    private Boolean active;
}
