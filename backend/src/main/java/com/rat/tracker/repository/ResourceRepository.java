package com.rat.tracker.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.JpaRepository;

import com.rat.tracker.entity.Resource;

import jakarta.persistence.LockModeType;

public interface ResourceRepository
        extends JpaRepository<Resource, Long> {

    Optional<Resource> findByEmail(String email);

    Optional<Resource> findByEmailIgnoreCase(String email);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select resource from Resource resource where resource.employeeId = :employeeId")
    Optional<Resource> findByEmployeeIdForUpdate(@Param("employeeId") String employeeId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select resource from Resource resource where lower(resource.email) = lower(:email)")
    Optional<Resource> findByEmailForUpdate(@Param("email") String email);

    Optional<Resource> findByEmployeeId(String employeeId);

    List<Resource> findByNameContainingIgnoreCase(String name);
}