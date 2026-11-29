package dev.gnad.SpringModulith.module.Collaboration.domain.event;

/**
 * Published whenever a list or one of its tasks changes, so schedule viewers'
 * open screens can refresh (see the ScheduleSharing module).
 */
public record ListChangedEvent(
        Integer listId,
        Integer ownerId,
        boolean isPrivate
) {
}
