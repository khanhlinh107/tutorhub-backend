package com.tutorhub.student;

import static org.assertj.core.api.Assertions.assertThat;

import com.tutorhub.support.ApiTestSupport;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;
import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import tools.jackson.databind.JsonNode;

/** IOC 941 acceptance (FR22): a wrong file is reported row by row and imports nothing. */
public class StudentImportTests extends ApiTestSupport {

    private static final String IMPORT = "/api/students/import";
    private static final Object[] HEADER = {"Họ và tên học sinh", "Mã học sinh", "Ngày sinh", "Họ và tên phụ huynh",
            "Quan hệ", "Email phụ huynh", "Số điện thoại phụ huynh"};

    @Test
    void importsStudentsAndGuardiansTogether() throws Exception {
        Account owner = premium("Lớp nhập Excel");
        createStudent(owner, "Có sẵn"); // HS0001
        byte[] file = excel(
                row("Nguyễn Minh An", null, "25/03/2012", "Phạm Thị Lan", "Mẹ", "Lan@Example.com", null),
                row("Nguyễn Minh Ánh", null, LocalDate.of(2014, 2, 1), "Phạm Thị Lan", "mẹ", "lan@example.com", null),
                row(null, null, null, null, null, null, null),
                row("Trần Quốc Bảo", "hs0002", null, "Trần Văn Bình", "Bố", null, 912345678),
                row("Trần Quốc Cường", 77, null, "Trần Văn Bình", null, null, "0912 345 678"),
                row("Lê Thu Hà", null, null, null, null, null, null));

        JsonNode preview = expect(200, upload(IMPORT + "?preview=true", owner.token(), file)).body();
        assertThat(preview.path("errors")).isEmpty();
        assertThat(preview.path("imported").asBoolean()).isFalse();
        assertThat(preview.path("students").asInt()).isEqualTo(5);
        assertThat(preview.path("newGuardians").asInt()).isEqualTo(2);
        assertThat(total(owner, "students")).isEqualTo(1);
        assertThat(total(owner, "guardians")).isZero();

        assertThat(expect(200, upload(IMPORT, owner.token(), file)).body().path("imported").asBoolean()).isTrue();
        assertThat(jdbc.queryForList("select code || ' ' || full_name from students where org_id = ? order by code",
                String.class, owner.orgId())).containsExactly("77 Trần Quốc Cường", "HS0001 Có sẵn",
                "HS0002 Trần Quốc Bảo", "HS0003 Nguyễn Minh An", "HS0004 Nguyễn Minh Ánh", "HS0005 Lê Thu Hà");
        assertThat(jdbc.queryForList("select cast(date_of_birth as varchar) from students where org_id = ? "
                + "and date_of_birth is not null order by code", String.class, owner.orgId()))
                .containsExactly("2012-03-25", "2014-02-01");
        JsonNode guardians = get("/api/guardians", owner.token()).body().path("items");
        assertThat(guardians).hasSize(2);
        assertThat(guardians.get(0).path("email").asString()).isEqualTo("lan@example.com");
        assertThat(guardians.get(0).path("students")).hasSize(2);
        assertThat(guardians.get(1).path("phone").asString()).isEqualTo("0912345678");
        assertThat(guardians.get(1).path("students")).hasSize(2);
        assertThat(get("/api/students?q=nguyen minh", owner.token()).body().path("total").asInt()).isEqualTo(2);

        // Uploading the same file again creates nobody twice.
        JsonNode again = expect(200, upload(IMPORT, owner.token(), file)).body();
        assertThat(again.path("imported").asBoolean()).isFalse();
        assertThat(errors(again)).containsExactly("2 Họ và tên học sinh STUDENT_EXISTS HS0003",
                "3 Họ và tên học sinh STUDENT_EXISTS HS0004", "5 Mã học sinh CODE_TAKEN Trần Quốc Bảo",
                "6 Mã học sinh CODE_TAKEN Trần Quốc Cường", "7 Họ và tên học sinh STUDENT_EXISTS HS0005");
        assertThat(total(owner, "students")).isEqualTo(6);
    }

    @Test
    void theSameFileSentSeveralTimesAtOnceIsImportedOnce() throws Exception {
        Account owner = premium("Lớp nhập cùng lúc");
        byte[] file = excel(row("Nguyễn Minh An", null, null, "Phạm Thị Lan", "Mẹ", "lan@example.com", null),
                row("Trần Quốc Bảo", null, null, null, null, null, null));

        List<Result> results = together(4, i -> upload(IMPORT, owner.token(), file));
        assertThat(results).extracting(Result::status).containsOnly(200);
        assertThat(results).filteredOn(r -> r.body().path("imported").asBoolean()).hasSize(1);
        assertThat(total(owner, "students")).isEqualTo(2);
        assertThat(total(owner, "guardians")).isEqualTo(1);
    }

    @Test
    void everyWrongRowIsReportedAndNothingIsImported() throws Exception {
        Account owner = premium("Lớp file lỗi");
        createStudent(owner, "Học sinh cũ");
        expect(201, post("/api/guardians", owner.token(),
                Map.of("fullName", "Phạm Thị Lan", "email", "lan@example.com")));
        UUID archived = uuid(expect(201, post("/api/guardians", owner.token(),
                Map.of("fullName", "Đã Lưu Trữ", "email", "cu@example.com"))).body().path("id"));
        expect(200, patch("/api/guardians/" + archived, owner.token(), Map.of("status", "ARCHIVED")));

        byte[] file = excel(
                row("Dòng đúng", "OK1", "01/09/2013", "Bố Đúng", "Bố", "bo@example.com", "0900000001"),
                row(null, "A1", null, null, null, null, null),
                row("Sai ngày", "A2", "31/02/2012", null, null, null, null),
                row("Ngày tương lai", "A3", "01/01/2999", null, null, null, null),
                row("Sai mã", "có dấu", null, null, null, null, null),
                row("Trùng mã", "ok1", null, null, null, null, null),
                row("Mã đã dùng", "HS0001", null, null, null, null, null),
                row("hoc sinh  cu", null, null, null, null, null, null),
                row("Hai Lần", null, null, null, null, null, null),
                row("Hai lần", null, null, null, null, null, null),
                row("Sai liên hệ", "A4", null, "Mẹ A", "Cô", "khong-phai-email", "abc"),
                row("Thiếu liên hệ", "A5", null, "Mẹ B", "Mẹ", null, null),
                row("Thiếu tên phụ huynh", "A6", null, null, null, "c@example.com", null),
                row("Nhầm phụ huynh", "A7", null, "Người Khác", null, "lan@example.com", null),
                row("Phụ huynh cũ", "A8", null, "Đã lưu trữ", null, "cu@example.com", null),
                row("x".repeat(121), "A9", null, null, null, null, null));
        JsonNode result = expect(200, upload(IMPORT, owner.token(), file)).body();

        assertThat(result.path("imported").asBoolean()).isFalse();
        assertThat(errors(result)).containsExactlyInAnyOrder(
                "3 Họ và tên học sinh REQUIRED null",
                "4 Ngày sinh INVALID_FORMAT 31/02/2012",
                "5 Ngày sinh DATE_NOT_PAST null",
                "6 Mã học sinh INVALID_FORMAT null",
                "7 Mã học sinh CODE_REPEATED 2",
                "8 Mã học sinh CODE_TAKEN Học sinh cũ",
                "9 Họ và tên học sinh STUDENT_EXISTS HS0001",
                "11 Họ và tên học sinh STUDENT_REPEATED 10",
                "12 Quan hệ INVALID_FORMAT Cô",
                "12 Email phụ huynh INVALID_FORMAT null",
                "12 Số điện thoại phụ huynh INVALID_FORMAT null",
                "13 Email phụ huynh GUARDIAN_CONTACT_REQUIRED null",
                "14 Họ và tên phụ huynh REQUIRED null",
                "15 Họ và tên phụ huynh GUARDIAN_NAME_MISMATCH Phạm Thị Lan",
                "16 Họ và tên phụ huynh GUARDIAN_ARCHIVED Đã Lưu Trữ",
                "17 Họ và tên học sinh TOO_LONG null");
        assertThat(result.path("errors").valueStream().map(e -> e.path("row").asInt()).toList()).isSorted();
        assertThat(total(owner, "students")).isEqualTo(1);
        assertThat(total(owner, "guardians")).isEqualTo(2);
    }

    @Test
    void theDownloadedTemplateCanBeFilledInAndUploaded() throws Exception {
        Account owner = premium("Lớp dùng mẫu");
        byte[] template = mvc.perform(MockMvcRequestBuilders.get(IMPORT + "/template")
                .header("Authorization", "Bearer " + owner.token())).andReturn().getResponse().getContentAsByteArray();
        expectCode(400, "IMPORT_EMPTY", upload(IMPORT, owner.token(), template));
        try (Workbook workbook = new XSSFWorkbook(new ByteArrayInputStream(template))) {
            fill(workbook, workbook.getSheetAt(0).createRow(1),
                    row("Từ Mẫu", null, "5/9/2013", "Mẹ Mẫu", "Mẹ", null, "0987654321"));
            assertThat(expect(200, upload(IMPORT, owner.token(), bytes(workbook))).body().path("imported").asBoolean())
                    .isTrue();
        }
    }

    @Test
    void unreadableFilesAreRefused() throws Exception {
        Account owner = premium("Lớp file hỏng");
        expectCode(400, "IMPORT_FILE_INVALID", upload(IMPORT, owner.token(), "không phải excel".getBytes()));
        expectCode(400, "IMPORT_FILE_INVALID", upload(IMPORT, owner.token(), new byte[0]));
        try (Workbook old = new HSSFWorkbook(); Workbook other = new XSSFWorkbook()) {
            old.createSheet().createRow(0).createCell(0).setCellValue("x");
            expectCode(400, "IMPORT_FILE_INVALID", upload(IMPORT, owner.token(), bytes(old)));
            other.createSheet().createRow(0).createCell(0).setCellValue("Họ và tên học sinh");
            expectCode(400, "IMPORT_COLUMNS_MISSING", upload(IMPORT, owner.token(), bytes(other)));
        }
        expectCode(413, "FILE_TOO_LARGE", upload(IMPORT, owner.token(), new byte[1024 * 1024 + 1]));
        expect(400, perform(MockMvcRequestBuilders.multipart(IMPORT), owner.token()));

        Object[][] many = IntStream.rangeClosed(1, 1001).mapToObj(i -> row("Học sinh " + i, null, null, null, null,
                null, null)).toArray(Object[][]::new);
        expectCode(400, "IMPORT_TOO_MANY_ROWS", upload(IMPORT, owner.token(), excel(many)));
        assertThat(total(owner, "students")).isZero();
    }

    @Test
    void excelNeedsAPaidPlanAndTheOwnerRole() throws Exception {
        byte[] file = excel(row("An", null, null, null, null, null, null));
        Account free = owner("Lớp miễn phí");
        expectCode(403, "PLAN_UPGRADE_REQUIRED", upload(IMPORT, free.token(), file));
        expectCode(403, "PLAN_UPGRADE_REQUIRED", get(IMPORT + "/template", free.token()));
        Account center = centerOwner("Trung tâm nhập", superAdmin());
        Account teacher = teacherOf(center);
        expect(403, upload(IMPORT, teacher.token(), file));
        expect(403, get(IMPORT + "/template", teacher.token()));
        expect(401, upload(IMPORT, null, file));
    }

    @Test
    void codesAndEmailsOfAnotherOrganizationDoNotMatter() throws Exception {
        Account a = premium("Nhập A");
        Account b = premium("Nhập B");
        byte[] file = excel(row("Trùng Tên", "X1", null, "Mẹ Chung", "Mẹ", "chung@example.com", null));
        assertThat(expect(200, upload(IMPORT, a.token(), file)).body().path("imported").asBoolean()).isTrue();
        assertThat(expect(200, upload(IMPORT, b.token(), file)).body().path("imported").asBoolean()).isTrue();
        assertThat(total(a, "students")).isEqualTo(1);
        assertThat(get("/api/guardians", b.token()).body().path("items").get(0).path("students")).hasSize(1);
    }

    private Account premium(String name) {
        Account owner = owner(name);
        activate(superAdmin(), owner, "PREMIUM");
        return owner;
    }

    private int total(Account owner, String list) {
        return get("/api/" + list, owner.token()).body().path("total").asInt();
    }

    private static List<String> errors(JsonNode result) {
        List<String> errors = new ArrayList<>();
        for (JsonNode e : result.path("errors")) {
            errors.add(e.path("row").asInt() + " " + e.path("column").asString() + " " + e.path("code").asString()
                    + " " + (e.path("detail").isNull() ? null : e.path("detail").asString()));
        }
        return errors;
    }

    private static Object[] row(Object... values) {
        return values;
    }

    private static byte[] excel(Object[]... rows) throws IOException {
        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet();
            fill(workbook, sheet.createRow(0), HEADER);
            for (int i = 0; i < rows.length; i++) {
                fill(workbook, sheet.createRow(i + 1), rows[i]);
            }
            return bytes(workbook);
        }
    }

    private static void fill(Workbook workbook, Row row, Object... values) {
        for (int i = 0; i < values.length; i++) {
            Cell cell = row.createCell(i);
            switch (values[i]) {
                case null -> { }
                case Integer number -> cell.setCellValue(number);
                case LocalDate date -> {
                    CellStyle style = workbook.createCellStyle();
                    style.setDataFormat(workbook.createDataFormat().getFormat("m/d/yy"));
                    cell.setCellStyle(style);
                    cell.setCellValue(date);
                }
                default -> cell.setCellValue(values[i].toString());
            }
        }
    }

    private static byte[] bytes(Workbook workbook) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        workbook.write(out);
        return out.toByteArray();
    }
}
