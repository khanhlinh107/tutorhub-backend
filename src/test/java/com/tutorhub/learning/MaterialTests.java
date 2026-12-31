package com.tutorhub.learning;

import static org.assertj.core.api.Assertions.assertThat;

import com.tutorhub.support.LearningTestSupport;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/** The library of a class (FR17): only its members see and download the files. */
public class MaterialTests extends LearningTestSupport {

    @Test
    void onlyMembersOfTheClassSeeItsMaterials() {
        Account owner = centerOwner("Kho tài liệu", superAdmin());
        Account teacher = teacherOf(owner);
        UUID math = createClass(owner, "Toán 9A", 10);
        UUID literature = createClass(owner, "Văn 7", 10);
        expect(201, post("/api/classes/" + math + "/teachers", owner.token(), Map.of("teacherId", teacher.membershipId())));
        Learner member = learner(owner, math, "Nguyễn Minh An");
        Learner outsider = learner(owner, literature, "Lê Lớp Khác");
        Account parent = parentOf(owner, member.id());

        JsonNode added = expect(201, add(teacher, math, "Công thức hệ thức Vi-ét", "Tóm tắt một trang", "vi-et.pdf")).body();
        UUID file = uuid(added.at("/file/id"));
        assertThat(added.path("addedBy").asString()).isEqualTo("Trần Thị Giáo Viên");
        expect(201, add(owner, literature, "Tài liệu môn Văn", null, "van.pdf"));

        assertThat(titles("/api/materials", owner)).containsExactly("Tài liệu môn Văn", "Công thức hệ thức Vi-ét");
        assertThat(titles("/api/materials", teacher)).containsExactly("Công thức hệ thức Vi-ét");
        assertThat(titles("/api/materials?classId=" + math, owner)).containsExactly("Công thức hệ thức Vi-ét");
        String ofMember = "/api/students/" + member.id() + "/materials";
        for (Account reader : List.of(member.account(), parent, teacher, owner)) {
            assertThat(titles(ofMember, reader)).containsExactly("Công thức hệ thức Vi-ét");
            assertThat(download(reader, file).getContentAsByteArray()).isEqualTo(PDF);
        }
        assertThat(titles(ofMember + "?classId=" + literature, member.account())).isEmpty();

        for (Account stranger : List.of(outsider.account(), owner("Đơn vị khác"))) {
            assertThat(downloadStatus(stranger, file)).isEqualTo(404);
            expect(404, get(ofMember, stranger.token()));
        }
        String material = added.path("id").asString();
        expect(404, get("/api/materials?classId=" + literature, teacher.token()));
        expect(404, add(teacher, literature, "Lấn lớp", null, "a.pdf"));
        expect(403, get("/api/materials", member.account().token()));
        expect(403, delete("/api/materials/" + material, member.account()));
        expect(404, delete("/api/materials/" + material, owner("Đơn vị thứ ba")));

        withdraw(owner, math, member);
        assertThat(titles(ofMember, member.account())).isEmpty();
        assertThat(downloadStatus(member.account(), file)).isEqualTo(404);
        assertThat(downloadStatus(parent, file)).isEqualTo(404);
    }

    @Test
    void searchesChangesAndRemoves() {
        Account owner = owner("Tìm tài liệu");
        UUID classId = createClass(owner, "Toán 9A", 10);
        UUID id = uuid(expect(201, add(owner, classId, "Đề ôn tập chương 3", "20 câu, có đáp án", "de.pdf")).body().path("id"));
        expect(201, add(owner, classId, "Giảm giá 100%", null, "b.png"));
        assertThat(titles("/api/materials?q=de on", owner)).containsExactly("Đề ôn tập chương 3");
        assertThat(titles("/api/materials?q=dap an", owner)).containsExactly("Đề ôn tập chương 3");
        assertThat(titles("/api/materials?q=%", owner)).containsExactly("Giảm giá 100%");
        assertThat(titles("/api/materials?q=_", owner)).isEmpty();
        JsonNode page = expect(200, get("/api/materials?size=1&page=1", owner.token())).body();
        assertThat(page.path("total").asInt()).isEqualTo(2);
        assertThat(page.path("items").findValuesAsString("title")).containsExactly("Đề ôn tập chương 3");

        JsonNode changed = expect(200, patch("/api/materials/" + id, owner.token(),
                Map.of("title", "Đề ôn tập chương 4", "description", " "))).body();
        assertThat(changed.path("description").isNull()).isTrue();
        assertThat(titles("/api/materials?q=chuong 4", owner)).hasSize(1);
        expectCode(400, "VALIDATION_ERROR", patch("/api/materials/" + id, owner.token(), Map.of("title", "")));

        UUID file = uuid(changed.at("/file/id"));
        String key = jdbc.queryForObject("SELECT storage_key FROM files WHERE id = ?", String.class, file);
        expect(204, delete("/api/materials/" + id, owner));
        assertThat(downloadStatus(owner, file)).isEqualTo(404);
        assertThat(count("file_contents", "storage_key = ?", key)).isZero();
        assertThat(count("audit_events", "entity_id = ? AND action = 'MATERIAL_REMOVED'", id)).isEqualTo(1);
        expect(404, delete("/api/materials/" + id, owner));

        expect(200, patch("/api/classes/" + classId, owner.token(), Map.of("status", "CLOSED")));
        expectCode(409, "CLASS_CLOSED", add(owner, classId, "Lớp đã đóng", null, "c.pdf"));
    }

    private Result add(Account user, UUID classId, String title, String description, String fileName) {
        Map<String, Object> body = new java.util.HashMap<>(Map.of("title", title, "fileId", file(user, fileName)));
        body.put("description", description);
        return post("/api/classes/" + classId + "/materials", user.token(), body);
    }

    private List<String> titles(String path, Account user) {
        return expect(200, get(path, user.token())).body().path("items").findValuesAsString("title");
    }
}
