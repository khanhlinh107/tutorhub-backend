package com.tutorhub.schedule.service;

import com.tutorhub.schedule.entity.Attendance;
import com.tutorhub.schedule.entity.ClassSession;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Lessons a student attended out of the lessons with attendance. A lesson and its make-up lesson count once, so making
 * up an absence restores the percentage.
 */
record AttendanceCount(int attended, int total) {

    static AttendanceCount of(Collection<Attendance> saved) {
        Map<UUID, Boolean> lessons = new HashMap<>();
        for (Attendance a : saved) {
            ClassSession lesson = a.getSession().getMakeupOf() == null ? a.getSession() : a.getSession().getMakeupOf();
            lessons.merge(lesson.getId(), a.getStatus().attended(), Boolean::logicalOr);
        }
        return new AttendanceCount((int) lessons.values().stream().filter(Boolean::booleanValue).count(),
                lessons.size());
    }

    /** Null without lessons. */
    Integer percent() {
        return total == 0 ? null : Math.round(attended * 100f / total);
    }
}
