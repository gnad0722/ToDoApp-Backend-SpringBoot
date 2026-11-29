package dev.gnad.SpringModulith.module.Chat.domain.entity;

import dev.gnad.SpringModulith.common.domain.BaseEntity;
import jakarta.persistence.*;

import java.time.LocalDateTime;

/**
 * How far a user has read a conversation. Unread count = messages with a larger
 * id than {@code lastReadMessageId} that the user did not send.
 */
@Entity
@Table(
        name = "conversation_read_state",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_read_state_conversation_user",
                columnNames = {"conversationId", "userId"})
)
public class ConversationReadState extends BaseEntity {

    @Column(nullable = false)
    private Integer conversationId;

    @Column(nullable = false)
    private Integer userId;

    @Column(nullable = false)
    private Integer lastReadMessageId = 0;

    public ConversationReadState() {
    }

    public ConversationReadState(Integer conversationId, Integer userId) {
        this.conversationId = conversationId;
        this.userId = userId;
    }

    /** Moves the read marker forward only; returns true when it moved. */
    public boolean advanceTo(Integer messageId) {
        if (messageId == null || messageId <= lastReadMessageId) {
            return false;
        }
        this.lastReadMessageId = messageId;
        this.setLastModifiedAt(LocalDateTime.now());
        return true;
    }

    public Integer getConversationId() {
        return conversationId;
    }

    public Integer getUserId() {
        return userId;
    }

    public Integer getLastReadMessageId() {
        return lastReadMessageId;
    }
}
