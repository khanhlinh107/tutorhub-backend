package com.tutorhub.learning.entity;

import com.tutorhub.common.entity.BaseEntity;
import com.tutorhub.common.text.SearchText;
import com.tutorhub.studyclass.entity.StudyClass;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.util.UUID;

/** One file in the library of a class. */
@Entity
@Table(name = "materials")
public class Material extends BaseEntity {

    @Column(name = "org_id", nullable = false, updatable = false)
    private UUID orgId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "class_id", nullable = false, updatable = false)
    private StudyClass studyClass;

    @Column(name = "title", nullable = false, length = 200)
    private String title;

    @Column(name = "description", length = 500)
    private String description;

    @Column(name = "search_text", nullable = false, length = 1000)
    private String searchText;

    @Column(name = "added_by", nullable = false, updatable = false)
    private UUID addedBy;

    protected Material() {
    }

    public Material(StudyClass studyClass, UUID addedBy, String title, String description) {
        this.orgId = studyClass.getOrgId();
        this.studyClass = studyClass;
        this.addedBy = addedBy;
        setDetails(title, description);
    }

    public final void setDetails(String newTitle, String newDescription) {
        title = newTitle;
        description = newDescription;
        searchText = SearchText.of(newTitle, newDescription);
    }

    public UUID getOrgId() {
        return orgId;
    }

    public StudyClass getStudyClass() {
        return studyClass;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public UUID getAddedBy() {
        return addedBy;
    }
}
