package dev.gnad.SpringModulith.module.Friendship.internal.repository;

import dev.gnad.SpringModulith.common.database.BaseRepository;
import dev.gnad.SpringModulith.module.Friendship.domain.Enum.FriendshipStatus;
import dev.gnad.SpringModulith.module.Friendship.domain.entity.Friendship;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface FriendshipRepository extends BaseRepository<Friendship> {

    Optional<Friendship> findByUserLowIdAndUserHighId(Integer userLowId, Integer userHighId);

    boolean existsByUserLowIdAndUserHighIdAndStatus(Integer userLowId, Integer userHighId, FriendshipStatus status);

    @Query("""
            select f from Friendship f
            where f.status = :status
              and (f.userLowId = :userId or f.userHighId = :userId)
            """)
    Page<Friendship> findByUserAndStatus(@Param("userId") Integer userId,
                                         @Param("status") FriendshipStatus status,
                                         Pageable pageable);

    @Query("""
            select f from Friendship f
            where f.status = dev.gnad.SpringModulith.module.Friendship.domain.Enum.FriendshipStatus.PENDING
              and f.requesterId <> :userId
              and (f.userLowId = :userId or f.userHighId = :userId)
            order by f.createdAt desc
            """)
    List<Friendship> findIncomingRequests(@Param("userId") Integer userId);

    @Query("""
            select f from Friendship f
            where f.status = dev.gnad.SpringModulith.module.Friendship.domain.Enum.FriendshipStatus.PENDING
              and f.requesterId = :userId
            order by f.createdAt desc
            """)
    List<Friendship> findOutgoingRequests(@Param("userId") Integer userId);

    @Query("""
            select case when f.userLowId = :userId then f.userHighId else f.userLowId end
            from Friendship f
            where f.status = dev.gnad.SpringModulith.module.Friendship.domain.Enum.FriendshipStatus.ACCEPTED
              and (f.userLowId = :userId or f.userHighId = :userId)
            """)
    List<Integer> findFriendIds(@Param("userId") Integer userId);

    @Query("""
            select f from Friendship f
            where f.status = dev.gnad.SpringModulith.module.Friendship.domain.Enum.FriendshipStatus.BLOCKED
              and f.blockedById = :userId
            """)
    List<Friendship> findBlockedBy(@Param("userId") Integer userId);
}
