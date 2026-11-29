package dev.gnad.SpringModulith.module.ScheduleSharing.controller;

import dev.gnad.SpringModulith.common.api.response.ApiResponse;
import dev.gnad.SpringModulith.common.provider.CurrentUserProvider;
import dev.gnad.SpringModulith.module.ScheduleSharing.domain.dto.ScheduleDtos.*;
import dev.gnad.SpringModulith.module.ScheduleSharing.service.ScheduleShareService;
import dev.gnad.SpringModulith.module.ScheduleSharing.service.ScheduleViewService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api")
@Tag(
        name = "Schedule Sharing",
        description = "Share a read-only view of your day with friends and family"
)
public class ScheduleSharingController {

    private final ScheduleShareService shareService;
    private final ScheduleViewService viewService;

    public ScheduleSharingController(ScheduleShareService shareService, ScheduleViewService viewService) {
        this.shareService = shareService;
        this.viewService = viewService;
    }

    // ---------- Managing shares ----------

    @PostMapping("/schedule-shares")
    public ResponseEntity<ApiResponse<ShareDto>> create(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody CreateShareDto request) {
        ShareDto response = shareService.create(CurrentUserProvider.getUserId(jwt), request);
        return ResponseEntity.ok(ApiResponse.success(response, "Schedule shared"));
    }

    @GetMapping("/schedule-shares/given")
    public ResponseEntity<ApiResponse<List<ShareDto>>> getGiven(@AuthenticationPrincipal Jwt jwt) {
        List<ShareDto> response = shareService.given(CurrentUserProvider.getUserId(jwt));
        return ResponseEntity.ok(ApiResponse.success(response, "Schedule shares retrieved successfully"));
    }

    @GetMapping("/schedule-shares/received")
    public ResponseEntity<ApiResponse<List<ShareDto>>> getReceived(@AuthenticationPrincipal Jwt jwt) {
        List<ShareDto> response = shareService.received(CurrentUserProvider.getUserId(jwt));
        return ResponseEntity.ok(ApiResponse.success(response, "Shared schedules retrieved successfully"));
    }

    @PatchMapping("/schedule-shares/{id}")
    public ResponseEntity<ApiResponse<ShareDto>> update(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("id") Integer id,
            @RequestBody UpdateShareDto request) {
        ShareDto response = shareService.update(id, CurrentUserProvider.getUserId(jwt), request);
        return ResponseEntity.ok(ApiResponse.success(response, "Schedule share updated"));
    }

    @DeleteMapping("/schedule-shares/{id}")
    public ResponseEntity<ApiResponse<Void>> revoke(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("id") Integer id) {
        shareService.revoke(id, CurrentUserProvider.getUserId(jwt));
        return ResponseEntity.ok(ApiResponse.success(null, "Schedule share revoked"));
    }

    /** The viewer stops seeing a schedule shared with them. */
    @DeleteMapping("/schedule-shares/received/{id}")
    public ResponseEntity<ApiResponse<Void>> leave(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("id") Integer id) {
        shareService.leave(id, CurrentUserProvider.getUserId(jwt));
        return ResponseEntity.ok(ApiResponse.success(null, "Schedule removed from your list"));
    }

    // ---------- Viewing ----------

    /** date defaults to today (server time). */
    @GetMapping("/schedules/{ownerId}/day")
    public ResponseEntity<ApiResponse<DayScheduleDto>> getDay(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("ownerId") Integer ownerId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        DayScheduleDto response = viewService.day(
                ownerId, CurrentUserProvider.getUserId(jwt), date == null ? LocalDate.now() : date);
        return ResponseEntity.ok(ApiResponse.success(response, "Schedule retrieved successfully"));
    }

    /** start defaults to today (server time); returns 7 days of counts. */
    @GetMapping("/schedules/{ownerId}/week")
    public ResponseEntity<ApiResponse<WeekScheduleDto>> getWeek(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("ownerId") Integer ownerId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start) {
        WeekScheduleDto response = viewService.week(
                ownerId, CurrentUserProvider.getUserId(jwt), start == null ? LocalDate.now() : start);
        return ResponseEntity.ok(ApiResponse.success(response, "Week retrieved successfully"));
    }
}
