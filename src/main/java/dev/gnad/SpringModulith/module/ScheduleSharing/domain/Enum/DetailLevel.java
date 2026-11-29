package dev.gnad.SpringModulith.module.ScheduleSharing.domain.Enum;

public enum DetailLevel {
    /** Topics, task names, times and done state. */
    FULL,
    /** Only time blocks labelled "Busy": the viewer sees when the owner is free, not what they do. */
    BUSY_ONLY
}
