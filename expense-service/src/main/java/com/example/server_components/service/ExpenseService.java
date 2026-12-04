package com.example.server_components.service;

import com.example.grpc.auth.ValidateUserResponse;
import com.example.server_components.dto.CategoryRequestDto;
import com.example.server_components.dto.CategoryResponseDto;
import com.example.server_components.dto.RecordRequestDto;
import com.example.server_components.dto.RecordResponseDto;
import com.example.server_components.exception.ApiException;
import com.example.server_components.grpc.UserGrpcClient;
import com.example.server_components.model.Category;
import com.example.server_components.model.ExpenseRecord;
import com.example.server_components.repository.CategoryRepository;
import com.example.server_components.repository.ExpenseRecordRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
public class ExpenseService {

    private final CategoryRepository categoryRepository;
    private final ExpenseRecordRepository recordRepository;
    private final UserGrpcClient userGrpcClient;

    public ExpenseService(CategoryRepository categoryRepository,
                          ExpenseRecordRepository recordRepository,
                          UserGrpcClient userGrpcClient) {
        this.categoryRepository = categoryRepository;
        this.recordRepository = recordRepository;
        this.userGrpcClient = userGrpcClient;
    }

    @Transactional(readOnly = true)
    public List<CategoryResponseDto> getCategories(Long userId) {
        ValidateUserResponse auth = userGrpcClient.validateUser(userId != null ? userId : 0L);
        String role = auth.getRole();
        long currentUserId = auth.getAuthenticatedUserId();

        List<Category> categories;
        if ("user".equals(role)) {
            if (userId != null && !userId.equals(currentUserId)) {
                throw new ApiException(HttpStatus.NOT_FOUND, "not_found", "User categories not found");
            }
            categories = categoryRepository.findVisibleForUser(currentUserId);
        } else if (userId == null) {
            categories = "admin".equals(role)
                    ? categoryRepository.findAll()
                    : categoryRepository.findByUserIdIsNull();
        } else {
            if (!auth.getExists()) {
                throw new ApiException(HttpStatus.NOT_FOUND, "not_found", "User with id " + userId + " not found");
            }
            categories = categoryRepository.findVisibleForUser(userId);
        }

        return categories.stream()
                .map(CategoryResponseDto::fromEntity)
                .toList();
    }

    @Transactional
    public CategoryResponseDto createGlobalCategory(CategoryRequestDto request) {
        ValidateUserResponse auth = userGrpcClient.validateUser(0L);
        if (!"admin".equals(auth.getRole())) {
            throw forbidden("Only admin can create global categories");
        }
        Category saved = categoryRepository.save(new Category(request.getName().trim(), null));
        return CategoryResponseDto.fromEntity(saved);
    }

    @Transactional
    public CategoryResponseDto createPersonalCategory(CategoryRequestDto request) {
        long requestedOwnerId = request.getUserId() != null ? request.getUserId() : 0L;
        ValidateUserResponse auth = userGrpcClient.validateUser(requestedOwnerId);
        String role = auth.getRole();
        long currentUserId = auth.getAuthenticatedUserId();

        if ("auditor".equals(role)) {
            throw forbidden("Auditor has read-only access");
        }

        Long ownerId;
        if ("user".equals(role)) {
            if (request.getUserId() != null && !request.getUserId().equals(currentUserId)) {
                throw forbidden("Regular user can create personal categories only for themselves");
            }
            ownerId = currentUserId;
        } else {
            if (request.getUserId() != null && !auth.getExists()) {
                throw new ApiException(HttpStatus.NOT_FOUND, "not_found",
                        "User with id " + request.getUserId() + " not found");
            }
            ownerId = request.getUserId();
        }

        Category saved = categoryRepository.save(new Category(request.getName().trim(), ownerId));
        return CategoryResponseDto.fromEntity(saved);
    }

    @Transactional
    public void deleteCategory(Long categoryId) {
        ValidateUserResponse auth = userGrpcClient.validateUser(0L);
        String role = auth.getRole();
        long currentUserId = auth.getAuthenticatedUserId();

        if ("auditor".equals(role)) {
            throw forbidden("Auditor has read-only access");
        }

        Category category = findCategoryEntity(categoryId);
        if (category.getUserId() == null) {
            if (!"admin".equals(role)) {
                throw forbidden("Only admin can delete global categories");
            }
        } else if ("user".equals(role) && !category.getUserId().equals(currentUserId)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "not_found",
                    "Category with id " + categoryId + " not found");
        }
        categoryRepository.delete(category);
    }

    @Transactional
    public RecordResponseDto createRecord(RecordRequestDto request) {
        ValidateUserResponse auth = userGrpcClient.validateUser(request.getUserId());
        String role = auth.getRole();
        long currentUserId = auth.getAuthenticatedUserId();

        if ("auditor".equals(role)) {
            throw forbidden("Auditor has read-only access");
        }
        if ("user".equals(role) && !request.getUserId().equals(currentUserId)) {
            throw forbidden("Regular user can create expense records only for themselves");
        }
        if (!auth.getExists()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "not_found",
                    "User with id " + request.getUserId() + " not found");
        }

        Category category = findCategoryEntity(request.getCategoryId());
        if (category.getUserId() != null && !category.getUserId().equals(request.getUserId())) {
            throw new ApiException(HttpStatus.NOT_FOUND, "not_found",
                    "Category with id " + request.getCategoryId() + " not found");
        }

        String createdAt = (request.getCreatedAt() != null && !request.getCreatedAt().isBlank())
                ? request.getCreatedAt()
                : Instant.now().toString();

        ExpenseRecord saved = recordRepository.save(
                new ExpenseRecord(request.getUserId(), category, createdAt, request.getAmount())
        );
        return RecordResponseDto.fromEntity(saved);
    }

    @Transactional(readOnly = true)
    public RecordResponseDto getRecordById(Long id) {
        ValidateUserResponse auth = userGrpcClient.validateUser(0L);
        ExpenseRecord record = recordRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "not_found",
                        "Record with id " + id + " not found"));

        if ("user".equals(auth.getRole()) && !record.getUserId().equals(auth.getAuthenticatedUserId())) {
            throw new ApiException(HttpStatus.NOT_FOUND, "not_found",
                    "Record with id " + id + " not found");
        }
        return RecordResponseDto.fromEntity(record);
    }

    @Transactional
    public void deleteRecord(Long id) {
        ValidateUserResponse auth = userGrpcClient.validateUser(0L);
        if ("auditor".equals(auth.getRole())) {
            throw forbidden("Auditor has read-only access");
        }

        ExpenseRecord record = recordRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "not_found",
                        "Record with id " + id + " not found"));

        if ("user".equals(auth.getRole()) && !record.getUserId().equals(auth.getAuthenticatedUserId())) {
            throw new ApiException(HttpStatus.NOT_FOUND, "not_found",
                    "Record with id " + id + " not found");
        }
        recordRepository.delete(record);
    }

    @Transactional(readOnly = true)
    public List<RecordResponseDto> filterRecords(Long userId, Long categoryId) {
        ValidateUserResponse auth = userGrpcClient.validateUser(userId != null ? userId : 0L);

        if (userId == null && categoryId == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_request",
                    "At least one query parameter ('user_id' or 'category_id') is required for filtration");
        }

        Long effectiveUserId = userId;
        if ("user".equals(auth.getRole())) {
            if (userId != null && !userId.equals(auth.getAuthenticatedUserId())) {
                throw forbidden("Regular user can filter records only by their own user_id");
            }
            effectiveUserId = auth.getAuthenticatedUserId();
        }

        return recordRepository.filterRecords(effectiveUserId, categoryId).stream()
                .map(RecordResponseDto::fromEntity)
                .toList();
    }

    private ApiException forbidden(String message) {
        return new ApiException(HttpStatus.FORBIDDEN, "forbidden", message);
    }

    private Category findCategoryEntity(Long id) {
        return categoryRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "not_found",
                        "Category with id " + id + " not found"));
    }
}