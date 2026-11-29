package dev.gnad.SpringModulith.module.Friendship.controller;

import dev.gnad.SpringModulith.common.api.response.ApiResponse;
import dev.gnad.SpringModulith.common.api.response.PageResponse;
import dev.gnad.SpringModulith.common.provider.CurrentUserProvider;
import dev.gnad.SpringModulith.module.Auth.domain.dto.UserSummaryDto;
import dev.gnad.SpringModulith.module.Friendship.domain.dto.FriendDto;
import dev.gnad.SpringModulith.module.Friendship.domain.dto.FriendRequestDto;
import dev.gnad.SpringModulith.module.Friendship.domain.dto.SendFriendRequestDto;
import dev.gnad.SpringModulith.module.Friendship.service.FriendshipService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.function.Function;

@RestController
@RequestMapping("/api/friends")
@Tag(
        name = "Friendship",
        description = "Friend requests, friend list and blocking"
)
public class FriendshipController {

    private final FriendshipService friendshipService;

    public FriendshipController(FriendshipService friendshipService) {
        this.friendshipService = friendshipService;
    }

    @PostMapping("/requests")
    public ResponseEntity<ApiResponse<FriendRequestDto>> sendRequest(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody SendFriendRequestDto request) {
        FriendRequestDto response = friendshipService.sendRequest(
                CurrentUserProvider.getUserId(jwt), request.email());
        return ResponseEntity.ok(ApiResponse.success(response, "Friend request sent"));
    }

    /** direction = incoming (default) or outgoing. */
    @GetMapping("/requests")
    public ResponseEntity<ApiResponse<List<FriendRequestDto>>> getRequests(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue = "incoming") String direction) {
        Integer userId = CurrentUserProvider.getUserId(jwt);
        List<FriendRequestDto> response = "outgoing".equalsIgnoreCase(direction)
                ? friendshipService.outgoingRequests(userId)
                : friendshipService.incomingRequests(userId);
        return ResponseEntity.ok(ApiResponse.success(response, "Friend requests retrieved successfully"));
    }

    @PostMapping("/requests/{id}/accept")
    public ResponseEntity<ApiResponse<FriendRequestDto>> accept(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("id") Integer id) {
        FriendRequestDto response = friendshipService.accept(id, CurrentUserProvider.getUserId(jwt));
        return ResponseEntity.ok(ApiResponse.success(response, "Friend request accepted"));
    }

    /** Decline a request you received, or cancel one you sent. */
    @DeleteMapping("/requests/{id}")
    public ResponseEntity<ApiResponse<Void>> deleteRequest(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("id") Integer id) {
        friendshipService.deleteRequest(id, CurrentUserProvider.getUserId(jwt));
        return ResponseEntity.ok(ApiResponse.success(null, "Friend request removed"));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<PageResponse<FriendDto>>> getFriends(
            @AuthenticationPrincipal Jwt jwt,
            Pageable pageable) {
        PageResponse<FriendDto> response = PageResponse.from(
                friendshipService.friends(CurrentUserProvider.getUserId(jwt), pageable),
                Function.identity());
        return ResponseEntity.ok(ApiResponse.success(response, "Friends retrieved successfully"));
    }

    @DeleteMapping("/{friendId}")
    public ResponseEntity<ApiResponse<Void>> unfriend(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("friendId") Integer friendId) {
        friendshipService.unfriend(CurrentUserProvider.getUserId(jwt), friendId);
        return ResponseEntity.ok(ApiResponse.success(null, "Friend removed"));
    }

    @GetMapping("/blocked")
    public ResponseEntity<ApiResponse<List<UserSummaryDto>>> getBlocked(@AuthenticationPrincipal Jwt jwt) {
        List<UserSummaryDto> response = friendshipService.blockedUsers(CurrentUserProvider.getUserId(jwt));
        return ResponseEntity.ok(ApiResponse.success(response, "Blocked users retrieved successfully"));
    }

    @PostMapping("/{userId}/block")
    public ResponseEntity<ApiResponse<Void>> block(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("userId") Integer userId) {
        friendshipService.block(CurrentUserProvider.getUserId(jwt), userId);
        return ResponseEntity.ok(ApiResponse.success(null, "User blocked"));
    }

    @DeleteMapping("/{userId}/block")
    public ResponseEntity<ApiResponse<Void>> unblock(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("userId") Integer userId) {
        friendshipService.unblock(CurrentUserProvider.getUserId(jwt), userId);
        return ResponseEntity.ok(ApiResponse.success(null, "User unblocked"));
    }
}
