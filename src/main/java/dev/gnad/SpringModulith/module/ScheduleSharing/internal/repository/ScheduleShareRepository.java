package dev.gnad.SpringModulith.module.ScheduleSharing.internal.repository;

import dev.gnad.SpringModulith.common.database.BaseRepository;
import dev.gnad.SpringModulith.module.ScheduleSharing.domain.entity.ScheduleShare;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ScheduleShareRepository extends BaseRepository<ScheduleShare> {

    Optional<ScheduleShare> findByOwnerIdAndViewerId(Integer ownerId, Integer viewerId);

    List<ScheduleShare> findByOwnerIdOrderByCreatedAtDesc(Integer ownerId);

    List<ScheduleShare> findByViewerIdOrderByCreatedAtDesc(Integer viewerId);
}
