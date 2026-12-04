package com.example.server_components.repository;

import com.example.server_components.model.Category;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface CategoryRepository extends JpaRepository<Category, Long> {

    List<Category> findByUserIdIsNull();

    @Query("SELECT c FROM Category c WHERE c.userId IS NULL OR c.userId = :userId")
    List<Category> findVisibleForUser(@Param("userId") Long userId);
}