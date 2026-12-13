package com.gurukul.authservice.user;

import com.gurukul.authservice.audit.AuditLogService;
import com.gurukul.authservice.company.CompanyService;
import com.gurukul.authservice.dto.CreateUserRequest;
import com.gurukul.authservice.dto.UpdateUserRequest;
import com.gurukul.authservice.dto.UserDto;
import com.gurukul.authservice.exception.DuplicateResourceException;
import com.gurukul.authservice.exception.ResourceNotFoundException;
import com.gurukul.authservice.keycloak.KeycloakProvisioningService;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.annotation.Caching;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional
class UserServiceImpl implements UserService {

    private final UserRepository userRepository;
    private final CompanyService companyService;
    private final PasswordEncoder passwordEncoder;
    private final KeycloakProvisioningService keycloakProvisioningService;
    private final AuditLogService auditLogService;

    // Default company code for Gurukul (ID: 1)
    private static final Long GURUKUL_COMPANY_ID = 1L;

    @Override
    @Caching(evict = {
            @CacheEvict(cacheNames = "users:byId", allEntries = true),
            @CacheEvict(cacheNames = "users:byUsername", key = "#request.username().toLowerCase()")
    })
    public UserDto create(CreateUserRequest request) {
        if (request.companyId() == null) {
            throw new ResourceNotFoundException("Company selection is mandatory. Please provide a valid company ID.");
        }

        if (!companyService.existsById(request.companyId())) {
            throw new ResourceNotFoundException("Company not found with id: " + request.companyId() +
                ". Company must exist before creating users.");
        }

        if (userRepository.findByUsernameIgnoreCase(request.username()).isPresent()) {
            throw new DuplicateResourceException("Username already exists: " + request.username());
        }

        if (userRepository.findByEmailIgnoreCase(request.email()).isPresent()) {
            throw new DuplicateResourceException("Email already exists: " + request.email());
        }

        Access access = Access.fromString(request.role());
        String encodedPassword = encodePasswordIfNeeded(request.password());

        User user = User.builder()
                .username(request.username())
                .email(request.email())
                .password(encodedPassword)
                .companyId(request.companyId())
                .access(access)
                .enabled(true)
                .build();

        User saved = userRepository.saveAndFlush(user);
        keycloakProvisioningService.createUser(
                saved.getUsername(),
                saved.getEmail(),
                request.password(),
                saved.getCompanyId(),
                saved.getAccess()
        );
        registerCreateRollbackCleanup(saved.getUsername());
        auditLogService.record("USER_CREATED", saved.getCompanyId(), saved.getUsername(), "Created user with access=" + saved.getAccess());
        return toDto(saved);
    }

    @Override
    public List<UserDto> findAll() {
        return userRepository.findAll().stream()
                .map(this::toDto)
                .toList();
    }

    @Override
    public Page<UserDto> findAll(Pageable pageable) {
        return userRepository.findAll(pageable)
                .map(this::toDto);
    }

    @Override
    @Cacheable(cacheNames = "users:byId", key = "#userId")
    public UserDto findById(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + userId));
        return toDto(user);
    }

    @Override
    public UserDto findByUsername(String username) {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with username: " + username));
        return toDto(user);
    }

    @Override
    @Cacheable(cacheNames = "users:byUsername", key = "#username.toLowerCase()")
    public UserDto findByUsernameIgnoreCase(String username) {
        User user = userRepository.findByUsernameIgnoreCase(username)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with username: " + username));
        return toDto(user);
    }

    @Override
    public UserDto findByEmail(String email) {
        return findByEmailIgnoreCase(email);
    }

    @Override
    public UserDto findByEmailIgnoreCase(String email) {
        User user = userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with email: " + email));
        return toDto(user);
    }

    @Override
    public List<UserDto> findByCompanyId(Long companyId) {
        return userRepository.findByCompanyId(companyId).stream()
                .map(this::toDto)
                .toList();
    }

    @Override
    public Page<UserDto> findByCompanyId(Long companyId, Pageable pageable) {
        return userRepository.findByCompanyId(companyId, pageable)
                .map(this::toDto);
    }

    @Override
    @Caching(evict = {
            @CacheEvict(cacheNames = "users:byId", key = "#userId"),
            @CacheEvict(cacheNames = "users:byUsername", allEntries = true)
    })
    public UserDto update(Long userId, UpdateUserRequest request) {
        if (request.username() != null && request.username().isBlank()) {
            throw new IllegalArgumentException("Username cannot be blank");
        }
        if (request.email() != null && request.email().isBlank()) {
            throw new IllegalArgumentException("Email cannot be blank");
        }

        User existing = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + userId));

        String previousUsername = existing.getUsername();
        String previousEmail = existing.getEmail();
        Long previousCompanyId = existing.getCompanyId();
        Access previousAccess = existing.getAccess();

        if (request.companyId() != null && !request.companyId().equals(existing.getCompanyId())) {
            if (!companyService.existsById(request.companyId())) {
                throw new ResourceNotFoundException("Company not found with id: " + request.companyId());
            }
            existing.setCompanyId(request.companyId());
        }

        if (request.username() != null && !request.username().equalsIgnoreCase(existing.getUsername())) {
            if (userRepository.findByUsernameIgnoreCase(request.username()).isPresent()) {
                throw new DuplicateResourceException("Username already exists: " + request.username());
            }
            existing.setUsername(request.username());
        } else if (request.username() != null && !request.username().equals(existing.getUsername())) {
            existing.setUsername(request.username());
        }

        if (request.email() != null && !request.email().equalsIgnoreCase(existing.getEmail())) {
            if (userRepository.findByEmailIgnoreCase(request.email()).isPresent()) {
                throw new DuplicateResourceException("Email already exists: " + request.email());
            }
            existing.setEmail(request.email());
        } else if (request.email() != null && !request.email().equals(existing.getEmail())) {
            existing.setEmail(request.email());
        }

        if (request.password() != null && !request.password().isBlank()) {
            if (request.password().length() < 6) {
                throw new IllegalArgumentException("Password must be at least 6 characters");
            }
            existing.setPassword(encodePasswordIfNeeded(request.password()));
        }

        if (request.role() != null && !request.role().isBlank()) {
            existing.setAccess(Access.fromString(request.role()));
        }

        User saved = userRepository.saveAndFlush(existing);
        keycloakProvisioningService.updateUser(
                previousUsername,
                saved.getUsername(),
                saved.getEmail(),
                request.password(),
                saved.getCompanyId(),
                saved.getAccess()
        );
        registerUpdateRollbackCleanup(
                saved.getUsername(),
                previousUsername,
                previousEmail,
                previousCompanyId,
                previousAccess
        );
        auditLogService.record("USER_UPDATED", saved.getCompanyId(), saved.getUsername(), "Updated user with access=" + saved.getAccess());
        return toDto(saved);
    }

    @Override
    public UserDto update(Long userId, CreateUserRequest request) {
        return update(userId, new UpdateUserRequest(
                request.username(),
                request.email(),
                request.password(),
                request.companyId(),
                request.role()
        ));
    }

    @Override
    @Caching(evict = {
            @CacheEvict(cacheNames = "users:byId", key = "#userId"),
            @CacheEvict(cacheNames = "users:byUsername", allEntries = true)
    })
    public void delete(Long userId) {
        User existing = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + userId));
        userRepository.delete(existing);
        userRepository.flush();
        keycloakProvisioningService.deleteUser(existing.getUsername());
        auditLogService.record("USER_DELETED", existing.getCompanyId(), existing.getUsername(), "Deleted user #" + userId);
    }

    @Override
    public boolean existsByUsername(String username) {
        return userRepository.existsByUsername(username);
    }

    @Override
    public boolean existsByEmail(String email) {
        return userRepository.existsByEmail(email);
    }

    @Override
    public Long createAdminUser(String username, String email, String password, Long companyId) {
        User user = User.builder()
                .username(username)
                .email(email)
                .password(encodePasswordIfNeeded(password))
                .companyId(companyId)
                .access(Access.ADMIN)
                .enabled(true)
                .build();
        User saved = userRepository.save(user);
        return saved.getUserId();
    }

    public boolean canCreateUserInCompany(Long creatorUserId, Long targetCompanyId) {
        User creator = userRepository.findById(creatorUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Creator user not found"));

        if (GURUKUL_COMPANY_ID.equals(creator.getCompanyId()) &&
            creator.getAccess() == Access.ADMIN) {
            return true;
        }

        return (creator.getAccess() == Access.ADMIN || creator.getAccess() == Access.ASSOCIATE) &&
               creator.getCompanyId().equals(targetCompanyId);
    }

    private void registerCreateRollbackCleanup(String username) {
        if (!keycloakProvisioningService.isSyncActive() || !TransactionSynchronizationManager.isSynchronizationActive()) {
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status != STATUS_COMMITTED) {
                    keycloakProvisioningService.deleteUserBestEffort(username);
                }
            }
        });
    }

    private void registerUpdateRollbackCleanup(
            String updatedUsername,
            String previousUsername,
            String previousEmail,
            Long previousCompanyId,
            Access previousAccess) {
        if (!keycloakProvisioningService.isSyncActive() || !TransactionSynchronizationManager.isSynchronizationActive()) {
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status != STATUS_COMMITTED) {
                    keycloakProvisioningService.updateUserBestEffort(
                            updatedUsername,
                            previousUsername,
                            previousEmail,
                            null,
                            previousCompanyId,
                            previousAccess
                    );
                }
            }
        });
    }

    @Override
    public java.util.Optional<UserDto> findOptionalByEmailOrUsername(String identifier) {
        if (identifier == null || identifier.isBlank()) {
            return java.util.Optional.empty();
        }
        String trimmed = identifier.trim();
        return userRepository.findByEmailIgnoreCase(trimmed)
                .or(() -> userRepository.findByUsernameIgnoreCase(trimmed))
                .map(this::toDto);
    }

    @Override
    @Caching(evict = {
            @CacheEvict(cacheNames = "users:byId", key = "#userId"),
            @CacheEvict(cacheNames = "users:byUsername", allEntries = true)
    })
    public void resetPassword(Long userId, String newRawPassword) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + userId));
        user.setPassword(encodePasswordIfNeeded(newRawPassword));
        userRepository.save(user);
        keycloakProvisioningService.updateUserBestEffort(
                user.getUsername(),
                user.getUsername(),
                user.getEmail(),
                newRawPassword,
                user.getCompanyId(),
                user.getAccess()
        );
        auditLogService.record("PASSWORD_RESET", user.getCompanyId(), user.getUsername(), "Self-service password reset completed");
    }

    private String encodePasswordIfNeeded(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        if (raw.startsWith("$2a$") || raw.startsWith("$2b$") || raw.startsWith("$2y$")) {
            return raw;
        }
        return passwordEncoder.encode(raw);
    }

    private UserDto toDto(User user) {
        return new UserDto(
                user.getUserId(),
                user.getUsername(),
                user.getEmail(),
                user.getCompanyId(),
                user.getAccess(),
                user.getEnabled(),
                user.getCreatedAt(),
                user.getUpdatedAt()
        );
    }
}
