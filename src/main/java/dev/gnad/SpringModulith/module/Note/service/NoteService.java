package dev.gnad.SpringModulith.module.Note.service;

import dev.gnad.SpringModulith.common.api.exception.ConflictException;
import dev.gnad.SpringModulith.common.api.exception.NotFoundException;
import dev.gnad.SpringModulith.common.cache.constants.CacheName;
import dev.gnad.SpringModulith.module.Collaboration.service.ListAccessService;
import dev.gnad.SpringModulith.module.Note.domain.dto.NoteCreateDto;
import dev.gnad.SpringModulith.module.Note.domain.dto.NoteResponseDto;
import dev.gnad.SpringModulith.module.Note.domain.dto.UpdateNoteDto;
import dev.gnad.SpringModulith.module.Note.domain.entity.Note;
import dev.gnad.SpringModulith.module.Note.internal.repository.NoteRepository;
import jakarta.transaction.Transactional;
import org.springframework.cache.annotation.CacheConfig;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;

/*
 * A note is the list owner's private note on a task: members of a shared list
 * use task comments instead and never see notes. Reads are not cached because a
 * cache keyed only by task id would skip the owner check.
 */
@Service
@CacheConfig(cacheNames = CacheName.Note)
public class NoteService {

    private final NoteRepository noteRepository;

    private final NoteMappedService noteMappedService;

    private final ListAccessService listAccessService;

    public NoteService(NoteRepository noteRepository,
                       NoteMappedService noteMappedService,
                       ListAccessService listAccessService) {
        this.noteRepository = noteRepository;
        this.noteMappedService = noteMappedService;
        this.listAccessService = listAccessService;
    }

    @Transactional
    public NoteResponseDto create(NoteCreateDto createDto, Integer userId){
        this.listAccessService.requireTaskOwner(createDto.taskId(), userId);
        if (this.noteRepository.existsByTask_id(createDto.taskId())){
            throw new ConflictException("This task already has a note");
        }
        Note note = this.noteRepository.save(
                this.noteMappedService.toObject(createDto)
        );
        return this.noteMappedService.toResponse(note);
    }


    public NoteResponseDto findByTaskId(Integer taskId, Integer userId){
        this.listAccessService.requireTaskOwner(taskId, userId);
        Note note = this.noteRepository.findByTask_id(taskId)
                .orElseThrow(()->
                        new NotFoundException("Note not found")
                        );
        return this.noteMappedService.toResponse(note);
    }

    @CacheEvict(key = "#taskId")
    @Transactional
    public NoteResponseDto updateByTaskId(Integer taskId, UpdateNoteDto updateNoteDto, Integer userId){
        this.listAccessService.requireTaskOwner(taskId, userId);
        Note note = this.noteRepository.findByTask_id(taskId)
                .orElseThrow(()->
                        new NotFoundException("Note not found")
                );

        note.setDescription(updateNoteDto.description());
        return this.noteMappedService.toResponse(
                this.noteRepository.save(note)
        );
    }

    @CacheEvict(key = "#taskId")
    @Transactional
    public void deleteByTaskId(Integer taskId, Integer userId){
        this.listAccessService.requireTaskOwner(taskId, userId);
        this.noteRepository.findByTask_id(taskId)
                .orElseThrow(()->
                        new NotFoundException("Note not found")
                );
        this.noteRepository.deleteByTask_id(taskId);
    }
}
