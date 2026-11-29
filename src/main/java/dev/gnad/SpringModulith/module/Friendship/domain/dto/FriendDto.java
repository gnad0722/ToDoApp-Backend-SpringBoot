package dev.gnad.SpringModulith.module.Friendship.domain.dto;

import dev.gnad.SpringModulith.module.Auth.domain.dto.UserSummaryDto;

import java.time.LocalDateTime;

public record FriendDto(
        Integer friendshipId,
        UserSummaryDto user,
        boolean online,
        LocalDateTime friendsSince
) {
}
