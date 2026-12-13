package com.gurukul.studio;

import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

interface VideoSessionRecordRepository extends MongoRepository<VideoSessionRecord, String> {

    Optional<VideoSessionRecord> findFirstByRoomNameAndStatusOrderByStartedAtDesc(String roomName, String status);

    List<VideoSessionRecord> findTop20ByCompanyIdOrderByStartedAtDesc(Long companyId);
}
