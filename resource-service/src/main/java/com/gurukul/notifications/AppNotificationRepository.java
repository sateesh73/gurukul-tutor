package com.gurukul.notifications;

import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;

import java.util.List;
import java.util.Optional;

interface AppNotificationRepository extends MongoRepository<AppNotification, String> {

    @Query(value = "{'companyId': ?0, '$or': [{'recipientUserId': ?1}, {'recipientUsername': ?2}]}",
            sort = "{'createdAt': -1}")
    List<AppNotification> findForRecipient(Long companyId, String recipientUserId, String recipientUsername);

    Optional<AppNotification> findByNotificationIdAndCompanyId(String notificationId, Long companyId);
}
