package com.gurukul.notes;

import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;

import java.util.List;
import java.util.Optional;

interface NoteRepository extends MongoRepository<Note, String> {

    @Query(value = "{'companyId': ?0, '$or': [{'userId': ?1}, {'visibility': 'PUBLIC'}]}", sort = "{'updatedAt': -1}")
    List<Note> findAccessibleNotes(Long companyId, String userId);

    @Query(value = "{'companyId': ?0, 'courseId': ?1, '$or': [{'userId': ?2}, {'visibility': 'PUBLIC'}]}", sort = "{'updatedAt': -1}")
    List<Note> findAccessibleCourseNotes(Long companyId, String courseId, String userId);

    List<Note> findByUserIdAndCompanyIdOrderByUpdatedAtDesc(String userId, Long companyId);

    Optional<Note> findByNoteIdAndCompanyId(String noteId, Long companyId);

    Optional<Note> findByNoteIdAndUserIdAndCompanyId(String noteId, String userId, Long companyId);

    Optional<Note> findByUserIdAndCompanyIdAndFullPath(String userId, Long companyId, String fullPath);
}
