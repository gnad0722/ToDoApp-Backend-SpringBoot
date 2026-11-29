package dev.gnad.SpringModulith.module.Chat.internal.repository;

import dev.gnad.SpringModulith.common.database.BaseRepository;
import dev.gnad.SpringModulith.module.Chat.domain.entity.ConversationReadState;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface ConversationReadStateRepository extends BaseRepository<ConversationReadState> {

    Optional<ConversationReadState> findByConversationIdAndUserId(Integer conversationId, Integer userId);
}
