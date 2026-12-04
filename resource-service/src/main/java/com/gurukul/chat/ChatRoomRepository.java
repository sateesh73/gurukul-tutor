package com.gurukul.chat;

import com.gurukul.dto.ChatRoomType;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

interface ChatRoomRepository extends MongoRepository<ChatRoom, String> {

    List<ChatRoom> findByCompanyIdOrderByUpdatedAtDesc(Long companyId);

    Optional<ChatRoom> findByCompanyIdAndCourseIdAndRoomType(Long companyId, String courseId, ChatRoomType roomType);

    Optional<ChatRoom> findByRoomIdAndCompanyId(String roomId, Long companyId);
}
