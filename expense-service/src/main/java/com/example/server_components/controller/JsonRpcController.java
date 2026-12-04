package com.example.server_components.controller;

import com.example.server_components.dto.CategoryRequestDto;
import com.example.server_components.dto.RecordRequestDto;
import com.example.server_components.dto.RecordResponseDto;
import com.example.server_components.exception.ApiException;
import com.example.server_components.service.ExpenseService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
public class JsonRpcController {

    private final ExpenseService expenseService;

    public JsonRpcController(ExpenseService expenseService) {
        this.expenseService = expenseService;
    }

    @PostMapping("/rpc")
    public ResponseEntity<Object> handleRpc(@RequestBody Object body) {
        if (body instanceof List<?> batch) {
            if (batch.isEmpty()) {
                return ResponseEntity.badRequest().body(errorResponse(null, -32600, "Invalid Request: empty batch"));
            }
            List responses = new ArrayList<>();
            for (Object item : batch) {
                if (item instanceof Map<?, ?> reqMap) {
                    responses.add(processSingle(reqMap));
                } else {
                    responses.add(errorResponse(null, -32600, "Invalid Request item in batch"));
                }
            }
            return ResponseEntity.ok(responses);
        }

        if (body instanceof Map<?, ?> single) {
            return ResponseEntity.ok(processSingle(single));
        }

        return ResponseEntity.badRequest().body(errorResponse(null, -32600, "Invalid Request"));
    }

    private Map<String, Object> processSingle(Map<?, ?> req) {
        Object id = req.get("id");
        Object version = req.get("jsonrpc");
        Object methodObj = req.get("method");
        Map<?, ?> params = req.get("params") instanceof Map<?, ?> p ? p : Map.of();

        if (!"2.0".equals(version) || !(methodObj instanceof String method) || method.isBlank()) {
            return errorResponse(id, -32600, "Invalid JSON-RPC 2.0 request");
        }

        try {
            Object result = switch (method) {
                case "create_record" -> {
                    Long userId = toLong(params.get("user_id"), "user_id", true);
                    Long categoryId = toLong(params.get("category_id"), "category_id", true);
                    BigDecimal amount = toBigDecimal(params.get("amount"));
                    String createdAt = params.get("created_at") instanceof String s ? s : null;

                    RecordRequestDto dto = new RecordRequestDto();
                    dto.setUserId(userId);
                    dto.setCategoryId(categoryId);
                    dto.setAmount(amount);
                    dto.setCreatedAt(createdAt);

                    RecordResponseDto created = expenseService.createRecord(dto);
                    yield Map.of("record_id", created.id(), "status", "created");
                }
                case "get_records" -> {
                    Long userId = toLong(params.get("user_id"), "user_id", false);
                    Long categoryId = toLong(params.get("category_id"), "category_id", false);
                    yield expenseService.filterRecords(userId, categoryId);
                }
                case "create_category" -> {
                    CategoryRequestDto dto = buildCategoryDto(params);
                    yield expenseService.createPersonalCategory(dto);
                }
                case "create_global_category" -> {
                    CategoryRequestDto dto = buildCategoryDto(params);
                    yield expenseService.createGlobalCategory(dto);
                }
                case "get_categories" -> {
                    Long userId = toLong(params.get("user_id"), "user_id", false);
                    yield expenseService.getCategories(userId);
                }
                default -> throw new ApiException(HttpStatus.NOT_FOUND, "method_not_found",
                        "Method not found: " + method);
            };
            return successResponse(id, result);
        } catch (ApiException ex) {
            int code = switch (ex.getErrorCode()) {
                case "method_not_found" -> -32601;
                case "invalid_params" -> -32602;
                default -> -32600;
            };
            return errorResponse(id, code, ex.getMessage());
        } catch (Exception ex) {
            return errorResponse(id, -32602, "Invalid params: " + ex.getMessage());
        }
    }

    private CategoryRequestDto buildCategoryDto(Map<?, ?> params) {
        Object nameObj = params.get("name");
        if (!(nameObj instanceof String name) || name.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_params", "Field 'name' must not be blank");
        }
        CategoryRequestDto dto = new CategoryRequestDto();
        dto.setName(name);
        dto.setUserId(toLong(params.get("user_id"), "user_id", false));
        return dto;
    }

    private Long toLong(Object val, String fieldName, boolean required) {
        if (val == null) {
            if (required) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_params",
                        "Field '" + fieldName + "' is required");
            }
            return null;
        }
        if (val instanceof Number num) {
            return num.longValue();
        }
        throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_params",
                "Field '" + fieldName + "' must be a number");
    }

    private BigDecimal toBigDecimal(Object val) {
        if (val instanceof Number num) {
            BigDecimal amount = new BigDecimal(num.toString());
            if (amount.compareTo(new BigDecimal("0.01")) < 0) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_params",
                        "Field 'amount' must be at least 0.01");
            }
            return amount;
        }
        throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_params",
                "Field 'amount' must be a number");
    }

    private Map<String, Object> successResponse(Object id, Object result) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("jsonrpc", "2.0");
        map.put("result", result);
        map.put("id", id);
        return map;
    }

    private Map<String, Object> errorResponse(Object id, int code, String message) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("jsonrpc", "2.0");
        map.put("error", Map.of("code", code, "message", message));
        map.put("id", id);
        return map;
    }
}