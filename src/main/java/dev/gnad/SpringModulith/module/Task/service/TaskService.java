package dev.gnad.SpringModulith.module.Task.service;

import dev.gnad.SpringModulith.common.api.exception.BadRequestException;
import dev.gnad.SpringModulith.common.api.exception.ConflictException;
import dev.gnad.SpringModulith.common.api.exception.ForbiddenException;
import dev.gnad.SpringModulith.common.api.exception.NotFoundException;
import dev.gnad.SpringModulith.common.notification.domain.MessageType;
import dev.gnad.SpringModulith.common.notification.service.NotificationService;
import dev.gnad.SpringModulith.common.utility.filter.FilterCondition;
import dev.gnad.SpringModulith.common.utility.filter.FilterSpecification;
import dev.gnad.SpringModulith.module.Auth.domain.dto.UserSummaryDto;
import dev.gnad.SpringModulith.module.Auth.service.AuthService;
import dev.gnad.SpringModulith.module.Collaboration.domain.Enum.ActivityType;
import dev.gnad.SpringModulith.module.Collaboration.domain.Enum.ListPermission;
import dev.gnad.SpringModulith.module.Collaboration.domain.Enum.ListRole;
import dev.gnad.SpringModulith.module.Collaboration.service.ActivityService;
import dev.gnad.SpringModulith.module.Collaboration.service.ListAccessService;
import dev.gnad.SpringModulith.module.Task.domain.dto.CreateTaskDto;
import dev.gnad.SpringModulith.module.Task.domain.dto.TaskDto;
import dev.gnad.SpringModulith.module.Task.domain.dto.TaskFilterField;
import dev.gnad.SpringModulith.module.Task.domain.dto.UpdateTaskDto;
import dev.gnad.SpringModulith.module.Task.domain.entity.Task;
import dev.gnad.SpringModulith.module.Task.internal.repository.TaskRepository;
import dev.gnad.SpringModulith.module.Task.policy.TaskPolicyFacade;
import dev.gnad.SpringModulith.module.ToDoList.domain.entity.ToDoList;
import dev.gnad.SpringModulith.module.ToDoList.service.ToDoService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;

/*
 * Every operation goes through ListAccessService, so the owner and the active
 * members of a shared list can work on its tasks (see ListRole for who may do what).
 * Task reads are not cached: a cache keyed only by task id would skip the access check.
 */
@Service
public class TaskService {

    private final TaskRepository taskRepository;
    private final TaskMappedService taskMappedService;
    private final ToDoService toDoService;
    private final TaskPolicyFacade taskPolicyFacade;
    private final NotificationService notificationService;
    private final ListAccessService listAccessService;
    private final ActivityService activityService;
    private final AuthService authService;

    public TaskService(TaskRepository taskRepository,
                       TaskMappedService taskMappedService,
                       ToDoService toDoService,
                       TaskPolicyFacade taskPolicyFacade,
                       NotificationService notificationService,
                       ListAccessService listAccessService,
                       ActivityService activityService,
                       AuthService authService) {
        this.taskRepository = taskRepository;
        this.taskMappedService = taskMappedService;
        this.toDoService = toDoService;
        this.taskPolicyFacade = taskPolicyFacade;
        this.notificationService = notificationService;
        this.listAccessService = listAccessService;
        this.activityService = activityService;
        this.authService = authService;
    }

    /**
     * Returns the managed entity (no access check). Use this from other modules
     * when an entity is needed to build a relation, e.g. Note -> Task.
     */
    public Task getReference(Integer id){
        return this.taskRepository.findById(id).orElseThrow(
                ()-> new NotFoundException("Task not found")
        );
    }

    public TaskDto findById(Integer id, Integer userId){
        return this.taskMappedService.toResponse(
                this.listAccessService.requireTask(id, userId, ListPermission.VIEW));
    }

    @Transactional
    public TaskDto create(CreateTaskDto taskDto, Integer userId){

        ToDoList toDoList = this.listAccessService.require(
                taskDto.toDoListId(), userId, ListPermission.EDIT_TASKS);

        Task task = this.taskMappedService.toObject(taskDto, toDoList);
        task.setCreatedById(userId);
        Task newTask = this.taskRepository.save(task);

        this.toDoService.changeTaskCount(
                toDoList.getId(),
                toDoList.getNumTask()+1
        );

        this.notificationService.notify(
                userId,
                MessageType.TASK_CREATED,
                newTask.getName()
        );
        this.activityService.record(toDoList, userId, ActivityType.TASK_CREATED, newTask.getId(), newTask.getName());

        return this.taskMappedService.toResponse(newTask);
    }

    public Page<TaskDto> findByToDoId(Integer toDoId,
                                      Integer userId,
                                      Pageable pageable,
                                      List<FilterCondition> conditionList){
        this.listAccessService.require(toDoId, userId, ListPermission.VIEW);

        Specification<Task> specification = FilterSpecification.build(
                conditionList,
                TaskFilterField.TASK_FILTER_FIELDS
        );

        return this.taskRepository.findAll( specification.and(
                FilterSpecification.belongsTo(toDoId,"toDoList")
        )
                ,pageable)
                .map(this.taskMappedService::toResponse);
    }

    @Transactional
    public TaskDto updateById(Integer taskId, UpdateTaskDto updateTaskDto, Integer userId){
        Task task = this.listAccessService.requireTask(taskId, userId, ListPermission.EDIT_TASKS);
        taskMappedService.patch(task, updateTaskDto);
        Task saved = this.taskRepository.save(task);

        this.notificationService.notify(
                userId,
                MessageType.TASK_UPDATED,
                saved.getName()
        );
        this.activityService.record(saved.getToDoList(), userId, ActivityType.TASK_UPDATED, saved.getId(), saved.getName());

        return this.taskMappedService.toResponse(saved);
    }

    /** Only the task's assignee or the owner of its list may complete it. */
    @Transactional
    public TaskDto markDone(Integer taskId , Integer userId){
        Task task = this.listAccessService.requireTask(taskId, userId, ListPermission.EDIT_TASKS);
        boolean isListOwner = this.listAccessService.isOwner(task.getToDoList(), userId);
        if (!isListOwner && !userId.equals(task.getAssigneeId())) {
            throw new ForbiddenException(task.getAssigneeId() == null
                    ? "Only the list owner can complete an unassigned task. Claim it first."
                    : "Only the assignee or the list owner can complete this task");
        }

        this.taskPolicyFacade.validateCanComplete(task);

        ToDoList toDoList = task.getToDoList();

        task.setDone(true);
        task.setCompletedById(userId);
        task.setCompletedAt(LocalDateTime.now());
        this.taskRepository.save(task);

        this.toDoService.changeTaskCompleteCount(
                toDoList.getId(),
                toDoList.getNumCompleteTask() +1);

        this.activityService.record(toDoList, userId, ActivityType.TASK_COMPLETED, task.getId(), task.getName());
        this.notifyCompletion(task, toDoList, userId);

        return this.taskMappedService.toResponse(task);
    }

    /** Owners delete any task; editors only the tasks they created. */
    @Transactional
    public void deleteById(
            Integer taskId,
            Integer userId
    ){
        Task task = this.getReference(taskId);
        ToDoList toDoList = task.getToDoList();

        ListRole role = this.listAccessService.roleOf(toDoList, userId);
        if (role == null) {
            throw new NotFoundException("Task not found");
        }
        boolean allowed = role == ListRole.OWNER
                || (role == ListRole.EDITOR && userId.equals(task.getCreatedById()));
        if (!allowed) {
            throw new ForbiddenException("Only the owner or the editor who created this task can delete it");
        }

        String name = task.getName();
        boolean wasDone = task.isDone();
        taskRepository.deleteById(taskId);

        this.toDoService.changeTaskCount(
                toDoList.getId(),
                toDoList.getNumTask()-1
        );
        if (wasDone) {
            this.toDoService.changeTaskCompleteCount(
                    toDoList.getId(),
                    Math.max(0, toDoList.getNumCompleteTask() - 1));
        }
        this.activityService.record(toDoList, userId, ActivityType.TASK_DELETED, taskId, name);
    }

    // ---------- Collaboration: assignment ----------

    /** Assigns an unassigned task to the current user. */
    @Transactional
    public TaskDto claim(Integer taskId, Integer userId) {
        Task task = this.listAccessService.requireTask(taskId, userId, ListPermission.EDIT_TASKS);
        if (task.isDone()) {
            throw new BadRequestException("This task is already completed");
        }
        if (task.getAssigneeId() != null && !task.getAssigneeId().equals(userId)) {
            throw new ConflictException("This task is already assigned to someone else");
        }
        task.setAssigneeId(userId);
        task.setAssignedById(userId);
        this.taskRepository.save(task);

        this.activityService.record(task.getToDoList(), userId, ActivityType.TASK_ASSIGNED, task.getId(), task.getName());
        return this.taskMappedService.toResponse(task);
    }

    /** Assigns the task to the owner or an editor of the list; {@code assigneeId} null unassigns it. */
    @Transactional
    public TaskDto assign(Integer taskId, Integer userId, Integer assigneeId) {
        Task task = this.listAccessService.requireTask(taskId, userId, ListPermission.EDIT_TASKS);
        ToDoList toDoList = task.getToDoList();

        if (assigneeId == null) {
            task.setAssigneeId(null);
            task.setAssignedById(null);
            this.taskRepository.save(task);
            this.activityService.record(toDoList, userId, ActivityType.TASK_UNASSIGNED, task.getId(), task.getName());
            return this.taskMappedService.toResponse(task);
        }

        if (task.isDone()) {
            throw new BadRequestException("This task is already completed");
        }
        ListRole assigneeRole = this.listAccessService.roleOf(toDoList, assigneeId);
        if (assigneeRole == null || !assigneeRole.canWorkOnTasks()) {
            throw new BadRequestException("Tasks can only be assigned to the owner or an editor of this list");
        }

        task.setAssigneeId(assigneeId);
        task.setAssignedById(userId);
        this.taskRepository.save(task);

        this.activityService.record(toDoList, userId, ActivityType.TASK_ASSIGNED, task.getId(), task.getName());
        if (!assigneeId.equals(userId)) {
            this.notificationService.notify(
                    assigneeId,
                    MessageType.TASK_ASSIGNED,
                    task.getName(),
                    this.usernameOf(userId),
                    this.taskData(task));
        }
        return this.taskMappedService.toResponse(task);
    }

    public Page<TaskDto> findAssignedTo(Integer userId, Pageable pageable) {
        return this.taskRepository.findByAssigneeId(userId, pageable)
                .map(this.taskMappedService::toResponse);
    }

    // ---------- Used by other modules ----------

    @Transactional
    public int unassignOpenTasks(Integer listId, Integer userId) {
        return this.taskRepository.unassignOpenTasks(listId, userId);
    }

    /** assigneeId -> [assigned, completed] for one list. */
    public Map<Integer, long[]> progressByAssignee(Integer listId) {
        Map<Integer, long[]> result = new HashMap<>();
        for (Object[] row : this.taskRepository.countByAssignee(listId)) {
            Integer assigneeId = (Integer) row[0];
            long assigned = ((Number) row[1]).longValue();
            long completed = row[2] == null ? 0 : ((Number) row[2]).longValue();
            result.put(assigneeId, new long[]{assigned, completed});
        }
        return result;
    }

    /** Tasks of the owner's lists overlapping [start, end), with their list loaded. */
    public List<Task> findOwnerTasksBetween(Integer ownerId,
                                            LocalDateTime start,
                                            LocalDateTime end,
                                            boolean includePrivate) {
        return this.taskRepository.findOwnerTasksBetween(ownerId, start, end, includePrivate);
    }

    /**
     * Start of the owner's next task at or after {@code after}, if any.
     * {@code listIds} = only these lists, or null for all of the owner's lists.
     */
    public Optional<LocalDateTime> findNextOwnerTaskStart(Integer ownerId,
                                                          LocalDateTime after,
                                                          boolean includePrivate,
                                                          Collection<Integer> listIds) {
        boolean allLists = listIds == null;
        if (!allLists && listIds.isEmpty()) {
            return Optional.empty();
        }
        return Optional.ofNullable(this.taskRepository.findNextOwnerTaskStart(
                ownerId, after, includePrivate, allLists, allLists ? List.of(-1) : listIds));
    }

    // ---------- Helpers ----------

    /** Tells the owner, and whoever assigned the task, that a member completed it. */
    private void notifyCompletion(Task task, ToDoList toDoList, Integer actorId) {
        Set<Integer> recipients = new LinkedHashSet<>();
        Integer ownerId = toDoList.getUser().getId();
        if (!ownerId.equals(actorId)) {
            recipients.add(ownerId);
        }
        Integer assignedBy = task.getAssignedById();
        if (assignedBy != null && !assignedBy.equals(actorId)
                && this.listAccessService.roleOf(toDoList, assignedBy) != null) {
            recipients.add(assignedBy);
        }
        if (recipients.isEmpty()) {
            return;
        }
        String actorName = this.usernameOf(actorId);
        for (Integer recipient : recipients) {
            this.notificationService.notify(
                    recipient,
                    MessageType.SHARED_TASK_COMPLETED,
                    task.getName(),
                    actorName,
                    this.taskData(task));
        }
    }

    private Map<String, String> taskData(Task task) {
        return Map.of(
                "screen", "task",
                "taskId", String.valueOf(task.getId()),
                "listId", String.valueOf(task.getToDoList().getId()));
    }

    private String usernameOf(Integer userId) {
        return this.authService.findSummaries(List.of(userId))
                .getOrDefault(userId, UserSummaryDto.unknown(userId))
                .username();
    }
}
