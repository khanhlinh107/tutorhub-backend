package com.tutorhub.schedule.service;

import com.tutorhub.studyclass.entity.StudyClass;
import java.time.LocalDate;
import java.util.List;

/**
 * Published in the changing transaction, while the class is locked, when lessons planned for these days are added or
 * removed. A listener that throws refuses the change. Make-up lessons are not part of the plan.
 */
public record LessonPlanChanged(StudyClass studyClass, List<LocalDate> days) {
}
