package com.duty.manager.service.impl;

import com.duty.manager.dto.GetTestimonyDTO;
import com.duty.manager.dto.PageResponse;
import com.duty.manager.entity.Role;
import com.duty.manager.entity.Testimony;
import com.duty.manager.repository.ExecutionFactRepository;
import com.duty.manager.repository.ParticipantRepository;
import com.duty.manager.repository.TestimonyRepository;
import com.duty.manager.service.ServiceException;
import com.duty.manager.service.TestimonyService;
import com.duty.manager.service.TimeService;
import jakarta.transaction.Transactional;
import org.modelmapper.ModelMapper;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
@Transactional
public class TestimonyServiceImpl extends RoleBasedMappingService implements TestimonyService {

    private static final Sort ORDER = Sort.by("timestamp", "id");

    private final TimeService timeService;
    private final TestimonyRepository testimonyRepository;
    private final ParticipantRepository participantRepository;
    private final ExecutionFactRepository executionFactRepository;

    public TestimonyServiceImpl(ModelMapper modelMapper,
                                TimeService timeService,
                                TestimonyRepository testimonyRepository,
                                ParticipantRepository participantRepository,
                                ExecutionFactRepository executionFactRepository) {
        super(modelMapper);
        this.timeService = timeService;
        this.testimonyRepository = testimonyRepository;
        this.participantRepository = participantRepository;
        this.executionFactRepository = executionFactRepository;
    }

    @Override
    public UUID testifyExecutionFact(UUID executionFactId, Authentication authentication) {
        UUID witnessId = participantRepository.findByEmail(authentication.getName())
                .orElseThrow(() -> new ServiceException("Participant %s not found".formatted(authentication.getName()),
                        HttpStatus.NOT_FOUND))
                .getId();
        if (!executionFactRepository.existsById(executionFactId)) {
            throw new ServiceException("Execution fact %s not found".formatted(executionFactId), HttpStatus.NOT_FOUND);
        }
        if (testimonyRepository.findByExecutionFactIdAndWitnessId(executionFactId, witnessId).isPresent()) {
            throw new ServiceException("You have already testified execution fact %s".formatted(executionFactId),
                    HttpStatus.CONFLICT);
        }
        return testimonyRepository.save(
                Testimony.builder()
                        .withExecutionFact(executionFactRepository.getReferenceById(executionFactId))
                        .withWitness(participantRepository.getReferenceById(witnessId))
                        .withTimestamp(timeService.utcNow())
                        .build()
        ).getId();
    }

    /** An unknown fact has no testimonies, so the page is empty (kept as current behavior). */
    @Override
    public PageResponse<GetTestimonyDTO> getTestimoniesForExecutionFact(UUID executionFactId, Integer page,
                                                                        Integer pageSize) {
        return PageResponse.of(
                testimonyRepository.findAllByExecutionFactId(executionFactId, PageRequest.of(page, pageSize, ORDER)),
                testimony -> super.mapToDto(testimony, GetTestimonyDTO.class, Role.GUEST));
    }

}
