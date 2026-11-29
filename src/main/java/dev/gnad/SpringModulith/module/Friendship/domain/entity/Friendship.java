package dev.gnad.SpringModulith.module.Friendship.domain.entity;

import dev.gnad.SpringModulith.common.domain.BaseEntity;
import dev.gnad.SpringModulith.module.Friendship.domain.Enum.FriendshipStatus;
import jakarta.persistence.*;

import java.time.LocalDateTime;

/**
 * One row per pair of users. The smaller user id is always stored in
 * {@code userLowId}, so the unique constraint guarantees a pair appears only once,
 * whoever sent the request. Declined, cancelled and removed friendships are deleted.
 */
@Entity
@Table(
        name = "friendship",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_friendship_pair",
                columnNames = {"userLowId", "userHighId"}),
        indexes = {
                @Index(name = "idx_friendship_low_status", columnList = "userLowId, status"),
                @Index(name = "idx_friendship_high_status", columnList = "userHighId, status")
        }
)
public class Friendship extends BaseEntity {

    @Column(nullable = false)
    private Integer userLowId;

    @Column(nullable = false)
    private Integer userHighId;

    /** Who sent the request (for BLOCKED rows: who created the row). */
    @Column(nullable = false)
    private Integer requesterId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private FriendshipStatus status;

    /** Set only when status is BLOCKED. */
    private Integer blockedById;

    private LocalDateTime acceptedAt;

    public Friendship() {
    }

    public Friendship(Integer requesterId, Integer otherUserId, FriendshipStatus status) {
        this.userLowId = Math.min(requesterId, otherUserId);
        this.userHighId = Math.max(requesterId, otherUserId);
        this.requesterId = requesterId;
        this.status = status;
    }

    public boolean involves(Integer userId) {
        return userLowId.equals(userId) || userHighId.equals(userId);
    }

    public Integer otherUser(Integer userId) {
        return userLowId.equals(userId) ? userHighId : userLowId;
    }

    /** The user who received the request. */
    public Integer receiverId() {
        return otherUser(requesterId);
    }

    public void accept() {
        this.status = FriendshipStatus.ACCEPTED;
        this.acceptedAt = LocalDateTime.now();
        this.blockedById = null;
        this.setLastModifiedAt(this.acceptedAt);
    }

    public void block(Integer byUserId) {
        this.status = FriendshipStatus.BLOCKED;
        this.blockedById = byUserId;
        this.acceptedAt = null;
        this.setLastModifiedAt(LocalDateTime.now());
    }

    public Integer getUserLowId() {
        return userLowId;
    }

    public Integer getUserHighId() {
        return userHighId;
    }

    public Integer getRequesterId() {
        return requesterId;
    }

    public FriendshipStatus getStatus() {
        return status;
    }

    public Integer getBlockedById() {
        return blockedById;
    }

    public LocalDateTime getAcceptedAt() {
        return acceptedAt;
    }
}
