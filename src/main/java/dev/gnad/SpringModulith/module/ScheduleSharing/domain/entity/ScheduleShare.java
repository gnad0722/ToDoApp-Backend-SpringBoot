package dev.gnad.SpringModulith.module.ScheduleSharing.domain.entity;

import dev.gnad.SpringModulith.common.domain.BaseEntity;
import dev.gnad.SpringModulith.module.ScheduleSharing.domain.Enum.DetailLevel;
import dev.gnad.SpringModulith.module.ScheduleSharing.domain.Enum.Relation;
import dev.gnad.SpringModulith.module.ScheduleSharing.domain.Enum.ShareScope;
import jakarta.persistence.*;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Set;

/**
 * Read-only access for {@code viewerId} to {@code ownerId}'s day. Revoking deletes
 * the row. {@code listIds} is used only when scope is SELECTED; ids of lists that
 * were deleted later are simply ignored.
 */
@Entity
@Table(
        name = "schedule_share",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_schedule_share_owner_viewer",
                columnNames = {"ownerId", "viewerId"}),
        indexes = @Index(name = "idx_schedule_share_viewer", columnList = "viewerId")
)
public class ScheduleShare extends BaseEntity {

    @Column(nullable = false)
    private Integer ownerId;

    @Column(nullable = false)
    private Integer viewerId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Relation relation = Relation.FRIEND;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ShareScope scope = ShareScope.ALL;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private DetailLevel detailLevel = DetailLevel.FULL;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(
            name = "schedule_share_list",
            joinColumns = @JoinColumn(name = "share_id"))
    @Column(name = "to_do_list_id", nullable = false)
    private Set<Integer> listIds = new HashSet<>();

    public ScheduleShare() {
    }

    public ScheduleShare(Integer ownerId, Integer viewerId) {
        this.ownerId = ownerId;
        this.viewerId = viewerId;
    }

    public boolean includesList(Integer listId) {
        return scope == ShareScope.ALL || listIds.contains(listId);
    }

    public void touch() {
        this.setLastModifiedAt(LocalDateTime.now());
    }

    public Integer getOwnerId() {
        return ownerId;
    }

    public Integer getViewerId() {
        return viewerId;
    }

    public Relation getRelation() {
        return relation;
    }

    public void setRelation(Relation relation) {
        this.relation = relation;
    }

    public ShareScope getScope() {
        return scope;
    }

    public void setScope(ShareScope scope) {
        this.scope = scope;
    }

    public DetailLevel getDetailLevel() {
        return detailLevel;
    }

    public void setDetailLevel(DetailLevel detailLevel) {
        this.detailLevel = detailLevel;
    }

    public Set<Integer> getListIds() {
        return listIds;
    }

    public void setListIds(Set<Integer> listIds) {
        this.listIds.clear();
        if (listIds != null) {
            this.listIds.addAll(listIds);
        }
    }
}
