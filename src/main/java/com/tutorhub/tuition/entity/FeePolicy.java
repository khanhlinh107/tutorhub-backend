package com.tutorhub.tuition.entity;

import com.tutorhub.common.entity.BaseEntity;
import com.tutorhub.studyclass.entity.StudyClass;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.UUID;

/** The price of a class from one month on, until a policy with a later month takes over. */
@Entity
@Table(name = "fee_policies")
public class FeePolicy extends BaseEntity {

    @Column(name = "org_id", nullable = false, updatable = false)
    private UUID orgId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "class_id", nullable = false, updatable = false)
    private StudyClass studyClass;

    @Embedded
    private FeeTerms terms;

    @Column(name = "effective_from", nullable = false, updatable = false)
    private LocalDate effectiveFrom;

    protected FeePolicy() {
    }

    public FeePolicy(StudyClass studyClass, YearMonth from) {
        this.orgId = studyClass.getOrgId();
        this.studyClass = studyClass;
        this.effectiveFrom = from.atDay(1);
    }

    public StudyClass getStudyClass() {
        return studyClass;
    }

    public FeeTerms getTerms() {
        return terms;
    }

    public void setTerms(FeeTerms terms) {
        this.terms = terms;
    }

    public YearMonth getFrom() {
        return YearMonth.from(effectiveFrom);
    }
}
