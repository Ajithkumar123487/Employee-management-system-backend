package com.ems.repo;

import com.ems.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;

public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByEmail(String email);
    List<User> findByRoleOrderByIdDesc(String role);
    List<User> findByRoleAndStatus(String role, String status);
    long countByRoleAndStatus(String role, String status);
    List<User> findByDepartmentId(Long departmentId);
}
