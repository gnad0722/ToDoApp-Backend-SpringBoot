package dev.gnad.SpringModulith.module.Collaboration.domain.Enum;

public enum ActivityType {
    LIST_UPDATED,
    TASK_CREATED,
    TASK_UPDATED,
    TASK_COMPLETED,
    TASK_DELETED,
    TASK_ASSIGNED,
    TASK_UNASSIGNED,
    COMMENT_ADDED,
    COMMENT_UPDATED,
    COMMENT_DELETED,
    MEMBER_INVITED,
    MEMBER_JOINED,
    MEMBER_DECLINED,
    MEMBER_LEFT,
    MEMBER_REMOVED,
    MEMBER_ROLE_CHANGED;

    /** Live-only events are pushed to open screens but not stored in the activity feed. */
    public boolean isStored() {
        return this != COMMENT_UPDATED && this != COMMENT_DELETED && this != TASK_UPDATED;
    }
}
