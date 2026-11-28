package com.duty.manager.repository;

import com.duty.manager.entity.Template;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface TemplateRepository extends JpaRepository<Template, UUID> {

    Optional<Template> findByName(String name);

    /** Most similar names first. Pass an unsorted Pageable: the order is part of the query. */
    @Query(
            nativeQuery = true,
            value = """
                    SELECT id, name, description, version
                    FROM templates
                    WHERE word_similarity(name, :name) >= 0.1
                    ORDER BY word_similarity(name, :name) DESC, name ASC, id ASC
                    """,
            countQuery = """
                    SELECT count(*)
                    FROM templates
                    WHERE word_similarity(name, :name) >= 0.1
                    """
    )
    Page<Template> fuzzySearchByName(@Param("name") String name, Pageable pageable);

}
