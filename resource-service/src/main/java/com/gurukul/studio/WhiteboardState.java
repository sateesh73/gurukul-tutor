package com.gurukul.studio;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

/**
 * Persisted collaborative whiteboard state (vector elements JSON) per room.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "whiteboard_states")
public class WhiteboardState {

    @Id
    private String id;

    @Indexed(unique = true)
    private String boardName;

    private Long companyId;
    private String elementsJson;
    private String updatedBy;
    private Instant updatedAt;
}
