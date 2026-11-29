package dev.gnad.SpringModulith.module.ToDoList.controller;

import dev.gnad.SpringModulith.common.api.exception.ForbiddenException;
import dev.gnad.SpringModulith.common.api.response.ApiResponse;
import dev.gnad.SpringModulith.common.api.response.PageResponse;
import dev.gnad.SpringModulith.common.provider.CurrentUserProvider;
import dev.gnad.SpringModulith.common.utility.filter.FilterCondition;
import dev.gnad.SpringModulith.common.utility.filter.FilterSpecification;
import dev.gnad.SpringModulith.module.ToDoList.domain.dto.CreateToDoDto;
import dev.gnad.SpringModulith.module.ToDoList.domain.dto.ToDoResponseDto;
import dev.gnad.SpringModulith.module.ToDoList.domain.dto.UpdateToDoDto;
import dev.gnad.SpringModulith.module.ToDoList.service.ToDoService;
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


@RestController()
@RequestMapping("/api/todo")
@Tag(
        name = "To Do List Management",
        description = "APIs for managing to-do list"
)
public class ToDoController {

    private final ToDoService toDoService;

    public ToDoController(ToDoService toDoService) {
        this.toDoService = toDoService;
    }

    @GetMapping("/me")
    public ResponseEntity<ApiResponse<PageResponse<ToDoResponseDto>>> getMyToDo(
          @AuthenticationPrincipal Jwt jwt,
          @RequestParam(required = false) List<String> filters,
          Pageable pageable)
    {
        List<FilterCondition> conditions = FilterSpecification.parseFilters(filters);

        Page<ToDoResponseDto> toDoLists = this.toDoService.findByUserId(
                CurrentUserProvider.getUserId(jwt)
                , pageable,
                conditions
        );
        PageResponse<ToDoResponseDto> response = PageResponse.from(
                toDoLists,
                Function.identity()
        );
        return ResponseEntity.ok(
                ApiResponse.success(
                        response,
                        "To Do List retrieved successfully"
                )
        );
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<ToDoResponseDto>> findById(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("id") Integer id){
            ToDoResponseDto responseDto = this.toDoService.getToDoById(id, CurrentUserProvider.getUserId(jwt));
            return ResponseEntity.ok(
                    ApiResponse.success(
                            responseDto,
                            "To Do List retrieved successfully.")
            );
    }

    /**
     * Lists of a user. Only that user may call it: to see someone else's day, use
     * schedule sharing (/api/schedules/{ownerId}/day); to work on their list, be a member.
     */
    @GetMapping("/user/{id}")
    public ResponseEntity<ApiResponse<PageResponse<ToDoResponseDto>>> findByUserId(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("id") Integer userId,
            @RequestParam(required = false) List<String> filters,
            Pageable pageable)
    {
        if (!userId.equals(CurrentUserProvider.getUserId(jwt))) {
            throw new ForbiddenException("You can only list your own to-do lists");
        }

        List<FilterCondition> conditions = FilterSpecification.parseFilters(filters);

        Page<ToDoResponseDto> toDoLists = this.toDoService.findByUserId(userId, pageable, conditions);
        PageResponse<ToDoResponseDto> response = PageResponse.from(
                toDoLists,
                Function.identity()
        );
        return ResponseEntity.ok(
                ApiResponse.success(
                        response,
                        "To Do List retrieved successfully"
                )
        );
    }

    @PostMapping("/")
    public ResponseEntity<ApiResponse<ToDoResponseDto>> create(
            @AuthenticationPrincipal Jwt jwt,
            @Valid  @RequestBody CreateToDoDto toDo){
        ToDoResponseDto responseDto = this.toDoService.createToDo(toDo, CurrentUserProvider.getUserId(jwt));
        return ResponseEntity.ok(
                ApiResponse.success(
                        responseDto,
                        "To Do List created successfully.")
        );
    }

    @PatchMapping("/{id}")
    public ResponseEntity<ApiResponse<ToDoResponseDto>> updateToDoById(
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody UpdateToDoDto toDoDto,
            @PathVariable("id") Integer id)
    {
        ToDoResponseDto response = this.toDoService.updateToDoById(
                        toDoDto,
                        id,
                        CurrentUserProvider.getUserId(jwt)
                );
        return ResponseEntity.ok(
                ApiResponse.success(
                        response,
                        "To Do List updated successfully"
                )
        );
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<Void>> deleteToDoById(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("id") Integer id
    ){
            this.toDoService.deleteToDoById(id, CurrentUserProvider.getUserId(jwt));
            return ResponseEntity.ok(
                    ApiResponse.success(
                            null,
                            "To Do List deleted successfully"
                    )
            );
    }
}
