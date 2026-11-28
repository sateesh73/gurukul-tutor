package com.gurukul.subscription;

import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Optional;

/**
 * MongoDB repository for Subscription documents.
 * Package-protected within the subscription feature package.
 */
interface SubscriptionRepository extends MongoRepository<Subscription, String> {

    Optional<Subscription> findByUserId(String userId);
}
