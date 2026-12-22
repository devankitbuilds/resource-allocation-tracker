package com.rat.tracker.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.rat.tracker.entity.ResourceSkill;
import com.rat.tracker.entity.ResourceSkillId;

public interface ResourceSkillRepository
        extends JpaRepository<ResourceSkill, ResourceSkillId> {

    List<ResourceSkill> findByResourceId(Long resourceId);

    List<ResourceSkill> findBySkillId(Long skillId);

    @Modifying
    @Query("delete from ResourceSkill resourceSkill where resourceSkill.resource.id = :resourceId")
    void deleteByResourceId(@Param("resourceId") Long resourceId);
}