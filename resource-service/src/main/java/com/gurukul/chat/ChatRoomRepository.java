package com.gurukul.chat;

import com.gurukul.dto.ChatRoomType;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;

import java.util.List;
import java.util.Optional;

interface ChatRoomRepository extends MongoRepository<ChatRoom, String> {

    @Query(value = "{'companyId': ?0, '$or': [{'roomType': 'COURSE_DISCUSSION'}, {'createdByUserId': ?1}, {'memberUserIds': ?1}, {'memberUsernames': ?2}]}",
            sort = "{'updatedAt': -1}")
    List<ChatRoom> findAccessibleRooms(Long companyId, String userId, String username);

    Optional<ChatRoom> findByCompanyIdAndCourseIdAndRoomType(Long companyId, String courseId, ChatRoomType roomType);

    Optional<ChatRoom> findByRoomIdAndCompanyId(String roomId, Long companyId);
}
