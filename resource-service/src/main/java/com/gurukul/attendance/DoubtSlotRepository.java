package com.gurukul.attendance;

import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

interface DoubtSlotRepository extends MongoRepository<DoubtSlot, String> {

    List<DoubtSlot> findByCompanyIdOrderBySlotDateAscStartTimeAsc(Long companyId);

    Optional<DoubtSlot> findBySlotIdAndCompanyId(String slotId, Long companyId);
}
