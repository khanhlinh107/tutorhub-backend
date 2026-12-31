package com.tutorhub.file;

import static org.assertj.core.api.Assertions.assertThat;

import com.tutorhub.common.security.CurrentUser;
import com.tutorhub.file.service.FileService;
import com.tutorhub.organization.entity.Role;
import com.tutorhub.support.LearningTestSupport;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.support.TransactionTemplate;

/** The default of a server with its own disk: files outside the database that follow its transactions. */
class DiskFileStorageTests extends LearningTestSupport {

    @TempDir
    static Path directory;

    @Autowired
    private FileService files;
    @Autowired
    private TransactionTemplate transaction;

    @DynamicPropertySource
    static void useDisk(DynamicPropertyRegistry registry) {
        registry.add("app.files.store", () -> "disk");
        registry.add("app.files.dir", () -> directory.resolve("tep").toString());
    }

    @Test
    void filesOnDiskFollowTheTransaction() {
        Account owner = owner("Lưu trên ổ đĩa");
        UUID classId = createClass(owner, "Toán 9A", 10);
        UUID file = file(owner, "../../ngoai-thu-muc.pdf");
        assertThat(stored()).hasSize(1).allMatch(name -> name.matches("[0-9a-f-]{36}"));
        assertThat(download(owner, file).getContentAsByteArray()).isEqualTo(PDF);
        assertThat(count("file_contents", "1 = 1")).isZero();

        UUID material = uuid(expect(201, post("/api/classes/" + classId + "/materials", owner.token(),
                Map.of("title", "Tài liệu", "fileId", file))).body().path("id"));
        transaction.executeWithoutResult(tx -> {
            files.deleteOf(owner.orgId(), material);
            assertThat(stored()).hasSize(1);
            tx.setRollbackOnly();
        });
        assertThat(download(owner, file).getContentAsByteArray()).isEqualTo(PDF);
        expect(204, delete("/api/materials/" + material, owner));
        assertThat(stored()).isEmpty();

        UUID userId = jdbc.queryForObject("SELECT id FROM users WHERE email = ?", UUID.class, owner.email());
        transaction.executeWithoutResult(tx -> {
            files.upload(new CurrentUser(userId, owner.orgId(), owner.membershipId(), Role.OWNER), "a.pdf", PDF);
            assertThat(stored()).hasSize(1);
            tx.setRollbackOnly();
        });
        assertThat(stored()).isEmpty();
    }

    private static List<String> stored() {
        try (Stream<Path> found = Files.list(directory.resolve("tep"))) {
            return found.map(path -> path.getFileName().toString()).toList();
        } catch (IOException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
