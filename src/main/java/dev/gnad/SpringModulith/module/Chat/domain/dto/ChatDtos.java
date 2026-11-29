package dev.gnad.SpringModulith.module.Chat.domain.dto;

import dev.gnad.SpringModulith.module.Auth.domain.dto.UserSummaryDto;
import dev.gnad.SpringModulith.module.Chat.domain.entity.ChatMessage;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

/** Request and response shapes of the chat API (REST and STOMP). */
public final class ChatDtos {

    private ChatDtos() {
    }

    /** REST POST /api/chat/messages and STOMP /app/chat.send. */
    public record SendMessageDto(
            @NotNull Integer toUserId,
            @NotBlank @Size(max = ChatMessage.MAX_LENGTH) String content,
            @Size(max = 64) String clientMessageId
    ) {
    }

    public record EditMessageDto(
            @NotBlank @Size(max = ChatMessage.MAX_LENGTH) String content
    ) {
    }

    /** {@code upToMessageId} null = everything up to the latest message. */
    public record MarkReadDto(Integer upToMessageId) {
    }

    /** STOMP /app/chat.read. */
    public record SocketMarkReadDto(@NotNull Integer conversationId, Integer upToMessageId) {
    }

    /** STOMP /app/chat.typing. */
    public record TypingDto(@NotNull Integer toUserId, boolean typing) {
    }

    /** Pushed on /user/queue/messages for new, edited and deleted messages; clients upsert by id. */
    public record ChatMessageDto(
            Integer id,
            Integer conversationId,
            Integer senderId,
            Integer recipientId,
            String content,
            String clientMessageId,
            LocalDateTime createdAt,
            LocalDateTime editedAt,
            boolean deleted
    ) {
        public static ChatMessageDto from(ChatMessage message) {
            return new ChatMessageDto(
                    message.getId(),
                    message.getConversationId(),
                    message.getSenderId(),
                    message.getRecipientId(),
                    message.isDeleted() ? null : message.getContent(),
                    message.getClientMessageId(),
                    message.getCreatedAt(),
                    message.getEditedAt(),
                    message.isDeleted());
        }
    }

    public record ConversationDto(
            Integer id,
            UserSummaryDto otherUser,
            boolean otherUserOnline,
            ChatMessageDto lastMessage,
            long unreadCount,
            LocalDateTime lastMessageAt
    ) {
    }

    /** Pushed on /user/queue/read-receipts to the other participant. */
    public record ReadReceiptDto(Integer conversationId, Integer readerId, Integer lastReadMessageId) {
    }

    /** Pushed on /user/queue/typing. */
    public record TypingEventDto(Integer conversationId, Integer fromUserId, boolean typing) {
    }

    /** Pushed on /user/queue/errors when a STOMP frame is rejected. */
    public record ChatErrorDto(String message) {
    }
}
