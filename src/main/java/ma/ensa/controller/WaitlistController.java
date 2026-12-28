package ma.ensa.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import ma.ensa.dto.request.BookingRequest;
import ma.ensa.dto.response.BookingResponse;
import ma.ensa.dto.response.WaitlistEntryResponse;
import ma.ensa.entity.User;
import ma.ensa.service.WaitlistService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/waitlist")
@RequiredArgsConstructor
public class WaitlistController {

    private final WaitlistService waitlistService;

    @GetMapping
    public Map<String, List<WaitlistEntryResponse>> list(@AuthenticationPrincipal User user) {
        return Map.of("data", waitlistService.list(user.getId()));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, WaitlistEntryResponse> join(@Valid @RequestBody BookingRequest request,
                                                   @AuthenticationPrincipal User user) {
        return Map.of("data", waitlistService.join(request, user));
    }

    @PostMapping("/{id}/confirm")
    public Map<String, BookingResponse> confirm(@PathVariable Long id, @AuthenticationPrincipal User user) {
        return Map.of("data", waitlistService.confirm(id, user));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cancel(@PathVariable Long id, @AuthenticationPrincipal User user) {
        waitlistService.cancel(id, user);
    }
}
