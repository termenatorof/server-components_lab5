package com.example.server_components.service;

import com.example.server_components.dto.UserResponseDto;
import com.example.server_components.exception.ApiException;
import com.example.server_components.model.User;
import com.example.server_components.repository.UserRepository;
import com.example.server_components.security.AuthenticatedUser;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class UserService {

    private final UserRepository userRepository;

    public UserService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public List<UserResponseDto> getAllUsers(AuthenticatedUser currentUser) {
        if (currentUser.isUser()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "forbidden", "Only auditor or admin can view all users");
        }
        return userRepository.findAll().stream()
                .map(UserResponseDto::fromEntity)
                .toList();
    }

    @Transactional(readOnly = true)
    public UserResponseDto getUserById(Long id, AuthenticatedUser currentUser) {
        if (currentUser.isUser() && !currentUser.id().equals(id)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "not_found", "User with id " + id + " not found");
        }
        return UserResponseDto.fromEntity(findUserEntity(id));
    }

    @Transactional
    public UserResponseDto updateUserRole(Long id, String newRole, AuthenticatedUser currentUser) {
        if (!currentUser.isAdmin()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "forbidden", "Only admin can change user roles");
        }
        User user = findUserEntity(id);
        user.setRole(newRole);
        return UserResponseDto.fromEntity(userRepository.save(user));
    }

    @Transactional
    public void deleteUser(Long id, AuthenticatedUser currentUser) {
        if (!currentUser.isAdmin()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "forbidden", "Only admin can delete users");
        }
        userRepository.delete(findUserEntity(id));
    }

    private User findUserEntity(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "not_found",
                        "User with id " + id + " not found"));
    }
}