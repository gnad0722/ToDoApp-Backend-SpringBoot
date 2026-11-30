package dev.gnad.SpringModulith.common.notification.domain;

public enum MessageType {
    TODO_LIST_CREATED,
    TODO_LIST_UPDATED,
    TASK_CREATED,
    TASK_UPDATED,
    TODO_LIST_DUE,

    // Friendship
    FRIEND_REQUEST_RECEIVED,
    FRIEND_REQUEST_ACCEPTED,

    // Chat (push only, not stored as a notification)
    CHAT_MESSAGE,

    // Collaboration
    LIST_INVITATION,
    INVITATION_ACCEPTED,
    INVITATION_DECLINED,
    TASK_ASSIGNED,
    TASK_COMMENTED,
    SHARED_TASK_COMPLETED,
    REMOVED_FROM_LIST,

    // Schedule sharing
    SCHEDULE_SHARED
}
