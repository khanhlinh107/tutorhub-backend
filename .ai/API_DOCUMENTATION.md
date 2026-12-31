# API Documentation

Live contract: `/v3/api-docs` (Swagger UI `/swagger-ui.html`). Full planned list (API001–API115) is in the
project plan sheet, tab "API & Swagger".

| Method | Path | Auth | Description |
|---|---|---|---|
| GET | `/api/health`, `/actuator/health` | Public | Liveness |
| GET | `/actuator/health/readiness` | Public | 200 when start-up has finished; used by the hosting service |
| POST | `/api/auth/register` | Public | Create OWNER + first organization, send verification email |
| POST | `/api/auth/resend-verification` | Public | Always 202 |
| POST | `/api/auth/verify-email` | Public | `{token}` |
| POST | `/api/auth/login` | Public | Access token in body, refresh token in HttpOnly cookie `tutorhub_refresh` |
| POST | `/api/auth/refresh` | Cookie | Rotate the refresh token |
| POST | `/api/auth/logout` | Cookie | Revoke the session |
| POST | `/api/auth/forgot-password`, `/api/auth/reset-password` | Public | Reset by one-time link; ends all sessions |
| POST | `/api/auth/invitations/preview`, `/api/auth/invitations/accept` | Public | Uses the emailed token |
| POST | `/api/auth/switch-organization` | JWT + cookie | `{membershipId}` |
| GET | `/api/users/me` | JWT | Profile, current organization, plan, memberships |
| GET, PATCH | `/api/organization` | OWNER | Name, model, bank account, plan, usage |
| GET | `/api/teachers` | OWNER, Business center | List teachers |
| PATCH | `/api/teachers/{id}/status` | OWNER, Business center | `ACTIVE` / `LOCKED` |
| GET, POST | `/api/teachers/invitations` | OWNER, Business center | List open / send |
| DELETE | `/api/teachers/invitations/{id}` | OWNER, Business center | Cancel |
| GET, POST | `/api/rooms` | OWNER, Business center | List / create |
| PATCH | `/api/rooms/{id}` | OWNER, Business center | Rename, resize, archive |
| GET | `/api/students?q&status&page&size` | OWNER, TEACHER, PARENT, STUDENT | Only students the caller may see |
| GET | `/api/students/{id}` | same | Enrollment history; `guardians` and `account` only for OWNER |
| POST, PATCH | `/api/students`, `/api/students/{id}` | OWNER | Create; `{profile?, status?}` |
| POST, DELETE | `/api/students/{id}/guardians`, `.../guardians/{guardianId}` | OWNER | Link `{guardianId}` or `{profile}`; end the link |
| POST | `/api/students/{id}/invitation` | OWNER | `{email}` |
| GET, POST | `/api/guardians?q&status&page&size` | OWNER | Search / create |
| PATCH | `/api/guardians/{id}` | OWNER | `{profile?, status?}` |
| POST | `/api/guardians/{id}/invitation` | OWNER | Uses the email in the profile |
| GET | `/api/classes`, `/api/classes/{id}`, `/api/classes/{id}/enrollments` | OWNER, assigned TEACHER | Class, size, current and past students |
| POST, PATCH | `/api/classes`, `/api/classes/{id}` | OWNER | `{details, status?}`; PATCH also takes `admissions {open, info}`, 409 `CLASS_NOT_ACTIVE` |
| POST, DELETE | `/api/classes/{id}/teachers`, `.../teachers/{teacherId}` | OWNER, Business center | Assign / unassign |
| POST | `/api/classes/{id}/enrollments` | OWNER | `{studentId, startDate?}`; 409 `CLASS_FULL`, `ALREADY_ENROLLED` |
| PATCH | `/api/classes/{id}/enrollments/{enrollmentId}` | OWNER | `{startDate}`, `{status: "WITHDRAWN", endDate?}` or `{discount: {type: NONE \| PERCENT \| AMOUNT, value?}}`. Teachers get `discount: null` |
| GET, POST | `/api/classes/{id}/schedules` | OWNER, assigned TEACHER | List running schedules; create `{daysOfWeek[], startTime, endTime, from, to, teacherId?, roomId?}` and all its lessons |
| GET | `/api/classes/{id}/schedule-options` | same | Teachers and rooms a lesson may use |
| PATCH | `/api/schedules/{id}` | same | `{from, change?: {dayOfWeek, startTime, endTime, teacherId?, roomId?}}`; without `change` the schedule stops. Returns `{created, removed, kept}` |
| GET | `/api/sessions?from&to&classId`, `/api/sessions/{id}` | same | Lessons, at most 62 days. Dates and times are Vietnam local |
| POST | `/api/classes/{id}/sessions` | same | Extra lesson `{date, startTime, endTime, teacherId?, roomId?}` |
| PATCH | `/api/sessions/{id}` | same | `{slot}` moves, `{status: "CANCELLED", reason?}` cancels, `{status: "SCHEDULED"}` restores; 409 `SESSION_HELD` |
| POST | `/api/sessions/{id}/makeup` | same | Make-up lesson of a cancelled lesson, or for students absent with permission; 409 `MAKEUP_EXISTS`, `MAKEUP_NOT_NEEDED` |
| GET, PUT | `/api/sessions/{id}/attendance` | same | `{version, records[{enrollmentId, status, lateMinutes?, note?}], reason?}`. First save needs every student; 409 `ATTENDANCE_CHANGED` when `version` is old; 400 `REASON_REQUIRED` for changing an earlier day |
| GET | `/api/classes/{id}/attendance?month=yyyy-MM` | same | Lessons and statuses of a month, percentage per student |
| GET | `/api/fee-policies` | OWNER | This month's price of every class that has one |
| GET, PATCH | `/api/classes/{id}/fee-policy` | OWNER | `{from: yyyy-MM, feeType: MONTHLY \| PER_SESSION, unitPrice, excusedAbsenceRule: DEDUCT \| CHARGE}`; 409 `PERIOD_ALREADY_ISSUED` |
| GET | `/api/invoices/preview?month=yyyy-MM` | OWNER | What would be issued per class, with a state: READY, NO_FEE, ATTENDANCE_MISSING, NOTHING_TO_ISSUE; 409 `PERIOD_NOT_FINISHED` |
| GET | `/api/invoices/preview/{classId}?month` | OWNER | The same for one class, per student with the lessons behind each amount |
| POST | `/api/invoices/batch` | OWNER | `{month, classIds[], dueDate, publish, expectedTotal}`; `publish: false` saves drafts. Repeating it creates nothing twice. 409 `BATCH_NOT_READY` (with the classes in `details`), `INVOICES_CHANGED` when the total is no longer `expectedTotal` |
| GET | `/api/invoices?month&classId&state&q&page&size` | OWNER | Totals, counts per state and a page of invoices. Without `month`: everything that is still owed |
| GET | `/api/invoices/{id}` | OWNER | The whole calculation, corrections in both directions, payments, what is owed, and `transfer` with the text of the VietQR code (null when nothing is owed or there is no bank account) |
| PATCH | `/api/invoices/{id}` | OWNER | `{dueDate}` or `{status: "CANCELLED", reason}`; 409 `INVOICE_NOT_ISSUED`, `INVOICE_HAS_PAYMENTS`, `INVOICE_ADJUSTED_LATER` |
| GET | `/api/students/{id}/invoices` | OWNER | All invoices of a student, newest first |
| POST | `/api/invoices/{id}/payments` | OWNER | `{method: CASH \| TRANSFER, amount, paidOn, note?, expectedRemaining}` → 201 receipt; 409 `REMAINING_CHANGED` when the debt is no longer `expectedRemaining`, 400 `PAYMENT_TOO_HIGH`, `INVALID_PAID_ON` |
| GET | `/api/payments/{id}/receipt` | OWNER | The receipt, also of a cancelled payment |
| PATCH | `/api/payments/{id}` | OWNER | `{status: "CANCELLED", reason}` for a payment recorded by mistake; 409 `PAYMENT_CANCELLED`. A bank transfer behind it waits for a decision again |
| GET | `/api/payments?month=yyyy-MM&page&size` | OWNER | Money received in a month, by the day it was paid, with the total. `recordedBy` is null when a transfer was matched automatically |
| POST | `/api/webhooks/payments/{orgId}` | Signature | Notification of the payment gateway, see below |
| GET, PATCH | `/api/payment-integration` | OWNER | `{provider, webhookPath, connectedAt, lastTransferAt}`; `{connected: true \| false}` connects or disconnects the test gateway |
| POST | `/api/payment-integration/test-transfers` | OWNER | Makes up a transfer: `{amount, content, delivery: ONCE \| TWICE \| LOST \| WRONG_SIGNATURE}` → `{results[]}`, one per notification sent; 409 `GATEWAY_NOT_CONNECTED` |
| GET | `/api/payments/reconciliation?status&page&size` | OWNER | Bank transfers that are PENDING (default), MATCHED or REJECTED, with counts |
| GET | `/api/payments/reconciliation/{id}/invoices?q` | OWNER | Unpaid invoices for a transfer, at most 20. Without `q` those that owe exactly its amount; `q` searches code, student and guardian |
| PATCH | `/api/payments/reconciliation/{id}` | OWNER | `{status: "MATCHED", invoiceId, amount}`, `{status: "REJECTED", reason}` or `{status: "PENDING"}` to take a rejection back; 409 `TRANSFER_ALREADY_HANDLED`, `REMAINING_CHANGED`, `INVOICE_NOT_ISSUED` |
| POST | `/api/payments/reconciliation/sync` | OWNER | Fetches transfers of the last 30 days whose notification got lost → `{received, matched}` |
| GET | `/api/students/{id}/lessons?from&to`, `/api/students/{id}/attendance?month=yyyy-MM` | OWNER, TEACHER, PARENT, STUDENT | Timetable with the student's attendance (at most 62 days); `{month, attended, total, late, percent}` |
| POST | `/api/files` | OWNER, TEACHER, STUDENT | Multipart `file`: PDF, Word, JPG, PNG or WebP up to 10 MB → 201 `{id, name, type, size}`. Use the id in a form within a day; 400 `FILE_TYPE_NOT_ALLOWED`, 413 `FILE_TOO_LARGE` |
| GET | `/api/files/{id}/download` | OWNER, TEACHER, PARENT, STUDENT | Only for members of the class, see [permissions](../docs/design/permissions.md) |
| GET | `/api/assignments?status&classId&page&size` | OWNER, assigned TEACHER | One status with counts of all three; handed in, expected and ungraded per assignment |
| GET | `/api/assignments/waiting` | same | Assignments with work nobody has graded |
| POST | `/api/classes/{id}/assignments` | same | `{details: {title, description, dueAt, maxScore, allowResubmit, fileIds[]}, status: DRAFT \| PUBLISHED}`; `dueAt` is Vietnam local time |
| GET, PATCH, DELETE | `/api/assignments/{id}` | same | Every student with their work; `{details?, status?}`; 409 `MAX_SCORE_LOCKED`, `ASSIGNMENT_HAS_WORK`, `CLASS_CLOSED` |
| POST | `/api/assignments/{id}/grades/publish` | same | Shows all new grades to the students; 409 `NOTHING_TO_PUBLISH` |
| GET | `/api/submissions/{id}` | same | What a student handed in |
| PATCH | `/api/submissions/{id}/grade` | same | `{attemptNo, score, feedback}`; 409 `SUBMISSION_CHANGED` when the student handed in again, 400 `SCORE_ABOVE_MAX` |
| GET | `/api/students/{id}/assignments`, `.../assignments/{assignmentId}` | OWNER, TEACHER, PARENT, STUDENT | Homework of one student: TODO, MISSED, SUBMITTED or GRADED. Scores only after they are published |
| POST | `/api/assignments/{id}/submissions` | STUDENT | `{content, fileIds[], previousAttempt}`; 409 `ASSIGNMENT_CLOSED`, `RESUBMIT_NOT_ALLOWED`, `SUBMISSION_CHANGED`, 400 `EMPTY_SUBMISSION` |
| GET | `/api/materials?classId&q&page&size` | OWNER, assigned TEACHER | Materials of the classes the caller works with |
| POST | `/api/classes/{id}/materials` | same | `{title, description, fileId}` |
| PATCH, DELETE | `/api/materials/{id}` | same | `{title, description}`; deleting removes the file for good |
| GET | `/api/students/{id}/materials?classId&q&page&size` | OWNER, TEACHER, PARENT, STUDENT | Materials of the classes the student is in now |
| GET | `/api/students/import/template` | OWNER, Premium | Empty `.xlsx` with instructions |
| POST | `/api/students/import?preview` | OWNER, Premium | Multipart `file`. 200 `{imported, students, newGuardians, errors[{row, column, code, detail}]}`; any error means nothing was imported |
| GET | `/api/public/{orgSlug}/classes` | Public | Organization name, open classes with free places and this month's price |
| POST | `/api/public/{orgSlug}/registrations` | Public, rate limited | Always 202 for an open class, also for repeated requests; 409 `ADMISSIONS_CLOSED` |
| POST | `/api/public/{orgSlug}/registrations/verify` | Public | `{token}` from the email; may be repeated |
| GET | `/api/registrations?status&page&size` | OWNER | Requests with free places and students of the same name |
| PATCH | `/api/registrations/{id}/decision` | OWNER | `{decision: APPROVE \| WAITLIST \| REJECT, studentId?, confirmNew?, startDate?, note?}`; 409 `STUDENT_MATCH_FOUND`, `REGISTRATION_DECIDED`, `CLASS_FULL`, `ALREADY_ENROLLED`, `PLAN_LIMIT_REACHED` |
| GET | `/api/admin/organizations?page&size` | SUPER_ADMIN | Operational data only |
| POST | `/api/admin/organizations/{id}/subscriptions` | SUPER_ADMIN | `{plan, months, note}` |

A busy teacher, room or class answers 409 `SCHEDULE_CONFLICT` with `details: {conflicts[{kind, name, className, dayOfWeek,
startTime, endTime, firstDate, count}], freeRooms[], freeTeachers[]}`; `className` is null when the caller may not see it.

**Payment notifications.** The body is `{id, amount, content, occurredAt}` and the header `X-Signature` is its HMAC-SHA256 in
hexadecimal, with the key of the connection. Answers: 200 `{result: MATCHED | PENDING | DUPLICATE}`; 401 `INVALID_SIGNATURE`, also
for an unknown or unconnected organization; 400 `MALFORMED_REQUEST`; 413 `BODY_TOO_LARGE` over 16 KB. In `PATCH
/api/payments/reconciliation/{id}` the `amount` is what the owner saw: the smaller of the unmatched part and the debt.

Adding or removing lessons in a month with issued invoices answers 409 `PERIOD_ALREADY_ISSUED`. Amounts are whole VND.

Errors use `ApiError`; clients should translate `code`, not `message`. Objects of another organization answer 404.
