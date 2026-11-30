package dev.gnad.SpringModulith.common.websocket.publisher;

/**
 * What a "sync" ping on /user/queue/sync is about, so the client knows which
 * data to fetch again. The ping itself carries no data.
 */
public enum SyncScope {
    /** A notification was stored for the user; {@code type} is its MessageType. */
    NOTIFICATIONS,
    /** Friend requests or the friend list changed (decline, cancel, unfriend, block). */
    FRIENDS,
    /** A schedule share given to or by the user changed (edited, revoked, left). */
    SCHEDULE_SHARES
}
