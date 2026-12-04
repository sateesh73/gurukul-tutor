package com.gurukul.chat;

import com.gurukul.dto.ChatRoomType;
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
import java.util.HashSet;
import java.util.Set;

@Document(collection = "chat_rooms")
@CompoundIndex(name = "idx_chat_room_company_course", def = "{'companyId': 1, 'courseId': 1, 'roomType': 1}")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
class ChatRoom {

    @Id
    private String roomId;

    @Indexed
    private Long companyId;

    private String name;

    @Builder.Default
    private ChatRoomType roomType = ChatRoomType.STUDY_GROUP;

    @Indexed
    private String courseId;

    private String courseTitle;

    private String createdByUserId;

    private String createdByUsername;

    @Builder.Default
    private Set<String> memberUserIds = new HashSet<>();

    @Builder.Default
    private Set<String> memberUsernames = new HashSet<>();

    private String rocketChatRoomId;

    private String rocketChatRoomName;

    @Builder.Default
    private Instant createdAt = Instant.now();

    @Builder.Default
    private Instant updatedAt = Instant.now();
}
