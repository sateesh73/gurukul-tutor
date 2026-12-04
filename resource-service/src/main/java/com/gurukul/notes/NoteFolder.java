package com.gurukul.notes;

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

@Document(collection = "note_folders")
@CompoundIndex(name = "idx_folder_user_company_path", def = "{'userId': 1, 'companyId': 1, 'folderPath': 1}", unique = true)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
class NoteFolder {

    @Id
    private String folderId;

    @Indexed
    private Long companyId;

    @Indexed
    private String userId;

    private String folderPath;

    private String courseId;

    private String courseTitle;

    @Builder.Default
    private Instant createdAt = Instant.now();

    @Builder.Default
    private Instant updatedAt = Instant.now();
}
