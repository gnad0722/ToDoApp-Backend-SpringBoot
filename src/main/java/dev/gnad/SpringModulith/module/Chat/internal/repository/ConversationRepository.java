package dev.gnad.SpringModulith.module.Chat.internal.repository;

import dev.gnad.SpringModulith.common.database.BaseRepository;
import dev.gnad.SpringModulith.module.Chat.domain.entity.Conversation;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface ConversationRepository extends BaseRepository<Conversation> {

    Optional<Conversation> findByUserLowIdAndUserHighId(Integer userLowId, Integer userHighId);

    @Query(value = """
            select c from Conversation c
            where (c.userLowId = :userId or c.userHighId = :userId)
              and c.lastMessageId is not null
            order by c.lastMessageAt desc, c.id desc
            """,
            countQuery = """
            select count(c) from Conversation c
            where (c.userLowId = :userId or c.userHighId = :userId)
              and c.lastMessageId is not null
            """)
    Page<Conversation> findActiveByUser(@Param("userId") Integer userId, Pageable pageable);
}
