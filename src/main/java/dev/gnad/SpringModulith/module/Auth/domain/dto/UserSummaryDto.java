package dev.gnad.SpringModulith.module.Auth.domain.dto;

import dev.gnad.SpringModulith.module.Auth.domain.entity.User;

/** The public part of a user shown to friends, members and viewers. */
public record UserSummaryDto(
        Integer id,
        String username,
        String email
) {
    public static UserSummaryDto from(User user) {
        return new UserSummaryDto(user.getId(), user.getUsername(), user.getEmail());
    }

    public static UserSummaryDto unknown(Integer id) {
        return new UserSummaryDto(id, "Unknown user", null);
    }
}
