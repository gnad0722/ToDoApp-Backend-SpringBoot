package dev.gnad.SpringModulith.common.websocket.presence;

/**
 * Published when a user comes online (first WebSocket session opened) or goes
 * offline (last session closed). Several tabs count as one: opening a second
 * tab or closing one of two does not publish anything.
 */
public record PresenceChangedEvent(
        Integer userId,
        boolean online
) {
}
