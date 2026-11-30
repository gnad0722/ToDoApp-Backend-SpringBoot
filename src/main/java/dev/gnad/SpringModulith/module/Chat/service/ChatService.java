package dev.gnad.SpringModulith.module.Chat.service;

import dev.gnad.SpringModulith.common.api.exception.BadRequestException;
import dev.gnad.SpringModulith.common.api.exception.ForbiddenException;
import dev.gnad.SpringModulith.common.api.exception.NotFoundException;
import dev.gnad.SpringModulith.common.notification.domain.MessageType;
import dev.gnad.SpringModulith.common.notification.service.NotificationService;
import dev.gnad.SpringModulith.common.ratelimit.RateLimiter;
import dev.gnad.SpringModulith.common.transaction.AfterCommit;
import dev.gnad.SpringModulith.common.websocket.presence.PresenceService;
import dev.gnad.SpringModulith.common.websocket.publisher.RealtimePublisher;
import dev.gnad.SpringModulith.module.Auth.domain.dto.UserSummaryDto;
import dev.gnad.SpringModulith.module.Auth.service.AuthService;
import dev.gnad.SpringModulith.module.Chat.domain.dto.ChatDtos.*;
import dev.gnad.SpringModulith.module.Chat.domain.entity.ChatMessage;
import dev.gnad.SpringModulith.module.Chat.domain.entity.Conversation;
import dev.gnad.SpringModulith.module.Chat.domain.entity.ConversationReadState;
import dev.gnad.SpringModulith.module.Chat.internal.repository.ChatMessageRepository;
import dev.gnad.SpringModulith.module.Chat.internal.repository.ConversationReadStateRepository;
import dev.gnad.SpringModulith.module.Chat.internal.repository.ConversationRepository;
import dev.gnad.SpringModulith.module.Friendship.service.FriendshipService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;

/**
 * 1-to-1 chat between friends. Messages are stored first, then pushed over
 * WebSocket to both participants after commit; when the recipient has no open
 * WebSocket session, an FCM push is sent instead (not stored as a notification).
 */
@Service
public class ChatService {

    public static final String QUEUE_MESSAGES = "/queue/messages";
    public static final String QUEUE_TYPING = "/queue/typing";
    public static final String QUEUE_READ_RECEIPTS = "/queue/read-receipts";

    private static final int MESSAGES_PER_WINDOW = 30;
    private static final Duration RATE_WINDOW = Duration.ofSeconds(10);
    private static final Duration EDIT_WINDOW = Duration.ofMinutes(15);
    private static final int MAX_PAGE_SIZE = 100;
    private static final int PREVIEW_LENGTH = 100;

    private final ConversationRepository conversationRepository;
    private final ChatMessageRepository messageRepository;
    private final ConversationReadStateRepository readStateRepository;
    private final ConversationProvider conversationProvider;
    private final FriendshipService friendshipService;
    private final AuthService authService;
    private final NotificationService notificationService;
    private final PresenceService presenceService;
    private final RealtimePublisher realtimePublisher;
    private final RateLimiter rateLimiter;

    public ChatService(ConversationRepository conversationRepository,
                       ChatMessageRepository messageRepository,
                       ConversationReadStateRepository readStateRepository,
                       ConversationProvider conversationProvider,
                       FriendshipService friendshipService,
                       AuthService authService,
                       NotificationService notificationService,
                       PresenceService presenceService,
                       RealtimePublisher realtimePublisher,
                       RateLimiter rateLimiter) {
        this.conversationRepository = conversationRepository;
        this.messageRepository = messageRepository;
        this.readStateRepository = readStateRepository;
        this.conversationProvider = conversationProvider;
        this.friendshipService = friendshipService;
        this.authService = authService;
        this.notificationService = notificationService;
        this.presenceService = presenceService;
        this.realtimePublisher = realtimePublisher;
        this.rateLimiter = rateLimiter;
    }

    // ---------- Sending ----------

    @Transactional
    public ChatMessageDto send(Integer senderId, SendMessageDto request) {
        if (request == null || request.toUserId() == null) {
            throw new BadRequestException("Recipient is required");
        }
        Integer recipientId = request.toUserId();
        String content = normalize(request.content());
        String clientMessageId = blankToNull(request.clientMessageId());
        if (clientMessageId != null && clientMessageId.length() > 64) {
            throw new BadRequestException("clientMessageId must be at most 64 characters");
        }
        if (recipientId.equals(senderId)) {
            throw new BadRequestException("You cannot send a message to yourself");
        }

        // A re-sent message (same clientMessageId) returns the stored copy.
        if (clientMessageId != null) {
            Optional<ChatMessage> duplicate =
                    messageRepository.findBySenderIdAndClientMessageId(senderId, clientMessageId);
            if (duplicate.isPresent()) {
                return ChatMessageDto.from(duplicate.get());
            }
        }

        rateLimiter.check("chat:" + senderId, MESSAGES_PER_WINDOW, RATE_WINDOW);
        requireFriends(senderId, recipientId);

        Conversation conversation = conversationProvider.findOrCreate(senderId, recipientId);
        conversation = conversationRepository.findById(conversation.getId()).orElseThrow();

        ChatMessage message = messageRepository.save(
                new ChatMessage(conversation.getId(), senderId, recipientId, content, clientMessageId));
        conversation.registerMessage(message);
        conversationRepository.save(conversation);

        // Your own message counts as read.
        readStateFor(conversation.getId(), senderId).advanceTo(message.getId());

        ChatMessageDto dto = ChatMessageDto.from(message);
        realtimePublisher.toUser(recipientId, QUEUE_MESSAGES, dto);
        realtimePublisher.toUser(senderId, QUEUE_MESSAGES, dto);
        pushIfOffline(senderId, recipientId, conversation.getId(), content);
        return dto;
    }

    @Transactional
    public ChatMessageDto edit(Integer messageId, Integer userId, EditMessageDto request) {
        ChatMessage message = getOwnMessage(messageId, userId);
        if (message.isDeleted()) {
            throw new BadRequestException("This message was deleted");
        }
        if (message.getCreatedAt().plus(EDIT_WINDOW).isBefore(LocalDateTime.now())) {
            throw new BadRequestException("Messages can only be edited within 15 minutes");
        }
        message.edit(normalize(request.content()));
        messageRepository.save(message);
        return broadcast(message);
    }

    @Transactional
    public ChatMessageDto delete(Integer messageId, Integer userId) {
        ChatMessage message = getOwnMessage(messageId, userId);
        if (!message.isDeleted()) {
            message.softDelete();
            messageRepository.save(message);
        }
        return broadcast(message);
    }

    // ---------- Reading ----------

    public Page<ConversationDto> conversations(Integer userId, Pageable pageable) {
        Page<Conversation> page = conversationRepository.findActiveByUser(userId, pageable);

        Set<Integer> otherIds = new HashSet<>();
        Set<Integer> lastIds = new HashSet<>();
        page.forEach(c -> {
            otherIds.add(c.otherUser(userId));
            if (c.getLastMessageId() != null) {
                lastIds.add(c.getLastMessageId());
            }
        });
        Map<Integer, UserSummaryDto> users = authService.findSummaries(otherIds);
        Map<Integer, ChatMessage> lastMessages = new HashMap<>();
        messageRepository.findAllById(lastIds).forEach(m -> lastMessages.put(m.getId(), m));

        return page.map(c -> toConversationDto(c, userId, users, lastMessages.get(c.getLastMessageId())));
    }

    /** Opens (creating if needed) the conversation with a friend, e.g. before the first message. */
    @Transactional
    public ConversationDto conversationWith(Integer userId, Integer friendId) {
        if (userId.equals(friendId)) {
            throw new BadRequestException("You cannot chat with yourself");
        }
        requireFriends(userId, friendId);
        Conversation conversation = conversationProvider.findOrCreate(userId, friendId);
        ChatMessage last = conversation.getLastMessageId() == null
                ? null
                : messageRepository.findById(conversation.getLastMessageId()).orElse(null);
        return toConversationDto(conversation, userId, authService.findSummaries(List.of(friendId)), last);
    }

    /**
     * One conversation by id, including one that has no messages yet
     * (those are left out of {@link #conversations(Integer, Pageable)}).
     */
    public ConversationDto conversation(Integer conversationId, Integer userId) {
        Conversation conversation = getParticipantConversation(conversationId, userId);
        Integer otherId = conversation.otherUser(userId);
        ChatMessage last = conversation.getLastMessageId() == null
                ? null
                : messageRepository.findById(conversation.getLastMessageId()).orElse(null);
        return toConversationDto(conversation, userId, authService.findSummaries(List.of(otherId)), last);
    }

    /** Messages older than {@code beforeMessageId} (or the latest ones), newest first. */
    public List<ChatMessageDto> history(Integer conversationId, Integer userId, Integer beforeMessageId, int size) {
        Conversation conversation = getParticipantConversation(conversationId, userId);
        Pageable limit = PageRequest.of(0, Math.max(1, Math.min(size, MAX_PAGE_SIZE)));
        List<ChatMessage> messages = beforeMessageId == null
                ? messageRepository.findByConversationIdOrderByIdDesc(conversation.getId(), limit)
                : messageRepository.findByConversationIdAndIdLessThanOrderByIdDesc(
                        conversation.getId(), beforeMessageId, limit);
        return messages.stream().map(ChatMessageDto::from).toList();
    }

    @Transactional
    public ReadReceiptDto markRead(Integer conversationId, Integer userId, Integer upToMessageId) {
        Conversation conversation = getParticipantConversation(conversationId, userId);
        Integer latestId = conversation.getLastMessageId();
        if (latestId == null) {
            return new ReadReceiptDto(conversationId, userId, 0);
        }
        Integer target = upToMessageId == null ? latestId : Math.min(upToMessageId, latestId);

        ConversationReadState state = readStateFor(conversationId, userId);
        if (state.advanceTo(target)) {
            readStateRepository.save(state);
            ReadReceiptDto receipt = new ReadReceiptDto(conversationId, userId, state.getLastReadMessageId());
            realtimePublisher.toUser(conversation.otherUser(userId), QUEUE_READ_RECEIPTS, receipt);
            realtimePublisher.toUser(userId, QUEUE_READ_RECEIPTS, receipt);
            return receipt;
        }
        return new ReadReceiptDto(conversationId, userId, state.getLastReadMessageId());
    }

    public long totalUnread(Integer userId) {
        long total = 0;
        int pageNumber = 0;
        Page<Conversation> page;
        do {
            page = conversationRepository.findActiveByUser(userId, PageRequest.of(pageNumber++, 100));
            for (Conversation conversation : page) {
                total += unreadCount(conversation.getId(), userId);
            }
        } while (page.hasNext());
        return total;
    }

    // ---------- Typing ----------

    public void typing(Integer userId, TypingDto request) {
        if (request == null || request.toUserId() == null || !friendshipService.areFriends(userId, request.toUserId())) {
            return;
        }
        Integer conversationId = conversationRepository
                .findByUserLowIdAndUserHighId(Math.min(userId, request.toUserId()), Math.max(userId, request.toUserId()))
                .map(Conversation::getId)
                .orElse(null);
        realtimePublisher.toUser(request.toUserId(), QUEUE_TYPING,
                new TypingEventDto(conversationId, userId, request.typing()));
    }

    // ---------- Helpers ----------

    private void pushIfOffline(Integer senderId, Integer recipientId, Integer conversationId, String content) {
        AfterCommit.run(() -> {
            if (presenceService.isOnline(recipientId)) {
                return;
            }
            String senderName = authService.findSummaries(List.of(senderId))
                    .getOrDefault(senderId, UserSummaryDto.unknown(senderId))
                    .username();
            notificationService.push(
                    recipientId,
                    MessageType.CHAT_MESSAGE,
                    preview(content),
                    senderName,
                    Map.of(
                            "screen", "chat",
                            "conversationId", String.valueOf(conversationId),
                            "senderId", String.valueOf(senderId)));
        });
    }

    private ChatMessageDto broadcast(ChatMessage message) {
        ChatMessageDto dto = ChatMessageDto.from(message);
        realtimePublisher.toUser(message.getSenderId(), QUEUE_MESSAGES, dto);
        realtimePublisher.toUser(message.getRecipientId(), QUEUE_MESSAGES, dto);
        return dto;
    }

    private ConversationDto toConversationDto(Conversation conversation,
                                              Integer userId,
                                              Map<Integer, UserSummaryDto> users,
                                              ChatMessage lastMessage) {
        Integer otherId = conversation.otherUser(userId);
        return new ConversationDto(
                conversation.getId(),
                users.getOrDefault(otherId, UserSummaryDto.unknown(otherId)),
                presenceService.isOnline(otherId),
                lastMessage == null ? null : ChatMessageDto.from(lastMessage),
                unreadCount(conversation.getId(), userId),
                conversation.getLastMessageAt());
    }

    private long unreadCount(Integer conversationId, Integer userId) {
        Integer lastRead = readStateRepository.findByConversationIdAndUserId(conversationId, userId)
                .map(ConversationReadState::getLastReadMessageId)
                .orElse(0);
        return messageRepository.countByConversationIdAndIdGreaterThanAndSenderIdNotAndDeletedAtIsNull(
                conversationId, lastRead, userId);
    }

    private ConversationReadState readStateFor(Integer conversationId, Integer userId) {
        return readStateRepository.findByConversationIdAndUserId(conversationId, userId)
                .orElseGet(() -> readStateRepository.save(new ConversationReadState(conversationId, userId)));
    }

    private Conversation getParticipantConversation(Integer conversationId, Integer userId) {
        return conversationRepository.findById(conversationId)
                .filter(c -> c.involves(userId))
                .orElseThrow(() -> new NotFoundException("Conversation not found"));
    }

    private ChatMessage getOwnMessage(Integer messageId, Integer userId) {
        return messageRepository.findById(messageId)
                .filter(m -> m.getSenderId().equals(userId))
                .orElseThrow(() -> new NotFoundException("Message not found"));
    }

    private void requireFriends(Integer userId, Integer otherUserId) {
        if (!friendshipService.areFriends(userId, otherUserId)) {
            throw new ForbiddenException("You can only chat with your friends");
        }
    }

    private static String normalize(String content) {
        if (content == null || content.isBlank()) {
            throw new BadRequestException("Message cannot be empty");
        }
        String trimmed = content.strip();
        if (trimmed.length() > ChatMessage.MAX_LENGTH) {
            throw new BadRequestException("Message must be at most " + ChatMessage.MAX_LENGTH + " characters");
        }
        return trimmed;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    private static String preview(String content) {
        return content.length() <= PREVIEW_LENGTH ? content : content.substring(0, PREVIEW_LENGTH - 3) + "...";
    }
}
