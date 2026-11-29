package dev.gnad.SpringModulith.module.Collaboration.domain.Enum;

import java.util.EnumSet;
import java.util.Set;

/**
 * OWNER is never stored: it is the list's user. EDITOR and VIEWER are stored on ListMember.
 * Deleting a task is special-cased: owners delete any task, editors only the tasks they created.
 */
public enum ListRole {
    OWNER(EnumSet.allOf(ListPermission.class)),
    EDITOR(EnumSet.of(ListPermission.VIEW, ListPermission.COMMENT, ListPermission.EDIT_TASKS)),
    VIEWER(EnumSet.of(ListPermission.VIEW, ListPermission.COMMENT));

    private final Set<ListPermission> permissions;

    ListRole(Set<ListPermission> permissions) {
        this.permissions = permissions;
    }

    public boolean allows(ListPermission permission) {
        return permissions.contains(permission);
    }

    public boolean canWorkOnTasks() {
        return allows(ListPermission.EDIT_TASKS);
    }
}
