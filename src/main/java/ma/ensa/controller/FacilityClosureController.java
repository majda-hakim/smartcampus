package ma.ensa.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import ma.ensa.dto.request.FacilityClosureRequest;
import ma.ensa.dto.response.FacilityClosureResponse;
import ma.ensa.entity.User;
import ma.ensa.service.FacilityClosureService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/closures")
@RequiredArgsConstructor
public class FacilityClosureController {

    private final FacilityClosureService closureService;

    @GetMapping
    public Map<String, List<FacilityClosureResponse>> list(
            @RequestParam(value = "facility_id", required = false) Long facilityId) {
        return Map.of("data", closureService.list(facilityId));
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Map<String, FacilityClosureResponse>> create(
            @Valid @RequestBody FacilityClosureRequest request,
            @AuthenticationPrincipal User user) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(Map.of("data", closureService.create(request, user)));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        closureService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
