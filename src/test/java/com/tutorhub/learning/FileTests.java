package com.tutorhub.learning;

import static org.assertj.core.api.Assertions.assertThat;

import com.tutorhub.support.LearningTestSupport;
import java.io.ByteArrayOutputStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/** Uploading and downloading files (FR15-FR17). Who may open files of a class is checked with each kind of owner. */
public class FileTests extends LearningTestSupport {

    @Test
    void acceptsOnlyPdfWordAndPicturesByTheirContent() throws Exception {
        Account owner = owner("Tệp hợp lệ");
        assertThat(type(owner, "de-bai.pdf", PDF)).isEqualTo("PDF");
        assertThat(type(owner, "hinh.png", PNG)).isEqualTo("PNG");
        assertThat(type(owner, "bai.docx", docx())).isEqualTo("DOCX");
        assertThat(type(owner, "a.jpg", new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 1})).isEqualTo("JPEG");
        assertThat(type(owner, "a.webp", "RIFF1234WEBPVP8 ".getBytes(StandardCharsets.US_ASCII))).isEqualTo("WEBP");

        ByteArrayOutputStream excel = new ByteArrayOutputStream();
        try (XSSFWorkbook workbook = new XSSFWorkbook()) {
            workbook.createSheet("Điểm");
            workbook.write(excel);
        }
        for (byte[] content : new byte[][] {excel.toByteArray(), "<script>alert(1)</script>".getBytes(),
                "MZ program".getBytes(), new byte[0]}) {
            expectCode(400, "FILE_TYPE_NOT_ALLOWED", uploadFile(owner, "de-bai.pdf", content));
        }
        expectCode(413, "FILE_TOO_LARGE", uploadFile(owner, "lon.pdf", largePdf(1)));
        expect(201, uploadFile(owner, "vua-du.pdf", largePdf(0)));
    }

    @Test
    void namesStayReadableAndAlwaysFitTheContent() {
        Account owner = owner("Tên tệp");
        assertThat(name(owner, "C:\\bai tap\\Đề số 1.PDF")).isEqualTo("Đề số 1.PDF");
        assertThat(name(owner, "../../etc/passwd")).isEqualTo("passwd.pdf");
        assertThat(name(owner, "virus.exe")).isEqualTo("virus.exe.pdf");
        assertThat(name(owner, Normalizer.normalize("Đề ôn tập.pdf", Normalizer.Form.NFD))).isEqualTo("Đề ôn tập.pdf");
        assertThat(name(owner, "\u0000")).isEqualTo("tep.pdf");
        assertThat(name(owner, "a".repeat(300) + ".pdf")).hasSize(180).endsWith("a.pdf");

        MockHttpServletResponse response = download(owner, file(owner, "Đề \"ôn\" tập.pdf"));
        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(response.getContentAsByteArray()).isEqualTo(PDF);
        assertThat(response.getContentType()).isEqualTo("application/pdf");
        assertThat(response.getHeader("X-Content-Type-Options")).isEqualTo("nosniff");
        assertThat(response.getHeader("Cache-Control")).contains("no-store");
        assertThat(response.getHeader("Content-Disposition")).startsWith("attachment;");
        assertThat(URLDecoder.decode(response.getHeader("Content-Disposition"), StandardCharsets.UTF_8))
                .contains("Đề \"ôn\" tập.pdf");
    }

    @Test
    void anUploadedFileBelongsToItsUploaderUntilItIsUsed() {
        Account owner = centerOwner("Tệp chờ dùng", superAdmin());
        Account teacher = teacherOf(owner);
        UUID classId = createClass(owner, "Toán 9", 10);
        Learner student = learner(owner, classId, "Nguyễn Minh An");
        UUID file = file(teacher, "de-bai.pdf");

        assertThat(downloadStatus(teacher, file)).isEqualTo(200);
        assertThat(downloadStatus(owner, file)).isEqualTo(404);
        assertThat(downloadStatus(student.account(), file)).isEqualTo(404);
        assertThat(downloadStatus(owner("Đơn vị khác"), file)).isEqualTo(404);
        assertThat(download(teacher, UUID.randomUUID()).getStatus()).isEqualTo(404);
        // Nobody can hand out a file that somebody else uploaded, or use a file twice
        expectCode(400, "FILE_NOT_USABLE", assign(owner, classId, "DRAFT", homework("Bài 1", inDays(3), true, file)));
        UUID own = file(owner, "de-bai.pdf");
        expect(201, assign(owner, classId, "DRAFT", homework("Bài 1", inDays(3), true, own)));
        expectCode(400, "FILE_NOT_USABLE", assign(owner, classId, "DRAFT", homework("Bài 2", inDays(3), true, own)));

        expect(401, get("/api/files/" + file + "/download", null));
        expect(403, uploadFile(parentOf(owner, student.id()), "a.pdf", PDF));
        expect(403, uploadFile(superAdmin(), "a.pdf", PDF));
    }

    @Test
    void filesThatWereNeverUsedDisappear() {
        Account owner = owner("Dọn tệp thừa");
        UUID old = file(owner, "hom-kia.pdf");
        jdbc.update("UPDATE files SET created_at = ? WHERE id = ?", OffsetDateTime.now().minusHours(25), old);
        UUID recent = file(owner, "vua-roi.pdf");
        assertThat(downloadStatus(owner, old)).isEqualTo(404);
        assertThat(downloadStatus(owner, recent)).isEqualTo(200);

        for (int i = 0; i < 20; i++) {
            file(owner, "trang-" + i + ".png");
        }
        assertThat(downloadStatus(owner, recent)).isEqualTo(404);
        assertThat(count("files", "org_id = ?", owner.orgId())).isEqualTo(20);
        assertThat(count("file_contents", "storage_key IN (SELECT storage_key FROM files WHERE org_id = ?)",
                owner.orgId())).isEqualTo(20);
    }

    @Test
    void uploadsAreLimitedPerPerson() {
        Account owner = owner("Giới hạn tải lên");
        for (int i = 0; i < 100; i++) {
            expect(400, uploadFile(owner, "a.txt", new byte[] {1}));
        }
        expectCode(429, "TOO_MANY_REQUESTS", uploadFile(owner, "a.pdf", PDF));
        expect(201, uploadFile(owner("Người khác"), "a.pdf", PDF));
    }

    private String type(Account user, String name, byte[] content) {
        JsonNode file = expect(201, uploadFile(user, name, content)).body();
        assertThat(file.path("name").asString()).isEqualTo(name);
        assertThat(file.path("size").asInt()).isEqualTo(content.length);
        return file.path("type").asString();
    }

    private String name(Account user, String name) {
        return expect(201, uploadFile(user, name, PDF)).body().path("name").asString();
    }

    private static byte[] largePdf(int tooMany) {
        byte[] content = new byte[10 * 1024 * 1024 + tooMany];
        System.arraycopy(PDF, 0, content, 0, PDF.length);
        return content;
    }
}
