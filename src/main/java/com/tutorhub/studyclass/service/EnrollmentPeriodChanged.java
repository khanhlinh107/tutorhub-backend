package com.tutorhub.studyclass.service;

import com.tutorhub.studyclass.entity.Enrollment;

/** Published in the changing transaction, so a listener that throws refuses the new dates. */
public record EnrollmentPeriodChanged(Enrollment enrollment) {
}
