package dev.gnad.SpringModulith.module.Task.domain.dto;

import java.time.LocalDateTime;

public record TaskDto(
        Integer id,
        String name,
        String description,
        boolean isDone,
        LocalDateTime expectStart,
        LocalDateTime expectEnd,
        LocalDateTime createdAt,
        LocalDateTime lastModifiedAt,
        Integer toDoId,
        Integer assigneeId,
        Integer createdById,
        Integer completedById,
        LocalDateTime completedAt
)
{
}
