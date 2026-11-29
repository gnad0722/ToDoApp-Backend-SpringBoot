package dev.gnad.SpringModulith.module.Friendship.domain.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

public record SendFriendRequestDto(
        @NotBlank
        @Email
        String email
) {
}
