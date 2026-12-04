package com.gurukul.web;

import com.gurukul.attendance.AttendanceService;
import com.gurukul.dto.AttendanceRecordDto;
import com.gurukul.dto.CalendarEventDto;
import com.gurukul.dto.CourseRosterDto;
import com.gurukul.dto.CreateDoubtSlotRequest;
import com.gurukul.dto.DoubtSlotDto;
import com.gurukul.dto.MarkAttendanceRequest;
import com.gurukul.dto.MonthlyAttendanceSummaryDto;
import com.gurukul.dto.RegisterRosterRequest;
import com.gurukul.dto.UpsertCalendarEventRequest;
import com.gurukul.security.RequestContext;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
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
                RequestContext.resolveCompanyId(jwt, companyContext),
                RequestContext.resolveUserId(jwt),
                RequestContext.resolveUsername(jwt),
                request);
        return ResponseEntity.status(HttpStatus.CREATED).body(saved);
    }

    @GetMapping("/roster")
    public List<CourseRosterDto> listRoster(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext,
            @RequestParam String courseId) {
        return attendanceService.listRoster(RequestContext.resolveCompanyId(jwt, companyContext), courseId);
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
        RequestContext.requireStaff(auth, accessContext, "Only teachers or admins can manage course roster.");
        attendanceService.removeFromRoster(RequestContext.resolveCompanyId(jwt, companyContext), courseId, studentUserId);
    }

    @PostMapping("/records")
    public List<AttendanceRecordDto> markAttendance(
            @AuthenticationPrincipal Jwt jwt,
            Authentication auth,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext,
            @RequestHeader(value = "X-Access-Context", required = false) String accessContext,
            @Valid @RequestBody MarkAttendanceRequest request) {
        RequestContext.requireStaff(auth, accessContext, "Only teachers or admins can mark attendance.");
        return attendanceService.markAttendance(
                RequestContext.resolveCompanyId(jwt, companyContext),
                RequestContext.resolveUsername(jwt),
                request);
    }

    @GetMapping("/records")
    public List<AttendanceRecordDto> listAttendanceByDate(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext,
            @RequestParam String courseId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate sessionDate) {
        return attendanceService.listAttendanceByDate(
                RequestContext.resolveCompanyId(jwt, companyContext), courseId, sessionDate);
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
                RequestContext.resolveCompanyId(jwt, companyContext), courseId, year, month, maxMarks);
    }

    @GetMapping("/calendar")
    public List<CalendarEventDto> listCalendarEvents(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String courseId) {
        return attendanceService.listCalendarEvents(
                RequestContext.resolveUserId(jwt),
                RequestContext.resolveCompanyId(jwt, companyContext),
                from, to, courseId);
    }

    @PostMapping("/calendar")
    public ResponseEntity<CalendarEventDto> createCalendarEvent(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext,
            @Valid @RequestBody UpsertCalendarEventRequest request) {
        CalendarEventDto created = attendanceService.createCalendarEvent(
                RequestContext.resolveUserId(jwt),
                RequestContext.resolveCompanyId(jwt, companyContext),
                RequestContext.resolveUsername(jwt),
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
                RequestContext.resolveUserId(jwt),
                RequestContext.resolveCompanyId(jwt, companyContext),
                eventId,
                request);
    }

    @PostMapping("/calendar/{eventId}/note")
    public CalendarEventDto ensureLinkedNote(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext,
            @PathVariable String eventId) {
        return attendanceService.ensureLinkedNote(
                RequestContext.resolveUserId(jwt),
                RequestContext.resolveCompanyId(jwt, companyContext),
                RequestContext.resolveUsername(jwt),
                eventId);
    }

    @DeleteMapping("/calendar/{eventId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteCalendarEvent(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext,
            @PathVariable String eventId) {
        attendanceService.deleteCalendarEvent(
                RequestContext.resolveUserId(jwt),
                RequestContext.resolveCompanyId(jwt, companyContext),
                eventId);
    }

    // -------------------------------------------------------------------------
    // 1-on-1 Doubt Slot Endpoints
    // -------------------------------------------------------------------------

    @GetMapping("/slots")
    public List<DoubtSlotDto> listDoubtSlots(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext) {
        return attendanceService.listDoubtSlots(RequestContext.resolveCompanyId(jwt, companyContext));
    }

    @PostMapping("/slots")
    public ResponseEntity<DoubtSlotDto> createDoubtSlot(
            @AuthenticationPrincipal Jwt jwt,
            Authentication auth,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext,
            @RequestHeader(value = "X-Access-Context", required = false) String accessContext,
            @Valid @RequestBody CreateDoubtSlotRequest request) {
        RequestContext.requireStaff(auth, accessContext, "Only teachers or admins can publish 1-on-1 doubt slots.");
        DoubtSlotDto created = attendanceService.createDoubtSlot(
                RequestContext.resolveCompanyId(jwt, companyContext),
                RequestContext.resolveUserId(jwt),
                RequestContext.resolveUsername(jwt),
                request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PostMapping("/slots/{slotId}/book")
    public DoubtSlotDto bookDoubtSlot(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext,
            @PathVariable String slotId) {
        return attendanceService.bookDoubtSlot(
                RequestContext.resolveCompanyId(jwt, companyContext),
                RequestContext.resolveUserId(jwt),
                RequestContext.resolveUsername(jwt),
                slotId);
    }
}
