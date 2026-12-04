package com.gurukul.attendance;

import com.gurukul.dto.AttendanceMode;
import com.gurukul.dto.AttendanceStatus;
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

@Document(collection = "attendance_records")
@CompoundIndex(name = "idx_att_company_course_date_user", def = "{'companyId': 1, 'courseId': 1, 'sessionDate': 1, 'studentUserId': 1}", unique = true)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
class AttendanceRecord {

    @Id
    private String recordId;

    @Indexed
    private Long companyId;

    @Indexed
    private String courseId;

    private String courseTitle;

    @Indexed
    private LocalDate sessionDate;

    @Builder.Default
    private AttendanceMode mode = AttendanceMode.ONLINE;

    private String studentUserId;

    private String studentUsername;

    @Builder.Default
    private AttendanceStatus status = AttendanceStatus.PRESENT;

    private String markedBy;

    private String remarks;

    @Builder.Default
    private Instant createdAt = Instant.now();

    @Builder.Default
    private Instant updatedAt = Instant.now();
}
