package dev.gnad.SpringModulith.module.Friendship.service;

import dev.gnad.SpringModulith.common.api.exception.BadRequestException;
import dev.gnad.SpringModulith.common.api.exception.ConflictException;
import dev.gnad.SpringModulith.common.api.exception.NotFoundException;
import dev.gnad.SpringModulith.common.notification.domain.MessageType;
import dev.gnad.SpringModulith.common.notification.service.NotificationService;
import dev.gnad.SpringModulith.common.ratelimit.RateLimiter;
import dev.gnad.SpringModulith.common.websocket.presence.PresenceService;
import dev.gnad.SpringModulith.common.websocket.publisher.RealtimePublisher;
import dev.gnad.SpringModulith.common.websocket.publisher.SyncScope;
import dev.gnad.SpringModulith.module.Auth.domain.dto.UserSummaryDto;
import dev.gnad.SpringModulith.module.Auth.domain.entity.User;
import dev.gnad.SpringModulith.module.Auth.service.AuthService;
import dev.gnad.SpringModulith.module.Friendship.domain.Enum.FriendshipStatus;
import dev.gnad.SpringModulith.module.Friendship.domain.dto.FriendDto;
import dev.gnad.SpringModulith.module.Friendship.domain.dto.FriendRequestDto;
import dev.gnad.SpringModulith.module.Friendship.domain.entity.Friendship;
import dev.gnad.SpringModulith.module.Friendship.domain.event.FriendshipEndedEvent;
import dev.gnad.SpringModulith.module.Friendship.internal.repository.FriendshipRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.*;

/**
 * Friend requests, the friend list and blocking. {@link #areFriends(Integer, Integer)}
 * is the single check used by chat, collaboration invites and schedule sharing.
 */
@Service
public class FriendshipService {

    private static final int REQUESTS_PER_HOUR = 20;
    private static final String NO_SUCH_USER = "No user found with this email";

    private final FriendshipRepository friendshipRepository;
    private final AuthService authService;
    private final NotificationService notificationService;
    private final PresenceService presenceService;
    private final RateLimiter rateLimiter;
    private final ApplicationEventPublisher eventPublisher;
    private final RealtimePublisher realtimePublisher;

    public FriendshipService(FriendshipRepository friendshipRepository,
                             AuthService authService,
                             NotificationService notificationService,
                             PresenceService presenceService,
                             RateLimiter rateLimiter,
                             ApplicationEventPublisher eventPublisher,
                             RealtimePublisher realtimePublisher) {
        this.friendshipRepository = friendshipRepository;
        this.authService = authService;
        this.notificationService = notificationService;
        this.presenceService = presenceService;
        this.rateLimiter = rateLimiter;
        this.eventPublisher = eventPublisher;
        this.realtimePublisher = realtimePublisher;
    }

    // ---------- Checks used by other modules ----------

    public boolean areFriends(Integer userId, Integer otherUserId) {
        if (userId == null || otherUserId == null || userId.equals(otherUserId)) {
            return false;
        }
        return friendshipRepository.existsByUserLowIdAndUserHighIdAndStatus(
                Math.min(userId, otherUserId),
                Math.max(userId, otherUserId),
                FriendshipStatus.ACCEPTED);
    }

    public List<Integer> friendIds(Integer userId) {
        return friendshipRepository.findFriendIds(userId);
    }

    // ---------- Requests ----------

    @Transactional
    public FriendRequestDto sendRequest(Integer userId, String email) {
        rateLimiter.check("friend-request:" + userId, REQUESTS_PER_HOUR, Duration.ofHours(1));

        User target = authService.findByEmail(email)
                .orElseThrow(() -> new NotFoundException(NO_SUCH_USER));
        Integer targetId = target.getId();
        if (targetId.equals(userId)) {
            throw new BadRequestException("You cannot send a friend request to yourself");
        }

        Optional<Friendship> existing = findPair(userId, targetId);
        if (existing.isPresent()) {
            Friendship friendship = existing.get();
            switch (friendship.getStatus()) {
                case ACCEPTED -> throw new ConflictException("You are already friends");
                case BLOCKED -> {
                    if (userId.equals(friendship.getBlockedById())) {
                        throw new ConflictException("Unblock this user before sending a friend request");
                    }
                    // Do not reveal that the other user blocked you.
                    throw new NotFoundException(NO_SUCH_USER);
                }
                case PENDING -> {
                    if (userId.equals(friendship.getRequesterId())) {
                        throw new ConflictException("Friend request already sent");
                    }
                    // They already asked you: sending a request back accepts theirs.
                    return accept(friendship.getId(), userId);
                }
            }
        }

        Friendship saved = friendshipRepository.save(
                new Friendship(userId, targetId, FriendshipStatus.PENDING));

        UserSummaryDto me = authService.findSummary(userId);
        notificationService.notify(
                targetId,
                MessageType.FRIEND_REQUEST_RECEIVED,
                me.username(),
                me.username(),
                Map.of("screen", "friend-requests", "requestId", String.valueOf(saved.getId())));

        return toRequestDto(saved, Map.of(userId, me, targetId, UserSummaryDto.from(target)));
    }

    @Transactional
    public FriendRequestDto accept(Integer requestId, Integer userId) {
        Friendship friendship = getPendingRequest(requestId, userId);
        if (userId.equals(friendship.getRequesterId())) {
            throw new BadRequestException("You cannot accept your own friend request");
        }
        friendship.accept();
        friendshipRepository.save(friendship);

        UserSummaryDto me = authService.findSummary(userId);
        notificationService.notify(
                friendship.getRequesterId(),
                MessageType.FRIEND_REQUEST_ACCEPTED,
                me.username(),
                me.username(),
                Map.of("screen", "friends", "userId", String.valueOf(userId)));

        return toRequestDto(friendship, users(friendship));
    }

    /** Decline (receiver) or cancel (sender) a pending request. */
    @Transactional
    public void deleteRequest(Integer requestId, Integer userId) {
        Friendship friendship = getPendingRequest(requestId, userId);
        friendshipRepository.delete(friendship);
        // The other side's incoming/outgoing list must drop it too.
        realtimePublisher.sync(friendship.otherUser(userId), SyncScope.FRIENDS);
    }

    public List<FriendRequestDto> incomingRequests(Integer userId) {
        return toRequestDtos(friendshipRepository.findIncomingRequests(userId));
    }

    public List<FriendRequestDto> outgoingRequests(Integer userId) {
        return toRequestDtos(friendshipRepository.findOutgoingRequests(userId));
    }

    // ---------- Friends ----------

    public Page<FriendDto> friends(Integer userId, Pageable pageable) {
        Page<Friendship> page = friendshipRepository.findByUserAndStatus(
                userId, FriendshipStatus.ACCEPTED, pageable);

        Set<Integer> otherIds = new HashSet<>();
        page.forEach(f -> otherIds.add(f.otherUser(userId)));
        Map<Integer, UserSummaryDto> summaries = authService.findSummaries(otherIds);

        return page.map(f -> {
            Integer otherId = f.otherUser(userId);
            return new FriendDto(
                    f.getId(),
                    summaries.getOrDefault(otherId, UserSummaryDto.unknown(otherId)),
                    presenceService.isOnline(otherId),
                    f.getAcceptedAt());
        });
    }

    @Transactional
    public void unfriend(Integer userId, Integer friendId) {
        Friendship friendship = findPair(userId, friendId)
                .filter(f -> f.getStatus() == FriendshipStatus.ACCEPTED)
                .orElseThrow(() -> new NotFoundException("Friend not found"));
        friendshipRepository.delete(friendship);
        eventPublisher.publishEvent(new FriendshipEndedEvent(userId, friendId, false));
        realtimePublisher.sync(friendId, SyncScope.FRIENDS);
    }

    // ---------- Blocking ----------

    @Transactional
    public void block(Integer userId, Integer otherUserId) {
        if (userId.equals(otherUserId)) {
            throw new BadRequestException("You cannot block yourself");
        }
        authService.getReference(otherUserId);

        Optional<Friendship> existing = findPair(userId, otherUserId);
        if (existing.isPresent() && existing.get().getStatus() == FriendshipStatus.BLOCKED) {
            // Already blocked (by either side): nothing to change.
            return;
        }
        Friendship friendship = existing
                .orElseGet(() -> new Friendship(userId, otherUserId, FriendshipStatus.BLOCKED));
        friendship.block(userId);
        friendshipRepository.save(friendship);
        eventPublisher.publishEvent(new FriendshipEndedEvent(userId, otherUserId, true));
        // Their friend list, pending request, shares and shared lists are gone.
        realtimePublisher.sync(otherUserId, SyncScope.FRIENDS);
    }

    @Transactional
    public void unblock(Integer userId, Integer otherUserId) {
        Friendship friendship = findPair(userId, otherUserId)
                .filter(f -> f.getStatus() == FriendshipStatus.BLOCKED && userId.equals(f.getBlockedById()))
                .orElseThrow(() -> new NotFoundException("Blocked user not found"));
        friendshipRepository.delete(friendship);
    }

    public List<UserSummaryDto> blockedUsers(Integer userId) {
        List<Integer> ids = friendshipRepository.findBlockedBy(userId).stream()
                .map(f -> f.otherUser(userId))
                .toList();
        Map<Integer, UserSummaryDto> summaries = authService.findSummaries(ids);
        return ids.stream().map(id -> summaries.getOrDefault(id, UserSummaryDto.unknown(id))).toList();
    }

    // ---------- Helpers ----------

    private Optional<Friendship> findPair(Integer userId, Integer otherUserId) {
        return friendshipRepository.findByUserLowIdAndUserHighId(
                Math.min(userId, otherUserId),
                Math.max(userId, otherUserId));
    }

    private Friendship getPendingRequest(Integer requestId, Integer userId) {
        return friendshipRepository.findById(requestId)
                .filter(f -> f.getStatus() == FriendshipStatus.PENDING && f.involves(userId))
                .orElseThrow(() -> new NotFoundException("Friend request not found"));
    }

    private Map<Integer, UserSummaryDto> users(Friendship friendship) {
        return authService.findSummaries(List.of(friendship.getUserLowId(), friendship.getUserHighId()));
    }

    private List<FriendRequestDto> toRequestDtos(List<Friendship> friendships) {
        Set<Integer> ids = new HashSet<>();
        friendships.forEach(f -> {
            ids.add(f.getUserLowId());
            ids.add(f.getUserHighId());
        });
        Map<Integer, UserSummaryDto> summaries = authService.findSummaries(ids);
        return friendships.stream().map(f -> toRequestDto(f, summaries)).toList();
    }

    private FriendRequestDto toRequestDto(Friendship friendship, Map<Integer, UserSummaryDto> summaries) {
        Integer requesterId = friendship.getRequesterId();
        Integer receiverId = friendship.receiverId();
        return new FriendRequestDto(
                friendship.getId(),
                summaries.getOrDefault(requesterId, UserSummaryDto.unknown(requesterId)),
                summaries.getOrDefault(receiverId, UserSummaryDto.unknown(receiverId)),
                friendship.getStatus(),
                friendship.getCreatedAt());
    }
}
