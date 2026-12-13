package com.gurukul.studio;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Set;

@Document(collection = "video_sessions")
@CompoundIndex(name = "idx_video_company_status", def = "{'companyId': 1, 'status': 1, 'startedAt': -1}")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
class VideoSessionRecord {

    @Id
    private String sessionId;

    private Long companyId;

    private String roomName;

    private String hostUsername;

    @Builder.Default
    private Set<String> participantUsernames = new LinkedHashSet<>();

    @Builder.Default
    private String status = "ACTIVE";

    private Instant startedAt;

    private Instant endedAt;

    private String recordingAttachedCourseId;

    private String recordingLessonId;

    private String recordingTitle;

    private Instant recordedAt;
}
