package com.gurukul.studio;

import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Optional;

public interface WhiteboardStateRepository extends MongoRepository<WhiteboardState, String> {
    Optional<WhiteboardState> findByBoardName(String boardName);
}
