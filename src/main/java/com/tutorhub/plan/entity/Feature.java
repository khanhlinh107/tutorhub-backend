package com.tutorhub.plan.entity;

/** Paid features and the lowest plan that includes them (docs/design/plans.md section 2). */
public enum Feature {
    EXCEL(PlanCode.PREMIUM),
    ADVANCED_REPORTS(PlanCode.PREMIUM),
    PROGRESS_CHARTS(PlanCode.PREMIUM),
    EXTERNAL_NOTIFICATIONS(PlanCode.PREMIUM),
    MULTI_TEACHER(PlanCode.BUSINESS),
    ROOMS(PlanCode.BUSINESS);

    private final PlanCode minimumPlan;

    Feature(PlanCode minimumPlan) {
        this.minimumPlan = minimumPlan;
    }

    public boolean includedIn(PlanCode plan) {
        return plan.compareTo(minimumPlan) >= 0;
    }
}
