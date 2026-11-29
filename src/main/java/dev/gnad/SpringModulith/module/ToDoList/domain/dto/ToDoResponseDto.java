package dev.gnad.SpringModulith.module.ToDoList.domain.dto;

import java.time.LocalDateTime;

public record ToDoResponseDto(
    Integer id,
    String topic,
    LocalDateTime startTime,
    Integer numTask,
    Integer numCompleteTask,
    LocalDateTime createdAt,
    LocalDateTime lastModifiedAt,
    Integer ownerId,
    boolean isPrivate
) {
}
