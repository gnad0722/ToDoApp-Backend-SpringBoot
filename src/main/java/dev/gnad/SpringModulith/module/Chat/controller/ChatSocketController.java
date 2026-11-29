package dev.gnad.SpringModulith.module.Chat.controller;

import dev.gnad.SpringModulith.common.api.exception.ApiException;
import dev.gnad.SpringModulith.common.websocket.security.StompPrincipal;
import dev.gnad.SpringModulith.module.Chat.domain.dto.ChatDtos.*;
import dev.gnad.SpringModulith.module.Chat.service.ChatService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.handler.annotation.MessageExceptionHandler;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.annotation.SendToUser;
import org.springframework.stereotype.Controller;

import java.security.Principal;

/**
 * STOMP endpoints (client sends to /app/...):
 * - /app/chat.send   {toUserId, content, clientMessageId}
 * - /app/chat.typing {toUserId, typing}
 * - /app/chat.read   {conversationId, upToMessageId}
 * Results arrive on /user/queue/messages, /user/queue/typing, /user/queue/read-receipts;
 * a rejected frame produces a message on /user/queue/errors.
 */
@Controller
public class ChatSocketController {

    private static final Logger log = LoggerFactory.getLogger(ChatSocketController.class);

    private final ChatService chatService;

    public ChatSocketController(ChatService chatService) {
        this.chatService = chatService;
    }

    @MessageMapping("chat.send")
    public void send(@Payload SendMessageDto request, Principal principal) {
        chatService.send(StompPrincipal.userId(principal), request);
    }

    @MessageMapping("chat.typing")
    public void typing(@Payload TypingDto request, Principal principal) {
        chatService.typing(StompPrincipal.userId(principal), request);
    }

    @MessageMapping("chat.read")
    public void read(@Payload SocketMarkReadDto request, Principal principal) {
        if (request == null || request.conversationId() == null) {
            return;
        }
        chatService.markRead(request.conversationId(), StompPrincipal.userId(principal), request.upToMessageId());
    }

    @MessageExceptionHandler
    @SendToUser(destinations = "/queue/errors", broadcast = false)
    public ChatErrorDto handleError(Exception exception) {
        Throwable cause = exception;
        while (cause != null) {
            if (cause instanceof ApiException apiException) {
                return new ChatErrorDto(apiException.getMessage());
            }
            cause = cause.getCause() == cause ? null : cause.getCause();
        }
        log.warn("Chat frame failed", exception);
        return new ChatErrorDto("Message could not be processed");
    }
}
