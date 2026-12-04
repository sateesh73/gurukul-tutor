package com.gurukul.attendance;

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

@Document(collection = "attendance_rosters")
@CompoundIndex(name = "idx_roster_company_course_user", def = "{'companyId': 1, 'courseId': 1, 'studentUserId': 1}", unique = true)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
class CourseRosterMember {

    @Id
    private String rosterId;

    @Indexed
    private Long companyId;

    @Indexed
    private String courseId;

    private String courseTitle;

    private String studentUserId;

    private String studentUsername;

    @Builder.Default
    private String enrolledVia = "COURSE";

    @Builder.Default
    private Instant enrolledAt = Instant.now();
}
