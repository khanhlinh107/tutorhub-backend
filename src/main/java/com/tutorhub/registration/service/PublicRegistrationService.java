package com.tutorhub.registration.service;

import com.tutorhub.common.exception.ApiException;
import com.tutorhub.common.exception.NotFoundException;
import com.tutorhub.common.security.SecureTokens;
import com.tutorhub.common.text.SearchText;
import com.tutorhub.email.EmailMessage;
import com.tutorhub.organization.entity.AccessStatus;
import com.tutorhub.organization.entity.Organization;
import com.tutorhub.organization.repository.OrganizationRepository;
import com.tutorhub.registration.dto.RegistrationDtos.AdmissionsPage;
import com.tutorhub.registration.dto.RegistrationDtos.OpenClass;
import com.tutorhub.registration.dto.RegistrationDtos.SubmitRegistration;
import com.tutorhub.registration.dto.RegistrationDtos.VerifiedRegistration;
import com.tutorhub.registration.entity.RegistrationRequest;
import com.tutorhub.registration.entity.RegistrationStatus;
import com.tutorhub.registration.repository.RegistrationRequestRepository;
import com.tutorhub.studyclass.entity.StudyClass;
import com.tutorhub.studyclass.repository.StudyClassRepository;
import com.tutorhub.studyclass.service.ClassService;
import com.tutorhub.tuition.dto.FeeDtos.CurrentFee;
import com.tutorhub.tuition.service.FeePolicyService;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The admissions page of an organization. Callers are anonymous, so answers never reveal who is registered. */
@Service
@Transactional(readOnly = true)
public class PublicRegistrationService {

    private static final Duration TTL = Duration.ofDays(3);

    private final OrganizationRepository organizations;
    private final StudyClassRepository classes;
    private final ClassService classService;
    private final FeePolicyService fees;
    private final RegistrationRequestRepository registrations;
    private final ApplicationEventPublisher events;
    private final String frontendUrl;

    public PublicRegistrationService(OrganizationRepository organizations, StudyClassRepository classes,
            ClassService classService, FeePolicyService fees, RegistrationRequestRepository registrations,
            ApplicationEventPublisher events, @Value("${app.frontend-url}") String frontendUrl) {
        this.organizations = organizations;
        this.classes = classes;
        this.classService = classService;
        this.fees = fees;
        this.registrations = registrations;
        this.events = events;
        this.frontendUrl = frontendUrl;
    }

    public AdmissionsPage openClasses(String slug) {
        Organization org = organization(slug);
        Map<UUID, Long> sizes = classService.sizes(org.getId());
        Map<UUID, CurrentFee> prices = fees.current(org.getId()).stream()
                .collect(Collectors.toMap(CurrentFee::classId, f -> f));
        return new AdmissionsPage(org.getName(), classes.findByOrgIdOrderByName(org.getId()).stream()
                .filter(StudyClass::acceptsRegistrations)
                .map(c -> new OpenClass(c.getId(), c.getName(), c.getSubject(), c.getEnrollmentInfo(),
                        Math.max(0, c.getCapacity() - sizes.getOrDefault(c.getId(), 0L)), prices.get(c.getId())))
                .toList());
    }

    /**
     * Stores the request until the contact opens the emailed link. The class is locked, so the same family
     * submitting twice at once still ends with one request.
     */
    @Transactional
    public void submit(String slug, SubmitRegistration request) {
        Organization org = organization(slug);
        StudyClass studyClass = classes.findForUpdateByIdAndOrgId(request.classId(), org.getId())
                .filter(StudyClass::acceptsRegistrations)
                .orElseThrow(() -> ApiException.conflict("ADMISSIONS_CLOSED", "The class does not take registrations"));
        Instant now = Instant.now();
        registrations.deleteExpired(studyClass.getId(), now);

        String email = request.email().strip().toLowerCase(Locale.ROOT);
        String studentName = request.studentName().strip();
        RegistrationRequest registration = registrations
                .findForUpdateByStudyClassIdAndContactEmailAndStudentKeyAndOpenMarkerTrue(studyClass.getId(), email,
                        SearchText.normalize(studentName))
                .orElseGet(() -> new RegistrationRequest(studyClass, email));
        if (registration.getStatus() != RegistrationStatus.UNVERIFIED) {
            sendAlreadyReceived(org, studyClass, email);
            return;
        }
        String raw = SecureTokens.generate();
        registration.setDetails(studentName, request.dateOfBirth(), request.guardianName().strip(),
                request.relationship(), request.phone() == null ? null : request.phone().replaceAll("[ .-]", ""));
        registration.setVerification(SecureTokens.hash(raw), now.plus(TTL));
        registrations.save(registration);
        sendVerification(org, studyClass, email, raw);
    }

    /** Opening the link again gives the same answer, because mail scanners and reloads repeat it. */
    @Transactional
    public VerifiedRegistration verify(String slug, String rawToken) {
        Organization org = organization(slug);
        Instant now = Instant.now();
        RegistrationRequest registration = registrations
                .findForUpdateByVerifyTokenHashAndOrgId(SecureTokens.hash(rawToken), org.getId())
                .filter(r -> r.getStatus() != RegistrationStatus.UNVERIFIED || r.getVerifyExpiresAt().isAfter(now))
                .orElseThrow(() -> ApiException.badRequest("INVALID_TOKEN", "The link is invalid or expired"));
        if (registration.getStatus() == RegistrationStatus.UNVERIFIED) {
            registration.confirmContact(now);
        }
        return new VerifiedRegistration(org.getName(), registration.getStudyClass().getName(),
                registration.getStudentName());
    }

    private Organization organization(String slug) {
        return organizations.findBySlugAndStatus(slug, AccessStatus.ACTIVE)
                .orElseThrow(() -> new NotFoundException("Organization not found"));
    }

    /** Names typed by the visitor stay out of the email, so the form cannot send text to strangers. */
    private void sendVerification(Organization org, StudyClass studyClass, String email, String raw) {
        events.publishEvent(new EmailMessage(email, "TutorHub - Xác nhận đăng ký học", """
                Có người vừa dùng địa chỉ này để đăng ký lớp "%s" tại "%s".

                Mở liên kết sau để xác nhận và gửi đăng ký. Liên kết có hiệu lực 3 ngày:
                %s/enroll/%s/verify#token=%s

                Nếu không phải bạn, hãy bỏ qua email. Đăng ký chưa xác nhận sẽ không được gửi đi."""
                .formatted(studyClass.getName(), org.getName(), frontendUrl, org.getSlug(), raw)));
    }

    private void sendAlreadyReceived(Organization org, StudyClass studyClass, String email) {
        events.publishEvent(new EmailMessage(email, "TutorHub - Đăng ký đã được nhận", """
                Đăng ký lớp "%s" tại "%s" từ địa chỉ này đã được nhận trước đó và đang chờ xử lý.

                Bạn không cần gửi lại. Đơn vị sẽ báo kết quả qua email này."""
                .formatted(studyClass.getName(), org.getName())));
    }
}
