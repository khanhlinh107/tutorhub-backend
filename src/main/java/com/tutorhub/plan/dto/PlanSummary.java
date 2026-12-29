package com.tutorhub.plan.dto;

import com.tutorhub.plan.entity.Feature;
import com.tutorhub.plan.entity.PlanCode;
import java.time.Instant;
import java.util.List;

/** Current plan of an organization. {@code endsAt} is null for Free; a null limit means unlimited. */
public record PlanSummary(PlanCode code, Instant endsAt, Integer maxClasses, Integer maxStudents, List<Feature> features) {
}
