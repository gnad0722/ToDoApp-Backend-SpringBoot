package dev.gnad.SpringModulith.module.Collaboration.domain.entity;

import dev.gnad.SpringModulith.common.domain.BaseEntity;
import dev.gnad.SpringModulith.module.Collaboration.domain.Enum.ListRole;
import dev.gnad.SpringModulith.module.Collaboration.domain.Enum.MemberStatus;
import dev.gnad.SpringModulith.module.ToDoList.domain.entity.ToDoList;
import jakarta.persistence.*;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import java.time.LocalDateTime;

/**
 * A user invited to (INVITED) or working on (ACTIVE) someone else's to-do list or
 * project. Rows are removed by the database when the list is deleted.
 */
@Entity
@Table(
        name = "list_member",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_list_member_list_user",
                columnNames = {"to_do_list_id", "userId"}),
        indexes = @Index(name = "idx_list_member_user_status", columnList = "userId, status")
)
public class ListMember extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "to_do_list_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private ToDoList toDoList;

    @Column(nullable = false)
    private Integer userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ListRole role;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private MemberStatus status = MemberStatus.INVITED;

    @Column(nullable = false)
    private Integer invitedById;

    private LocalDateTime joinedAt;

    public ListMember() {
    }

    public ListMember(ToDoList toDoList, Integer userId, ListRole role, Integer invitedById) {
        this.toDoList = toDoList;
        this.userId = userId;
        this.role = role;
        this.invitedById = invitedById;
    }

    public void activate() {
        this.status = MemberStatus.ACTIVE;
        this.joinedAt = LocalDateTime.now();
        this.setLastModifiedAt(this.joinedAt);
    }

    public boolean isActive() {
        return status == MemberStatus.ACTIVE;
    }

    public ToDoList getToDoList() {
        return toDoList;
    }

    public Integer getUserId() {
        return userId;
    }

    public ListRole getRole() {
        return role;
    }

    public void setRole(ListRole role) {
        this.role = role;
        this.setLastModifiedAt(LocalDateTime.now());
    }

    public MemberStatus getStatus() {
        return status;
    }

    public Integer getInvitedById() {
        return invitedById;
    }

    public LocalDateTime getJoinedAt() {
        return joinedAt;
    }
}
