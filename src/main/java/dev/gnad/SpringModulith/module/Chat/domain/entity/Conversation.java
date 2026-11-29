package dev.gnad.SpringModulith.module.Chat.domain.entity;

import dev.gnad.SpringModulith.common.domain.BaseEntity;
import jakarta.persistence.*;

import java.time.LocalDateTime;

/**
 * A 1-to-1 conversation between two friends, created on the first message.
 * As in Friendship, the smaller user id is stored in {@code userLowId}.
 */
@Entity
@Table(
        name = "conversation",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_conversation_pair",
                columnNames = {"userLowId", "userHighId"}),
        indexes = {
                @Index(name = "idx_conversation_low_last", columnList = "userLowId, lastMessageAt"),
                @Index(name = "idx_conversation_high_last", columnList = "userHighId, lastMessageAt")
        }
)
public class Conversation extends BaseEntity {

    @Column(nullable = false)
    private Integer userLowId;

    @Column(nullable = false)
    private Integer userHighId;

    private Integer lastMessageId;

    private LocalDateTime lastMessageAt;

    public Conversation() {
    }

    public Conversation(Integer userId, Integer otherUserId) {
        this.userLowId = Math.min(userId, otherUserId);
        this.userHighId = Math.max(userId, otherUserId);
    }

    public boolean involves(Integer userId) {
        return userLowId.equals(userId) || userHighId.equals(userId);
    }

    public Integer otherUser(Integer userId) {
        return userLowId.equals(userId) ? userHighId : userLowId;
    }

    public void registerMessage(ChatMessage message) {
        this.lastMessageId = message.getId();
        this.lastMessageAt = message.getCreatedAt();
        this.setLastModifiedAt(LocalDateTime.now());
    }

    public Integer getUserLowId() {
        return userLowId;
    }

    public Integer getUserHighId() {
        return userHighId;
    }

    public Integer getLastMessageId() {
        return lastMessageId;
    }

    public LocalDateTime getLastMessageAt() {
        return lastMessageAt;
    }
}
