package com.gurukul.notes;

import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

interface NoteRepository extends MongoRepository<Note, String> {

    List<Note> findByUserIdAndCompanyIdOrderByUpdatedAtDesc(String userId, Long companyId);

    List<Note> findByUserIdAndCompanyIdAndCourseIdOrderByUpdatedAtDesc(String userId, Long companyId, String courseId);

    Optional<Note> findByNoteIdAndUserIdAndCompanyId(String noteId, String userId, Long companyId);

    Optional<Note> findByUserIdAndCompanyIdAndFullPath(String userId, Long companyId, String fullPath);
}
