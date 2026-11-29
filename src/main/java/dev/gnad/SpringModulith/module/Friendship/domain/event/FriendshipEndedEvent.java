package dev.gnad.SpringModulith.module.Friendship.domain.event;

/**
 * Published (synchronously, inside the transaction) when two users stop being
 * friends: unfriend ({@code blocked = false}) or block ({@code blocked = true}).
 * Schedule sharing revokes shares between them; collaboration removes them from
 * each other's lists when the friendship ended with a block.
 */
public record FriendshipEndedEvent(
        Integer userId,
        Integer otherUserId,
        boolean blocked
) {
}
