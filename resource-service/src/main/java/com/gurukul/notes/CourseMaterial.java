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

@Document(collection = "course_materials")
@CompoundIndex(name = "idx_material_company_course", def = "{'companyId': 1, 'courseId': 1}")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
class CourseMaterial {

    @Id
    private String materialId;

    @Indexed
    private Long companyId;

    @Indexed
    private String courseId;

    private String courseTitle;

    private String title;

    private String description;

    private String fileName;

    private String contentType;

    private long fileSize;

    private String storagePath;

    private String extractedText;

    private String uploadedByUserId;

    private String uploadedByUsername;

    @Builder.Default
    private Instant createdAt = Instant.now();

    @Builder.Default
    private Instant updatedAt = Instant.now();
}
