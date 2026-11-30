package dev.gnad.SpringModulith.module.Chat.controller;

import dev.gnad.SpringModulith.common.api.response.ApiResponse;
import dev.gnad.SpringModulith.common.api.response.PageResponse;
import dev.gnad.SpringModulith.common.provider.CurrentUserProvider;
import dev.gnad.SpringModulith.module.Chat.domain.dto.ChatDtos.*;
import dev.gnad.SpringModulith.module.Chat.service.ChatService;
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
 * REST side of chat: history, conversation list and a fallback for sending
 * without a WebSocket. Real-time delivery happens over STOMP (see ChatSocketController).
 */
@RestController
@RequestMapping("/api/chat")
@Tag(
        name = "Chat",
        description = "1-to-1 chat between friends (history and REST fallback; live delivery over STOMP /ws)"
)
public class ChatController {

    private final ChatService chatService;

    public ChatController(ChatService chatService) {
        this.chatService = chatService;
    }

    @GetMapping("/conversations")
    public ResponseEntity<ApiResponse<PageResponse<ConversationDto>>> getConversations(
            @AuthenticationPrincipal Jwt jwt,
            Pageable pageable) {
        PageResponse<ConversationDto> response = PageResponse.from(
                chatService.conversations(CurrentUserProvider.getUserId(jwt), pageable),
                Function.identity());
        return ResponseEntity.ok(ApiResponse.success(response, "Conversations retrieved successfully"));
    }

    @GetMapping("/conversations/with/{friendId}")
    public ResponseEntity<ApiResponse<ConversationDto>> getConversationWith(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("friendId") Integer friendId) {
        ConversationDto response = chatService.conversationWith(CurrentUserProvider.getUserId(jwt), friendId);
        return ResponseEntity.ok(ApiResponse.success(response, "Conversation retrieved successfully"));
    }

    @GetMapping("/conversations/{id}")
    public ResponseEntity<ApiResponse<ConversationDto>> getConversation(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("id") Integer conversationId) {
        ConversationDto response = chatService.conversation(conversationId, CurrentUserProvider.getUserId(jwt));
        return ResponseEntity.ok(ApiResponse.success(response, "Conversation retrieved successfully"));
    }

    @GetMapping("/conversations/{id}/messages")
    public ResponseEntity<ApiResponse<List<ChatMessageDto>>> getMessages(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("id") Integer conversationId,
            @RequestParam(required = false) Integer before,
            @RequestParam(defaultValue = "30") int size) {
        List<ChatMessageDto> response = chatService.history(
                conversationId, CurrentUserProvider.getUserId(jwt), before, size);
        return ResponseEntity.ok(ApiResponse.success(response, "Messages retrieved successfully"));
    }

    @PostMapping("/conversations/{id}/read")
    public ResponseEntity<ApiResponse<ReadReceiptDto>> markRead(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("id") Integer conversationId,
            @RequestBody(required = false) MarkReadDto request) {
        ReadReceiptDto response = chatService.markRead(
                conversationId,
                CurrentUserProvider.getUserId(jwt),
                request == null ? null : request.upToMessageId());
        return ResponseEntity.ok(ApiResponse.success(response, "Conversation marked as read"));
    }

    @GetMapping("/unread-count")
    public ResponseEntity<ApiResponse<Long>> getUnreadCount(@AuthenticationPrincipal Jwt jwt) {
        long response = chatService.totalUnread(CurrentUserProvider.getUserId(jwt));
        return ResponseEntity.ok(ApiResponse.success(response, "Unread message count retrieved successfully"));
    }

    @PostMapping("/messages")
    public ResponseEntity<ApiResponse<ChatMessageDto>> send(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody SendMessageDto request) {
        ChatMessageDto response = chatService.send(CurrentUserProvider.getUserId(jwt), request);
        return ResponseEntity.ok(ApiResponse.success(response, "Message sent"));
    }

    @PatchMapping("/messages/{id}")
    public ResponseEntity<ApiResponse<ChatMessageDto>> edit(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("id") Integer messageId,
            @Valid @RequestBody EditMessageDto request) {
        ChatMessageDto response = chatService.edit(messageId, CurrentUserProvider.getUserId(jwt), request);
        return ResponseEntity.ok(ApiResponse.success(response, "Message updated"));
    }

    @DeleteMapping("/messages/{id}")
    public ResponseEntity<ApiResponse<ChatMessageDto>> delete(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("id") Integer messageId) {
        ChatMessageDto response = chatService.delete(messageId, CurrentUserProvider.getUserId(jwt));
        return ResponseEntity.ok(ApiResponse.success(response, "Message deleted"));
    }
}
