package dev.gnad.SpringModulith.module.Friendship.domain.dto;

import dev.gnad.SpringModulith.module.Auth.domain.dto.UserSummaryDto;
import dev.gnad.SpringModulith.module.Friendship.domain.Enum.FriendshipStatus;

import java.time.LocalDateTime;

public record FriendRequestDto(
        Integer id,
        UserSummaryDto requester,
        UserSummaryDto receiver,
        FriendshipStatus status,
        LocalDateTime createdAt
) {
}
