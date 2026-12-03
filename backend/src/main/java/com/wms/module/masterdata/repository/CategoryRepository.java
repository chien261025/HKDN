package com.wms.module.masterdata.repository;

import com.wms.module.masterdata.entity.Category;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface CategoryRepository extends JpaRepository<Category, Long> {
    Optional<Category> findByCode(String code);
    Optional<Category> findByCodeIgnoreCase(String code);
    List<Category> findByParentId(Long parentId);
    long countByParentIdAndDeletedAtIsNull(Long parentId);
    long countByParentIdAndDeletedAtIsNullAndIsActiveTrue(Long parentId);
    List<Category> findAllByOrderByCreatedAtDesc();
}
