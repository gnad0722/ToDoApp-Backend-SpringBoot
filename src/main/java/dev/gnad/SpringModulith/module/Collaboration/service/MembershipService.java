package dev.gnad.SpringModulith.module.Collaboration.service;

import dev.gnad.SpringModulith.common.api.exception.BadRequestException;
import dev.gnad.SpringModulith.common.api.exception.NotFoundException;
import dev.gnad.SpringModulith.common.notification.domain.MessageType;
import dev.gnad.SpringModulith.common.notification.service.NotificationService;
import dev.gnad.SpringModulith.common.transaction.AfterCommit;
import dev.gnad.SpringModulith.common.websocket.security.TopicAccessGuard;
import dev.gnad.SpringModulith.module.Auth.domain.dto.UserSummaryDto;
import dev.gnad.SpringModulith.module.Auth.service.AuthService;
import dev.gnad.SpringModulith.module.Collaboration.domain.Enum.ActivityType;
import dev.gnad.SpringModulith.module.Collaboration.domain.Enum.ListPermission;
import dev.gnad.SpringModulith.module.Collaboration.domain.Enum.ListRole;
import dev.gnad.SpringModulith.module.Collaboration.domain.Enum.MemberStatus;
import dev.gnad.SpringModulith.module.Collaboration.domain.dto.CollaborationDtos.*;
import dev.gnad.SpringModulith.module.Collaboration.domain.entity.ListMember;
import dev.gnad.SpringModulith.module.Collaboration.internal.repository.ListMemberRepository;
import dev.gnad.SpringModulith.module.Friendship.domain.event.FriendshipEndedEvent;
import dev.gnad.SpringModulith.module.Friendship.service.FriendshipService;
import dev.gnad.SpringModulith.module.Project.domain.entity.Project;
import dev.gnad.SpringModulith.module.Task.service.TaskService;
import dev.gnad.SpringModulith.module.ToDoList.domain.entity.ToDoList;
import org.springframework.context.event.EventListener;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

/**
 * Inviting friends into a to-do list or project, answering invitations,
 * roles, removing members and leaving.
 */
@Service
public class MembershipService {

    private final ListMemberRepository memberRepository;
    private final ListAccessService accessService;
    private final ActivityService activityService;
    private final FriendshipService friendshipService;
    private final AuthService authService;
    private final NotificationService notificationService;
    private final TaskService taskService;
    private final TopicAccessGuard topicAccessGuard;

    public MembershipService(ListMemberRepository memberRepository,
                             ListAccessService accessService,
                             ActivityService activityService,
                             FriendshipService friendshipService,
                             AuthService authService,
                             NotificationService notificationService,
                             TaskService taskService,
                             TopicAccessGuard topicAccessGuard) {
        this.memberRepository = memberRepository;
        this.accessService = accessService;
        this.activityService = activityService;
        this.friendshipService = friendshipService;
        this.authService = authService;
        this.notificationService = notificationService;
        this.taskService = taskService;
        this.topicAccessGuard = topicAccessGuard;
    }

    // ---------- Owner actions ----------

    @Transactional
    public List<MemberDto> invite(Integer listId, Integer ownerId, InviteMembersDto request) {
        ToDoList list = accessService.require(listId, ownerId, ListPermission.MANAGE_MEMBERS);
        ListRole role = requireMemberRole(request.role());

        Set<Integer> userIds = new LinkedHashSet<>(request.userIds());
        userIds.remove(ownerId);
        for (Integer userId : userIds) {
            if (!friendshipService.areFriends(ownerId, userId)) {
                throw new BadRequestException("You can only invite your friends (user " + userId + " is not your friend)");
            }
        }

        String ownerName = usernameOf(ownerId);
        for (Integer userId : userIds) {
            if (memberRepository.findByToDoList_IdAndUserId(listId, userId).isPresent()) {
                continue;
            }
            ListMember member = memberRepository.save(new ListMember(list, userId, role, ownerId));
            notificationService.notify(
                    userId,
                    MessageType.LIST_INVITATION,
                    list.getTopic(),
                    ownerName,
                    Map.of(
                            "screen", "list-invitations",
                            "invitationId", String.valueOf(member.getId()),
                            "listId", String.valueOf(listId)));
            activityService.record(list, ownerId, ActivityType.MEMBER_INVITED, null, usernameOf(userId));
        }
        return members(listId, ownerId);
    }

    @Transactional
    public MemberDto changeRole(Integer listId, Integer ownerId, Integer memberUserId, ListRole newRole) {
        ToDoList list = accessService.require(listId, ownerId, ListPermission.MANAGE_MEMBERS);
        ListRole role = requireMemberRole(newRole);
        ListMember member = getMember(listId, memberUserId);

        member.setRole(role);
        memberRepository.save(member);
        if (!role.canWorkOnTasks()) {
            taskService.unassignOpenTasks(listId, memberUserId);
        }
        activityService.record(list, ownerId, ActivityType.MEMBER_ROLE_CHANGED, null,
                usernameOf(memberUserId) + " is now " + role.name().toLowerCase());
        return toMemberDto(member, authService.findSummaries(List.of(memberUserId)), taskService.progressByAssignee(listId));
    }

    @Transactional
    public void removeMember(Integer listId, Integer ownerId, Integer memberUserId) {
        ToDoList list = accessService.require(listId, ownerId, ListPermission.MANAGE_MEMBERS);
        ListMember member = getMember(listId, memberUserId);
        boolean wasActive = member.isActive();

        deleteMembership(member);
        if (wasActive) {
            notificationService.notify(
                    memberUserId,
                    MessageType.REMOVED_FROM_LIST,
                    list.getTopic(),
                    usernameOf(ownerId),
                    Map.of("screen", "shared-lists", "listId", String.valueOf(listId)));
        }
        activityService.record(list, ownerId, ActivityType.MEMBER_REMOVED, null, usernameOf(memberUserId));
    }

    // ---------- Member actions ----------

    public List<InvitationDto> myInvitations(Integer userId) {
        List<ListMember> invitations = memberRepository.findByUserAndStatus(userId, MemberStatus.INVITED);
        Set<Integer> ownerIds = new HashSet<>();
        invitations.forEach(m -> ownerIds.add(m.getToDoList().getUser().getId()));
        Map<Integer, UserSummaryDto> owners = authService.findSummaries(ownerIds);

        return invitations.stream()
                .map(m -> {
                    ToDoList list = m.getToDoList();
                    Integer ownerId = list.getUser().getId();
                    return new InvitationDto(
                            m.getId(),
                            list.getId(),
                            list.getTopic(),
                            list instanceof Project,
                            owners.getOrDefault(ownerId, UserSummaryDto.unknown(ownerId)),
                            m.getRole(),
                            m.getCreatedAt());
                })
                .toList();
    }

    @Transactional
    public SharedListDto acceptInvitation(Integer invitationId, Integer userId) {
        ListMember member = getInvitation(invitationId, userId);
        member.activate();
        memberRepository.save(member);

        ToDoList list = member.getToDoList();
        String username = usernameOf(userId);
        invalidateTopicAfterCommit(list.getId());
        activityService.record(list, userId, ActivityType.MEMBER_JOINED, null, username);
        notifyInviter(member, list, userId, username, MessageType.INVITATION_ACCEPTED);

        Integer ownerId = list.getUser().getId();
        return toSharedListDto(member, authService.findSummaries(List.of(ownerId)));
    }

    @Transactional
    public void declineInvitation(Integer invitationId, Integer userId) {
        ListMember member = getInvitation(invitationId, userId);
        ToDoList list = member.getToDoList();
        String username = usernameOf(userId);
        memberRepository.delete(member);
        // Shown in the feed and pushed to open list screens, so the owner sees the pending invite go away.
        activityService.record(list, userId, ActivityType.MEMBER_DECLINED, null, username);
        notifyInviter(member, list, userId, username, MessageType.INVITATION_DECLINED);
    }

    /** Tells whoever sent the invitation (the list owner when unknown) how it was answered. */
    private void notifyInviter(ListMember member, ToDoList list, Integer userId, String username, MessageType type) {
        Integer inviterId = member.getInvitedById() != null ? member.getInvitedById() : list.getUser().getId();
        if (inviterId == null || inviterId.equals(userId)) {
            return;
        }
        notificationService.notify(
                inviterId,
                type,
                list.getTopic(),
                username,
                // "task" without a taskId opens the list itself (see firebase-messaging-sw.js).
                Map.of("screen", "task", "listId", String.valueOf(list.getId())));
    }

    @Transactional
    public void leave(Integer listId, Integer userId) {
        ListMember member = memberRepository.findByToDoList_IdAndUserId(listId, userId)
                .orElseThrow(() -> new NotFoundException("You are not a member of this list"));
        ToDoList list = member.getToDoList();
        deleteMembership(member);
        activityService.record(list, userId, ActivityType.MEMBER_LEFT, null, usernameOf(userId));
    }

    // ---------- Reading ----------

    /** Owner first, then members. Pending invitations are visible to the owner only. */
    public List<MemberDto> members(Integer listId, Integer userId) {
        ToDoList list = accessService.require(listId, userId, ListPermission.VIEW);
        boolean isOwner = accessService.isOwner(list, userId);
        Integer ownerId = list.getUser().getId();

        List<ListMember> rows = memberRepository.findByToDoList_IdOrderByCreatedAtAsc(listId).stream()
                .filter(m -> isOwner || m.isActive())
                .toList();

        Set<Integer> ids = new HashSet<>();
        ids.add(ownerId);
        rows.forEach(m -> ids.add(m.getUserId()));
        Map<Integer, UserSummaryDto> users = authService.findSummaries(ids);
        Map<Integer, long[]> progress = taskService.progressByAssignee(listId);

        List<MemberDto> result = new ArrayList<>();
        long[] ownerProgress = progress.getOrDefault(ownerId, new long[]{0, 0});
        result.add(new MemberDto(
                users.getOrDefault(ownerId, UserSummaryDto.unknown(ownerId)),
                ListRole.OWNER,
                MemberStatus.ACTIVE,
                list.getCreatedAt(),
                ownerProgress[0],
                ownerProgress[1]));
        rows.forEach(m -> result.add(toMemberDto(m, users, progress)));
        return result;
    }

    public Page<SharedListDto> sharedWithMe(Integer userId, Pageable pageable) {
        Page<ListMember> page = memberRepository.findActiveByUser(userId, pageable);
        Set<Integer> ownerIds = new HashSet<>();
        page.forEach(m -> ownerIds.add(m.getToDoList().getUser().getId()));
        Map<Integer, UserSummaryDto> owners = authService.findSummaries(ownerIds);
        return page.map(m -> toSharedListDto(m, owners));
    }

    // ---------- Friendship ended ----------

    /** A block removes both users from each other's lists; a plain unfriend keeps memberships. */
    @EventListener
    @Transactional
    public void onFriendshipEnded(FriendshipEndedEvent event) {
        if (!event.blocked()) {
            return;
        }
        List<ListMember> memberships = new ArrayList<>();
        memberships.addAll(memberRepository.findMembershipsInListsOf(event.userId(), event.otherUserId()));
        memberships.addAll(memberRepository.findMembershipsInListsOf(event.otherUserId(), event.userId()));
        memberships.forEach(this::deleteMembership);
    }

    // ---------- Helpers ----------

    private void deleteMembership(ListMember member) {
        Integer listId = member.getToDoList().getId();
        Integer userId = member.getUserId();
        memberRepository.delete(member);
        taskService.unassignOpenTasks(listId, userId);
        invalidateTopicAfterCommit(listId);
    }

    /** Drops cached WebSocket access decisions once the membership change is committed. */
    private void invalidateTopicAfterCommit(Integer listId) {
        AfterCommit.run(() -> topicAccessGuard.invalidate(ActivityService.LIST_TOPIC_PREFIX + listId));
    }

    private ListMember getMember(Integer listId, Integer userId) {
        return memberRepository.findByToDoList_IdAndUserId(listId, userId)
                .orElseThrow(() -> new NotFoundException("Member not found"));
    }

    private ListMember getInvitation(Integer invitationId, Integer userId) {
        return memberRepository.findById(invitationId)
                .filter(m -> m.getUserId().equals(userId) && m.getStatus() == MemberStatus.INVITED)
                .orElseThrow(() -> new NotFoundException("Invitation not found"));
    }

    private static ListRole requireMemberRole(ListRole role) {
        if (role == null || role == ListRole.OWNER) {
            throw new BadRequestException("Role must be EDITOR or VIEWER");
        }
        return role;
    }

    private MemberDto toMemberDto(ListMember member, Map<Integer, UserSummaryDto> users, Map<Integer, long[]> progress) {
        long[] counts = progress.getOrDefault(member.getUserId(), new long[]{0, 0});
        return new MemberDto(
                users.getOrDefault(member.getUserId(), UserSummaryDto.unknown(member.getUserId())),
                member.getRole(),
                member.getStatus(),
                member.getJoinedAt(),
                counts[0],
                counts[1]);
    }

    private SharedListDto toSharedListDto(ListMember member, Map<Integer, UserSummaryDto> owners) {
        ToDoList list = member.getToDoList();
        Integer ownerId = list.getUser().getId();
        return new SharedListDto(
                list.getId(),
                list.getTopic(),
                list instanceof Project,
                owners.getOrDefault(ownerId, UserSummaryDto.unknown(ownerId)),
                member.getRole(),
                list.getStartTime(),
                list.getNumTask(),
                list.getNumCompleteTask(),
                member.getJoinedAt());
    }

    private String usernameOf(Integer userId) {
        return authService.findSummaries(List.of(userId))
                .getOrDefault(userId, UserSummaryDto.unknown(userId))
                .username();
    }
}
