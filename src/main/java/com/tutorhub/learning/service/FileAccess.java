package com.tutorhub.learning.service;

import com.tutorhub.common.security.CurrentUser;
import com.tutorhub.file.entity.StoredFile;
import com.tutorhub.file.service.FileService;
import com.tutorhub.learning.entity.Assignment;
import com.tutorhub.learning.entity.Submission;
import com.tutorhub.learning.repository.AssignmentRepository;
import com.tutorhub.learning.repository.MaterialRepository;
import com.tutorhub.learning.repository.SubmissionRepository;
import com.tutorhub.organization.entity.Role;
import com.tutorhub.student.entity.Student;
import com.tutorhub.student.service.StudentAccess;
import com.tutorhub.studyclass.entity.Enrollment;
import com.tutorhub.studyclass.repository.EnrollmentRepository;
import com.tutorhub.studyclass.service.ClassService;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Who may open a file (docs/design/permissions.md section 3). The staff of a class open everything in it. Students and
 * parents open materials and published assignments while the student is in the class, and the student's own work.
 */
@Service
@Transactional(readOnly = true)
public class FileAccess {

    private final FileService files;
    private final AssignmentRepository assignments;
    private final SubmissionRepository submissions;
    private final MaterialRepository materials;
    private final EnrollmentRepository enrollments;
    private final StudentAccess students;
    private final ClassService classes;

    public FileAccess(FileService files, AssignmentRepository assignments, SubmissionRepository submissions,
            MaterialRepository materials, EnrollmentRepository enrollments, StudentAccess students,
            ClassService classes) {
        this.files = files;
        this.assignments = assignments;
        this.submissions = submissions;
        this.materials = materials;
        this.enrollments = enrollments;
        this.students = students;
        this.classes = classes;
    }

    /** The file with its content; 404 for everybody else, so nobody learns that it exists. */
    public Download open(CurrentUser user, UUID fileId) {
        StoredFile file = files.require(user.orgId(), fileId);
        if (!mayOpen(user, file)) {
            throw FileService.notFound();
        }
        return new Download(file, files.read(file));
    }

    private boolean mayOpen(CurrentUser user, StoredFile file) {
        return switch (file.getOwner()) {
            case null -> file.getUploadedBy().equals(user.userId());
            case MATERIAL -> {
                UUID classId = materials.findByIdAndOrgId(file.getOwnerId(), user.orgId()).orElseThrow()
                        .getStudyClass().getId();
                yield isStaff(user) ? worksWith(user, classId)
                        : periods(user, classId).stream().anyMatch(Enrollment::isCurrent);
            }
            case ASSIGNMENT -> {
                Assignment a = assignments.findByIdAndOrgId(file.getOwnerId(), user.orgId()).orElseThrow();
                UUID classId = a.getStudyClass().getId();
                yield isStaff(user) ? worksWith(user, classId)
                        : HomeworkService.membership(a, periods(user, classId)).isPresent();
            }
            case SUBMISSION -> {
                Submission s = submissions.findByIdAndOrgId(file.getOwnerId(), user.orgId()).orElseThrow();
                yield isStaff(user) ? worksWith(user, s.getAssignment().getStudyClass().getId())
                        : students.all(user).stream().map(Student::getId)
                                .anyMatch(s.getEnrollment().getStudent().getId()::equals);
            }
        };
    }

    private static boolean isStaff(CurrentUser user) {
        return user.role() == Role.OWNER || user.role() == Role.TEACHER;
    }

    private boolean worksWith(CurrentUser user, UUID classId) {
        return classes.visibleIds(user).contains(classId);
    }

    /** Enrollments of the calling student, or of the children of the calling parent, in one class. */
    private List<Enrollment> periods(CurrentUser user, UUID classId) {
        return enrollments.findByOrgIdAndStudyClassIdAndStudentIdIn(user.orgId(), classId,
                students.all(user).stream().map(Student::getId).toList());
    }

    public record Download(StoredFile file, byte[] content) {
    }
}
