package com.duty.manager.service.impl;

import com.duty.manager.dto.CreateTemplateDTO;
import com.duty.manager.dto.GetTemplateDTO;
import com.duty.manager.dto.PageResponse;
import com.duty.manager.dto.UpdateTemplateDTO;
import com.duty.manager.entity.Role;
import com.duty.manager.entity.Template;
import com.duty.manager.repository.TemplateRepository;
import com.duty.manager.service.ServiceException;
import com.duty.manager.service.TemplateService;
import jakarta.transaction.Transactional;
import org.modelmapper.ModelMapper;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
@Transactional
public class TemplateServiceImpl extends RoleBasedMappingService implements TemplateService {

    private static final Sort ORDER = Sort.by("name", "id");

    private final TemplateRepository templateRepository;
    private final ModelMapper modelMapper;

    public TemplateServiceImpl(ModelMapper modelMapper, TemplateRepository templateRepository) {
        super(modelMapper);
        this.templateRepository = templateRepository;
        this.modelMapper = modelMapper;
    }

    @Override
    public UUID createTemplate(CreateTemplateDTO templateDTO) {
        if (templateRepository.findByName(templateDTO.getName()).isPresent()) {
            throw new ServiceException("Template with name %s already exists".formatted(templateDTO.getName()),
                    HttpStatus.CONFLICT);
        }
        Template template = modelMapper.map(templateDTO, Template.class);
        return templateRepository.save(template).getId();
    }

    @Override
    public PageResponse<GetTemplateDTO> getTemplates(Integer page, Integer pageSize) {
        return PageResponse.of(templateRepository.findAll(PageRequest.of(page, pageSize, ORDER)),
                this::templateEntityToGetDTO);
    }

    @Override
    public PageResponse<GetTemplateDTO> getTemplatesByFuzzyName(String fuzzyName, Integer page, Integer pageSize) {
        return PageResponse.of(templateRepository.fuzzySearchByName(fuzzyName, PageRequest.of(page, pageSize)),
                this::templateEntityToGetDTO);
    }

    private GetTemplateDTO templateEntityToGetDTO(Template template) {
        return super.mapToDto(template, GetTemplateDTO.class, Role.GUEST);
    }

    @Override
    public GetTemplateDTO getTemplate(UUID id) {
        return templateEntityToGetDTO(getRawTemplate(id));
    }

    @Override
    public GetTemplateDTO getTemplateByName(String name) {
        return templateEntityToGetDTO(templateRepository.findByName(name).orElseThrow(() -> notFound(name)));
    }

    private Template getRawTemplate(UUID id) {
        return templateRepository.findById(id).orElseThrow(() -> notFound(id.toString()));
    }

    private ServiceException notFound(String identifier) {
        return new ServiceException("Template %s not found".formatted(identifier), HttpStatus.NOT_FOUND);
    }

    @Override
    public void updateTemplate(UUID id, UpdateTemplateDTO templateUpdates) {
        Template template = getRawTemplate(id);
        String newName = templateUpdates.getName();
        if (newName != null) {
            templateRepository.findByName(newName)
                    .filter(other -> !other.getId().equals(id))
                    .ifPresent(other -> {
                        throw new ServiceException("Template with name %s already exists".formatted(newName),
                                HttpStatus.CONFLICT);
                    });
            template.setName(newName);
        }
        if (templateUpdates.getDescription() != null) {
            template.setDescription(templateUpdates.getDescription());
        }
        templateRepository.flush();
    }

    /** Facts recorded from the template stay, without a template. */
    @Override
    public void deleteTemplate(UUID id) {
        Template template = getRawTemplate(id);
        template.getFacts().forEach(fact -> fact.setTemplate(null));
        templateRepository.delete(template);
        templateRepository.flush();
    }

}
