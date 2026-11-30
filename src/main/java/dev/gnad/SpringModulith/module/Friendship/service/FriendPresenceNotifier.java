package dev.gnad.SpringModulith.module.Friendship.service;

import dev.gnad.SpringModulith.common.websocket.presence.PresenceChangedEvent;
import dev.gnad.SpringModulith.common.websocket.publisher.RealtimePublisher;
import dev.gnad.SpringModulith.module.Friendship.internal.repository.FriendshipRepository;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * /user/queue/presence: tells each friend when a user comes online or goes
 * offline, so online dots (friend list, chat) update without polling.
 * Only friends are told, the same people who can already see the flag over REST.
 */
@Component
public class FriendPresenceNotifier {

    static final String QUEUE = "/queue/presence";

    private final FriendshipRepository friendshipRepository;
    private final RealtimePublisher realtimePublisher;

    public FriendPresenceNotifier(FriendshipRepository friendshipRepository, RealtimePublisher realtimePublisher) {
        this.friendshipRepository = friendshipRepository;
        this.realtimePublisher = realtimePublisher;
    }

    @EventListener
    public void onPresenceChanged(PresenceChangedEvent event) {
        PresenceDto payload = new PresenceDto(event.userId(), event.online());
        for (Integer friendId : friendshipRepository.findFriendIds(event.userId())) {
            realtimePublisher.toUser(friendId, QUEUE, payload);
        }
    }

    public record PresenceDto(Integer userId, boolean online) {
    }
}
