package com.duty.manager.repository;

import com.duty.manager.entity.ExecutionFact;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;

import java.util.UUID;

@Repository
public interface ExecutionFactRepository extends JpaRepository<ExecutionFact, UUID> {

    /*
     * The range queries fetch the executor and the template of every fact in the same select (joins on to-one
     * links, so paging stays in the database). Without it, each distinct executor and template of a page was
     * loaded by its own select. Testimonies are batch-loaded, see ExecutionFact.testimonies.
     */

    @EntityGraph(attributePaths = {"executor", "template"})
    @Query("select f from ExecutionFact f "
            + "where f.startTime >= :from and f.startTime <= :to or f.finishTime >= :from and f.finishTime <= :to")
    Page<ExecutionFact> getAllInRange(@Param("from") LocalDateTime from, @Param("to") LocalDateTime to,
                                      Pageable pageable);

    @EntityGraph(attributePaths = {"executor", "template"})
    @Query("select f from ExecutionFact f "
            + "where (f.startTime >= :from and f.startTime <= :to or"
            + " f.finishTime >= :from and f.finishTime <= :to) and f.executor.id = :participantId")
    Page<ExecutionFact> getAllInRangeForParticipant(@Param("from") LocalDateTime from,
                                                    @Param("to") LocalDateTime to,
                                                    @Param("participantId") UUID participantId,
                                                    Pageable pageable);

    @EntityGraph(attributePaths = {"executor", "template"})
    @Query("select f from ExecutionFact f where f.finishTime >= :from and f.finishTime <= :to")
    Page<ExecutionFact> getAllFinishedInRange(@Param("from") LocalDateTime from, @Param("to") LocalDateTime to,
                                              Pageable pageable);

    @EntityGraph(attributePaths = {"executor", "template"})
    @Query("select f from ExecutionFact f where f.finishTime >= :from and f.finishTime <= :to and f.executor.id = :participantId")
    Page<ExecutionFact> getAllFinishedInRangeForParticipant(@Param("from") LocalDateTime from,
                                                            @Param("to") LocalDateTime to,
                                                            @Param("participantId") UUID participantId,
                                                            Pageable pageable);

    @EntityGraph(attributePaths = {"executor", "template"})
    @Query("select f from ExecutionFact f where f.startTime >= :from and f.startTime <= :to and f.finishTime is null")
    Page<ExecutionFact> getAllActiveInRange(@Param("from") LocalDateTime from, @Param("to") LocalDateTime to,
                                            Pageable pageable);

    @EntityGraph(attributePaths = {"executor", "template"})
    @Query("select f from ExecutionFact f where f.startTime >= :from and f.startTime <= :to and f.executor.id = :participantId and f.finishTime is null")
    Page<ExecutionFact> getAllActiveInRangeForParticipant(@Param("from") LocalDateTime from,
                                                          @Param("to") LocalDateTime to,
                                                          @Param("participantId") UUID participantId,
                                                          Pageable pageable);

}
