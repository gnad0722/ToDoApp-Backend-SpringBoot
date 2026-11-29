package dev.gnad.SpringModulith.module.Task.controller;

import dev.gnad.SpringModulith.common.api.response.ApiResponse;
import dev.gnad.SpringModulith.common.api.response.PageResponse;
import dev.gnad.SpringModulith.common.provider.CurrentUserProvider;
import dev.gnad.SpringModulith.common.utility.filter.FilterCondition;
import dev.gnad.SpringModulith.common.utility.filter.FilterSpecification;
import dev.gnad.SpringModulith.module.Collaboration.domain.dto.CollaborationDtos.AssignTaskDto;
import dev.gnad.SpringModulith.module.Task.domain.dto.CreateTaskDto;
import dev.gnad.SpringModulith.module.Task.domain.dto.UpdateTaskDto;
import dev.gnad.SpringModulith.module.Task.domain.dto.TaskDto;
import dev.gnad.SpringModulith.module.Task.service.TaskService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.function.Function;

@RestController
@RequestMapping("/api/task")
@Tag(
        name = "Task Management",
        description = "APIs for managing tasks"
)
public class TaskController {
    private final TaskService taskService;


    public TaskController(TaskService taskService) {
        this.taskService = taskService;
    }

    @GetMapping("/{id}")
    public ResponseEntity <ApiResponse<TaskDto>> findById(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("id") Integer id)
    {

             TaskDto response= this.taskService.findById(id, CurrentUserProvider.getUserId(jwt));
             return ResponseEntity.ok(
                     ApiResponse.success(
                             response,
                             "Task retrieved successfully")
             );
    }

    /** Tasks assigned to the current user across all lists they can access. */
    @GetMapping("/assigned-to-me")
    public ResponseEntity<ApiResponse<PageResponse<TaskDto>>> findAssignedToMe(
            @AuthenticationPrincipal Jwt jwt,
            Pageable pageable)
    {
        PageResponse<TaskDto> response = PageResponse.from(
                this.taskService.findAssignedTo(CurrentUserProvider.getUserId(jwt), pageable),
                Function.identity());
        return ResponseEntity.ok(
                ApiResponse.success(response, "Assigned tasks retrieved successfully"));
    }

    @PostMapping("/{id}/claim")
    public ResponseEntity<ApiResponse<TaskDto>> claim(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("id") Integer id)
    {
        TaskDto response = this.taskService.claim(id, CurrentUserProvider.getUserId(jwt));
        return ResponseEntity.ok(ApiResponse.success(response, "Task claimed successfully"));
    }

    /** Body {"userId": 12} assigns the task; {"userId": null} unassigns it. */
    @PutMapping("/{id}/assignee")
    public ResponseEntity<ApiResponse<TaskDto>> assign(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("id") Integer id,
            @RequestBody AssignTaskDto request)
    {
        TaskDto response = this.taskService.assign(
                id, CurrentUserProvider.getUserId(jwt), request == null ? null : request.userId());
        return ResponseEntity.ok(ApiResponse.success(response, "Task assignee updated successfully"));
    }

    @PostMapping()
    public ResponseEntity <ApiResponse<TaskDto>> create(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody()CreateTaskDto taskDto)
    {
        TaskDto response = this.taskService.create(
                        taskDto,
                        CurrentUserProvider.getUserId(jwt)
                );
        return ResponseEntity.ok(
                ApiResponse.success(
                        response,
                        "Task created successfully")
        );
    }

    @GetMapping("/todo/{id}")
    public ResponseEntity<ApiResponse<PageResponse<TaskDto>>> findByToDoId(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) List<String> filters,
            @PathVariable("id") Integer toDoId,
            Pageable pageable)
    {
            List<FilterCondition>  conditions = FilterSpecification.parseFilters(filters);

            Page<TaskDto> tasks = this.taskService.findByToDoId(
                    toDoId, CurrentUserProvider.getUserId(jwt), pageable, conditions);

            PageResponse<TaskDto> response = PageResponse.from(tasks, Function.identity());
            return ResponseEntity.ok(
                    ApiResponse.success(
                            response,
                            "Tasks retrieved successfully "
                    )
            );
    }

    @PatchMapping("/{id}")
    public ResponseEntity<ApiResponse<TaskDto>> updateByTaskId(
            @PathVariable("id") Integer id,
            @RequestBody UpdateTaskDto updateTaskDto,
            @AuthenticationPrincipal Jwt jwt){

        TaskDto response = this.taskService.updateById(
                id,
                updateTaskDto,
                CurrentUserProvider.getUserId(jwt)
        );

        return ResponseEntity.ok(
                ApiResponse.success(
                        response,
                        "Update Task with Id: " + id + "is Successfully"
                )
        );
    }

    @PatchMapping("/done/{id}")
    public ResponseEntity<ApiResponse<TaskDto>> markDone(
            @PathVariable("id") Integer id,
            @AuthenticationPrincipal Jwt jwt){
        TaskDto response = this.taskService.markDone(
                        id,
                        CurrentUserProvider.getUserId(jwt)
                );

        return ResponseEntity.ok(
                ApiResponse.success(
                        response,
                        "Mark Done Task with Id: " + id + " successfully"
                )
        );
    }



    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<Void>> deleteTask(
            @PathVariable Integer id,
            @AuthenticationPrincipal Jwt jwt
    ) {
        this.taskService.deleteById(
                id,
                CurrentUserProvider.getUserId(jwt)
        );

        return ResponseEntity.ok(
                ApiResponse.success(null, "Task deleted successfully")
        );
    }
}

