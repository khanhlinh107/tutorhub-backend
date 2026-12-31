# Changelog

## Unreleased
- Homework (FR15, FR16): assignments with files, drafts and deadlines, handing in again, late work marked with the minutes,
  grading with feedback, and grades that students see only after they are published.
  Decision: one row per student and assignment. Handing in again replaces the work and removes a grade nobody has seen,
  because the teacher only grades the last version. The planned row per attempt would keep files that nobody opens; the audit
  log still has the time and the file names of every attempt.
  Decision: an overdue assignment accepts work until the teacher closes it, but work that is already in can only be replaced
  until the deadline.
- Class materials (FR17) and files: only people of the class can download them, and leaving the class ends that at once. What
  a student handed in stays readable for the student.
  Decision: files go through the API instead of public or signed links, so every download checks the current permissions.
  Decision: files are kept on disk, or in the database for hosts without a lasting disk (`APP_FILES_STORE`). A storage service
  such as S3 would need another account; `FileStorage` is the place to add it.
- Student portal (FR14): timetable, monthly attendance, homework and materials of one student.
- Bank transfers (FR12): a webhook for payment notifications, automatic matching with invoices, a list of transfers for the
  owner to decide on, fetching lost notifications, and a test gateway that behaves like a real one.
  Decision: money is recorded without asking only when the transfer names exactly one issued invoice, pays exactly what is
  owed, and the owner has not recorded the same amount by hand. A wrong guess would hide a debt; a question costs one click.
  Decision: one transfer may pay several invoices, because parents of two children pay once. Cancelling such a payment gives
  the money back to the transfer instead of losing it.
  Decision: the planned columns for a secret and for the raw notification are left out. The key of the test gateway is derived
  from the server's secret, and a stored notification would only repeat personal data. Both can come with a real gateway.
- Tuition (FR09, FR10): prices per class from a month on, discounts per student, monthly invoices for many classes at once
  with a preview, drafts, corrections of earlier months, cancelling, and debts. The five examples of the design are tests.
  Decision: an invoice stores its own copy of the price, the discount and the lessons instead of pointing at a price version
  and item rows as first planned, so no later change can reach an issued invoice. Corrections have their own table.
  Decision: after the invoices of a month are issued, its lessons can no longer be added or removed, because their number
  decides the price of each one. Attendance can still change; the difference goes into the next invoice.
- Payments (FR11): cash and transfers recorded by hand, in parts if needed, numbered receipts, and a VietQR code per
  invoice. The QR text is built here and checked against the examples of the NAPAS specification, so account numbers never
  go to a picture service.
  Decision: a payment is never changed or deleted, only cancelled with a reason, and its receipt number is not used again.
  Decision: recording a payment names the debt the owner saw (`expectedRemaining`), so a double click or two open windows
  cannot record the same money twice.
- The admissions page shows the price of a class.
- Deployment (IOC 944): Docker image, Compose file with automatic HTTPS, Render blueprint, smoke test, CI and
  [guide](../docs/deploy.md). Decision: the image contains the website, pinned to a frontend commit, so one address serves
  both and cookies stay SameSite=Strict. The alternative, a separate static site, needs CORS and a second deployment.
  Decision: the JVM runs with an AOT cache and only the C1 compiler, because the free server has 0.1 CPU. Starting then
  took 8 s of CPU time instead of 41 s on the development computer. The heap starts at 25 % of the memory, because with
  the default of 8 MB on a 512 MB server Java cannot load the cache and exits; building the image checks this.
- Sample center for demos, created when `APP_DEMO_PASSWORD` is set.
- Behind a proxy, rate limits now count per visitor. Before, all visitors shared one limit.
- The `prod` profile can print emails (`APP_MAIL_MODE=log`) for a demo without a mail account; the default stays `smtp`,
  which now refuses to start without `SMTP_HOST` and `APP_MAIL_FROM`.
- `mvnw` is executable on Linux and macOS.
- Attendance (FR08): one save per lesson for the whole class, corrections with a reason and a log, a monthly table with
  percentages, and make-up lessons for students absent with permission.
  Decision: a lesson and its make-up lesson count once in the percentage. Enrollment dates that would leave out an attended
  lesson are refused (409 `ATTENDED_OUTSIDE_PERIOD`), because that lesson would never be charged.
- Timetable (FR07): weekly schedules, extra lessons, moving, cancelling, restoring and make-up lessons. A busy teacher, room
  or class is refused with the overlapping lessons and with free rooms and teachers.
  Decision: lessons are stored rows, created with the schedule (at most one year). Changing a schedule replaces only what has
  not been held and keeps cancelled holidays, moved lessons and make-up links. Closing a class cancels its later lessons.
- `ApiError` has an optional `details` field; so far only `SCHEDULE_CONFLICT` uses it.
- Online admissions (FR06): the owner opens a class for registration, families apply on `/enroll/{slug}` without an
  account and confirm by email, and the owner approves, waitlists or rejects.
  Decision: a request is hidden until its email link is opened, so the form cannot fill the list with fake requests or
  send typed text to strangers. Approval creates the student, guardian link and enrollment in one transaction, and asks
  which student it is when the name is already known.
- Excel import of students and guardians (FR22, Premium and Business), with a template and a check before importing.
  Decision: all or nothing. Every wrong row is reported, and nothing is imported until the file is correct, so a
  corrected file can be sent again without creating anyone twice.
- New dependency: Apache POI (`poi-ooxml`), to read and write `.xlsx`.
- Students, guardians, classes, teacher assignment and enrollments (FR04, FR05). Leaving a class ends the enrollment and
  keeps it as history. A full class refuses new students; the owner raises the capacity to admit more.
- Plan limits on classes and students are enforced (409 `PLAN_LIMIT_REACHED`), also for simultaneous requests.
- Invitations for parents and students open the invited profile. Changing a guardian's email cancels the old invitation.
- Tests: `@PostgresTest` runs a test class on a real PostgreSQL.
- Accounts: register, email verification, login, refresh, logout, password reset, invitations, organization switching.
- Organizations: settings, bank account, small class / center model. Teachers and rooms for centers on Business.
- Platform: SUPER_ADMIN lists organizations and activates plans; first admin comes from `APP_ADMIN_EMAIL/PASSWORD`.
- Breaking: `APP_JWT_SECRET` is required outside the `dev` profile; unlisted endpoints are denied.
- New dependencies: `spring-security-oauth2-jose` (JWT), `spring-boot-starter-mail`, and `embedded-postgres` (tests only,
  so tenant isolation also runs on a real PostgreSQL).
- Design docs: multi-tenant ERD, 5-role permission matrix, tuition rules with 5 worked examples (IOC 938).
  Decision: shared schema with `org_id` plus composite foreign keys, so cross-tenant links fail in the database too.
- Design: Free (0đ), Premium (99.000đ), Business (299.000đ) monthly plans, attached to the organization.
  Decision: VietQR auto-confirmation and fee reminders are free; the AI assistant is out of scope; MVP activates plans manually.

## 0.1.0 – 2026-12-28
- Initial runnable base code (T01 / IOC task "Tạo base code").
