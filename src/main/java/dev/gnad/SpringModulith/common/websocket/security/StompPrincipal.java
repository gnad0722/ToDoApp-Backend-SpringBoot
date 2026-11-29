package dev.gnad.SpringModulith.common.websocket.security;

import java.security.Principal;

/** WebSocket principal whose name is the user id, so convertAndSendToUser(userId, ...) works. */
public record StompPrincipal(Integer userId) implements Principal {

    @Override
    public String getName() {
        return String.valueOf(userId);
    }

    public static Integer userId(Principal principal) {
        if (principal instanceof StompPrincipal stompPrincipal) {
            return stompPrincipal.userId();
        }
        if (principal == null) {
            return null;
        }
        try {
            return Integer.valueOf(principal.getName());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
