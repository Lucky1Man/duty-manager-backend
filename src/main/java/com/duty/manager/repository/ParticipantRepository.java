package com.duty.manager.repository;

import com.duty.manager.entity.Participant;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

/** The role is fetched in the same select: it is always needed (authorities, DTO) and was a second query. */
@Repository
public interface ParticipantRepository extends JpaRepository<Participant, UUID> {

    /** Runs on every authenticated request (JwtAuthenticationFilter). */
    @EntityGraph(attributePaths = "role")
    Optional<Participant> findByEmail(String email);

    @Override
    @EntityGraph(attributePaths = "role")
    Page<Participant> findAll(Pageable pageable);

}
