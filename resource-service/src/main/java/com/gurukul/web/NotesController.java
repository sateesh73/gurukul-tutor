package com.gurukul.web;

import com.gurukul.attendance.AttendanceService;
import com.gurukul.dto.CourseMaterialDto;
import com.gurukul.dto.CourseRosterDto;
import com.gurukul.dto.CreateNoteFolderRequest;
import com.gurukul.dto.CreateNoteRequest;
import com.gurukul.dto.NoteDto;
import com.gurukul.dto.NoteFolderDto;
import com.gurukul.dto.NoteVisibility;
import com.gurukul.dto.RenameNoteFolderRequest;
import com.gurukul.dto.UpdateNoteRequest;
import com.gurukul.notes.CourseMaterialService;
import com.gurukul.notes.NotesService;
import com.gurukul.notifications.NotificationService;
import com.gurukul.security.RequestContext;
import org.springframework.util.StringUtils;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/v1/notes")
@RequiredArgsConstructor
public class NotesController {

    private final NotesService notesService;
    private final CourseMaterialService materialService;
    private final AttendanceService attendanceService;
    private final NotificationService notificationService;

    @GetMapping
    public List<NoteDto> listNotes(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext,
            @RequestParam(required = false) String courseId,
            @RequestParam(required = false) String folderPath) {
        return notesService.listNotes(
                RequestContext.resolveUserId(jwt),
                RequestContext.resolveCompanyId(jwt, companyContext),
                courseId,
                folderPath);
    }

    @GetMapping("/{noteId}")
    public NoteDto getNote(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext,
            @PathVariable String noteId) {
        return notesService.getNote(
                RequestContext.resolveUserId(jwt),
                RequestContext.resolveCompanyId(jwt, companyContext),
                noteId);
    }

    @PostMapping
    public ResponseEntity<NoteDto> createNote(
            @AuthenticationPrincipal Jwt jwt,
            Authentication auth,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext,
            @RequestHeader(value = "X-Access-Context", required = false) String accessContext,
            @Valid @RequestBody CreateNoteRequest request) {
        NoteDto created = notesService.createNote(
                RequestContext.resolveUserId(jwt),
                RequestContext.resolveCompanyId(jwt, companyContext),
                RequestContext.resolveUsername(jwt),
                RequestContext.isStaff(auth, accessContext),
                request);
        if (created.visibility() == NoteVisibility.PUBLIC && StringUtils.hasText(created.courseId())) {
            Long cid = RequestContext.resolveCompanyId(jwt, companyContext);
            String authorId = RequestContext.resolveUserId(jwt);
            String authorName = RequestContext.resolveUsername(jwt);
            for (CourseRosterDto member : attendanceService.listRoster(cid, created.courseId())) {
                if (!authorId.equals(member.studentUserId())) {
                    notificationService.notifyUserAsync(
                            cid,
                            member.studentUserId(),
                            member.studentUsername(),
                            "COURSE_NOTE",
                            "New Course Note in " + (created.courseTitle() != null ? created.courseTitle() : created.courseId()),
                            authorName + " published \"" + created.fileName() + "\".",
                            "/courses");
                }
            }
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PutMapping("/{noteId}")
    public NoteDto updateNote(
            @AuthenticationPrincipal Jwt jwt,
            Authentication auth,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext,
            @RequestHeader(value = "X-Access-Context", required = false) String accessContext,
            @PathVariable String noteId,
            @Valid @RequestBody UpdateNoteRequest request) {
        return notesService.updateNote(
                RequestContext.resolveUserId(jwt),
                RequestContext.resolveCompanyId(jwt, companyContext),
                RequestContext.isStaff(auth, accessContext),
                noteId,
                request);
    }

    @DeleteMapping("/{noteId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteNote(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext,
            @PathVariable String noteId) {
        notesService.deleteNote(
                RequestContext.resolveUserId(jwt),
                RequestContext.resolveCompanyId(jwt, companyContext),
                noteId);
    }

    @GetMapping("/folders")
    public List<NoteFolderDto> listFolders(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext) {
        return notesService.listFolders(
                RequestContext.resolveUserId(jwt),
                RequestContext.resolveCompanyId(jwt, companyContext));
    }

    @PostMapping("/folders")
    public ResponseEntity<NoteFolderDto> createFolder(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext,
            @Valid @RequestBody CreateNoteFolderRequest request) {
        NoteFolderDto created = notesService.createFolder(
                RequestContext.resolveUserId(jwt),
                RequestContext.resolveCompanyId(jwt, companyContext),
                request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PutMapping("/folders")
    public List<NoteFolderDto> renameFolder(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext,
            @Valid @RequestBody RenameNoteFolderRequest request) {
        return notesService.renameFolder(
                RequestContext.resolveUserId(jwt),
                RequestContext.resolveCompanyId(jwt, companyContext),
                request);
    }

    @DeleteMapping("/folders")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteFolder(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext,
            @RequestParam String folderPath) {
        notesService.deleteFolder(
                RequestContext.resolveUserId(jwt),
                RequestContext.resolveCompanyId(jwt, companyContext),
                folderPath);
    }

    // -------------------------------------------------------------------------
    // Teacher-Shared Course Materials (PDF, Markdown, Handouts)
    // -------------------------------------------------------------------------

    @GetMapping("/materials")
    public List<CourseMaterialDto> listMaterials(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext,
            @RequestParam(required = false) String courseId) {
        return materialService.listMaterials(RequestContext.resolveCompanyId(jwt, companyContext), courseId);
    }

    @PostMapping(value = "/materials", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<CourseMaterialDto> uploadMaterial(
            @AuthenticationPrincipal Jwt jwt,
            Authentication auth,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext,
            @RequestHeader(value = "X-Access-Context", required = false) String accessContext,
            @RequestParam String courseId,
            @RequestParam(required = false) String courseTitle,
            @RequestParam(required = false) String title,
            @RequestParam(required = false) String description,
            @RequestPart("file") MultipartFile file) {
        RequestContext.requireStaff(auth, accessContext, "Only teachers or admins can upload course study materials.");
        CourseMaterialDto uploaded = materialService.uploadMaterial(
                RequestContext.resolveCompanyId(jwt, companyContext),
                RequestContext.resolveUserId(jwt),
                RequestContext.resolveUsername(jwt),
                courseId, courseTitle, title, description, file);
        return ResponseEntity.status(HttpStatus.CREATED).body(uploaded);
    }

    @GetMapping("/materials/{materialId}/download")
    public ResponseEntity<Resource> downloadMaterial(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext,
            @PathVariable String materialId) {
        var dl = materialService.loadMaterial(RequestContext.resolveCompanyId(jwt, companyContext), materialId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(dl.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + dl.fileName() + "\"")
                .body(dl.resource());
    }

    @DeleteMapping("/materials/{materialId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteMaterial(
            @AuthenticationPrincipal Jwt jwt,
            Authentication auth,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext,
            @RequestHeader(value = "X-Access-Context", required = false) String accessContext,
            @PathVariable String materialId) {
        RequestContext.requireStaff(auth, accessContext, "Only teachers or admins can delete course study materials.");
        materialService.deleteMaterial(RequestContext.resolveCompanyId(jwt, companyContext), materialId);
    }
}
