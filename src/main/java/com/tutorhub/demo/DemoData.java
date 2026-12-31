package com.tutorhub.demo;

import com.tutorhub.auth.entity.User;
import com.tutorhub.auth.repository.UserRepository;
import com.tutorhub.auth.service.PasswordService;
import com.tutorhub.common.security.CurrentUser;
import com.tutorhub.common.time.BusinessTime;
import com.tutorhub.organization.dto.UpdateOrganizationRequest;
import com.tutorhub.organization.entity.Membership;
import com.tutorhub.organization.entity.Organization;
import com.tutorhub.organization.entity.OrganizationModel;
import com.tutorhub.organization.entity.Role;
import com.tutorhub.organization.repository.MembershipRepository;
import com.tutorhub.organization.service.OrganizationService;
import com.tutorhub.plan.entity.PlanCode;
import com.tutorhub.plan.service.PlanService;
import com.tutorhub.room.dto.RoomDtos.CreateRoomRequest;
import com.tutorhub.room.service.RoomService;
import com.tutorhub.schedule.dto.AttendanceDtos.AttendanceRecord;
import com.tutorhub.schedule.dto.AttendanceDtos.AttendanceSheet;
import com.tutorhub.schedule.dto.AttendanceDtos.SaveAttendanceRequest;
import com.tutorhub.schedule.dto.AttendanceDtos.SheetRow;
import com.tutorhub.schedule.dto.ScheduleDtos.CreateScheduleRequest;
import com.tutorhub.schedule.dto.ScheduleDtos.SessionResponse;
import com.tutorhub.schedule.dto.ScheduleDtos.Slot;
import com.tutorhub.schedule.dto.ScheduleDtos.UpdateSessionRequest;
import com.tutorhub.schedule.entity.AttendanceStatus;
import com.tutorhub.schedule.entity.SessionStatus;
import com.tutorhub.schedule.service.AttendanceService;
import com.tutorhub.schedule.service.LessonService;
import com.tutorhub.schedule.service.ScheduleService;
import com.tutorhub.student.dto.GuardianDtos.GuardianProfile;
import com.tutorhub.student.dto.GuardianDtos.LinkGuardianRequest;
import com.tutorhub.student.dto.StudentDtos.StudentProfile;
import com.tutorhub.student.entity.Relationship;
import com.tutorhub.student.repository.GuardianRepository;
import com.tutorhub.student.repository.StudentRepository;
import com.tutorhub.student.service.GuardianService;
import com.tutorhub.student.service.StudentService;
import com.tutorhub.studyclass.dto.ClassDtos.Admissions;
import com.tutorhub.studyclass.dto.ClassDtos.ClassDetails;
import com.tutorhub.studyclass.dto.ClassDtos.CreateClassRequest;
import com.tutorhub.studyclass.dto.ClassDtos.DiscountRequest;
import com.tutorhub.studyclass.dto.ClassDtos.EnrollRequest;
import com.tutorhub.studyclass.dto.ClassDtos.UpdateClassRequest;
import com.tutorhub.studyclass.dto.ClassDtos.UpdateEnrollmentRequest;
import com.tutorhub.studyclass.entity.DiscountType;
import com.tutorhub.studyclass.service.ClassService;
import com.tutorhub.studyclass.service.EnrollmentService;
import com.tutorhub.tuition.dto.FeeDtos.SetFeeRequest;
import com.tutorhub.tuition.dto.InvoiceDtos.BatchRequest;
import com.tutorhub.tuition.dto.InvoiceDtos.ClassPreview;
import com.tutorhub.tuition.dto.InvoiceDtos.InvoiceRow;
import com.tutorhub.tuition.dto.PaymentDtos.RecordPaymentRequest;
import com.tutorhub.tuition.dto.ReconciliationDtos.Delivery;
import com.tutorhub.tuition.dto.ReconciliationDtos.TestTransferRequest;
import com.tutorhub.tuition.entity.ExcusedAbsenceRule;
import com.tutorhub.tuition.entity.FeeType;
import com.tutorhub.tuition.entity.PaymentMethod;
import com.tutorhub.tuition.service.FeePolicyService;
import com.tutorhub.tuition.service.GatewayService;
import com.tutorhub.tuition.service.InvoiceBatchService;
import com.tutorhub.tuition.service.InvoiceService;
import com.tutorhub.tuition.service.PaymentService;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * A sample center for demos, created at startup when {@code app.demo.password} is set and it does not exist yet.
 * It goes through the services, so it follows the same rules as real input. The accounts are created directly,
 * because nobody reads their mailboxes. All people are invented and nothing here can reach a real person or bank.
 */
@Component
public class DemoData implements ApplicationRunner {

    public static final String OWNER = "chu@example.com";
    public static final String TEACHER = "nam@example.com";
    public static final String PARENT = "phuhuynh@example.com";
    public static final String STUDENT = "hocsinh@example.com";
    /** The person behind {@link #STUDENT}. */
    static final String STUDENT_NAME = "Phạm Ngọc Diệp";

    private static final Logger log = LoggerFactory.getLogger(DemoData.class);

    private static final List<String> MATH = List.of("Nguyễn Minh An", "Trần Quốc Bảo", "Hoàng Gia Bình",
            STUDENT_NAME, "Đỗ Tiến Dũng", "Vũ Thu Giang", "Lê Thu Hà", "Phạm Gia Huy", "Bùi Đức Khải",
            "Đỗ Khánh Linh", "Nguyễn Hoàng Long", "Lý Hải Nam", "Trần Bảo Ngọc", "Đặng Yến Nhi", "Cao Minh Quân",
            "Ngô Phương Thảo", "Mai Anh Tuấn", "Phan Hải Yến");
    private static final List<String> ENGLISH = List.of("Nguyễn Đức Anh", "Lê Mai Chi", "Trần Thùy Dương",
            "Võ Thành Đạt", "Phạm Gia Huy", "Đinh Bảo Hân", "Nguyễn Quang Hiếu", "Phạm Khánh Huyền", "Lưu Tuấn Kiệt",
            "Hồ Nhật Minh", "Tạ Kim Ngân", "Dương Thanh Trúc");
    private static final List<String> LITERATURE = List.of("Vũ Ngọc Ánh", "Lê Mai Chi", "Đinh Bảo Hân", "Hà Minh Khôi",
            "Nguyễn Hà My", "Tạ Kim Ngân", "Trịnh Gia Phúc", "Bùi Thảo Vy");
    /** The two children of the sample parent. */
    private static final Set<String> SIBLINGS = Set.of(STUDENT_NAME, "Phạm Gia Huy");

    private final UserRepository users;
    private final MembershipRepository memberships;
    private final PasswordService passwords;
    private final OrganizationService organizations;
    private final PlanService plans;
    private final RoomService rooms;
    private final StudentService students;
    private final GuardianService guardians;
    private final StudentRepository studentProfiles;
    private final GuardianRepository guardianProfiles;
    private final ClassService classes;
    private final EnrollmentService enrollments;
    private final ScheduleService schedules;
    private final LessonService lessons;
    private final AttendanceService attendance;
    private final FeePolicyService fees;
    private final InvoiceBatchService batches;
    private final InvoiceService invoices;
    private final PaymentService payments;
    private final GatewayService gateway;
    private final DemoHomework homework;
    private final String password;

    public DemoData(UserRepository users, MembershipRepository memberships, PasswordService passwords,
            OrganizationService organizations, PlanService plans, RoomService rooms, StudentService students,
            GuardianService guardians, StudentRepository studentProfiles, GuardianRepository guardianProfiles,
            ClassService classes, EnrollmentService enrollments, ScheduleService schedules, LessonService lessons,
            AttendanceService attendance, FeePolicyService fees, InvoiceBatchService batches, InvoiceService invoices,
            PaymentService payments, GatewayService gateway, DemoHomework homework,
            @Value("${app.demo.password:}") String password) {
        this.users = users;
        this.memberships = memberships;
        this.passwords = passwords;
        this.organizations = organizations;
        this.plans = plans;
        this.rooms = rooms;
        this.students = students;
        this.guardians = guardians;
        this.studentProfiles = studentProfiles;
        this.guardianProfiles = guardianProfiles;
        this.classes = classes;
        this.enrollments = enrollments;
        this.schedules = schedules;
        this.lessons = lessons;
        this.attendance = attendance;
        this.fees = fees;
        this.batches = batches;
        this.invoices = invoices;
        this.payments = payments;
        this.gateway = gateway;
        this.homework = homework;
        this.password = password;
    }

    /** One transaction: after a failure the next start tries again from nothing. */
    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (password.isEmpty() || users.existsByEmail(OWNER)) {
            return;
        }
        Organization center = organizations.create("Trung tâm Cô Hoa");
        CurrentUser owner = caller(account(center, OWNER, "Nguyễn Thị Hoa", Role.OWNER));
        plans.activate(owner, center.getId(), PlanCode.BUSINESS, 12, "Dữ liệu mẫu");
        organizations.update(owner, new UpdateOrganizationRequest(null, OrganizationModel.CENTER,
                new UpdateOrganizationRequest.BankAccount("970436", "TUTORHUBDEMO", "NGUYEN THI HOA")));

        CurrentUser nam = caller(account(center, TEACHER, "Trần Văn Nam", Role.TEACHER));
        CurrentUser phuong = caller(account(center, "phuong@example.com", "Lê Thu Phương", Role.TEACHER));
        UUID room101 = rooms.create(owner, new CreateRoomRequest("Phòng 101", 20)).id();
        UUID room102 = rooms.create(owner, new CreateRoomRequest("Phòng 102", 15)).id();

        Map<String, UUID> people = createStudents(center, owner);
        // The whole previous month is complete, so its invoices are issued
        LocalDate start = BusinessTime.today().minusMonths(1).withDayOfMonth(1);
        UUID math = createClass(owner, new ClassDetails("Toán 9A", "Toán", 20), nam, MATH, people, start);
        UUID english = createClass(owner, new ClassDetails("Anh 8", "Tiếng Anh", 15), phuong, ENGLISH, people, start);
        UUID literature = createClass(owner, new ClassDetails("Văn 7", "Ngữ văn", 15), owner, LITERATURE,
                people, start);
        classes.update(owner, math, new UpdateClassRequest(null, null,
                new Admissions(true, "Tối thứ Ba và thứ Năm, 18:00–19:30. Phù hợp với học sinh ôn thi vào lớp 10.")));

        LocalTime evening = LocalTime.of(18, 0);
        repeat(owner, math, Set.of(DayOfWeek.TUESDAY, DayOfWeek.THURSDAY), evening, start, nam, room101);
        repeat(owner, english, Set.of(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY), evening, start, phuong, room102);
        repeat(owner, literature, Set.of(DayOfWeek.SATURDAY), LocalTime.of(8, 0), start, owner, room101);
        cancelOneLesson(owner, english, start);
        markPastLessons(owner, start);

        YearMonth month = YearMonth.from(start);
        price(owner, math, month, FeeType.MONTHLY, 800_000);
        price(owner, english, month, FeeType.MONTHLY, 1_000_000);
        price(owner, literature, month, FeeType.PER_SESSION, 120_000);
        enrollments.update(owner, literature, enrollments.list(owner, literature).getFirst().id(),
                new UpdateEnrollmentRequest(null, null, null,
                        new DiscountRequest(DiscountType.PERCENT, BigDecimal.TEN)));
        issueInvoices(owner, month);
        recordPayments(owner, month);

        homework.math(nam, math);
        homework.english(phuong, english);
        log.info("Created the sample center from APP_DEMO_PASSWORD");
    }

    private Membership account(Organization center, String email, String fullName, Role role) {
        User user = new User(email, passwords.encode(password), fullName);
        user.confirmEmail();
        return memberships.save(new Membership(center, users.save(user), role));
    }

    private static CurrentUser caller(Membership m) {
        return new CurrentUser(m.getUser().getId(), m.getOrganization().getId(), m.getId(), m.getRole());
    }

    /** Every student has a guardian; the sample parent and student can log in. */
    private Map<String, UUID> createStudents(Organization center, CurrentUser owner) {
        UUID parent = guardians.create(owner, new GuardianProfile("Phạm Thị Lan", PARENT, "0900000000")).id();
        guardianProfiles.findById(parent).orElseThrow()
                .setUserId(account(center, PARENT, "Phạm Thị Lan", Role.PARENT).getUser().getId());

        Map<String, UUID> people = new HashMap<>();
        for (List<String> group : List.of(MATH, ENGLISH, LITERATURE)) {
            for (String name : group) {
                if (people.containsKey(name)) {
                    continue;
                }
                int number = people.size() + 1;
                UUID id = students.create(owner, new StudentProfile(name, null, null)).id();
                people.put(name, id);
                guardians.link(owner, id, SIBLINGS.contains(name)
                        ? new LinkGuardianRequest(parent, null, Relationship.MOTHER)
                        : new LinkGuardianRequest(null, new GuardianProfile("Phụ huynh em " + name,
                                "phuhuynh%02d@example.com".formatted(number), "09000000%02d".formatted(number)),
                                Relationship.OTHER));
            }
        }
        studentProfiles.findById(people.get(STUDENT_NAME)).orElseThrow()
                .setUserId(account(center, STUDENT, STUDENT_NAME, Role.STUDENT).getUser().getId());
        return people;
    }

    private UUID createClass(CurrentUser owner, ClassDetails details, CurrentUser teacher, List<String> names,
            Map<String, UUID> people, LocalDate start) {
        UUID id = classes.create(owner, new CreateClassRequest(details, null)).id();
        classes.assignTeacher(owner, id, teacher.membershipId());
        names.forEach(name -> enrollments.enroll(owner, id, new EnrollRequest(people.get(name), start)));
        return id;
    }

    private void repeat(CurrentUser owner, UUID classId, Set<DayOfWeek> days, LocalTime from, LocalDate start,
            CurrentUser teacher, UUID room) {
        schedules.create(owner, classId, new CreateScheduleRequest(days, from, from.plusMinutes(90), start,
                start.plusMonths(6), teacher.membershipId(), room));
    }

    /** The second lesson of the class was cancelled and made up on the Sunday after it. */
    private void cancelOneLesson(CurrentUser owner, UUID classId, LocalDate start) {
        SessionResponse lesson = lessons.list(owner, start, start.plusDays(14), classId).get(1);
        lessons.update(owner, lesson.id(), new UpdateSessionRequest(null, SessionStatus.CANCELLED, "Giáo viên ốm"));
        LocalDate sunday = lesson.date().plusDays(7L - lesson.date().getDayOfWeek().getValue());
        lessons.addMakeup(owner, lesson.id(), new Slot(sunday, LocalTime.of(9, 0), LocalTime.of(10, 30),
                lesson.teacher().id(), lesson.room().id()));
    }

    /** Leaves the latest lesson of this month open, so there is something to do after logging in. */
    private void markPastLessons(CurrentUser owner, LocalDate start) {
        LocalDate today = BusinessTime.today();
        List<SessionResponse> past = new ArrayList<>(lessons.list(owner, start, today.minusDays(1), null));
        past.removeIf(lesson -> lesson.status() == SessionStatus.CANCELLED);
        if (!past.isEmpty() && !past.getLast().date().isBefore(today.withDayOfMonth(1))) {
            past.removeLast();
        }
        for (int i = 0; i < past.size(); i++) {
            AttendanceSheet sheet = attendance.get(owner, past.get(i).id());
            List<AttendanceRecord> records = new ArrayList<>();
            for (int j = 0; j < sheet.students().size(); j++) {
                records.add(record(sheet.students().get(j), (i * 5 + j * 7) % 23));
            }
            attendance.save(owner, past.get(i).id(), new SaveAttendanceRequest(sheet.version(), records, null));
        }
    }

    private void price(CurrentUser owner, UUID classId, YearMonth from, FeeType type, int amount) {
        fees.set(owner, classId, new SetFeeRequest(from, type, BigDecimal.valueOf(amount), ExcusedAbsenceRule.DEDUCT));
    }

    /** Due on the 10th, like most centers do. */
    private void issueInvoices(CurrentUser owner, YearMonth month) {
        List<ClassPreview> classes = batches.preview(owner, month).classes();
        LocalDate today = BusinessTime.today();
        LocalDate tenth = today.withDayOfMonth(10);
        batches.save(owner, new BatchRequest(month,
                classes.stream().map(ClassPreview::classId).collect(Collectors.toSet()),
                tenth.isBefore(today) ? today : tenth, true,
                classes.stream().map(ClassPreview::total).reduce(BigDecimal.ZERO, BigDecimal::add)));
    }

    /**
     * Half of the families paid by transfer, which the test gateway reported, and a quarter paid a part in cash.
     * One child of the sample parent has not paid, so there is an invoice to try. Two transfers wait for the owner,
     * and the notification of a third one got lost.
     */
    private void recordPayments(CurrentUser owner, YearMonth month) {
        gateway.setConnected(owner, true);
        List<InvoiceRow> unpaid = new ArrayList<>();
        List<InvoiceRow> issued = invoices.list(owner, month, null, null, null, 0, 100).items();
        for (int i = 0; i < issued.size(); i++) {
            InvoiceRow invoice = issued.get(i);
            if (invoice.studentName().equals(STUDENT_NAME)) {
                continue;
            }
            switch (i % 4) {
                case 0, 1 -> transfer(owner, invoice.total(), invoice.code(), Delivery.ONCE);
                case 2 -> payments.record(owner, invoice.id(), new RecordPaymentRequest(PaymentMethod.CASH,
                        BigDecimal.valueOf(300_000).min(invoice.total()), BusinessTime.today(),
                        "Đóng trước một phần tại lớp", invoice.remaining()));
                default -> unpaid.add(invoice);
            }
        }
        transfer(owner, BigDecimal.valueOf(500_000), unpaid.get(0).code(), Delivery.ONCE);
        transfer(owner, unpaid.get(1).total(), "chuyen tien hoc cho con", Delivery.ONCE);
        transfer(owner, unpaid.get(2).total(), unpaid.get(2).code(), Delivery.LOST);
    }

    private void transfer(CurrentUser owner, BigDecimal amount, String content, Delivery delivery) {
        gateway.transfer(owner, new TestTransferRequest(amount, content, delivery));
    }

    private static AttendanceRecord record(SheetRow row, int number) {
        return switch (number) {
            case 0 -> new AttendanceRecord(row.enrollmentId(), AttendanceStatus.ABSENT_EXCUSED, null, "Mẹ báo ốm");
            case 1 -> new AttendanceRecord(row.enrollmentId(), AttendanceStatus.ABSENT_UNEXCUSED, null, null);
            case 2 -> new AttendanceRecord(row.enrollmentId(), AttendanceStatus.LATE, 10, null);
            default -> new AttendanceRecord(row.enrollmentId(), AttendanceStatus.PRESENT, null, null);
        };
    }
}
