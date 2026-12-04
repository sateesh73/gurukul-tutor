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
import java.time.LocalDate;

@Document(collection = "doubt_slots")
@CompoundIndex(name = "idx_slot_company_date", def = "{'companyId': 1, 'slotDate': 1, 'status': 1}")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
class DoubtSlot {

    @Id
    private String slotId;

    @Indexed
    private Long companyId;

    private String teacherUserId;

    private String teacherUsername;

    private String courseId;

    private String courseTitle;

    private LocalDate slotDate;

    private String startTime;

    private String endTime;

    private String topic;

    @Builder.Default
    private String status = "AVAILABLE";

    private String bookedByUserId;

    private String bookedByUsername;

    private String meetingRoom;

    @Builder.Default
    private Instant createdAt = Instant.now();
}
