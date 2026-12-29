package com.tutorhub.plan.repository;

import com.tutorhub.plan.entity.Plan;
import com.tutorhub.plan.entity.PlanCode;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PlanRepository extends JpaRepository<Plan, PlanCode> {
}
