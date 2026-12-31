package com.tutorhub.learning.repository;

import com.tutorhub.learning.entity.Material;
import java.util.Collection;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface MaterialRepository extends JpaRepository<Material, UUID> {

    /** @param pattern see SearchText#containsPattern */
    @EntityGraph(attributePaths = "studyClass")
    @Query("""
            select m from Material m
            where m.orgId = :orgId and m.studyClass.id in :classIds and m.searchText like :pattern escape '\\'""")
    Page<Material> search(UUID orgId, Collection<UUID> classIds, String pattern, Pageable page);

    @EntityGraph(attributePaths = "studyClass")
    Optional<Material> findByIdAndOrgId(UUID id, UUID orgId);
}
