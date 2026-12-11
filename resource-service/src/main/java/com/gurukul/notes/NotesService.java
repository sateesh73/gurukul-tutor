package com.gurukul.notes;

import com.gurukul.dto.CreateNoteFolderRequest;
import com.gurukul.dto.CreateNoteRequest;
import com.gurukul.dto.NoteDto;
import com.gurukul.dto.NoteFolderDto;
import com.gurukul.dto.NoteVisibility;
import com.gurukul.dto.RenameNoteFolderRequest;
import com.gurukul.dto.UpdateNoteRequest;
import com.gurukul.search.SearchService;
import com.gurukul.util.PathValidationUtils;
import com.gurukul.util.PathValidationUtils.ResolvedNotePath;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class NotesService {

    private final NoteRepository noteRepository;
    private final NoteFolderRepository folderRepository;
    private final SearchService searchService;

    @Cacheable(cacheNames = "notes:list", key = "#companyId + ':' + #userId + ':' + (#courseId == null ? '' : #courseId.trim()) + ':' + (#folderPath == null ? '' : #folderPath.trim())")
    public List<NoteDto> listNotes(String userId, Long companyId, String courseId, String folderPath) {
        List<Note> rows = StringUtils.hasText(courseId)
                ? noteRepository.findAccessibleCourseNotes(companyId, courseId.trim(), userId)
                : noteRepository.findAccessibleNotes(companyId, userId);

        if (StringUtils.hasText(folderPath)) {
            String normalized = PathValidationUtils.normalizeFolderPath(folderPath);
            rows = rows.stream()
                    .filter(n -> PathValidationUtils.isExactOrDescendant(n.getFolderPath(), normalized))
                    .toList();
        }
        return rows.stream().map(this::toDto).toList();
    }

    public NoteDto getNote(String userId, Long companyId, String noteId) {
        Note note = noteRepository.findByNoteIdAndCompanyId(noteId, companyId)
                .filter(n -> userId.equals(n.getUserId()) || n.getVisibility() == NoteVisibility.PUBLIC)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Note not found"));
        return toDto(note);
    }

    @CacheEvict(cacheNames = "notes:list", allEntries = true)
    public NoteDto createNote(String userId, Long companyId, String username, CreateNoteRequest req) {
        return createNote(userId, companyId, username, true, req);
    }

    @CacheEvict(cacheNames = "notes:list", allEntries = true)
    public NoteDto createNote(String userId, Long companyId, String username, boolean isStaff, CreateNoteRequest req) {
        NoteVisibility visibility = req.visibility() != null ? req.visibility() : NoteVisibility.PERSONAL;
        if (!isStaff && visibility == NoteVisibility.PUBLIC) {
            throw new AccessDeniedException("Only teachers or admins can publish public notes.");
        }
        if (!isStaff && StringUtils.hasText(req.courseId())) {
            throw new AccessDeniedException("Students can only create personal notes; course-wide notes are shared by teachers.");
        }
        ResolvedNotePath resolved = PathValidationUtils.resolveNotePath(
                req.fullPath(), req.folderPath(), req.fileName(), req.courseTitle());

        Optional<Note> duplicate = noteRepository.findByUserIdAndCompanyIdAndFullPath(userId, companyId, resolved.fullPath());
        if (duplicate.isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Note already exists at " + resolved.fullPath());
        }

        ensureFolderExists(userId, companyId, resolved.folderPath(), req.courseId(), req.courseTitle());

        Instant now = Instant.now();
        Note note = Note.builder()
                .companyId(companyId)
                .userId(userId)
                .username(username)
                .fullPath(resolved.fullPath())
                .folderPath(resolved.folderPath())
                .fileName(resolved.fileName())
                .content(req.content() != null ? req.content() : "")
                .courseId(StringUtils.hasText(req.courseId()) ? req.courseId().trim() : null)
                .courseTitle(StringUtils.hasText(req.courseTitle()) ? req.courseTitle().trim() : null)
                .visibility(isStaff ? visibility : NoteVisibility.PERSONAL)
                .createdAt(now)
                .updatedAt(now)
                .build();

        NoteDto saved = toDto(noteRepository.save(note));
        searchService.indexNote(saved.noteId(), companyId, userId, saved.fullPath(),
                saved.fileName(), saved.content(), saved.courseId(), saved.courseTitle());
        return saved;
    }

    @CacheEvict(cacheNames = "notes:list", allEntries = true)
    public NoteDto updateNote(String userId, Long companyId, String noteId, UpdateNoteRequest req) {
        return updateNote(userId, companyId, true, noteId, req);
    }

    @CacheEvict(cacheNames = "notes:list", allEntries = true)
    public NoteDto updateNote(String userId, Long companyId, boolean isStaff, String noteId, UpdateNoteRequest req) {
        Note existing = noteRepository.findByNoteIdAndUserIdAndCompanyId(noteId, userId, companyId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Note not found"));

        if (!isStaff && req.visibility() == NoteVisibility.PUBLIC) {
            throw new AccessDeniedException("Only teachers or admins can publish public notes.");
        }

        if (StringUtils.hasText(req.fullPath()) || StringUtils.hasText(req.fileName()) || req.folderPath() != null) {
            String targetFolder = req.folderPath() != null ? req.folderPath() : existing.getFolderPath();
            String targetFile = StringUtils.hasText(req.fileName()) ? req.fileName() : existing.getFileName();
            ResolvedNotePath resolved = PathValidationUtils.resolveNotePath(
                    req.fullPath(), targetFolder, targetFile, existing.getCourseTitle());

            noteRepository.findByUserIdAndCompanyIdAndFullPath(userId, companyId, resolved.fullPath())
                    .filter(other -> !other.getNoteId().equals(noteId))
                    .ifPresent(other -> {
                        throw new ResponseStatusException(HttpStatus.CONFLICT, "Note already exists at " + resolved.fullPath());
                    });

            ensureFolderExists(userId, companyId, resolved.folderPath(), existing.getCourseId(), existing.getCourseTitle());
            existing.setFullPath(resolved.fullPath());
            existing.setFolderPath(resolved.folderPath());
            existing.setFileName(resolved.fileName());
        }

        if (req.content() != null) {
            existing.setContent(req.content());
        }
        if (isStaff && req.visibility() != null) {
            existing.setVisibility(req.visibility());
        }
        existing.setUpdatedAt(Instant.now());

        NoteDto saved = toDto(noteRepository.save(existing));
        searchService.indexNote(saved.noteId(), companyId, userId, saved.fullPath(),
                saved.fileName(), saved.content(), saved.courseId(), saved.courseTitle());
        return saved;
    }

    @CacheEvict(cacheNames = "notes:list", allEntries = true)
    public void deleteNote(String userId, Long companyId, String noteId) {
        Note existing = noteRepository.findByNoteIdAndUserIdAndCompanyId(noteId, userId, companyId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Note not found"));
        noteRepository.delete(existing);
        searchService.deleteNote(noteId);
    }

    public List<NoteFolderDto> listFolders(String userId, Long companyId) {
        return folderRepository.findByUserIdAndCompanyIdOrderByFolderPathAsc(userId, companyId)
                .stream()
                .map(this::toFolderDto)
                .toList();
    }

    public NoteFolderDto createFolder(String userId, Long companyId, CreateNoteFolderRequest req) {
        String normalized = PathValidationUtils.normalizeFolderPath(req.folderPath());
        if (!StringUtils.hasText(normalized)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Folder path cannot be empty");
        }

        Optional<NoteFolder> existing = folderRepository.findByUserIdAndCompanyIdAndFolderPath(userId, companyId, normalized);
        if (existing.isPresent()) {
            return toFolderDto(existing.get());
        }

        Instant now = Instant.now();
        NoteFolder folder = NoteFolder.builder()
                .companyId(companyId)
                .userId(userId)
                .folderPath(normalized)
                .courseId(StringUtils.hasText(req.courseId()) ? req.courseId().trim() : null)
                .courseTitle(StringUtils.hasText(req.courseTitle()) ? req.courseTitle().trim() : null)
                .createdAt(now)
                .updatedAt(now)
                .build();

        return toFolderDto(folderRepository.save(folder));
    }

    @CacheEvict(cacheNames = "notes:list", allEntries = true)
    public List<NoteFolderDto> renameFolder(String userId, Long companyId, RenameNoteFolderRequest req) {
        String oldPath = PathValidationUtils.normalizeFolderPath(req.oldPath());
        String newPath = PathValidationUtils.normalizeFolderPath(req.newPath());
        if (!StringUtils.hasText(oldPath) || !StringUtils.hasText(newPath)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Folder paths cannot be empty");
        }
        if (oldPath.equals(newPath)) {
            return listFolders(userId, companyId);
        }
        if (newPath.startsWith(oldPath + "/")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cannot move a folder inside itself");
        }

        Instant now = Instant.now();
        List<NoteFolder> allFolders = folderRepository.findByUserIdAndCompanyIdOrderByFolderPathAsc(userId, companyId);
        List<NoteFolder> toUpdateFolders = new ArrayList<>();
        for (NoteFolder folder : allFolders) {
            if (PathValidationUtils.isExactOrDescendant(folder.getFolderPath(), oldPath)) {
                String updatedPath = PathValidationUtils.replacePrefix(folder.getFolderPath(), oldPath, newPath);
                folder.setFolderPath(updatedPath);
                folder.setUpdatedAt(now);
                toUpdateFolders.add(folder);
            }
        }
        if (!toUpdateFolders.isEmpty()) {
            folderRepository.saveAll(toUpdateFolders);
        } else {
            ensureFolderExists(userId, companyId, newPath, null, null);
        }

        List<Note> allNotes = noteRepository.findByUserIdAndCompanyIdOrderByUpdatedAtDesc(userId, companyId);
        List<Note> toUpdateNotes = new ArrayList<>();
        for (Note note : allNotes) {
            if (PathValidationUtils.isExactOrDescendant(note.getFolderPath(), oldPath)) {
                String updatedFolder = PathValidationUtils.replacePrefix(note.getFolderPath(), oldPath, newPath);
                note.setFolderPath(updatedFolder);
                note.setFullPath(updatedFolder + "/" + note.getFileName());
                note.setUpdatedAt(now);
                toUpdateNotes.add(note);
            }
        }
        if (!toUpdateNotes.isEmpty()) {
            noteRepository.saveAll(toUpdateNotes);
        }

        return listFolders(userId, companyId);
    }

    @CacheEvict(cacheNames = "notes:list", allEntries = true)
    public void deleteFolder(String userId, Long companyId, String folderPath) {
        String normalized = PathValidationUtils.normalizeFolderPath(folderPath);
        if (!StringUtils.hasText(normalized)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Folder path cannot be empty");
        }

        List<NoteFolder> matchingFolders = folderRepository.findByUserIdAndCompanyIdOrderByFolderPathAsc(userId, companyId)
                .stream()
                .filter(f -> PathValidationUtils.isExactOrDescendant(f.getFolderPath(), normalized))
                .toList();
        if (!matchingFolders.isEmpty()) {
            folderRepository.deleteAll(matchingFolders);
        }

        List<Note> matchingNotes = noteRepository.findByUserIdAndCompanyIdOrderByUpdatedAtDesc(userId, companyId)
                .stream()
                .filter(n -> PathValidationUtils.isExactOrDescendant(n.getFolderPath(), normalized))
                .toList();
        if (!matchingNotes.isEmpty()) {
            noteRepository.deleteAll(matchingNotes);
        }
    }

    private void ensureFolderExists(String userId, Long companyId, String folderPath, String courseId, String courseTitle) {
        if (!StringUtils.hasText(folderPath)) {
            return;
        }
        if (folderRepository.findByUserIdAndCompanyIdAndFolderPath(userId, companyId, folderPath).isEmpty()) {
            Instant now = Instant.now();
            folderRepository.save(NoteFolder.builder()
                    .companyId(companyId)
                    .userId(userId)
                    .folderPath(folderPath)
                    .courseId(StringUtils.hasText(courseId) ? courseId.trim() : null)
                    .courseTitle(StringUtils.hasText(courseTitle) ? courseTitle.trim() : null)
                    .createdAt(now)
                    .updatedAt(now)
                    .build());
        }
    }

    private NoteDto toDto(Note n) {
        return new NoteDto(
                n.getNoteId(),
                n.getCompanyId(),
                n.getUserId(),
                n.getUsername(),
                n.getFullPath(),
                n.getFolderPath(),
                n.getFileName(),
                n.getContent(),
                n.getCourseId(),
                n.getCourseTitle(),
                n.getVisibility() != null ? n.getVisibility() : NoteVisibility.PERSONAL,
                n.getCreatedAt(),
                n.getUpdatedAt()
        );
    }

    private NoteFolderDto toFolderDto(NoteFolder f) {
        return new NoteFolderDto(
                f.getFolderId(),
                f.getCompanyId(),
                f.getUserId(),
                f.getFolderPath(),
                f.getCourseId(),
                f.getCourseTitle(),
                f.getCreatedAt(),
                f.getUpdatedAt()
        );
    }
}
