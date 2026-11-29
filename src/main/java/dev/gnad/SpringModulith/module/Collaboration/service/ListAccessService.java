package dev.gnad.SpringModulith.module.Collaboration.service;

import dev.gnad.SpringModulith.common.api.exception.ForbiddenException;
import dev.gnad.SpringModulith.common.api.exception.NotFoundException;
import dev.gnad.SpringModulith.module.Collaboration.domain.Enum.ListPermission;
import dev.gnad.SpringModulith.module.Collaboration.domain.Enum.ListRole;
import dev.gnad.SpringModulith.module.Collaboration.domain.Enum.MemberStatus;
import dev.gnad.SpringModulith.module.Collaboration.domain.entity.ListMember;
import dev.gnad.SpringModulith.module.Collaboration.internal.repository.ListMemberRepository;
import dev.gnad.SpringModulith.module.Task.domain.entity.Task;
import dev.gnad.SpringModulith.module.Task.internal.repository.TaskRepository;
import dev.gnad.SpringModulith.module.ToDoList.domain.entity.ToDoList;
import dev.gnad.SpringModulith.module.ToDoList.internal.repository.ToDoRepository;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * The single access check for to-do lists, projects and their tasks.
 * Owner = the list's user; members come from ListMember (ACTIVE only).
 *
 * - No relation to the list at all -> 404, so ids of other people's lists are not revealed.
 * - A member without the permission -> 403.
 */
@Service
public class ListAccessService {

    private final ToDoRepository toDoRepository;
    private final TaskRepository taskRepository;
    private final ListMemberRepository memberRepository;

    public ListAccessService(ToDoRepository toDoRepository,
                             TaskRepository taskRepository,
                             ListMemberRepository memberRepository) {
        this.toDoRepository = toDoRepository;
        this.taskRepository = taskRepository;
        this.memberRepository = memberRepository;
    }

    public ToDoList require(Integer listId, Integer userId, ListPermission permission) {
        ToDoList list = toDoRepository.findById(listId)
                .orElseThrow(() -> new NotFoundException("To-do list not found"));
        check(list, userId, permission, "To-do list not found");
        return list;
    }

    public Task requireTask(Integer taskId, Integer userId, ListPermission permission) {
        Task task = taskRepository.findById(taskId)
                .orElseThrow(() -> new NotFoundException("Task not found"));
        check(task.getToDoList(), userId, permission, "Task not found");
        return task;
    }

    /** Only the owner of the task's list; everyone else gets 404 (used for the private Note). */
    public Task requireTaskOwner(Integer taskId, Integer userId) {
        Task task = taskRepository.findById(taskId)
                .orElseThrow(() -> new NotFoundException("Task not found"));
        if (!isOwner(task.getToDoList(), userId)) {
            throw new NotFoundException("Task not found");
        }
        return task;
    }

    /** OWNER, EDITOR, VIEWER, or null when the user has no (active) access. */
    public ListRole roleOf(ToDoList list, Integer userId) {
        if (list == null || userId == null) {
            return null;
        }
        if (isOwner(list, userId)) {
            return ListRole.OWNER;
        }
        return memberRepository.findByToDoList_IdAndUserId(list.getId(), userId)
                .filter(ListMember::isActive)
                .map(ListMember::getRole)
                .orElse(null);
    }

    public ListRole roleOf(Integer listId, Integer userId) {
        return toDoRepository.findById(listId).map(list -> roleOf(list, userId)).orElse(null);
    }

    public boolean isOwner(ToDoList list, Integer userId) {
        return list.getUser() != null && list.getUser().getId().equals(userId);
    }

    public List<Integer> activeMemberIds(Integer listId) {
        return memberRepository.findByToDoList_IdAndStatus(listId, MemberStatus.ACTIVE).stream()
                .map(ListMember::getUserId)
                .toList();
    }

    public boolean hasActiveMembers(Integer listId) {
        return memberRepository.existsByToDoList_IdAndStatus(listId, MemberStatus.ACTIVE);
    }

    private void check(ToDoList list, Integer userId, ListPermission permission, String notFoundMessage) {
        ListRole role = roleOf(list, userId);
        if (role == null) {
            throw new NotFoundException(notFoundMessage);
        }
        if (!role.allows(permission)) {
            throw new ForbiddenException(messageFor(permission));
        }
    }

    private static String messageFor(ListPermission permission) {
        return switch (permission) {
            case VIEW -> "You cannot view this list";
            case COMMENT -> "You cannot comment on this list";
            case EDIT_TASKS -> "Viewers cannot change tasks";
            case MANAGE_LIST -> "Only the owner can change this list";
            case MANAGE_MEMBERS -> "Only the owner can manage members";
        };
    }
}
