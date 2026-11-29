package dev.gnad.SpringModulith.module.Collaboration.controller;

import dev.gnad.SpringModulith.common.api.response.ApiResponse;
import dev.gnad.SpringModulith.common.api.response.PageResponse;
import dev.gnad.SpringModulith.common.provider.CurrentUserProvider;
import dev.gnad.SpringModulith.module.Collaboration.domain.dto.CollaborationDtos.*;
import dev.gnad.SpringModulith.module.Collaboration.service.ActivityService;
import dev.gnad.SpringModulith.module.Collaboration.service.MembershipService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.function.Function;

/**
 * Sharing a to-do list or project with friends (a project id is also a list id).
 * The list's tasks are used through the existing /api/task endpoints.
 */
@RestController
@RequestMapping("/api/lists")
@Tag(
        name = "Collaboration",
        description = "Share to-do lists and projects with friends: members, invitations, activity"
)
public class CollaborationController {

    private final MembershipService membershipService;
    private final ActivityService activityService;

    public CollaborationController(MembershipService membershipService, ActivityService activityService) {
        this.membershipService = membershipService;
        this.activityService = activityService;
    }

    @PostMapping("/{listId}/members")
    public ResponseEntity<ApiResponse<List<MemberDto>>> invite(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("listId") Integer listId,
            @Valid @RequestBody InviteMembersDto request) {
        List<MemberDto> response = membershipService.invite(listId, CurrentUserProvider.getUserId(jwt), request);
        return ResponseEntity.ok(ApiResponse.success(response, "Invitations sent"));
    }

    @GetMapping("/{listId}/members")
    public ResponseEntity<ApiResponse<List<MemberDto>>> getMembers(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("listId") Integer listId) {
        List<MemberDto> response = membershipService.members(listId, CurrentUserProvider.getUserId(jwt));
        return ResponseEntity.ok(ApiResponse.success(response, "Members retrieved successfully"));
    }

    @PatchMapping("/{listId}/members/{userId}")
    public ResponseEntity<ApiResponse<MemberDto>> changeRole(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("listId") Integer listId,
            @PathVariable("userId") Integer userId,
            @Valid @RequestBody ChangeRoleDto request) {
        MemberDto response = membershipService.changeRole(
                listId, CurrentUserProvider.getUserId(jwt), userId, request.role());
        return ResponseEntity.ok(ApiResponse.success(response, "Member role updated"));
    }

    @DeleteMapping("/{listId}/members/me")
    public ResponseEntity<ApiResponse<Void>> leave(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("listId") Integer listId) {
        membershipService.leave(listId, CurrentUserProvider.getUserId(jwt));
        return ResponseEntity.ok(ApiResponse.success(null, "You left the list"));
    }

    @DeleteMapping("/{listId}/members/{userId}")
    public ResponseEntity<ApiResponse<Void>> removeMember(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("listId") Integer listId,
            @PathVariable("userId") Integer userId) {
        membershipService.removeMember(listId, CurrentUserProvider.getUserId(jwt), userId);
        return ResponseEntity.ok(ApiResponse.success(null, "Member removed"));
    }

    @GetMapping("/invitations")
    public ResponseEntity<ApiResponse<List<InvitationDto>>> getInvitations(@AuthenticationPrincipal Jwt jwt) {
        List<InvitationDto> response = membershipService.myInvitations(CurrentUserProvider.getUserId(jwt));
        return ResponseEntity.ok(ApiResponse.success(response, "Invitations retrieved successfully"));
    }

    @PostMapping("/invitations/{id}/accept")
    public ResponseEntity<ApiResponse<SharedListDto>> acceptInvitation(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("id") Integer id) {
        SharedListDto response = membershipService.acceptInvitation(id, CurrentUserProvider.getUserId(jwt));
        return ResponseEntity.ok(ApiResponse.success(response, "Invitation accepted"));
    }

    @PostMapping("/invitations/{id}/decline")
    public ResponseEntity<ApiResponse<Void>> declineInvitation(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("id") Integer id) {
        membershipService.declineInvitation(id, CurrentUserProvider.getUserId(jwt));
        return ResponseEntity.ok(ApiResponse.success(null, "Invitation declined"));
    }

    @GetMapping("/shared-with-me")
    public ResponseEntity<ApiResponse<PageResponse<SharedListDto>>> getSharedWithMe(
            @AuthenticationPrincipal Jwt jwt,
            Pageable pageable) {
        PageResponse<SharedListDto> response = PageResponse.from(
                membershipService.sharedWithMe(CurrentUserProvider.getUserId(jwt), pageable),
                Function.identity());
        return ResponseEntity.ok(ApiResponse.success(response, "Shared lists retrieved successfully"));
    }

    @GetMapping("/{listId}/activity")
    public ResponseEntity<ApiResponse<List<ActivityDto>>> getActivity(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("listId") Integer listId,
            @RequestParam(required = false) Integer before,
            @RequestParam(defaultValue = "30") int size) {
        List<ActivityDto> response = activityService.feed(listId, CurrentUserProvider.getUserId(jwt), before, size);
        return ResponseEntity.ok(ApiResponse.success(response, "Activity retrieved successfully"));
    }
}
