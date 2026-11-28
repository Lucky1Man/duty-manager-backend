package com.duty.manager.service.impl;

import com.duty.manager.dto.ChangePasswordDTO;
import com.duty.manager.dto.GetParticipantDTO;
import com.duty.manager.dto.PageResponse;
import com.duty.manager.dto.RegisterParticipantDTO;
import com.duty.manager.entity.Participant;
import com.duty.manager.entity.Role;
import com.duty.manager.repository.ParticipantRepository;
import com.duty.manager.repository.RoleRepository;
import com.duty.manager.service.ParticipantService;
import com.duty.manager.service.ServiceException;
import com.duty.manager.service.UserDetailsProvider;
import jakarta.annotation.PostConstruct;
import jakarta.transaction.Transactional;
import org.modelmapper.ModelMapper;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.Optional;
import java.util.UUID;

@Service
@Transactional
public class ParticipantServiceImpl extends RoleBasedMappingService implements ParticipantService, UserDetailsProvider<Participant> {

    private static final Sort ORDER = Sort.by("fullName", "id");

    private final ParticipantRepository participantRepository;
    private final ModelMapper modelMapper;
    private final PasswordEncoder passwordEncoder;
    private final RoleRepository roleRepository;

    public ParticipantServiceImpl(ModelMapper modelMapper,
                                  ParticipantRepository participantRepository,
                                  PasswordEncoder passwordEncoder,
                                  RoleRepository roleRepository) {
        super(modelMapper);
        this.participantRepository = participantRepository;
        this.modelMapper = modelMapper;
        this.passwordEncoder = passwordEncoder;
        this.roleRepository = roleRepository;
    }

    @PostConstruct
    private void configureModelMapper() {
        modelMapper.typeMap(Participant.class, GetParticipantDTO.class)
                .addMappings(mapping -> mapping.map(src -> src.getRole().getName(), GetParticipantDTO::setRole));
    }

    @Override
    public UUID registerParticipant(RegisterParticipantDTO registerParticipantDTO) {
        if (participantRepository.findByEmail(registerParticipantDTO.getEmail()).isPresent()) {
            throw new ServiceException("Email is already taken", HttpStatus.CONFLICT);
        }
        Participant newParticipant = modelMapper.map(registerParticipantDTO, Participant.class);
        newParticipant.setPassword(passwordEncoder.encode(newParticipant.getPassword()));
        newParticipant.setRole(roleRepository.findByName(Role.PARTICIPANT.getName())
                .orElseThrow(() -> new ServiceException("Roles are not configured in the database",
                        HttpStatus.INTERNAL_SERVER_ERROR)));
        return participantRepository.saveAndFlush(newParticipant).getId();
    }

    @Override
    public GetParticipantDTO getParticipant(UUID id) {
        return mapToGetDTO(getRawParticipant(id));
    }

    @Override
    public GetParticipantDTO getParticipantByEmail(String email) {
        return mapToGetDTO(participantRepository.findByEmail(email).orElseThrow(() -> notFound(email)));
    }

    private Participant getRawParticipant(UUID id) {
        return participantRepository.findById(id).orElseThrow(() -> notFound(id.toString()));
    }

    private GetParticipantDTO mapToGetDTO(Participant participant) {
        return super.mapToDto(participant, GetParticipantDTO.class, Role.GUEST);
    }

    private ServiceException notFound(String identifier) {
        return new ServiceException("Participant %s not found".formatted(identifier), HttpStatus.NOT_FOUND);
    }

    @Override
    public PageResponse<GetParticipantDTO> getParticipants(Integer page, Integer pageSize) {
        return PageResponse.of(participantRepository.findAll(PageRequest.of(page, pageSize, ORDER)), this::mapToGetDTO);
    }

    @Override
    public void changePassword(UUID id, ChangePasswordDTO changePasswordDTO, Authentication authentication) {
        Participant participant = getRawParticipant(id);
        if (!participant.getEmail().equals(authentication.getName()) && !containsRole(authentication, Role.ADMIN)) {
            throw new ServiceException("You may change only your own password", HttpStatus.FORBIDDEN);
        }
        if (!passwordEncoder.matches(changePasswordDTO.getOldPassword(), participant.getPassword())) {
            throw new ServiceException("Old password is incorrect", HttpStatus.BAD_REQUEST);
        }
        participant.setPassword(passwordEncoder.encode(changePasswordDTO.getNewPassword()));
    }

    @Override
    public Optional<Participant> getUserByIdentifier(String identifier) {
        return participantRepository.findByEmail(identifier);
    }

}
