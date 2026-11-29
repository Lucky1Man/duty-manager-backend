package com.duty.manager.service.impl;

import com.duty.manager.config.RequestTimeZone;
import com.duty.manager.dto.GetExecutionFactDTO;
import com.duty.manager.dto.GetTestimonyDTO;
import com.duty.manager.dto.PageResponse;
import com.duty.manager.dto.RecordExecutionFactDTO;
import com.duty.manager.entity.ExecutionFact;
import com.duty.manager.entity.Role;
import com.duty.manager.entity.Template;
import com.duty.manager.entity.Testimony;
import com.duty.manager.repository.ExecutionFactRepository;
import com.duty.manager.repository.ParticipantRepository;
import com.duty.manager.repository.TemplateRepository;
import com.duty.manager.service.ExecutionFactService;
import com.duty.manager.service.ServiceException;
import com.duty.manager.service.TimeService;
import jakarta.annotation.PostConstruct;
import jakarta.transaction.Transactional;
import org.modelmapper.Converter;
import org.modelmapper.ModelMapper;
import org.modelmapper.PropertyMap;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.UUID;
import java.util.function.Function;

@Service
@Transactional
public class ExecutionFactServiceImpl extends RoleBasedMappingService implements ExecutionFactService {

    private static final Sort ORDER = Sort.by(Sort.Order.desc("startTime"), Sort.Order.desc("id"));
    private static final Comparator<GetTestimonyDTO> TESTIMONY_ORDER =
            Comparator.comparing(GetTestimonyDTO::getTimestamp).thenComparing(GetTestimonyDTO::getId);

    private final ExecutionFactRepository executionFactRepository;
    private final TimeService timeService;
    private final ModelMapper modelMapper;
    private final TemplateRepository templateRepository;
    private final ParticipantRepository participantRepository;

    public ExecutionFactServiceImpl(ModelMapper modelMapper,
                                    ExecutionFactRepository executionFactRepository,
                                    TimeService timeService,
                                    TemplateRepository templateRepository,
                                    ParticipantRepository participantRepository) {
        super(modelMapper);
        this.executionFactRepository = executionFactRepository;
        this.timeService = timeService;
        this.modelMapper = modelMapper;
        this.templateRepository = templateRepository;
        this.participantRepository = participantRepository;
    }

    @PostConstruct
    private void configureModelMapper() {
        modelMapper.addMappings(new PropertyMap<RecordExecutionFactDTO, ExecutionFact>() {
            @Override
            protected void configure() {
                skip().setId(null);
                using(idToEntityConvertor(id -> getNullableReferenceById(id, templateRepository::getReferenceById)))
                        .map(source.getTemplateId()).setTemplate(null);
                using(idToEntityConvertor(participantRepository::getReferenceById))
                        .map(source.getExecutorId()).setExecutor(null);
                with(req -> timeService.utcNow()).map().setStartTime(null);
            }
        });
    }

    private <E> Converter<UUID, E> idToEntityConvertor(Function<UUID, E> supplier) {
        return ctx -> supplier.apply(ctx.getSource());
    }

    private <E> E getNullableReferenceById(UUID id, Function<UUID, E> supplier) {
        return id == null ? null : supplier.apply(id);
    }

    /** Participants record facts only for themselves; admins may record for anyone. */
    @Override
    public UUID recordExecutionFact(RecordExecutionFactDTO factDTO) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        boolean forThemselves = participantRepository.findByEmail(authentication.getName())
                .map(caller -> caller.getId().equals(factDTO.getExecutorId()))
                .orElse(false);
        if (!forThemselves && !containsRole(authentication, Role.ADMIN)) {
            throw new ServiceException("You may record execution facts only for yourself", HttpStatus.FORBIDDEN);
        }
        // The caller was just loaded, so the executor needs a lookup only when an admin records for someone else.
        if (!forThemselves && !participantRepository.existsById(factDTO.getExecutorId())) {
            throw new ServiceException("Executor %s does not exist".formatted(factDTO.getExecutorId()),
                    HttpStatus.UNPROCESSABLE_ENTITY);
        }
        // Loaded once here; the mapping below then gets the same managed instance without another select.
        if (factDTO.getTemplateId() != null && templateRepository.findById(factDTO.getTemplateId()).isEmpty()) {
            throw new ServiceException("Template %s does not exist".formatted(factDTO.getTemplateId()),
                    HttpStatus.UNPROCESSABLE_ENTITY);
        }
        ExecutionFact fact = modelMapper.map(factDTO, ExecutionFact.class);
        boolean noOwnDescription = factDTO.getDescription() == null || factDTO.getDescription().isBlank();
        if (noOwnDescription && fact.getTemplate() != null) {
            fact.setDescription(fact.getTemplate().getDescription());
        }
        return executionFactRepository.save(fact).getId();
    }

    @Override
    public GetExecutionFactDTO getById(UUID id) {
        return mapEntityToGetDTO(getRawExecutionFact(id));
    }

    @Override
    public PageResponse<GetExecutionFactDTO> getInRange(LocalDateTime from, LocalDateTime to, UUID executorId,
                                                        Integer page, Integer pageSize) {
        return query(from, to, page, pageSize, executorId == null
                ? executionFactRepository::getAllInRange
                : (f, t, p) -> executionFactRepository.getAllInRangeForParticipant(f, t, executorId, p));
    }

    @Override
    public PageResponse<GetExecutionFactDTO> getActiveInRange(LocalDateTime from, LocalDateTime to, UUID executorId,
                                                              Integer page, Integer pageSize) {
        return query(from, to, page, pageSize, executorId == null
                ? executionFactRepository::getAllActiveInRange
                : (f, t, p) -> executionFactRepository.getAllActiveInRangeForParticipant(f, t, executorId, p));
    }

    @Override
    public PageResponse<GetExecutionFactDTO> getFinishedInRange(LocalDateTime from, LocalDateTime to, UUID executorId,
                                                                Integer page, Integer pageSize) {
        return query(from, to, page, pageSize, executorId == null
                ? executionFactRepository::getAllFinishedInRange
                : (f, t, p) -> executionFactRepository.getAllFinishedInRangeForParticipant(f, t, executorId, p));
    }

    private PageResponse<GetExecutionFactDTO> query(LocalDateTime from, LocalDateTime to, int page, int pageSize,
                                                    RangeQuery rangeQuery) {
        LocalDateTime now = timeService.utcNow();
        LocalDateTime utcFrom = RequestTimeZone.toUtc(from);
        LocalDateTime utcTo = to == null ? now : RequestTimeZone.toUtc(to);
        if (utcFrom.isAfter(utcTo)) {
            throw new ServiceException("From date can not be after to date", HttpStatus.BAD_REQUEST);
        }
        if (utcFrom.isAfter(now)) {
            return PageResponse.empty(page, pageSize);
        }
        return PageResponse.of(rangeQuery.find(utcFrom, utcTo, PageRequest.of(page, pageSize, ORDER)),
                this::mapEntityToGetDTO);
    }

    /**
     * Plain code instead of ModelMapper: this runs for every fact of every list page, and ModelMapper's
     * reflective mapping of the fact, its executor, template and testimonies was a large part of the request.
     * Guests get masked names and descriptions, as with every other DTO.
     */
    private GetExecutionFactDTO mapEntityToGetDTO(ExecutionFact fact) {
        boolean secured = roleAwareCall(isGuest -> isGuest, Role.GUEST);
        Template template = fact.getTemplate();
        GetExecutionFactDTO getDTO = new GetExecutionFactDTO();
        getDTO.setSecured(secured);
        getDTO.setId(fact.getId());
        getDTO.setStartTime(RequestTimeZone.fromUtc(fact.getStartTime()));
        getDTO.setFinishTime(RequestTimeZone.fromUtc(fact.getFinishTime()));
        getDTO.setExecutorId(fact.getExecutor().getId());
        getDTO.setExecutorFullName(fact.getExecutor().getFullName());
        getDTO.setTemplateId(template == null ? null : template.getId());
        getDTO.setTemplateName(template == null ? null : template.getName());
        getDTO.setDescription(fact.getDescription());
        getDTO.setTestimonies(fact.getTestimonies().stream()
                .map(ExecutionFactServiceImpl::mapTestimonyToGetDTO)
                .sorted(TESTIMONY_ORDER)
                .toList());
        return getDTO;
    }

    private static GetTestimonyDTO mapTestimonyToGetDTO(Testimony testimony) {
        return new GetTestimonyDTO(testimony.getId(), testimony.getWitness().getId(),
                testimony.getWitness().getFullName(), RequestTimeZone.fromUtc(testimony.getTimestamp()));
    }

    @Override
    public void finishExecution(UUID id, Authentication authentication) {
        ExecutionFact executionFact = getRawExecutionFact(id);
        if (!authentication.getName().equals(executionFact.getExecutor().getEmail()) &&
                !containsRole(authentication, Role.ADMIN)) {
            throw new ServiceException("You are not allowed to finish this execution fact", HttpStatus.FORBIDDEN);
        }
        if (executionFact.getFinishTime() != null) {
            throw new ServiceException("Execution fact %s is already finished".formatted(id), HttpStatus.CONFLICT);
        }
        executionFact.setFinishTime(timeService.utcNow());
        executionFactRepository.flush();
    }

    private ExecutionFact getRawExecutionFact(UUID id) {
        return executionFactRepository.findById(id).orElseThrow(
                () -> new ServiceException("Execution fact %s not found".formatted(id), HttpStatus.NOT_FOUND));
    }

    /** Participants delete only their own facts; admins may delete any. Testified facts can not be deleted. */
    @Override
    public void deleteExecutionFact(UUID factId) {
        ExecutionFact fact = getRawExecutionFact(factId);
        authAwareCall(authentication -> {
            if (!fact.getExecutor().getEmail().equals(authentication.getName()) &&
                    !containsRole(authentication, Role.ADMIN)) {
                throw new ServiceException("You are not allowed to delete this execution fact", HttpStatus.FORBIDDEN);
            }
        });
        if (!fact.getTestimonies().isEmpty()) {
            throw new ServiceException("You can not delete this execution fact as it was testified.",
                    HttpStatus.CONFLICT);
        }
        executionFactRepository.delete(fact);
    }

    @FunctionalInterface
    private interface RangeQuery {
        Page<ExecutionFact> find(LocalDateTime from, LocalDateTime to, Pageable pageable);
    }
}
