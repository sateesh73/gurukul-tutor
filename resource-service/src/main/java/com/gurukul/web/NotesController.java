package com.gurukul.web;

import com.gurukul.dto.CreateNoteFolderRequest;
import com.gurukul.dto.CreateNoteRequest;
import com.gurukul.dto.NoteDto;
import com.gurukul.dto.NoteFolderDto;
import com.gurukul.dto.RenameNoteFolderRequest;
import com.gurukul.dto.UpdateNoteRequest;
import com.gurukul.notes.NotesService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/notes")
@RequiredArgsConstructor
public class NotesController {

    private final NotesService notesService;

    @GetMapping
    public List<NoteDto> listNotes(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext,
            @RequestParam(required = false) String courseId,
            @RequestParam(required = false) String folderPath) {
        return notesService.listNotes(resolveUserId(jwt), resolveCompanyId(jwt, companyContext), courseId, folderPath);
    }

    @GetMapping("/{noteId}")
    public NoteDto getNote(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext,
            @PathVariable String noteId) {
        return notesService.getNote(resolveUserId(jwt), resolveCompanyId(jwt, companyContext), noteId);
    }

    @PostMapping
    public ResponseEntity<NoteDto> createNote(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext,
            @Valid @RequestBody CreateNoteRequest request) {
        String username = jwt != null && StringUtils.hasText(jwt.getClaimAsString("preferred_username"))
                ? jwt.getClaimAsString("preferred_username")
                : resolveUserId(jwt);
        NoteDto created = notesService.createNote(resolveUserId(jwt), resolveCompanyId(jwt, companyContext), username, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PutMapping("/{noteId}")
    public NoteDto updateNote(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext,
            @PathVariable String noteId,
            @Valid @RequestBody UpdateNoteRequest request) {
        return notesService.updateNote(resolveUserId(jwt), resolveCompanyId(jwt, companyContext), noteId, request);
    }

    @DeleteMapping("/{noteId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteNote(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext,
            @PathVariable String noteId) {
        notesService.deleteNote(resolveUserId(jwt), resolveCompanyId(jwt, companyContext), noteId);
    }

    @GetMapping("/folders")
    public List<NoteFolderDto> listFolders(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext) {
        return notesService.listFolders(resolveUserId(jwt), resolveCompanyId(jwt, companyContext));
    }

    @PostMapping("/folders")
    public ResponseEntity<NoteFolderDto> createFolder(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext,
            @Valid @RequestBody CreateNoteFolderRequest request) {
        NoteFolderDto created = notesService.createFolder(resolveUserId(jwt), resolveCompanyId(jwt, companyContext), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PutMapping("/folders")
    public List<NoteFolderDto> renameFolder(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext,
            @Valid @RequestBody RenameNoteFolderRequest request) {
        return notesService.renameFolder(resolveUserId(jwt), resolveCompanyId(jwt, companyContext), request);
    }

    @DeleteMapping("/folders")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteFolder(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext,
            @RequestParam String folderPath) {
        notesService.deleteFolder(resolveUserId(jwt), resolveCompanyId(jwt, companyContext), folderPath);
    }

    private String resolveUserId(Jwt jwt) {
        if (jwt != null) {
            if (StringUtils.hasText(jwt.getSubject())) {
                return jwt.getSubject().trim();
            }
            String userId = jwt.getClaimAsString("user_id");
            if (StringUtils.hasText(userId)) {
                return userId.trim();
            }
            String username = jwt.getClaimAsString("preferred_username");
            if (StringUtils.hasText(username)) {
                return username.trim();
            }
        }
        return "anonymous";
    }

    private Long resolveCompanyId(Jwt jwt, String companyContext) {
        if (StringUtils.hasText(companyContext)) {
            return Long.parseLong(companyContext.trim());
        }
        if (jwt != null) {
            Object claim = jwt.getClaim("company_id");
            if (claim instanceof Number n) return n.longValue();
            if (claim instanceof String s && StringUtils.hasText(s)) return Long.parseLong(s.trim());
        }
        return 1L;
    }
}
