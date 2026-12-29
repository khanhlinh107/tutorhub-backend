package com.tutorhub.plan.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;

/** Catalogue row, seeded by Flyway. A null limit means unlimited. */
@Entity
@Table(name = "plans")
public class Plan {

    @Id
    @Enumerated(EnumType.STRING)
    @Column(name = "code", nullable = false, length = 20)
    private PlanCode code;

    @Column(name = "name", nullable = false, length = 40)
    private String name;

    @Column(name = "monthly_price", nullable = false)
    private BigDecimal monthlyPrice;

    @Column(name = "max_classes")
    private Integer maxClasses;

    @Column(name = "max_students")
    private Integer maxStudents;

    protected Plan() {
    }

    public PlanCode getCode() {
        return code;
    }

    public String getName() {
        return name;
    }

    public BigDecimal getMonthlyPrice() {
        return monthlyPrice;
    }

    public Integer getMaxClasses() {
        return maxClasses;
    }

    public Integer getMaxStudents() {
        return maxStudents;
    }
}
