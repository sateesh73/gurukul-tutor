package com.gurukul.notes;

import com.gurukul.dto.NoteVisibility;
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

@Document(collection = "notes")
@CompoundIndex(name = "idx_note_user_company_path", def = "{'userId': 1, 'companyId': 1, 'fullPath': 1}", unique = true)
@CompoundIndex(name = "idx_note_user_company_course", def = "{'userId': 1, 'companyId': 1, 'courseId': 1}")
@CompoundIndex(name = "idx_note_company_vis_course", def = "{'companyId': 1, 'visibility': 1, 'courseId': 1}")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
class Note {

    @Id
    private String noteId;

    @Indexed
    private Long companyId;

    @Indexed
    private String userId;

    private String username;

    /**
     * Full hierarchical path, e.g. "online/java/springboot.md".
     */
    private String fullPath;

    /**
     * Folder prefix without trailing slash, e.g. "online/java" or "" for root.
     */
    private String folderPath;

    /**
     * Note file name, e.g. "springboot.md".
     */
    private String fileName;

    @Builder.Default
    private String content = "";

    private String courseId;

    private String courseTitle;

    @Builder.Default
    private NoteVisibility visibility = NoteVisibility.PERSONAL;

    @Builder.Default
    private Instant createdAt = Instant.now();

    @Builder.Default
    private Instant updatedAt = Instant.now();
}
