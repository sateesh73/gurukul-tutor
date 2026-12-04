package com.gurukul.chat;

import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

interface ChatMessageRepository extends MongoRepository<ChatMessage, String> {

    List<ChatMessage> findByRoomIdAndCompanyIdOrderByCreatedAtAsc(String roomId, Long companyId);
}
