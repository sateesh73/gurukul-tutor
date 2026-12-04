package com.gurukul.attendance;

import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

interface CalendarEventRepository extends MongoRepository<CalendarEvent, String> {

    List<CalendarEvent> findByCompanyIdAndUserIdOrderByEventDateAscStartTimeAsc(Long companyId, String userId);

    @Query(value = "{'companyId': ?0, 'userId': ?1, 'eventDate': {'$gte': ?2, '$lte': ?3}}", sort = "{'eventDate': 1, 'startTime': 1}")
    List<CalendarEvent> findByCompanyIdAndUserIdAndEventDateBetweenOrderByEventDateAscStartTimeAsc(
            Long companyId, String userId, LocalDate from, LocalDate to);

    Optional<CalendarEvent> findByEventIdAndCompanyIdAndUserId(String eventId, Long companyId, String userId);
}
