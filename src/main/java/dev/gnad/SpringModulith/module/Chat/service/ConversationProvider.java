package dev.gnad.SpringModulith.module.Chat.service;

import dev.gnad.SpringModulith.module.Chat.domain.entity.Conversation;
import dev.gnad.SpringModulith.module.Chat.internal.repository.ConversationRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Finds the conversation of a pair, creating it in its own transaction. When two
 * first messages race, one insert hits the unique constraint and the existing row
 * is read instead, without rolling back the caller's transaction.
 */
@Component
public class ConversationProvider {

    private final ConversationRepository conversationRepository;

    public ConversationProvider(ConversationRepository conversationRepository) {
        this.conversationRepository = conversationRepository;
    }

    public Conversation findOrCreate(Integer userId, Integer otherUserId) {
        Integer low = Math.min(userId, otherUserId);
        Integer high = Math.max(userId, otherUserId);
        return conversationRepository.findByUserLowIdAndUserHighId(low, high)
                .orElseGet(() -> {
                    try {
                        return this.create(userId, otherUserId);
                    } catch (DataIntegrityViolationException e) {
                        return conversationRepository.findByUserLowIdAndUserHighId(low, high).orElseThrow(() -> e);
                    }
                });
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Conversation create(Integer userId, Integer otherUserId) {
        return conversationRepository.saveAndFlush(new Conversation(userId, otherUserId));
    }
}
