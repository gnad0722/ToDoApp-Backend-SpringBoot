package dev.gnad.SpringModulith.module.Collaboration.internal.repository;

import dev.gnad.SpringModulith.common.database.BaseRepository;
import dev.gnad.SpringModulith.module.Collaboration.domain.Enum.MemberStatus;
import dev.gnad.SpringModulith.module.Collaboration.domain.entity.ListMember;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ListMemberRepository extends BaseRepository<ListMember> {

    Optional<ListMember> findByToDoList_IdAndUserId(Integer toDoListId, Integer userId);

    List<ListMember> findByToDoList_IdOrderByCreatedAtAsc(Integer toDoListId);

    List<ListMember> findByToDoList_IdAndStatus(Integer toDoListId, MemberStatus status);

    boolean existsByToDoList_IdAndStatus(Integer toDoListId, MemberStatus status);

    @Query("""
            select m from ListMember m join fetch m.toDoList l
            where m.userId = :userId and m.status = :status
            order by m.createdAt desc
            """)
    List<ListMember> findByUserAndStatus(@Param("userId") Integer userId,
                                         @Param("status") MemberStatus status);

    @Query(value = """
            select m from ListMember m join fetch m.toDoList l
            where m.userId = :userId
              and m.status = dev.gnad.SpringModulith.module.Collaboration.domain.Enum.MemberStatus.ACTIVE
            """,
            countQuery = """
            select count(m) from ListMember m
            where m.userId = :userId
              and m.status = dev.gnad.SpringModulith.module.Collaboration.domain.Enum.MemberStatus.ACTIVE
            """)
    Page<ListMember> findActiveByUser(@Param("userId") Integer userId, Pageable pageable);

    /** Memberships of {@code memberId} in lists owned by {@code ownerId}. */
    @Query("select m from ListMember m where m.userId = :memberId and m.toDoList.user.id = :ownerId")
    List<ListMember> findMembershipsInListsOf(@Param("memberId") Integer memberId,
                                              @Param("ownerId") Integer ownerId);
}
