package com.gurukul.authservice.user;

import com.gurukul.authservice.dto.CreateUserRequest;
import com.gurukul.authservice.dto.UpdateUserRequest;
import com.gurukul.authservice.dto.UserDto;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;

public interface UserService {

    UserDto create(CreateUserRequest request);

    List<UserDto> findAll();

    Page<UserDto> findAll(Pageable pageable);

    UserDto findById(Long userId);

    UserDto findByUsername(String username);

    UserDto findByUsernameIgnoreCase(String username);

    UserDto findByEmail(String email);

    UserDto findByEmailIgnoreCase(String email);

    List<UserDto> findByCompanyId(Long companyId);

    Page<UserDto> findByCompanyId(Long companyId, Pageable pageable);

    UserDto update(Long userId, UpdateUserRequest request);

    UserDto update(Long userId, CreateUserRequest request);

    void delete(Long userId);

    boolean existsByUsername(String username);

    boolean existsByEmail(String email);

    Long createAdminUser(String username, String email, String password, Long companyId);

    java.util.Optional<UserDto> findOptionalByEmailOrUsername(String identifier);

    void resetPassword(Long userId, String newRawPassword);
}