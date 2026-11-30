package dev.gnad.SpringModulith.module.ScheduleSharing.service;

import dev.gnad.SpringModulith.common.api.exception.BadRequestException;
import dev.gnad.SpringModulith.common.api.exception.ConflictException;
import dev.gnad.SpringModulith.common.api.exception.NotFoundException;
import dev.gnad.SpringModulith.common.notification.domain.MessageType;
import dev.gnad.SpringModulith.common.notification.service.NotificationService;
import dev.gnad.SpringModulith.common.transaction.AfterCommit;
import dev.gnad.SpringModulith.common.websocket.publisher.RealtimePublisher;
import dev.gnad.SpringModulith.common.websocket.publisher.SyncScope;
import dev.gnad.SpringModulith.common.websocket.security.TopicAccessGuard;
import dev.gnad.SpringModulith.module.Auth.domain.dto.UserSummaryDto;
import dev.gnad.SpringModulith.module.Auth.service.AuthService;
import dev.gnad.SpringModulith.module.Friendship.domain.event.FriendshipEndedEvent;
import dev.gnad.SpringModulith.module.Friendship.service.FriendshipService;
import dev.gnad.SpringModulith.module.ScheduleSharing.domain.Enum.Relation;
import dev.gnad.SpringModulith.module.ScheduleSharing.domain.Enum.ShareScope;
import dev.gnad.SpringModulith.module.ScheduleSharing.domain.dto.ScheduleDtos.*;
import dev.gnad.SpringModulith.module.ScheduleSharing.domain.entity.ScheduleShare;
import dev.gnad.SpringModulith.module.ScheduleSharing.internal.repository.ScheduleShareRepository;
import dev.gnad.SpringModulith.module.ToDoList.domain.entity.ToDoList;
import dev.gnad.SpringModulith.module.ToDoList.service.ToDoService;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

/** Granting, changing and revoking read-only access to the owner's schedule. */
@Service
public class ScheduleShareService {

    public static final String SCHEDULE_TOPIC_PREFIX = "/topic/schedules/";

    private final ScheduleShareRepository shareRepository;
    private final FriendshipService friendshipService;
    private final AuthService authService;
    private final ToDoService toDoService;
    private final NotificationService notificationService;
    private final TopicAccessGuard topicAccessGuard;
    private final RealtimePublisher realtimePublisher;

    public ScheduleShareService(ScheduleShareRepository shareRepository,
                                FriendshipService friendshipService,
                                AuthService authService,
                                ToDoService toDoService,
                                NotificationService notificationService,
                                TopicAccessGuard topicAccessGuard,
                                RealtimePublisher realtimePublisher) {
        this.shareRepository = shareRepository;
        this.friendshipService = friendshipService;
        this.authService = authService;
        this.toDoService = toDoService;
        this.notificationService = notificationService;
        this.topicAccessGuard = topicAccessGuard;
        this.realtimePublisher = realtimePublisher;
    }

    @Transactional
    public ShareDto create(Integer ownerId, CreateShareDto request) {
        Integer viewerId = request.viewerId();
        if (viewerId.equals(ownerId)) {
            throw new BadRequestException("You cannot share your schedule with yourself");
        }
        if (!friendshipService.areFriends(ownerId, viewerId)) {
            throw new BadRequestException("You can only share your schedule with your friends");
        }
        if (shareRepository.findByOwnerIdAndViewerId(ownerId, viewerId).isPresent()) {
            throw new ConflictException("You already share your schedule with this person");
        }

        ScheduleShare share = new ScheduleShare(ownerId, viewerId);
        share.setRelation(request.relation() == null ? Relation.FRIEND : request.relation());
        share.setDetailLevel(request.detailLevel());
        applyScope(share, ownerId, request.scope(), request.listIds());
        ScheduleShare saved = shareRepository.save(share);

        UserSummaryDto owner = authService.findSummary(ownerId);
        notificationService.notify(
                viewerId,
                MessageType.SCHEDULE_SHARED,
                owner.username(),
                owner.username(),
                Map.of("screen", "schedule", "ownerId", String.valueOf(ownerId)));

        return toDto(saved);
    }

    @Transactional
    public ShareDto update(Integer shareId, Integer ownerId, UpdateShareDto request) {
        ScheduleShare share = getOwned(shareId, ownerId);
        if (request.relation() != null) {
            share.setRelation(request.relation());
        }
        if (request.detailLevel() != null) {
            share.setDetailLevel(request.detailLevel());
        }
        if (request.scope() != null || request.listIds() != null) {
            ShareScope scope = request.scope() != null ? request.scope() : share.getScope();
            Set<Integer> listIds = request.listIds() != null ? request.listIds() : share.getListIds();
            applyScope(share, ownerId, scope, listIds);
        }
        share.touch();
        shareRepository.save(share);
        // The viewer's list and open schedule view show the new scope / detail level.
        realtimePublisher.sync(share.getViewerId(), SyncScope.SCHEDULE_SHARES);
        return toDto(share);
    }

    @Transactional
    public void revoke(Integer shareId, Integer ownerId) {
        ScheduleShare share = getOwned(shareId, ownerId);
        shareRepository.delete(share);
        invalidateAfterCommit(ownerId);
        realtimePublisher.sync(share.getViewerId(), SyncScope.SCHEDULE_SHARES);
    }

    /** A viewer may also stop following someone's schedule. */
    @Transactional
    public void leave(Integer shareId, Integer viewerId) {
        ScheduleShare share = shareRepository.findById(shareId)
                .filter(s -> s.getViewerId().equals(viewerId))
                .orElseThrow(() -> new NotFoundException("Schedule share not found"));
        shareRepository.delete(share);
        invalidateAfterCommit(share.getOwnerId());
        // The owner's "Shared with" list drops this viewer.
        realtimePublisher.sync(share.getOwnerId(), SyncScope.SCHEDULE_SHARES);
    }

    public List<ShareDto> given(Integer ownerId) {
        return toDtos(shareRepository.findByOwnerIdOrderByCreatedAtDesc(ownerId));
    }

    public List<ShareDto> received(Integer viewerId) {
        return toDtos(shareRepository.findByViewerIdOrderByCreatedAtDesc(viewerId).stream()
                .filter(s -> friendshipService.areFriends(s.getOwnerId(), viewerId))
                .toList());
    }

    /** The share that lets {@code viewerId} see {@code ownerId}'s schedule, if any is still valid. */
    public Optional<ScheduleShare> findValidShare(Integer ownerId, Integer viewerId) {
        return shareRepository.findByOwnerIdAndViewerId(ownerId, viewerId)
                .filter(s -> friendshipService.areFriends(ownerId, viewerId));
    }

    /** Unfriending or blocking revokes the shares in both directions. */
    @EventListener
    @Transactional
    public void onFriendshipEnded(FriendshipEndedEvent event) {
        removeShare(event.userId(), event.otherUserId());
        removeShare(event.otherUserId(), event.userId());
    }

    // ---------- Helpers ----------

    private void removeShare(Integer ownerId, Integer viewerId) {
        shareRepository.findByOwnerIdAndViewerId(ownerId, viewerId).ifPresent(share -> {
            shareRepository.delete(share);
            invalidateAfterCommit(ownerId);
        });
    }

    private void applyScope(ScheduleShare share, Integer ownerId, ShareScope scope, Set<Integer> listIds) {
        share.setScope(scope);
        if (scope == ShareScope.ALL) {
            share.setListIds(Set.of());
            return;
        }
        if (listIds == null || listIds.isEmpty()) {
            throw new BadRequestException("Choose at least one list to share");
        }
        List<ToDoList> owned = toDoService.findOwnedLists(ownerId, listIds);
        if (owned.size() != new HashSet<>(listIds).size()) {
            throw new BadRequestException("You can only share your own lists");
        }
        share.setListIds(new HashSet<>(listIds));
    }

    private ScheduleShare getOwned(Integer shareId, Integer ownerId) {
        return shareRepository.findById(shareId)
                .filter(s -> s.getOwnerId().equals(ownerId))
                .orElseThrow(() -> new NotFoundException("Schedule share not found"));
    }

    private void invalidateAfterCommit(Integer ownerId) {
        AfterCommit.run(() -> topicAccessGuard.invalidate(SCHEDULE_TOPIC_PREFIX + ownerId));
    }

    private List<ShareDto> toDtos(List<ScheduleShare> shares) {
        Set<Integer> userIds = new HashSet<>();
        shares.forEach(s -> {
            userIds.add(s.getOwnerId());
            userIds.add(s.getViewerId());
        });
        Map<Integer, UserSummaryDto> users = authService.findSummaries(userIds);
        return shares.stream().map(s -> toDto(s, users)).toList();
    }

    private ShareDto toDto(ScheduleShare share) {
        return toDto(share, authService.findSummaries(List.of(share.getOwnerId(), share.getViewerId())));
    }

    private ShareDto toDto(ScheduleShare share, Map<Integer, UserSummaryDto> users) {
        List<ListRefDto> lists = share.getScope() == ShareScope.ALL
                ? List.of()
                : toDoService.findOwnedLists(share.getOwnerId(), share.getListIds()).stream()
                        .map(l -> new ListRefDto(l.getId(), l.getTopic()))
                        .toList();
        return new ShareDto(
                share.getId(),
                users.getOrDefault(share.getOwnerId(), UserSummaryDto.unknown(share.getOwnerId())),
                users.getOrDefault(share.getViewerId(), UserSummaryDto.unknown(share.getViewerId())),
                share.getRelation(),
                share.getScope(),
                share.getDetailLevel(),
                lists,
                share.getCreatedAt());
    }
}
