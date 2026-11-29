package dev.gnad.SpringModulith.module.Collaboration.internal.repository;

import dev.gnad.SpringModulith.common.database.BaseRepository;
import dev.gnad.SpringModulith.module.Collaboration.domain.entity.ListActivity;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ListActivityRepository extends BaseRepository<ListActivity> {

    List<ListActivity> findByToDoList_IdOrderByIdDesc(Integer toDoListId, Pageable pageable);

    List<ListActivity> findByToDoList_IdAndIdLessThanOrderByIdDesc(Integer toDoListId,
                                                                   Integer beforeId,
                                                                   Pageable pageable);
}
