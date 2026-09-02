package com.afriklonnya.sfe.dev.backend.services.v1;

import com.afriklonnya.sfe.dev.backend.dtos.user.UserCreateDTO;
import com.afriklonnya.sfe.dev.backend.dtos.user.UserResponseDTO;
import com.afriklonnya.sfe.dev.backend.dtos.user.UserUpdateDTO;
import com.afriklonnya.sfe.dev.backend.entities.Profile;
import com.afriklonnya.sfe.dev.backend.entities.User;
import com.afriklonnya.sfe.dev.backend.repositories.ProfileRepository;
import com.afriklonnya.sfe.dev.backend.repositories.UserRepository;
import jakarta.persistence.EntityNotFoundException;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import org.modelmapper.ModelMapper;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Predicate;

@Service
@RequiredArgsConstructor
public class UserV1Service {

    private static final String USER_NOT_FOUND_MESSAGE = "User not found with id: ";
    private static final String PROFILE_NOT_FOUND_MESSAGE = "Profile not found with id: ";

    private final UserRepository userRepository;
    private final ProfileRepository profileRepository;
    private final ModelMapper modelMapper;
    private final PasswordEncoder passwordEncoder;

    @Transactional
    public UserResponseDTO createUser(UserCreateDTO createDTO) {
        // Validation prénom et nom obligatoires
        if (createDTO.getFirstName() == null || createDTO.getFirstName().isBlank()) {
            throw new ValidationException("Le prénom est obligatoire.");
        }
        if (createDTO.getLastName() == null || createDTO.getLastName().isBlank()) {
            throw new ValidationException("Le nom est obligatoire.");
        }

        // Validation : au moins un identifiant (username, email, phone)
        if (!createDTO.isAtLeastOneIdentifierPresent()) {
            throw new ValidationException("Au moins un identifiant (username, email ou phone) doit être fourni.");
        }

        // Vérification d'unicité
        checkUniquenessForCreate(createDTO);

        // Récupération du profil optionnel
        Profile profile = null;
        if (createDTO.getProfileId() != null) {
            profile = profileRepository.findById(createDTO.getProfileId())
                    .orElseThrow(() -> new EntityNotFoundException(PROFILE_NOT_FOUND_MESSAGE + createDTO.getProfileId()));
        }

        User user = modelMapper.map(createDTO, User.class);
        user.setProfile(profile);
        user.setPassword(passwordEncoder.encode(createDTO.getPassword()));

        // @PrePersist dans l'entité va déclencher validation/sanitization
        user = userRepository.save(user);
        return mapToResponseDTO(user);
    }

    @Transactional(readOnly = true)
    public Page<UserResponseDTO> getAllUsers(Specification<User> spec, Pageable pageable) {
        Specification<User> effectiveSpec = spec != null ? spec : Specification.where(null);
        Pageable effectivePageable = pageable != null ? pageable : Pageable.unpaged();
        return userRepository.findAll(effectiveSpec, effectivePageable)
                .map(this::mapToResponseDTO);
    }

    @Transactional(readOnly = true)
    public UserResponseDTO getUserById(UUID id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException(USER_NOT_FOUND_MESSAGE + id));
        return mapToResponseDTO(user);
    }

    @Transactional
    public UserResponseDTO updateUser(UserUpdateDTO updateDTO) {
        Objects.requireNonNull(updateDTO, "UserUpdateDTO cannot be null");
        UUID userId = Objects.requireNonNull(updateDTO.getId(), "User ID cannot be null");
        Integer version = Objects.requireNonNull(updateDTO.getVersion(), "Version cannot be null");

        User existing = userRepository.findById(userId)
                .orElseThrow(() -> new EntityNotFoundException(USER_NOT_FOUND_MESSAGE + userId));

        if (!existing.getVersion().equals(version)) {
            throw new OptimisticLockingFailureException(
                    "User with id " + userId + " has been modified by another transaction. " +
                            "Current version: " + existing.getVersion() + ", sent version: " + version);
        }

        boolean hasChanges = false;

        // Mise à jour prénom
        if (updateDTO.getFirstName() != null && !updateDTO.getFirstName().isBlank()
                && !updateDTO.getFirstName().equals(existing.getFirstName())) {
            existing.setFirstName(updateDTO.getFirstName());
            hasChanges = true;
        }

        // Mise à jour nom
        if (updateDTO.getLastName() != null && !updateDTO.getLastName().isBlank()
                && !updateDTO.getLastName().equals(existing.getLastName())) {
            existing.setLastName(updateDTO.getLastName());
            hasChanges = true;
        }

        // Mise à jour des identifiants
        hasChanges |= updateIdentifier(existing, updateDTO.getUsername(),
                existing.getUsername(), userRepository::existsByUsername, User::setUsername);
        hasChanges |= updateIdentifier(existing, updateDTO.getEmail(),
                existing.getEmail(), userRepository::existsByEmail, User::setEmail);
        hasChanges |= updateIdentifier(existing, updateDTO.getPhone(),
                existing.getPhone(), userRepository::existsByPhone, User::setPhone);

        // Mise à jour mot de passe
        if (updateDTO.getPassword() != null && !updateDTO.getPassword().isBlank()) {
            existing.setPassword(passwordEncoder.encode(updateDTO.getPassword()));
            hasChanges = true;
        }

        // Mise à jour profil
        if (updateDTO.getProfileId() != null) {
            Profile newProfile = profileRepository.findById(updateDTO.getProfileId())
                    .orElseThrow(() -> new EntityNotFoundException(PROFILE_NOT_FOUND_MESSAGE + updateDTO.getProfileId()));
            if (!Objects.equals(existing.getProfile() != null ? existing.getProfile().getId() : null, updateDTO.getProfileId())) {
                existing.setProfile(newProfile);
                hasChanges = true;
            }
        }

        // Mise à jour actif
        if (updateDTO.getActive() != null && !Objects.equals(updateDTO.getActive(), existing.getActive())) {
            existing.setActive(updateDTO.getActive());
            hasChanges = true;
        }

        if (hasChanges) {
            existing.validateAndSanitize(); // Vérifie aussi firstName/lastName non vides
            existing = userRepository.save(existing);
        }

        return mapToResponseDTO(existing);
    }

    @Transactional
    public void deleteUser(UUID id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException(USER_NOT_FOUND_MESSAGE + id));
        user.setDeleted(true);
        userRepository.save(user);
    }

    @Transactional
    public void deleteUsersInBulk(List<UUID> ids) {
        if (ids != null && !ids.isEmpty()) {
            userRepository.softDeleteAllById(ids);
        }
    }

    // ====================== Méthodes privées ======================

    private void checkUniquenessForCreate(UserCreateDTO dto) {
        if (dto.getUsername() != null && userRepository.existsByUsername(dto.getUsername())) {
            throw new IllegalArgumentException("Username already exists: " + dto.getUsername());
        }
        if (dto.getEmail() != null && userRepository.existsByEmail(dto.getEmail())) {
            throw new IllegalArgumentException("Email already exists: " + dto.getEmail());
        }
        if (dto.getPhone() != null && userRepository.existsByPhone(dto.getPhone())) {
            throw new IllegalArgumentException("Phone already exists: " + dto.getPhone());
        }
    }

    private boolean updateIdentifier(User user, String newValue, String currentValue,
                                     Predicate<String> existsChecker,
                                     BiConsumer<User, String> setter) {
        if (newValue != null && !newValue.equals(currentValue)) {
            if (existsChecker.test(newValue)) {
                throw new IllegalArgumentException("Value already exists: " + newValue);
            }
            setter.accept(user, newValue);
            return true;
        }
        return false;
    }

    private UserResponseDTO mapToResponseDTO(User user) {
        UserResponseDTO dto = modelMapper.map(user, UserResponseDTO.class);
        if (user.getProfile() != null) {
            dto.setProfileId(user.getProfile().getId());
        }
        return dto;
    }
}
