package com.tutorhub.demo;

import com.tutorhub.common.security.CurrentUser;
import com.tutorhub.common.time.BusinessTime;
import com.tutorhub.file.entity.FileOwner;
import com.tutorhub.file.service.FileService;
import com.tutorhub.learning.dto.AssignmentDtos.GradeRequest;
import com.tutorhub.learning.dto.MaterialDtos.AddMaterialRequest;
import com.tutorhub.learning.entity.Assignment;
import com.tutorhub.learning.entity.AssignmentStatus;
import com.tutorhub.learning.entity.Submission;
import com.tutorhub.learning.repository.AssignmentRepository;
import com.tutorhub.learning.repository.SubmissionRepository;
import com.tutorhub.learning.service.GradingService;
import com.tutorhub.learning.service.MaterialService;
import com.tutorhub.studyclass.entity.Enrollment;
import com.tutorhub.studyclass.repository.EnrollmentRepository;
import com.tutorhub.studyclass.repository.StudyClassRepository;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/**
 * Homework and materials of the sample center. Assignments and what was handed in are saved directly, because the
 * services refuse a deadline in the past and most sample students have no account.
 */
@Component
class DemoHomework {

    private static final List<String> SCORES = List.of("9", "7", "10", "8.5", "8", "6.5", "9.5", "7.5", "8", "5.5");
    private static final String TYPED_WORK = """
            Bài 1: a) x = 3, y = 1; b) x = 2, y = 3
            Bài 2: hai số là 28 và 29
            Bài 3: vườn dài 20 m, rộng 12 m
            Bài 4: m < 2""";

    private final AssignmentRepository assignments;
    private final SubmissionRepository submissions;
    private final StudyClassRepository classes;
    private final EnrollmentRepository enrollments;
    private final FileService files;
    private final GradingService grading;
    private final MaterialService materials;

    DemoHomework(AssignmentRepository assignments, SubmissionRepository submissions, StudyClassRepository classes,
            EnrollmentRepository enrollments, FileService files, GradingService grading, MaterialService materials) {
        this.assignments = assignments;
        this.submissions = submissions;
        this.classes = classes;
        this.enrollments = enrollments;
        this.files = files;
        this.grading = grading;
        this.materials = materials;
    }

    /** One assignment in every state. The sample student has a grade, work that waits for one, and something to do. */
    void math(CurrentUser teacher, UUID classId) {
        materials.add(teacher, classId, new AddMaterialRequest("Hai cách giải hệ phương trình",
                "Tóm tắt lý thuyết và bài mẫu", upload(teacher, "hai-cach-giai-he-phuong-trinh.pdf")));
        List<Enrollment> students = students(teacher, classId);
        LocalDateTime tonight = BusinessTime.today().atTime(21, 0);

        Assignment finished = assign(teacher, classId, AssignmentStatus.CLOSED,
                "Đề luyện số 4: hai cách giải hệ phương trình",
                "Bài 1 đến bài 4, trang 22 sách bài tập. Mỗi bài trình bày theo hai cách.", tonight.minusDays(9));
        for (int i = 0; i < students.size(); i++) {
            if (i != 11) {
                grade(teacher, handIn(finished, students.get(i), finished.getDueAt().minusHours(2 + i),
                        "Em trình bày cả hai cách trong vở và đã đối chiếu, kết quả giống nhau."), i);
            }
        }
        grading.publish(teacher, finished.getId());

        Assignment overdue = assign(teacher, classId, AssignmentStatus.PUBLISHED,
                "Đề luyện số 5: giải bài toán bằng cách lập hệ",
                "Làm cả 4 bài trong tệp đính kèm. Em có thể chụp ảnh bài viết tay hoặc gõ lời giải.",
                tonight.minusDays(1), upload(teacher, "de-luyen-so-5.pdf"));
        Set<Integer> late = Set.of(9, 16);
        for (int i = 0; i < students.size(); i++) {
            if (i == 8 || i == 14) {
                continue;
            }
            LocalDateTime at = late.contains(i) ? overdue.getDueAt().plusMinutes(8L * i)
                    : overdue.getDueAt().minusHours(1 + i);
            boolean photos = i % 3 == 0;
            Submission work = handIn(overdue, students.get(i), at, photos ? null : TYPED_WORK);
            if (photos) {
                files.replace(teacher, FileOwner.SUBMISSION, work.getId(),
                        List.of(upload(teacher, "bai-lam-trang-1.jpg"), upload(teacher, "bai-lam-trang-2.jpg")));
            }
            if (i < 8 && !isSampleStudent(students.get(i))) {
                grade(teacher, work, i);
            }
        }

        Assignment open = assign(teacher, classId, AssignmentStatus.PUBLISHED, "Đề luyện số 6: hàm số y = ax²",
                "Bài 1 đến bài 3, trang 38 sách bài tập. Vẽ đồ thị trên giấy kẻ ô rồi chụp ảnh.",
                tonight.plusDays(5));
        for (int i : new int[] {0, 6, 13}) {
            handIn(open, students.get(i), LocalDateTime.now(BusinessTime.ZONE).minusHours(i + 1L),
                    "Bài 1: đồ thị đi qua (1; 2) và (−1; 2). Bài 2: a = 3. Bài 3: hai giao điểm.");
        }
        assign(teacher, classId, AssignmentStatus.DRAFT, "Đề kiểm tra thử giữa kỳ", null, tonight.plusDays(12));
    }

    void english(CurrentUser teacher, UUID classId) {
        materials.add(teacher, classId, new AddMaterialRequest("Từ vựng: Customs and traditions",
                "Kiểm tra vào đầu buổi sau", upload(teacher, "tu-vung-phong-tuc-va-truyen-thong.pdf")));
        List<Enrollment> students = students(teacher, classId);
        Assignment open = assign(teacher, classId, AssignmentStatus.PUBLISHED, "Viết đoạn văn về một lễ hội",
                "Khoảng 60 từ, dùng ít nhất 5 từ trong danh sách từ vựng.",
                BusinessTime.today().plusDays(3).atTime(20, 0));
        for (int i : new int[] {1, 5, 8}) {
            handIn(open, students.get(i), LocalDateTime.now(BusinessTime.ZONE).minusHours(i), """
                    Every year my hometown holds a boat race on the fourth day of Tet. People of all ages stand along \
                    the river to cheer for their village. Before the race there is a ceremony to show respect to our \
                    ancestors. I love this tradition because families reunite and everyone feels festive.""");
        }
    }

    private List<Enrollment> students(CurrentUser teacher, UUID classId) {
        return enrollments.findByOrgIdAndStudyClassIdOrderByStartDateAscCreatedAtAsc(teacher.orgId(), classId);
    }

    private static boolean isSampleStudent(Enrollment enrollment) {
        return enrollment.getStudent().getFullName().equals(DemoData.STUDENT_NAME);
    }

    private Assignment assign(CurrentUser teacher, UUID classId, AssignmentStatus status, String title,
            String description, LocalDateTime dueAt, UUID... fileIds) {
        Assignment a = new Assignment(classes.getReferenceById(classId), status);
        a.setDetails(title, description, dueAt, 10, true);
        assignments.save(a);
        files.replace(teacher, FileOwner.ASSIGNMENT, a.getId(), List.of(fileIds));
        return a;
    }

    private Submission handIn(Assignment assignment, Enrollment student, LocalDateTime at, String content) {
        Submission work = new Submission(assignment, student);
        work.handIn(content, at.atZone(BusinessTime.ZONE).toInstant());
        return submissions.save(work);
    }

    private void grade(CurrentUser teacher, Submission work, int number) {
        BigDecimal score = new BigDecimal(SCORES.get(number % SCORES.size()));
        String feedback = score.intValue() >= 9 ? "Trình bày rõ ràng, lời giải gọn."
                : score.intValue() >= 7 ? "Bài làm tốt. Bài 3 nhớ ghi điều kiện của ẩn trước khi lập hệ."
                : "Em xem lại bước nhân hai vế ở bài 2, còn sót dấu trừ.";
        grading.grade(teacher, work.getId(), new GradeRequest(work.getAttemptNo(), score, feedback));
    }

    private UUID upload(CurrentUser teacher, String name) {
        try {
            return files.upload(teacher, name, new ClassPathResource("demo/" + name).getContentAsByteArray()).id();
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }
}
