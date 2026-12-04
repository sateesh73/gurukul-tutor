package com.gurukul.notes;

import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

interface NoteFolderRepository extends MongoRepository<NoteFolder, String> {

    List<NoteFolder> findByUserIdAndCompanyIdOrderByFolderPathAsc(String userId, Long companyId);

    Optional<NoteFolder> findByUserIdAndCompanyIdAndFolderPath(String userId, Long companyId, String folderPath);
}
