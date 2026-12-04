package com.gurukul.chat;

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

@Document(collection = "chat_messages")
@CompoundIndex(name = "idx_chat_msg_room_time", def = "{'companyId': 1, 'roomId': 1, 'createdAt': 1}")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
class ChatMessage {

    @Id
    private String messageId;

    @Indexed
    private String roomId;

    @Indexed
    private Long companyId;

    @Indexed
    private String senderUserId;

    private String senderUsername;

    private String senderRole;

    private String content;

    private String courseId;

    @Builder.Default
    private Instant createdAt = Instant.now();
}
