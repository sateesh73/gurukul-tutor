package com.gurukul.web;

import com.gurukul.client.SubscriptionClient;
import com.gurukul.course.CourseService;
import com.gurukul.course.LessonStorageService;
import com.gurukul.course.MediaUrlSigner;
import com.gurukul.dto.CourseDto;
import com.gurukul.dto.CourseModuleDto;
import com.gurukul.dto.LessonDto;
import com.gurukul.exception.ResourceNotFoundException;
import com.gurukul.security.UserContext;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.AbstractResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpRange;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.MediaTypeFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Objects;

/**
 * Serves uploaded lesson video files with HMAC-SHA256 signed URLs or authenticated JWT access,
 * supporting HTTP byte-range streaming for HTML5 video players.
 */
@RestController
@RequestMapping("/media")
@RequiredArgsConstructor
public class MediaController {

    private static final long MAX_CHUNK_SIZE = 1024L * 1024L;

    private final LessonStorageService lessonStorageService;
    private final MediaUrlSigner mediaUrlSigner;
    private final CourseService courseService;
    private final SubscriptionClient subscriptionClient;

    @GetMapping("/{companyId}/{courseId}/{lessonId}/{fileName:.+}")
    public ResponseEntity<Resource> streamVideo(
            Authentication authentication,
            @PathVariable Long companyId,
            @PathVariable String courseId,
            @PathVariable String lessonId,
            @PathVariable String fileName,
            @RequestParam(value = "expires", required = false) Long expires,
            @RequestParam(value = "sig", required = false) String sig,
            @RequestHeader HttpHeaders headers) throws IOException {

        String mediaPath = "/media/" + companyId + "/" + courseId + "/" + lessonId + "/" + fileName;
        if (expires != null || StringUtils.hasText(sig)) {
            if (expires == null || !mediaUrlSigner.verify(mediaPath, expires, sig)) {
                throw new AccessDeniedException("Access denied: invalid or expired media signature.");
            }
        } else if (authentication != null && authentication.isAuthenticated()
                && !(authentication instanceof AnonymousAuthenticationToken)) {
            Long callerCompanyId = UserContext.requireCompanyId(authentication);
            if (!Objects.equals(callerCompanyId, companyId)) {
                throw new AccessDeniedException("Access denied: cross-company media access is forbidden.");
            }
            boolean isStaff = UserContext.hasStaffRole(authentication);
            CourseDto course = courseService.findById(companyId, courseId, isStaff);
            LessonDto lesson = findLesson(course, lessonId);
            if (!isStaff && !lesson.preview()) {
                subscriptionClient.requireStudentCourseAccess(courseId, course.subscriptionPackage());
            }
        } else {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        Resource video = lessonStorageService.loadVideo(companyId, courseId, lessonId, fileName);
        long contentLength = video.contentLength();
        MediaType mediaType = MediaTypeFactory.getMediaType(video)
                .orElse(MediaType.APPLICATION_OCTET_STREAM);

        if (headers.getRange().isEmpty()) {
            return ResponseEntity.ok()
                    .contentType(mediaType)
                    .contentLength(contentLength)
                    .header(HttpHeaders.ACCEPT_RANGES, "bytes")
                    .header(HttpHeaders.CACHE_CONTROL, "private, max-age=300")
                    .body(video);
        }

        HttpRange range = headers.getRange().getFirst();
        long start = range.getRangeStart(contentLength);
        long requestedEnd = range.getRangeEnd(contentLength);
        if (start >= contentLength || start > requestedEnd) {
            return ResponseEntity.status(HttpStatus.REQUESTED_RANGE_NOT_SATISFIABLE)
                    .header(HttpHeaders.CONTENT_RANGE, "bytes */" + contentLength)
                    .build();
        }
        long rangeLength = Math.min(MAX_CHUNK_SIZE, requestedEnd - start + 1);
        long end = start + rangeLength - 1;

        Resource rangeResource = new BoundedRangeResource(video, start, rangeLength);
        return ResponseEntity.status(HttpStatus.PARTIAL_CONTENT)
                .contentType(mediaType)
                .contentLength(rangeLength)
                .header(HttpHeaders.ACCEPT_RANGES, "bytes")
                .header(HttpHeaders.CONTENT_RANGE, "bytes " + start + "-" + end + "/" + contentLength)
                .header(HttpHeaders.CACHE_CONTROL, "private, max-age=300")
                .body(rangeResource);
    }

    private LessonDto findLesson(CourseDto course, String lessonId) {
        if (course.modules() != null) {
            for (CourseModuleDto module : course.modules()) {
                if (module.lessons() != null) {
                    for (LessonDto lesson : module.lessons()) {
                        if (lesson.lessonId().equals(lessonId)) {
                            return lesson;
                        }
                    }
                }
            }
        }
        throw new ResourceNotFoundException("Lesson not found in course: " + lessonId);
    }

    private static final class BoundedRangeResource extends AbstractResource {
        private final Resource delegate;
        private final long offset;
        private final long length;

        private BoundedRangeResource(Resource delegate, long offset, long length) {
            this.delegate = delegate;
            this.offset = offset;
            this.length = length;
        }

        @Override
        public String getDescription() {
            return "Bounded range [" + offset + ".." + (offset + length - 1) + "] of " + delegate.getDescription();
        }

        @Override
        public String getFilename() {
            return delegate.getFilename();
        }

        @Override
        public long contentLength() {
            return length;
        }

        @Override
        public InputStream getInputStream() throws IOException {
            InputStream is = delegate.getInputStream();
            long skipped = 0;
            while (skipped < offset) {
                long s = is.skip(offset - skipped);
                if (s <= 0) {
                    if (is.read() == -1) {
                        break;
                    }
                    s = 1;
                }
                skipped += s;
            }
            return new FilterInputStream(is) {
                private long remaining = length;

                @Override
                public int read() throws IOException {
                    if (remaining <= 0) {
                        return -1;
                    }
                    int b = super.read();
                    if (b != -1) {
                        remaining--;
                    }
                    return b;
                }

                @Override
                public int read(byte[] b, int off, int len) throws IOException {
                    if (remaining <= 0) {
                        return -1;
                    }
                    int toRead = (int) Math.min(len, remaining);
                    int count = super.read(b, off, toRead);
                    if (count > 0) {
                        remaining -= count;
                    }
                    return count;
                }
            };
        }
    }
}
