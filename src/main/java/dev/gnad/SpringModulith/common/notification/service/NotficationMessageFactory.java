package dev.gnad.SpringModulith.common.notification.service;

import dev.gnad.SpringModulith.common.notification.domain.MessageContent;
import dev.gnad.SpringModulith.common.notification.domain.MessageType;


public class NotficationMessageFactory {

    public static MessageContent create(
            MessageType type,
            String resourceName
    ) {
        return create(type, resourceName, null);
    }

    /**
     * @param resourceName the to-do list topic, task name, or chat message preview
     * @param actorName    username of the user who caused the event (may be null)
     */
    public static MessageContent create(
            MessageType type,
            String resourceName,
            String actorName
    ) {
        String actor = actorName == null || actorName.isBlank() ? "Someone" : actorName;

        return switch (type) {
            case TODO_LIST_CREATED -> new MessageContent(
                    "ToDo List Created",
                    "Your ToDo List '" + resourceName
                            + "' has been created successfully."
            );

            case TODO_LIST_UPDATED -> new MessageContent(
                    "ToDo List Updated",
                    "Your ToDo List '" + resourceName
                            + "' has been updated successfully."
            );


            case TASK_CREATED -> new MessageContent(
                    "Task Created",
                    "Your task '" + resourceName
                            + "' has been created successfully."
            );

            case TASK_UPDATED -> new MessageContent(
                    "Task Updated",
                    "Your task '" + resourceName
                            + "' has been updated successfully."
            );

            case TODO_LIST_DUE -> new MessageContent(
                    "To Do List Starts Today",
                    "Your To Do List '" + resourceName
                            + "' is scheduled to start today."
            );

            case FRIEND_REQUEST_RECEIVED -> new MessageContent(
                    "New Friend Request",
                    actor + " sent you a friend request."
            );

            case FRIEND_REQUEST_ACCEPTED -> new MessageContent(
                    "Friend Request Accepted",
                    actor + " accepted your friend request."
            );

            case CHAT_MESSAGE -> new MessageContent(
                    actor,
                    resourceName
            );

            case LIST_INVITATION -> new MessageContent(
                    "New Invitation",
                    actor + " invited you to join '" + resourceName + "'."
            );

            case INVITATION_ACCEPTED -> new MessageContent(
                    "Invitation Accepted",
                    actor + " accepted your invitation and joined '" + resourceName + "'."
            );

            case INVITATION_DECLINED -> new MessageContent(
                    "Invitation Declined",
                    actor + " declined your invitation to '" + resourceName + "'."
            );

            case TASK_ASSIGNED -> new MessageContent(
                    "Task Assigned",
                    actor + " assigned you the task '" + resourceName + "'."
            );

            case TASK_COMMENTED -> new MessageContent(
                    "New Comment",
                    actor + " commented on the task '" + resourceName + "'."
            );

            case SHARED_TASK_COMPLETED -> new MessageContent(
                    "Task Completed",
                    actor + " completed the task '" + resourceName + "'."
            );

            case REMOVED_FROM_LIST -> new MessageContent(
                    "Removed From List",
                    "You were removed from '" + resourceName + "'."
            );

            case SCHEDULE_SHARED -> new MessageContent(
                    "Schedule Shared",
                    actor + " shared their schedule with you."
            );
        };
    }
}
