package com.duty.manager.service.impl;

import com.duty.manager.dto.GetTestimonyDTO;
import com.duty.manager.dto.PageResponse;
import com.duty.manager.entity.ExecutionFact;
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
import org.springframework.data.domain.Page;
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
        ExecutionFact fact = executionFactRepository.findById(executionFactId).orElseThrow(() -> notFound(executionFactId));
        if (fact.getExecutor().getId().equals(witnessId)) {
            throw new ServiceException("You can not testify your own execution fact", HttpStatus.FORBIDDEN);
        }
        if (testimonyRepository.findByExecutionFactIdAndWitnessId(executionFactId, witnessId).isPresent()) {
            throw new ServiceException("You have already testified execution fact %s".formatted(executionFactId),
                    HttpStatus.CONFLICT);
        }
        return testimonyRepository.save(
                Testimony.builder()
                        .withExecutionFact(fact)
                        .withWitness(participantRepository.getReferenceById(witnessId))
                        .withTimestamp(timeService.utcNow())
                        .build()
        ).getId();
    }

    @Override
    public PageResponse<GetTestimonyDTO> getTestimoniesForExecutionFact(UUID executionFactId, Integer page,
                                                                        Integer pageSize) {
        Page<Testimony> testimonies =
                testimonyRepository.findAllByExecutionFactId(executionFactId, PageRequest.of(page, pageSize, ORDER));
        // A testimony references its fact (foreign key), so only an empty page needs the existence check.
        if (testimonies.isEmpty() && !executionFactRepository.existsById(executionFactId)) {
            throw notFound(executionFactId);
        }
        return PageResponse.of(testimonies, testimony -> super.mapToDto(testimony, GetTestimonyDTO.class, Role.GUEST));
    }

    private static ServiceException notFound(UUID executionFactId) {
        return new ServiceException("Execution fact %s not found".formatted(executionFactId), HttpStatus.NOT_FOUND);
    }

}
