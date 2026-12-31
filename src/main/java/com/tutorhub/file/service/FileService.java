package com.tutorhub.file.service;

import com.tutorhub.common.exception.ApiException;
import com.tutorhub.common.exception.NotFoundException;
import com.tutorhub.common.security.CurrentUser;
import com.tutorhub.common.security.RateLimiter;
import com.tutorhub.file.dto.FileResponse;
import com.tutorhub.file.entity.FileOwner;
import com.tutorhub.file.entity.FileType;
import com.tutorhub.file.entity.StoredFile;
import com.tutorhub.file.repository.StoredFileRepository;
import java.text.Normalizer;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Files are uploaded on their own first, so each one shows its progress and can be tried again. A form then sends the
 * ids of the files it uses. Who may open a file is decided by what it belongs to, see FileAccess.
 */
@Service
@Transactional(readOnly = true)
public class FileService {

    /** Also the multipart limit in application.yml. */
    public static final int MAX_BYTES = 10 * 1024 * 1024;
    /** Files of one assignment or submission. */
    public static final int MAX_FILES = 10;

    private static final int UPLOADS_PER_HOUR = 100;
    private static final int MAX_WAITING = 2 * MAX_FILES;
    private static final Duration WAITING_TIME = Duration.ofDays(1);
    private static final int MAX_NAME = 180;

    private final StoredFileRepository files;
    private final FileStorage storage;
    private final RateLimiter limiter;

    public FileService(StoredFileRepository files, FileStorage storage, RateLimiter limiter) {
        this.files = files;
        this.storage = storage;
        this.limiter = limiter;
    }

    @Transactional
    public FileResponse upload(CurrentUser user, String name, byte[] content) {
        limiter.acquire("file-upload:" + user.userId(), UPLOADS_PER_HOUR, Duration.ofHours(1));
        if (content.length > MAX_BYTES) {
            throw new ApiException(HttpStatus.CONTENT_TOO_LARGE, "FILE_TOO_LARGE", "The file is too large");
        }
        FileType type = FileType.of(content).orElseThrow(() -> ApiException.badRequest("FILE_TYPE_NOT_ALLOWED",
                "Only PDF, Word and JPG, PNG or WebP pictures are accepted"));
        discardUnused(user);
        StoredFile file = files.save(new StoredFile(user.orgId(), user.userId(), type.named(clean(name)), type,
                content.length));
        storage.write(file.getStorageKey(), content);
        return FileResponse.of(file);
    }

    /** Forms that were never sent leave files behind. The next upload of the same person removes them. */
    private void discardUnused(CurrentUser user) {
        Instant oldest = Instant.now().minus(WAITING_TIME);
        List<StoredFile> waiting = files.findWaiting(user.orgId(), user.userId());
        for (int i = 0; i < waiting.size(); i++) {
            if (i >= MAX_WAITING - 1 || waiting.get(i).getCreatedAt().isBefore(oldest)) {
                delete(waiting.get(i));
            }
        }
    }

    /** Keeps the name people know, without directories, control characters or split accents. */
    private static String clean(String name) {
        String cleaned = name == null ? "" : Normalizer.normalize(name, Normalizer.Form.NFC)
                .replaceAll(".*[/\\\\]", "").replaceAll("\\p{Cntrl}", "").strip();
        if (cleaned.isEmpty()) {
            return "tep";
        }
        int extra = cleaned.length() - MAX_NAME;
        int dot = cleaned.lastIndexOf('.');
        // Shortens the part before the extension
        return extra <= 0 ? cleaned : dot > extra ? cleaned.substring(0, dot - extra) + cleaned.substring(dot)
                : cleaned.substring(0, MAX_NAME);
    }

    /**
     * Makes {@code fileIds} the complete list of files of the owner and deletes those that are no longer in it. New
     * files must have been uploaded by the caller and not be used elsewhere.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void replace(CurrentUser user, FileOwner owner, UUID ownerId, Collection<UUID> fileIds) {
        List<StoredFile> current = files.findOf(user.orgId(), List.of(ownerId));
        Map<UUID, StoredFile> usable = Stream.concat(current.stream(),
                        files.findWaiting(user.orgId(), user.userId()).stream())
                .collect(Collectors.toMap(StoredFile::getId, Function.identity()));
        if (!usable.keySet().containsAll(fileIds)) {
            throw ApiException.badRequest("FILE_NOT_USABLE", "A file is missing or already used; upload it again");
        }
        fileIds.forEach(id -> usable.get(id).attachTo(owner, ownerId));
        current.stream().filter(file -> !fileIds.contains(file.getId())).forEach(this::delete);
    }

    /** Call before deleting the owner itself. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void deleteOf(UUID orgId, UUID ownerId) {
        files.findOf(orgId, List.of(ownerId)).forEach(this::delete);
        files.flush();
    }

    private void delete(StoredFile file) {
        files.delete(file);
        storage.delete(file.getStorageKey());
    }

    public List<FileResponse> of(UUID orgId, UUID ownerId) {
        return ofEach(orgId, List.of(ownerId)).getOrDefault(ownerId, List.of());
    }

    /** Files by owner id; owners without files are missing. */
    public Map<UUID, List<FileResponse>> ofEach(UUID orgId, Collection<UUID> ownerIds) {
        return ownerIds.isEmpty() ? Map.of() : files.findOf(orgId, ownerIds).stream()
                .collect(Collectors.groupingBy(StoredFile::getOwnerId,
                        Collectors.mapping(FileResponse::of, Collectors.toList())));
    }

    public StoredFile require(UUID orgId, UUID id) {
        return files.findByIdAndOrgId(id, orgId).orElseThrow(FileService::notFound);
    }

    public byte[] read(StoredFile file) {
        return storage.read(file.getStorageKey());
    }

    public static NotFoundException notFound() {
        return new NotFoundException("File not found");
    }
}
