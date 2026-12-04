package com.gurukul.web;

import com.gurukul.attendance.AttendanceService;
import com.gurukul.dto.AttendanceRecordDto;
import com.gurukul.dto.CalendarEventDto;
import com.gurukul.dto.CourseRosterDto;
import com.gurukul.dto.MarkAttendanceRequest;
import com.gurukul.dto.MonthlyAttendanceSummaryDto;
import com.gurukul.dto.RegisterRosterRequest;
import com.gurukul.dto.UpsertCalendarEventRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/v1/attendance")
@RequiredArgsConstructor
public class AttendanceController {

    private final AttendanceService attendanceService;

    @PostMapping("/roster")
    public ResponseEntity<CourseRosterDto> registerStudent(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext,
            @Valid @RequestBody RegisterRosterRequest request) {
        CourseRosterDto saved = attendanceService.registerStudent(
                resolveCompanyId(jwt, companyContext),
                resolveUserId(jwt),
                resolveUsername(jwt),
                request);
        return ResponseEntity.status(HttpStatus.CREATED).body(saved);
    }

    @GetMapping("/roster")
    public List<CourseRosterDto> listRoster(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext,
            @RequestParam String courseId) {
        return attendanceService.listRoster(resolveCompanyId(jwt, companyContext), courseId);
    }

    @DeleteMapping("/roster")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeFromRoster(
            @AuthenticationPrincipal Jwt jwt,
            Authentication auth,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext,
            @RequestHeader(value = "X-Access-Context", required = false) String accessContext,
            @RequestParam String courseId,
            @RequestParam String studentUserId) {
        requireStaff(auth, accessContext);
        attendanceService.removeFromRoster(resolveCompanyId(jwt, companyContext), courseId, studentUserId);
    }

    @PostMapping("/records")
    public List<AttendanceRecordDto> markAttendance(
            @AuthenticationPrincipal Jwt jwt,
            Authentication auth,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext,
            @RequestHeader(value = "X-Access-Context", required = false) String accessContext,
            @Valid @RequestBody MarkAttendanceRequest request) {
        requireStaff(auth, accessContext);
        return attendanceService.markAttendance(
                resolveCompanyId(jwt, companyContext),
                resolveUsername(jwt),
                request);
    }

    @GetMapping("/records")
    public List<AttendanceRecordDto> listAttendanceByDate(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext,
            @RequestParam String courseId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate sessionDate) {
        return attendanceService.listAttendanceByDate(resolveCompanyId(jwt, companyContext), courseId, sessionDate);
    }

    @GetMapping("/monthly")
    public List<MonthlyAttendanceSummaryDto> getMonthlySummary(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext,
            @RequestParam String courseId,
            @RequestParam int year,
            @RequestParam int month,
            @RequestParam(defaultValue = "10.0") double maxMarks) {
        return attendanceService.getMonthlySummary(
                resolveCompanyId(jwt, companyContext), courseId, year, month, maxMarks);
    }

    @GetMapping("/calendar")
    public List<CalendarEventDto> listCalendarEvents(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String courseId) {
        return attendanceService.listCalendarEvents(
                resolveUserId(jwt), resolveCompanyId(jwt, companyContext), from, to, courseId);
    }

    @PostMapping("/calendar")
    public ResponseEntity<CalendarEventDto> createCalendarEvent(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext,
            @Valid @RequestBody UpsertCalendarEventRequest request) {
        CalendarEventDto created = attendanceService.createCalendarEvent(
                resolveUserId(jwt),
                resolveCompanyId(jwt, companyContext),
                resolveUsername(jwt),
                request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PutMapping("/calendar/{eventId}")
    public CalendarEventDto updateCalendarEvent(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext,
            @PathVariable String eventId,
            @Valid @RequestBody UpsertCalendarEventRequest request) {
        return attendanceService.updateCalendarEvent(
                resolveUserId(jwt), resolveCompanyId(jwt, companyContext), eventId, request);
    }

    @PostMapping("/calendar/{eventId}/note")
    public CalendarEventDto ensureLinkedNote(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext,
            @PathVariable String eventId) {
        return attendanceService.ensureLinkedNote(
                resolveUserId(jwt), resolveCompanyId(jwt, companyContext), resolveUsername(jwt), eventId);
    }

    @DeleteMapping("/calendar/{eventId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteCalendarEvent(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext,
            @PathVariable String eventId) {
        attendanceService.deleteCalendarEvent(resolveUserId(jwt), resolveCompanyId(jwt, companyContext), eventId);
    }

    private void requireStaff(Authentication auth, String accessContext) {
        if (StringUtils.hasText(accessContext)) {
            String upper = accessContext.trim().toUpperCase();
            if ("ADMIN".equals(upper) || "ASSOCIATE".equals(upper) || "TEACHER".equals(upper) || "GURUKUL_ADMIN".equals(upper)) {
                return;
            }
            throw new AccessDeniedException("Only teachers or admins can mark attendance.");
        }
        boolean staff = auth != null && auth.getAuthorities().stream()
                .map(a -> a.getAuthority().replace("ROLE_", "").toUpperCase())
                .anyMatch(r -> r.equals("GURUKUL_ADMIN") || r.equals("ADMIN") || r.equals("ASSOCIATE") || r.equals("TEACHER"));
        if (!staff) {
            throw new AccessDeniedException("Only teachers or admins can mark attendance.");
        }
    }

    private String resolveUserId(Jwt jwt) {
        if (jwt != null) {
            if (StringUtils.hasText(jwt.getSubject())) return jwt.getSubject().trim();
            String userId = jwt.getClaimAsString("user_id");
            if (StringUtils.hasText(userId)) return userId.trim();
            String username = jwt.getClaimAsString("preferred_username");
            if (StringUtils.hasText(username)) return username.trim();
        }
        return "anonymous";
    }

    private String resolveUsername(Jwt jwt) {
        if (jwt != null && StringUtils.hasText(jwt.getClaimAsString("preferred_username"))) {
            return jwt.getClaimAsString("preferred_username").trim();
        }
        return resolveUserId(jwt);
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
