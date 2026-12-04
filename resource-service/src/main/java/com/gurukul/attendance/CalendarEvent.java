package com.gurukul.attendance;

import com.gurukul.dto.AttendanceMode;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.time.LocalDate;

@Document(collection = "calendar_events")
@CompoundIndex(name = "idx_cal_company_user_date", def = "{'companyId': 1, 'userId': 1, 'eventDate': 1}")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
class CalendarEvent {

    @Id
    private String eventId;

    @Indexed
    private Long companyId;

    @Indexed
    private String userId;

    private String username;

    private String title;

    private String description;

    @Indexed
    private LocalDate eventDate;

    private String startTime;

    private String endTime;

    @Builder.Default
    private String eventType = "CLASS";

    private AttendanceMode mode;

    private String courseId;

    private String courseTitle;

    private String linkedNoteId;

    private String linkedNotePath;

    @Builder.Default
    private Instant createdAt = Instant.now();

    @Builder.Default
    private Instant updatedAt = Instant.now();
}
