package com.gurukul.attendance;

import com.gurukul.dto.AttendanceMode;
import com.gurukul.dto.AttendanceRecordDto;
import com.gurukul.dto.AttendanceStatus;
import com.gurukul.dto.CalendarEventDto;
import com.gurukul.dto.CourseRosterDto;
import com.gurukul.dto.CreateDoubtSlotRequest;
import com.gurukul.dto.CreateNoteRequest;
import com.gurukul.dto.DoubtSlotDto;
import com.gurukul.dto.MarkAttendanceRequest;
import com.gurukul.dto.MonthlyAttendanceSummaryDto;
import com.gurukul.dto.NoteDto;
import com.gurukul.dto.NoteVisibility;
import com.gurukul.dto.RegisterRosterRequest;
import com.gurukul.dto.UpsertCalendarEventRequest;
import com.gurukul.notes.NotesService;
import com.gurukul.notifications.NotificationService;
import com.gurukul.util.CorrelationUtils;
import com.gurukul.util.SlugUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class AttendanceService {

    private final CourseRosterRepository rosterRepository;
    private final AttendanceRecordRepository attendanceRepository;
    private final CalendarEventRepository calendarRepository;
    private final DoubtSlotRepository doubtSlotRepository;
    private final NotesService notesService;
    private final NotificationService notificationService;

    // -------------------------------------------------------------------------
    // Course Roster Management
    // -------------------------------------------------------------------------

    public CourseRosterDto registerStudent(Long companyId, String callerUserId, String callerUsername, RegisterRosterRequest req) {
        String studentUserId = StringUtils.hasText(req.studentUserId()) ? req.studentUserId().trim() : callerUserId;
        String studentUsername = StringUtils.hasText(req.studentUsername()) ? req.studentUsername().trim() : callerUsername;
        String courseId = req.courseId().trim();

        var existing = rosterRepository.findByCompanyIdAndCourseIdAndStudentUserId(companyId, courseId, studentUserId);
        if (existing.isPresent()) {
            CourseRosterMember member = existing.get();
            if (StringUtils.hasText(req.courseTitle())) {
                member.setCourseTitle(req.courseTitle().trim());
            }
            if (StringUtils.hasText(studentUsername)) {
                member.setStudentUsername(studentUsername);
            }
            return toRosterDto(rosterRepository.save(member));
        }

        CourseRosterMember saved = rosterRepository.save(CourseRosterMember.builder()
                .companyId(companyId)
                .courseId(courseId)
                .courseTitle(StringUtils.hasText(req.courseTitle()) ? req.courseTitle().trim() : null)
                .studentUserId(studentUserId)
                .studentUsername(studentUsername)
                .enrolledVia(StringUtils.hasText(req.enrolledVia()) ? req.enrolledVia().trim().toUpperCase() : "COURSE")
                .enrolledAt(Instant.now())
                .build());
        return toRosterDto(saved);
    }

    public List<CourseRosterDto> listRoster(Long companyId, String courseId) {
        return rosterRepository.findByCompanyIdAndCourseIdOrderByStudentUsernameAsc(companyId, courseId.trim())
                .stream()
                .map(this::toRosterDto)
                .toList();
    }

    public void removeFromRoster(Long companyId, String courseId, String studentUserId) {
        CourseRosterMember member = rosterRepository
                .findByCompanyIdAndCourseIdAndStudentUserId(companyId, courseId.trim(), studentUserId.trim())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Student not in course roster"));
        rosterRepository.delete(member);
    }

    // -------------------------------------------------------------------------
    // Attendance Register (Online & Offline)
    // -------------------------------------------------------------------------

    public List<AttendanceRecordDto> markAttendance(Long companyId, String teacherUsername, MarkAttendanceRequest req) {
        String courseId = req.courseId().trim();
        Instant now = Instant.now();

        Map<String, CourseRosterMember> rosterByUser = new LinkedHashMap<>();
        for (CourseRosterMember m : rosterRepository.findByCompanyIdAndCourseIdOrderByStudentUsernameAsc(companyId, courseId)) {
            rosterByUser.put(m.getStudentUserId(), m);
        }

        Map<String, AttendanceRecord> existingByUser = new LinkedHashMap<>();
        for (AttendanceRecord r : attendanceRepository
                .findByCompanyIdAndCourseIdAndSessionDateOrderByStudentUsernameAsc(companyId, courseId, req.sessionDate())) {
            existingByUser.put(r.getStudentUserId(), r);
        }

        List<CourseRosterMember> newRosterMembers = new ArrayList<>();
        List<AttendanceRecord> recordsToSave = new ArrayList<>();
        String trimmedTitle = StringUtils.hasText(req.courseTitle()) ? req.courseTitle().trim() : null;

        for (MarkAttendanceRequest.StudentAttendanceEntry entry : req.entries()) {
            String studentUserId = entry.studentUserId().trim();
            String studentUsername = entry.studentUsername().trim();

            if (!rosterByUser.containsKey(studentUserId)) {
                CourseRosterMember newMember = CourseRosterMember.builder()
                        .companyId(companyId)
                        .courseId(courseId)
                        .courseTitle(trimmedTitle)
                        .studentUserId(studentUserId)
                        .studentUsername(studentUsername)
                        .enrolledVia("ATTENDANCE")
                        .enrolledAt(now)
                        .build();
                rosterByUser.put(studentUserId, newMember);
                newRosterMembers.add(newMember);
            }

            AttendanceRecord record = existingByUser.getOrDefault(
                    studentUserId,
                    AttendanceRecord.builder()
                            .companyId(companyId)
                            .courseId(courseId)
                            .sessionDate(req.sessionDate())
                            .studentUserId(studentUserId)
                            .createdAt(now)
                            .build());

            if (trimmedTitle != null) {
                record.setCourseTitle(trimmedTitle);
            }
            record.setMode(req.mode());
            record.setStudentUsername(studentUsername);
            record.setStatus(entry.status());
            record.setMarkedBy(teacherUsername);
            record.setRemarks(entry.remarks());
            record.setUpdatedAt(now);
            recordsToSave.add(record);
        }

        if (!newRosterMembers.isEmpty()) {
            rosterRepository.saveAll(newRosterMembers);
        }
        List<AttendanceRecordDto> saved = attendanceRepository.saveAll(recordsToSave).stream()
                .map(this::toRecordDto)
                .toList();
        log.info("[corrId={}] ATTENDANCE_MARKED courseId={} date={} mode={} count={} by={}",
                CorrelationUtils.currentOrNone(), courseId, req.sessionDate(), req.mode(), saved.size(), teacherUsername);
        return saved;
    }

    public List<AttendanceRecordDto> listAttendanceByDate(Long companyId, String courseId, LocalDate sessionDate) {
        return attendanceRepository
                .findByCompanyIdAndCourseIdAndSessionDateOrderByStudentUsernameAsc(companyId, courseId.trim(), sessionDate)
                .stream()
                .map(this::toRecordDto)
                .toList();
    }

    public List<MonthlyAttendanceSummaryDto> getMonthlySummary(Long companyId, String courseId, int year, int month, double maxMarks) {
        YearMonth ym = YearMonth.of(year, month);
        LocalDate start = ym.atDay(1);
        LocalDate end = ym.atEndOfMonth();

        List<AttendanceRecord> records = attendanceRepository
                .findByCompanyIdAndCourseIdAndSessionDateBetweenOrderBySessionDateAsc(companyId, courseId.trim(), start, end);
        List<CourseRosterMember> roster = rosterRepository
                .findByCompanyIdAndCourseIdOrderByStudentUsernameAsc(companyId, courseId.trim());

        Map<String, StudentAccumulator> map = new LinkedHashMap<>();
        String resolvedTitle = null;
        for (CourseRosterMember m : roster) {
            if (resolvedTitle == null && StringUtils.hasText(m.getCourseTitle())) {
                resolvedTitle = m.getCourseTitle();
            }
            map.put(m.getStudentUserId(), new StudentAccumulator(m.getStudentUserId(), m.getStudentUsername()));
        }

        for (AttendanceRecord r : records) {
            if (resolvedTitle == null && StringUtils.hasText(r.getCourseTitle())) {
                resolvedTitle = r.getCourseTitle();
            }
            StudentAccumulator acc = map.computeIfAbsent(
                    r.getStudentUserId(),
                    id -> new StudentAccumulator(id, r.getStudentUsername()));
            acc.total++;
            switch (r.getStatus()) {
                case PRESENT -> acc.present++;
                case LATE -> acc.late++;
                case ABSENT -> acc.absent++;
                case EXCUSED -> acc.excused++;
            }
        }

        double effectiveMaxMarks = maxMarks > 0 ? maxMarks : 10.0;
        String finalCourseTitle = resolvedTitle;
        return map.values().stream()
                .map(acc -> {
                    double pct = acc.total == 0
                            ? 0.0
                            : Math.round(((acc.present + acc.late + acc.excused) * 1000.0) / acc.total) / 10.0;
                    double marks = Math.round((pct / 100.0) * effectiveMaxMarks * 10.0) / 10.0;
                    return new MonthlyAttendanceSummaryDto(
                            courseId.trim(),
                            finalCourseTitle,
                            year,
                            month,
                            acc.userId,
                            acc.username,
                            acc.total,
                            acc.present,
                            acc.late,
                            acc.absent,
                            acc.excused,
                            pct,
                            effectiveMaxMarks,
                            marks
                    );
                })
                .toList();
    }

    // -------------------------------------------------------------------------
    // Calendar & Notion-style Notes Integration
    // -------------------------------------------------------------------------

    public List<CalendarEventDto> listCalendarEvents(String userId, Long companyId, LocalDate from, LocalDate to, String courseId) {
        List<CalendarEvent> rows = (from != null && to != null)
                ? calendarRepository.findByCompanyIdAndUserIdAndEventDateBetweenOrderByEventDateAscStartTimeAsc(
                        companyId, userId, from, to)
                : calendarRepository.findByCompanyIdAndUserIdOrderByEventDateAscStartTimeAsc(companyId, userId);

        if (StringUtils.hasText(courseId)) {
            String target = courseId.trim();
            rows = rows.stream().filter(e -> target.equals(e.getCourseId())).toList();
        }
        return rows.stream().map(this::toEventDto).toList();
    }

    public CalendarEventDto createCalendarEvent(String userId, Long companyId, String username, UpsertCalendarEventRequest req) {
        String noteId = req.linkedNoteId();
        String notePath = req.linkedNotePath();

        if (Boolean.TRUE.equals(req.createLinkedNote()) && !StringUtils.hasText(noteId)) {
            NoteDto createdNote = createNoteForEvent(userId, companyId, username, req.title(), req.eventDate(),
                    req.courseId(), req.courseTitle(), req.description());
            noteId = createdNote.noteId();
            notePath = createdNote.fullPath();
        }

        Instant now = Instant.now();
        CalendarEvent event = CalendarEvent.builder()
                .companyId(companyId)
                .userId(userId)
                .username(username)
                .title(req.title().trim())
                .description(req.description())
                .eventDate(req.eventDate())
                .startTime(StringUtils.hasText(req.startTime()) ? req.startTime().trim() : "09:00")
                .endTime(StringUtils.hasText(req.endTime()) ? req.endTime().trim() : "10:00")
                .eventType(StringUtils.hasText(req.eventType()) ? req.eventType().trim().toUpperCase() : "CLASS")
                .mode(req.mode() != null ? req.mode() : AttendanceMode.ONLINE)
                .courseId(StringUtils.hasText(req.courseId()) ? req.courseId().trim() : null)
                .courseTitle(StringUtils.hasText(req.courseTitle()) ? req.courseTitle().trim() : null)
                .linkedNoteId(noteId)
                .linkedNotePath(notePath)
                .createdAt(now)
                .updatedAt(now)
                .build();

        return toEventDto(calendarRepository.save(event));
    }

    public CalendarEventDto updateCalendarEvent(String userId, Long companyId, String eventId, UpsertCalendarEventRequest req) {
        CalendarEvent existing = calendarRepository.findByEventIdAndCompanyIdAndUserId(eventId, companyId, userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Calendar event not found"));

        existing.setTitle(req.title().trim());
        existing.setDescription(req.description());
        existing.setEventDate(req.eventDate());
        if (StringUtils.hasText(req.startTime())) existing.setStartTime(req.startTime().trim());
        if (StringUtils.hasText(req.endTime())) existing.setEndTime(req.endTime().trim());
        if (StringUtils.hasText(req.eventType())) existing.setEventType(req.eventType().trim().toUpperCase());
        if (req.mode() != null) existing.setMode(req.mode());
        existing.setCourseId(StringUtils.hasText(req.courseId()) ? req.courseId().trim() : null);
        existing.setCourseTitle(StringUtils.hasText(req.courseTitle()) ? req.courseTitle().trim() : null);
        if (req.linkedNoteId() != null) existing.setLinkedNoteId(req.linkedNoteId());
        if (req.linkedNotePath() != null) existing.setLinkedNotePath(req.linkedNotePath());
        existing.setUpdatedAt(Instant.now());

        return toEventDto(calendarRepository.save(existing));
    }

    public CalendarEventDto ensureLinkedNote(String userId, Long companyId, String username, String eventId) {
        CalendarEvent existing = calendarRepository.findByEventIdAndCompanyIdAndUserId(eventId, companyId, userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Calendar event not found"));
        if (StringUtils.hasText(existing.getLinkedNoteId())) {
            return toEventDto(existing);
        }
        NoteDto createdNote = createNoteForEvent(
                userId, companyId, username,
                existing.getTitle(), existing.getEventDate(),
                existing.getCourseId(), existing.getCourseTitle(), existing.getDescription());
        existing.setLinkedNoteId(createdNote.noteId());
        existing.setLinkedNotePath(createdNote.fullPath());
        existing.setUpdatedAt(Instant.now());
        return toEventDto(calendarRepository.save(existing));
    }

    // -------------------------------------------------------------------------
    // 1-on-1 Doubt Slot Booking (Integrated with Calendar & Notifications)
    // -------------------------------------------------------------------------

    public List<DoubtSlotDto> listDoubtSlots(Long companyId) {
        return doubtSlotRepository.findByCompanyIdOrderBySlotDateAscStartTimeAsc(companyId)
                .stream()
                .map(this::toSlotDto)
                .toList();
    }

    public DoubtSlotDto createDoubtSlot(Long companyId, String teacherUserId, String teacherUsername, CreateDoubtSlotRequest req) {
        String room = "doubt-" + companyId + "-" + SlugUtils.toSlug(teacherUsername, "teacher") + "-" + System.currentTimeMillis() % 10000;
        DoubtSlot saved = doubtSlotRepository.save(DoubtSlot.builder()
                .companyId(companyId)
                .teacherUserId(teacherUserId)
                .teacherUsername(teacherUsername)
                .courseId(StringUtils.hasText(req.courseId()) ? req.courseId().trim() : null)
                .courseTitle(StringUtils.hasText(req.courseTitle()) ? req.courseTitle().trim() : null)
                .slotDate(req.slotDate())
                .startTime(req.startTime().trim())
                .endTime(req.endTime().trim())
                .topic(StringUtils.hasText(req.topic()) ? req.topic().trim() : "1-on-1 Doubt Session")
                .status("AVAILABLE")
                .meetingRoom(room)
                .createdAt(Instant.now())
                .build());
        return toSlotDto(saved);
    }

    public DoubtSlotDto bookDoubtSlot(Long companyId, String studentUserId, String studentUsername, String slotId) {
        DoubtSlot slot = doubtSlotRepository.findBySlotIdAndCompanyId(slotId, companyId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Doubt slot not found"));
        if (!"AVAILABLE".equals(slot.getStatus())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This doubt slot is already booked");
        }
        slot.setStatus("BOOKED");
        slot.setBookedByUserId(studentUserId);
        slot.setBookedByUsername(studentUsername);
        DoubtSlot saved = doubtSlotRepository.save(slot);

        String title = "1-on-1 Doubt: " + (slot.getTopic() != null ? slot.getTopic() : "Office Hours");
        String desc = "Teacher: " + slot.getTeacherUsername() + " | Student: " + studentUsername + " | Studio Room: " + slot.getMeetingRoom();

        // Add to student's calendar (with linked note)
        createCalendarEvent(studentUserId, companyId, studentUsername, new UpsertCalendarEventRequest(
                title, desc, slot.getSlotDate(), slot.getStartTime(), slot.getEndTime(),
                "DOUBT_SLOT", AttendanceMode.ONLINE, slot.getCourseId(), slot.getCourseTitle(),
                null, null, true));

        // Add to teacher's calendar
        createCalendarEvent(slot.getTeacherUserId(), companyId, slot.getTeacherUsername(), new UpsertCalendarEventRequest(
                title + " (" + studentUsername + ")", desc, slot.getSlotDate(), slot.getStartTime(), slot.getEndTime(),
                "DOUBT_SLOT", AttendanceMode.ONLINE, slot.getCourseId(), slot.getCourseTitle(),
                null, null, false));

        // Notify teacher
        notificationService.notifyUser(
                companyId,
                slot.getTeacherUserId(),
                slot.getTeacherUsername(),
                "DOUBT_SLOT_BOOKED",
                "New 1-on-1 Doubt Slot Booked",
                studentUsername + " booked your " + slot.getSlotDate() + " (" + slot.getStartTime() + ") slot.",
                "/attendance");

        // Confirm to student
        notificationService.notifyUserAsync(
                companyId,
                studentUserId,
                studentUsername,
                "DOUBT_SLOT_CONFIRMED",
                "1-on-1 Doubt Slot Confirmed",
                "Confirmed with " + slot.getTeacherUsername() + " on " + slot.getSlotDate() + " (" + slot.getStartTime() + ").",
                "/attendance");

        return toSlotDto(saved);
    }

    private DoubtSlotDto toSlotDto(DoubtSlot s) {
        return new DoubtSlotDto(
                s.getSlotId(), s.getCompanyId(), s.getTeacherUserId(), s.getTeacherUsername(),
                s.getCourseId(), s.getCourseTitle(), s.getSlotDate(), s.getStartTime(), s.getEndTime(),
                s.getTopic(), s.getStatus(), s.getBookedByUserId(), s.getBookedByUsername(),
                s.getMeetingRoom(), s.getCreatedAt());
    }

    public void deleteCalendarEvent(String userId, Long companyId, String eventId) {
        CalendarEvent existing = calendarRepository.findByEventIdAndCompanyIdAndUserId(eventId, companyId, userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Calendar event not found"));
        calendarRepository.delete(existing);
    }

    private NoteDto createNoteForEvent(String userId, Long companyId, String username,
                                       String title, LocalDate date,
                                       String courseId, String courseTitle, String description) {
        String folder = StringUtils.hasText(courseTitle) ? courseTitle.trim() : "Calendar";
        String slug = SlugUtils.toSlug(title, "session");
        String fileName = date + "-" + slug + ".md";
        String initialHtml = "<h2>" + title + "</h2><p><strong>Date:</strong> " + date + "</p>"
                + (StringUtils.hasText(description) ? "<p>" + description + "</p>" : "<p>Session notes and action items...</p>");

        try {
            return notesService.createNote(userId, companyId, username, true, new CreateNoteRequest(
                    null, folder, fileName, initialHtml, courseId, courseTitle, NoteVisibility.PERSONAL));
        } catch (ResponseStatusException ex) {
            if (ex.getStatusCode() == HttpStatus.CONFLICT) {
                String uniqueFileName = date + "-" + slug + "-" + System.currentTimeMillis() % 10000 + ".md";
                return notesService.createNote(userId, companyId, username, true, new CreateNoteRequest(
                        null, folder, uniqueFileName, initialHtml, courseId, courseTitle, NoteVisibility.PERSONAL));
            }
            throw ex;
        }
    }

    private CourseRosterDto toRosterDto(CourseRosterMember m) {
        return new CourseRosterDto(
                m.getRosterId(), m.getCompanyId(), m.getCourseId(), m.getCourseTitle(),
                m.getStudentUserId(), m.getStudentUsername(), m.getEnrolledVia(), m.getEnrolledAt());
    }

    private AttendanceRecordDto toRecordDto(AttendanceRecord r) {
        return new AttendanceRecordDto(
                r.getRecordId(), r.getCompanyId(), r.getCourseId(), r.getCourseTitle(),
                r.getSessionDate(), r.getMode(), r.getStudentUserId(), r.getStudentUsername(),
                r.getStatus(), r.getMarkedBy(), r.getRemarks(), r.getCreatedAt(), r.getUpdatedAt());
    }

    private CalendarEventDto toEventDto(CalendarEvent e) {
        return new CalendarEventDto(
                e.getEventId(), e.getCompanyId(), e.getUserId(), e.getUsername(),
                e.getTitle(), e.getDescription(), e.getEventDate(), e.getStartTime(), e.getEndTime(),
                e.getEventType(), e.getMode(), e.getCourseId(), e.getCourseTitle(),
                e.getLinkedNoteId(), e.getLinkedNotePath(), e.getCreatedAt(), e.getUpdatedAt());
    }

    private static final class StudentAccumulator {
        final String userId;
        final String username;
        int total = 0;
        int present = 0;
        int late = 0;
        int absent = 0;
        int excused = 0;

        StudentAccumulator(String userId, String username) {
            this.userId = userId;
            this.username = username;
        }
    }
}
