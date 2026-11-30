package dev.gnad.SpringModulith.common.notification.service;

import dev.gnad.SpringModulith.common.api.exception.NotFoundException;
import dev.gnad.SpringModulith.common.email.EmailChannel;
import dev.gnad.SpringModulith.common.fcm.service.PushNotificationChannel;
import dev.gnad.SpringModulith.common.notification.domain.MessageContent;
import dev.gnad.SpringModulith.common.notification.domain.MessageType;
import dev.gnad.SpringModulith.common.notification.domain.dto.NotificationResponseDto;
import dev.gnad.SpringModulith.common.notification.domain.entity.Notification;
import dev.gnad.SpringModulith.common.notification.internal.repository.NotificationRepository;
import dev.gnad.SpringModulith.common.websocket.publisher.RealtimePublisher;
import dev.gnad.SpringModulith.common.websocket.publisher.SyncScope;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    private final EmailChannel emailChannel;
    private final PushNotificationChannel pushNotificationChannel;
    private final NotificationRepository notificationRepository;
    private final RealtimePublisher realtimePublisher;

    public NotificationService(
            EmailChannel emailChannel,
            PushNotificationChannel pushNotificationChannel,
            NotificationRepository notificationRepository,
            RealtimePublisher realtimePublisher
    ) {
        this.emailChannel = emailChannel;
        this.pushNotificationChannel = pushNotificationChannel;
        this.notificationRepository = notificationRepository;
        this.realtimePublisher = realtimePublisher;
    }

    public void sendEmailMessage(String recipientEmail, String htmlContent, String subject){
        this.emailChannel.deliveryMessage(recipientEmail, htmlContent,  subject);
    }

    public void sendFcmMessage(Integer userId, String body, String title){
        this.pushNotificationChannel.sendToUser(userId,body,title);
    }

    /**
     * Stores an in-app notification for the user and pushes it to their devices.
     * A push failure is logged and never breaks the operation that triggered
     * the notification; the stored message is still available in-app.
     */
    public NotificationResponseDto notify(Integer userId, MessageType type, String resourceName) {
        return this.notify(userId, type, resourceName, null, Map.of());
    }

    /**
     * Same as {@link #notify(Integer, MessageType, String)}, with the name of the
     * user who caused the event and extra FCM data (e.g. screen=chat, listId=12)
     * so the app can open the right screen when the push is tapped.
     */
    public NotificationResponseDto notify(Integer userId,
                                          MessageType type,
                                          String resourceName,
                                          String actorName,
                                          Map<String, String> data) {
        MessageContent content = NotficationMessageFactory.create(type, resourceName, actorName);

        Notification notification = this.notificationRepository.save(
                new Notification(userId, type, content.title(), content.body()));

        this.pushSafely(userId, type, content, data);
        // Open tabs refresh the badge and the data the notification is about
        // (friend requests, shared schedules, ...), whether or not FCM is set up.
        this.realtimePublisher.sync(userId, SyncScope.NOTIFICATIONS, type.name());

        return NotificationResponseDto.from(notification);
    }

    /**
     * Pushes to the user's devices without storing a notification. Used for chat
     * messages, which would otherwise flood the notification list.
     */
    public void push(Integer userId,
                     MessageType type,
                     String resourceName,
                     String actorName,
                     Map<String, String> data) {
        MessageContent content = NotficationMessageFactory.create(type, resourceName, actorName);
        this.pushSafely(userId, type, content, data);
    }

    private void pushSafely(Integer userId, MessageType type, MessageContent content, Map<String, String> data) {
        Map<String, String> payload = new HashMap<>(data == null ? Map.of() : data);
        payload.putIfAbsent("type", type.name());
        try {
            this.pushNotificationChannel.sendToUser(userId, content.body(), content.title(), payload);
        } catch (Exception e) {
            log.warn("Push notification failed for user {} ({})", userId, type, e);
        }
    }

    /** The five most recent notifications of the user, newest first. */
    public List<NotificationResponseDto> getRecent(Integer userId) {
        return this.notificationRepository
                .findTop5ByUserIdOrderByCreatedAtDescIdDesc(userId)
                .stream()
                .map(NotificationResponseDto::from)
                .toList();
    }

    public long countUnread(Integer userId) {
        return this.notificationRepository.countByUserIdAndIsReadFalse(userId);
    }

    @Transactional
    public NotificationResponseDto markRead(Integer notificationId, Integer userId) {
        Notification notification = this.getOwned(notificationId, userId);
        if (!notification.isRead()) {
            notification.markRead();
        }
        return NotificationResponseDto.from(notification);
    }

    @Transactional
    public NotificationResponseDto markUnread(Integer notificationId, Integer userId) {
        Notification notification = this.getOwned(notificationId, userId);
        if (notification.isRead()) {
            notification.markUnread();
        }
        return NotificationResponseDto.from(notification);
    }

    @Transactional
    public int markAllRead(Integer userId) {
        return this.notificationRepository.markAllRead(userId, LocalDateTime.now());
    }

    /** Looks the notification up by id and owner, so users cannot touch each other's messages. */
    private Notification getOwned(Integer notificationId, Integer userId) {
        return this.notificationRepository.findByIdAndUserId(notificationId, userId)
                .orElseThrow(() -> new NotFoundException("Notification not found"));
    }
}
