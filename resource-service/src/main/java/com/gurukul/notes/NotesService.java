package com.gurukul.notes;

import com.gurukul.dto.CreateNoteFolderRequest;
import com.gurukul.dto.CreateNoteRequest;
import com.gurukul.dto.NoteDto;
import com.gurukul.dto.NoteFolderDto;
import com.gurukul.dto.RenameNoteFolderRequest;
import com.gurukul.dto.UpdateNoteRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class NotesService {

    private final NoteRepository noteRepository;
    private final NoteFolderRepository folderRepository;

    public List<NoteDto> listNotes(String userId, Long companyId, String courseId, String folderPath) {
        List<Note> rows = StringUtils.hasText(courseId)
                ? noteRepository.findByUserIdAndCompanyIdAndCourseIdOrderByUpdatedAtDesc(userId, companyId, courseId.trim())
                : noteRepository.findByUserIdAndCompanyIdOrderByUpdatedAtDesc(userId, companyId);

        if (StringUtils.hasText(folderPath)) {
            String normalized = normalizeFolderPath(folderPath);
            rows = rows.stream()
                    .filter(n -> n.getFolderPath().equals(normalized) || n.getFolderPath().startsWith(normalized + "/"))
                    .toList();
        }
        return rows.stream().map(this::toDto).toList();
    }

    public NoteDto getNote(String userId, Long companyId, String noteId) {
        Note note = noteRepository.findByNoteIdAndUserIdAndCompanyId(noteId, userId, companyId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Note not found"));
        return toDto(note);
    }

    public NoteDto createNote(String userId, Long companyId, String username, CreateNoteRequest req) {
        ResolvedPath resolved = resolveNotePath(req.fullPath(), req.folderPath(), req.fileName(), req.courseTitle());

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
                .createdAt(now)
                .updatedAt(now)
                .build();

        return toDto(noteRepository.save(note));
    }

    public NoteDto updateNote(String userId, Long companyId, String noteId, UpdateNoteRequest req) {
        Note existing = noteRepository.findByNoteIdAndUserIdAndCompanyId(noteId, userId, companyId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Note not found"));

        if (StringUtils.hasText(req.fullPath()) || StringUtils.hasText(req.fileName()) || req.folderPath() != null) {
            String targetFolder = req.folderPath() != null ? req.folderPath() : existing.getFolderPath();
            String targetFile = StringUtils.hasText(req.fileName()) ? req.fileName() : existing.getFileName();
            ResolvedPath resolved = resolveNotePath(req.fullPath(), targetFolder, targetFile, existing.getCourseTitle());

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
        existing.setUpdatedAt(Instant.now());

        return toDto(noteRepository.save(existing));
    }

    public void deleteNote(String userId, Long companyId, String noteId) {
        Note existing = noteRepository.findByNoteIdAndUserIdAndCompanyId(noteId, userId, companyId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Note not found"));
        noteRepository.delete(existing);
    }

    public List<NoteFolderDto> listFolders(String userId, Long companyId) {
        return folderRepository.findByUserIdAndCompanyIdOrderByFolderPathAsc(userId, companyId)
                .stream()
                .map(this::toFolderDto)
                .toList();
    }

    public NoteFolderDto createFolder(String userId, Long companyId, CreateNoteFolderRequest req) {
        String normalized = normalizeFolderPath(req.folderPath());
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

    public List<NoteFolderDto> renameFolder(String userId, Long companyId, RenameNoteFolderRequest req) {
        String oldPath = normalizeFolderPath(req.oldPath());
        String newPath = normalizeFolderPath(req.newPath());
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
            if (isExactOrDescendant(folder.getFolderPath(), oldPath)) {
                String updatedPath = replacePrefix(folder.getFolderPath(), oldPath, newPath);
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
            if (isExactOrDescendant(note.getFolderPath(), oldPath)) {
                String updatedFolder = replacePrefix(note.getFolderPath(), oldPath, newPath);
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

    public void deleteFolder(String userId, Long companyId, String folderPath) {
        String normalized = normalizeFolderPath(folderPath);
        if (!StringUtils.hasText(normalized)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Folder path cannot be empty");
        }

        List<NoteFolder> matchingFolders = folderRepository.findByUserIdAndCompanyIdOrderByFolderPathAsc(userId, companyId)
                .stream()
                .filter(f -> isExactOrDescendant(f.getFolderPath(), normalized))
                .toList();
        if (!matchingFolders.isEmpty()) {
            folderRepository.deleteAll(matchingFolders);
        }

        List<Note> matchingNotes = noteRepository.findByUserIdAndCompanyIdOrderByUpdatedAtDesc(userId, companyId)
                .stream()
                .filter(n -> isExactOrDescendant(n.getFolderPath(), normalized))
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

    private ResolvedPath resolveNotePath(String fullPath, String folderPath, String fileName, String courseTitle) {
        String resolvedFolder;
        String resolvedFile;

        if (StringUtils.hasText(fullPath)) {
            String sanitized = fullPath.replace('\\', '/').trim();
            int lastSlash = sanitized.lastIndexOf('/');
            if (lastSlash >= 0) {
                resolvedFolder = normalizeFolderPath(sanitized.substring(0, lastSlash));
                resolvedFile = normalizeFileName(sanitized.substring(lastSlash + 1));
            } else {
                resolvedFolder = StringUtils.hasText(folderPath)
                        ? normalizeFolderPath(folderPath)
                        : normalizeFolderPath(courseTitle);
                resolvedFile = normalizeFileName(sanitized);
            }
        } else {
            resolvedFolder = StringUtils.hasText(folderPath)
                    ? normalizeFolderPath(folderPath)
                    : normalizeFolderPath(courseTitle);
            resolvedFile = normalizeFileName(fileName);
        }

        String resolvedFullPath = resolvedFolder.isEmpty() ? resolvedFile : resolvedFolder + "/" + resolvedFile;
        return new ResolvedPath(resolvedFolder, resolvedFile, resolvedFullPath);
    }

    private String normalizeFolderPath(String raw) {
        if (!StringUtils.hasText(raw)) {
            return "";
        }
        String cleaned = raw.replace('\\', '/').trim();
        List<String> segments = Arrays.stream(cleaned.split("/"))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toList());
        for (String seg : segments) {
            if (".".equals(seg) || "..".equals(seg)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid folder segment: " + seg);
            }
        }
        return String.join("/", segments);
    }

    private String normalizeFileName(String raw) {
        if (!StringUtils.hasText(raw)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Note file name is required");
        }
        String cleaned = raw.replace('\\', '/').trim();
        int lastSlash = cleaned.lastIndexOf('/');
        if (lastSlash >= 0) {
            cleaned = cleaned.substring(lastSlash + 1).trim();
        }
        if (!StringUtils.hasText(cleaned) || ".".equals(cleaned) || "..".equals(cleaned)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid note file name");
        }
        if (!cleaned.toLowerCase().endsWith(".md")) {
            cleaned = cleaned + ".md";
        }
        return cleaned;
    }

    private boolean isExactOrDescendant(String path, String prefix) {
        return path.equals(prefix) || path.startsWith(prefix + "/");
    }

    private String replacePrefix(String path, String oldPrefix, String newPrefix) {
        if (path.equals(oldPrefix)) {
            return newPrefix;
        }
        return newPrefix + path.substring(oldPrefix.length());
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

    private record ResolvedPath(String folderPath, String fileName, String fullPath) {
    }
}
