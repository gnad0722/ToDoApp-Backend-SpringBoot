package dev.gnad.SpringModulith.module.Collaboration.domain.Enum;

public enum ListPermission {
    /** See the list, its tasks, comments, members, progress and activity. */
    VIEW,
    /** Comment on tasks. */
    COMMENT,
    /** Create, edit, complete, claim and assign tasks. */
    EDIT_TASKS,
    /** Edit list or project details and its schedule; delete it. */
    MANAGE_LIST,
    /** Invite and remove members, change roles. */
    MANAGE_MEMBERS
}
