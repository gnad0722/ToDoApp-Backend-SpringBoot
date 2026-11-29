package dev.gnad.SpringModulith.module.Collaboration.controller;

import dev.gnad.SpringModulith.common.api.response.ApiResponse;
import dev.gnad.SpringModulith.common.api.response.PageResponse;
import dev.gnad.SpringModulith.common.provider.CurrentUserProvider;
import dev.gnad.SpringModulith.module.Collaboration.domain.dto.CollaborationDtos.CommentDto;
import dev.gnad.SpringModulith.module.Collaboration.domain.dto.CollaborationDtos.CommentRequestDto;
import dev.gnad.SpringModulith.module.Collaboration.service.CommentService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.function.Function;

@RestController
@RequestMapping("/api")
@Tag(
        name = "Task Comments",
        description = "Comments on tasks of shared to-do lists and projects"
)
public class CommentController {

    private final CommentService commentService;

    public CommentController(CommentService commentService) {
        this.commentService = commentService;
    }

    @GetMapping("/task/{taskId}/comments")
    public ResponseEntity<ApiResponse<PageResponse<CommentDto>>> getComments(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("taskId") Integer taskId,
            Pageable pageable) {
        PageResponse<CommentDto> response = PageResponse.from(
                commentService.list(taskId, CurrentUserProvider.getUserId(jwt), pageable),
                Function.identity());
        return ResponseEntity.ok(ApiResponse.success(response, "Comments retrieved successfully"));
    }

    @PostMapping("/task/{taskId}/comments")
    public ResponseEntity<ApiResponse<CommentDto>> addComment(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("taskId") Integer taskId,
            @Valid @RequestBody CommentRequestDto request) {
        CommentDto response = commentService.add(taskId, CurrentUserProvider.getUserId(jwt), request.content());
        return ResponseEntity.ok(ApiResponse.success(response, "Comment added"));
    }

    @PatchMapping("/comments/{id}")
    public ResponseEntity<ApiResponse<CommentDto>> editComment(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("id") Integer id,
            @Valid @RequestBody CommentRequestDto request) {
        CommentDto response = commentService.edit(id, CurrentUserProvider.getUserId(jwt), request.content());
        return ResponseEntity.ok(ApiResponse.success(response, "Comment updated"));
    }

    @DeleteMapping("/comments/{id}")
    public ResponseEntity<ApiResponse<Void>> deleteComment(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("id") Integer id) {
        commentService.delete(id, CurrentUserProvider.getUserId(jwt));
        return ResponseEntity.ok(ApiResponse.success(null, "Comment deleted"));
    }
}
