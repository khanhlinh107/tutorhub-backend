package com.tutorhub.student.service;

import com.tutorhub.audit.service.AuditService;
import com.tutorhub.common.exception.ApiException;
import com.tutorhub.common.security.CurrentUser;
import com.tutorhub.common.text.SearchText;
import com.tutorhub.plan.entity.Feature;
import com.tutorhub.plan.service.PlanService;
import com.tutorhub.student.dto.GuardianDtos.GuardianProfile;
import com.tutorhub.student.dto.ImportDtos.ImportResult;
import com.tutorhub.student.dto.ImportDtos.RowError;
import com.tutorhub.student.dto.ImportDtos.RowErrorCode;
import com.tutorhub.student.dto.StudentDtos.StudentProfile;
import com.tutorhub.student.entity.Guardian;
import com.tutorhub.student.entity.ProfileStatus;
import com.tutorhub.student.entity.Relationship;
import com.tutorhub.student.entity.Student;
import com.tutorhub.student.entity.StudentGuardian;
import com.tutorhub.student.repository.GuardianRepository;
import com.tutorhub.student.repository.StudentGuardianRepository;
import com.tutorhub.student.repository.StudentRepository;
import com.tutorhub.student.service.StudentSheet.Column;
import com.tutorhub.student.service.StudentSheet.Line;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Size;
import java.lang.annotation.Annotation;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Imports students and guardians from Excel (FR22). Every row is checked first; one wrong row stops the whole
 * file, so the owner corrects it and uploads it again without creating anyone twice.
 */
@Service
public class StudentImportService {

    private static final Map<String, Relationship> RELATIONSHIPS = Map.of("bo", Relationship.FATHER,
            "cha", Relationship.FATHER, "ba", Relationship.FATHER, "me", Relationship.MOTHER,
            "ma", Relationship.MOTHER, "khac", Relationship.OTHER);
    private static final Map<String, Column> STUDENT_COLUMNS = Map.of("fullName", Column.STUDENT_NAME,
            "code", Column.STUDENT_CODE, "dateOfBirth", Column.DATE_OF_BIRTH);
    private static final Map<String, Column> GUARDIAN_COLUMNS = Map.of("fullName", Column.GUARDIAN_NAME,
            "email", Column.GUARDIAN_EMAIL, "phone", Column.GUARDIAN_PHONE);

    private final StudentRepository students;
    private final GuardianRepository guardians;
    private final StudentGuardianRepository links;
    private final PlanService plans;
    private final AuditService audit;
    private final Validator validator;
    private final TransactionTemplate transaction;

    public StudentImportService(StudentRepository students, GuardianRepository guardians,
            StudentGuardianRepository links, PlanService plans, AuditService audit, Validator validator,
            PlatformTransactionManager transactions) {
        this.students = students;
        this.guardians = guardians;
        this.links = links;
        this.plans = plans;
        this.audit = audit;
        this.validator = validator;
        this.transaction = new TransactionTemplate(transactions);
    }

    public byte[] template(CurrentUser user) {
        plans.requireFeature(user.orgId(), Feature.EXCEL);
        return StudentSheet.template();
    }

    /** @param preview only check the file and report what would happen */
    public ImportResult importFile(CurrentUser user, byte[] file, boolean preview) {
        plans.requireFeature(user.orgId(), Feature.EXCEL);
        if (file.length > StudentSheet.MAX_BYTES) {
            throw new ApiException(HttpStatus.CONTENT_TOO_LARGE, "FILE_TOO_LARGE", "The file is too large");
        }
        // Parsing is slow, so it happens before the organization is locked.
        List<Line> lines = StudentSheet.read(file);
        if (lines.isEmpty()) {
            throw ApiException.badRequest("IMPORT_EMPTY", "The file has no students");
        }
        return transaction.execute(tx -> run(user, lines, preview));
    }

    private ImportResult run(CurrentUser user, List<Line> lines, boolean preview) {
        UUID orgId = user.orgId();
        // Locks the organization: no student can appear between the checks and the inserts.
        plans.requireStudentSlot(orgId,
                () -> students.countByOrgIdAndStatus(orgId, ProfileStatus.ACTIVE) + lines.size() - 1);

        List<RowError> errors = new ArrayList<>();
        List<Entry> entries = lines.stream().map(line -> parse(line, errors)).toList();
        KnownStudents known = new KnownStudents(students.findByOrgId(orgId));
        GuardianBook book = new GuardianBook(orgId, guardians.findByOrgId(orgId));
        for (Entry entry : entries) {
            known.check(entry, errors);
            book.check(entry, errors);
        }
        errors.sort((a, b) -> Integer.compare(a.row(), b.row()));
        if (preview || !errors.isEmpty()) {
            return new ImportResult(false, lines.size(), book.created.size(), errors);
        }

        guardians.saveAll(book.created);
        for (Entry entry : entries) {
            String code = entry.student.code() == null ? known.nextCode() : entry.code();
            Student student = students.save(
                    new Student(orgId, code, entry.student.fullName(), entry.student.dateOfBirth()));
            if (entry.guardian != null) {
                links.save(new StudentGuardian(student, book.find(entry), entry.relationship));
            }
        }
        audit.record(user, orgId, "STUDENTS_IMPORTED", "organization", orgId, null,
                Map.of("students", entries.size(), "newGuardians", book.created.size()));
        return new ImportResult(true, entries.size(), book.created.size(), List.of());
    }

    private Entry parse(Line line, List<RowError> errors) {
        LocalDate dateOfBirth = null;
        String date = line.get(Column.DATE_OF_BIRTH);
        if (date != null) {
            try {
                dateOfBirth = StudentSheet.parseDate(date);
            } catch (DateTimeParseException ex) {
                errors.add(error(line, Column.DATE_OF_BIRTH, RowErrorCode.INVALID_FORMAT, date));
            }
        }
        StudentProfile student = new StudentProfile(line.get(Column.STUDENT_NAME), line.get(Column.STUDENT_CODE),
                dateOfBirth);
        validate(line, student, STUDENT_COLUMNS, errors);

        String name = line.get(Column.GUARDIAN_NAME);
        String email = line.get(Column.GUARDIAN_EMAIL);
        String phone = line.get(Column.GUARDIAN_PHONE);
        String relationshipText = line.get(Column.RELATIONSHIP);
        Relationship relationship = relationshipText == null ? Relationship.OTHER
                : RELATIONSHIPS.get(SearchText.normalize(relationshipText));
        if (relationship == null) {
            errors.add(error(line, Column.RELATIONSHIP, RowErrorCode.INVALID_FORMAT, relationshipText));
        }
        if (name == null && email == null && phone == null && relationshipText == null) {
            return new Entry(line, student, null, null);
        }
        GuardianProfile guardian = new GuardianProfile(name, email == null ? null : email.toLowerCase(Locale.ROOT),
                phone);
        validate(line, guardian, GUARDIAN_COLUMNS, errors);
        if (email == null && phone == null) {
            errors.add(error(line, Column.GUARDIAN_EMAIL, RowErrorCode.GUARDIAN_CONTACT_REQUIRED, null));
        }
        return new Entry(line, student,
                new GuardianProfile(name, guardian.email(), phone == null ? null : phone.replaceAll("[ .-]", "")),
                relationship);
    }

    /** Applies the same rules as the forms, taken from the annotations of the request records. */
    private <T> void validate(Line line, T profile, Map<String, Column> columns, List<RowError> errors) {
        for (ConstraintViolation<T> violation : validator.validate(profile)) {
            Class<? extends Annotation> rule = violation.getConstraintDescriptor().getAnnotation().annotationType();
            RowErrorCode code = rule == NotBlank.class ? RowErrorCode.REQUIRED
                    : rule == Size.class ? RowErrorCode.TOO_LONG
                    : rule == Past.class ? RowErrorCode.DATE_NOT_PAST : RowErrorCode.INVALID_FORMAT;
            errors.add(error(line, columns.get(violation.getPropertyPath().toString()), code, null));
        }
    }

    private static RowError error(Line line, Column column, RowErrorCode code, String detail) {
        return new RowError(line.number(), column.header, code, detail);
    }

    /** {@code guardian} is null when the row has no guardian columns. */
    private record Entry(Line line, StudentProfile student, GuardianProfile guardian, Relationship relationship) {

        String code() {
            return student.code() == null ? null : student.code().toUpperCase(Locale.ROOT);
        }
    }

    private record Person(String name, LocalDate dateOfBirth) {

        static Person of(String fullName, LocalDate dateOfBirth) {
            return new Person(SearchText.normalize(fullName), dateOfBirth);
        }
    }

    /** Finds students that the file would create twice. An own code says that a namesake is someone else. */
    private static final class KnownStudents {

        private final Map<String, Student> byCode = new HashMap<>();
        private final Map<Person, Student> byPerson = new HashMap<>();
        private final Map<String, Integer> rowByCode = new HashMap<>();
        private final Map<Person, Integer> rowByPerson = new HashMap<>();
        private int lastNumber;

        KnownStudents(List<Student> existing) {
            for (Student s : existing) {
                byCode.put(s.getCode(), s);
                byPerson.putIfAbsent(Person.of(s.getFullName(), s.getDateOfBirth()), s);
            }
            lastNumber = existing.size();
        }

        void check(Entry entry, List<RowError> errors) {
            if (entry.student.fullName() == null) {
                return;
            }
            Line line = entry.line;
            String code = entry.code();
            Person person = Person.of(entry.student.fullName(), entry.student.dateOfBirth());
            if (code != null) {
                Integer otherRow = rowByCode.putIfAbsent(code, line.number());
                if (otherRow != null) {
                    errors.add(error(line, Column.STUDENT_CODE, RowErrorCode.CODE_REPEATED, otherRow.toString()));
                } else if (byCode.containsKey(code)) {
                    errors.add(error(line, Column.STUDENT_CODE, RowErrorCode.CODE_TAKEN,
                            byCode.get(code).getFullName()));
                }
            } else if (rowByPerson.containsKey(person)) {
                errors.add(error(line, Column.STUDENT_NAME, RowErrorCode.STUDENT_REPEATED,
                        rowByPerson.get(person).toString()));
            } else if (byPerson.containsKey(person)) {
                errors.add(error(line, Column.STUDENT_NAME, RowErrorCode.STUDENT_EXISTS,
                        byPerson.get(person).getCode()));
            }
            rowByPerson.putIfAbsent(person, line.number());
        }

        /** Call after every row is checked, so a generated code never takes one that the file uses. */
        String nextCode() {
            String code;
            do {
                code = "HS%04d".formatted(++lastNumber);
            } while (byCode.containsKey(code) || rowByCode.containsKey(code));
            return code;
        }
    }

    /** Siblings share one guardian: the same email, or the same phone and name when there is no email. */
    private static final class GuardianBook {

        private final UUID orgId;
        private final Map<String, Guardian> byContact = new HashMap<>();
        private final List<Guardian> created = new ArrayList<>();

        GuardianBook(UUID orgId, List<Guardian> existing) {
            this.orgId = orgId;
            existing.forEach(this::remember);
        }

        void check(Entry entry, List<RowError> errors) {
            GuardianProfile profile = entry.guardian;
            if (profile == null || profile.fullName() == null || profile.email() == null && profile.phone() == null) {
                return;
            }
            Guardian found = find(entry);
            if (found == null) {
                Guardian guardian = new Guardian(orgId, profile.fullName(), profile.email(), profile.phone());
                remember(guardian);
                created.add(guardian);
            } else if (found.getStatus() != ProfileStatus.ACTIVE) {
                errors.add(error(entry.line, Column.GUARDIAN_NAME, RowErrorCode.GUARDIAN_ARCHIVED,
                        found.getFullName()));
            } else if (!SearchText.normalize(found.getFullName()).equals(SearchText.normalize(profile.fullName()))) {
                errors.add(error(entry.line, Column.GUARDIAN_NAME, RowErrorCode.GUARDIAN_NAME_MISMATCH,
                        found.getFullName()));
            }
        }

        Guardian find(Entry entry) {
            GuardianProfile p = entry.guardian;
            return byContact.get(p.email() != null ? p.email() : phoneKey(p.phone(), p.fullName()));
        }

        private void remember(Guardian g) {
            if (g.getEmail() != null) {
                byContact.put(g.getEmail(), g);
            }
            if (g.getPhone() != null) {
                byContact.merge(phoneKey(g.getPhone(), g.getFullName()), g,
                        (first, next) -> first.getStatus() == ProfileStatus.ACTIVE ? first : next);
            }
        }

        private static String phoneKey(String phone, String name) {
            return phone + " " + SearchText.normalize(Objects.requireNonNull(name));
        }
    }
}
