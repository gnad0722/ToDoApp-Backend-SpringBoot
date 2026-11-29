package dev.gnad.SpringModulith.module.Chat.internal.repository;

import dev.gnad.SpringModulith.common.database.BaseRepository;
import dev.gnad.SpringModulith.module.Chat.domain.entity.ChatMessage;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ChatMessageRepository extends BaseRepository<ChatMessage> {

    Optional<ChatMessage> findBySenderIdAndClientMessageId(Integer senderId, String clientMessageId);

    List<ChatMessage> findByConversationIdOrderByIdDesc(Integer conversationId, Pageable pageable);

    List<ChatMessage> findByConversationIdAndIdLessThanOrderByIdDesc(Integer conversationId,
                                                                     Integer beforeId,
                                                                     Pageable pageable);

    Optional<ChatMessage> findTopByConversationIdOrderByIdDesc(Integer conversationId);

    long countByConversationIdAndIdGreaterThanAndSenderIdNotAndDeletedAtIsNull(Integer conversationId,
                                                                               Integer afterId,
                                                                               Integer senderId);
}
