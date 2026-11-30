package com.ems.repo;

import com.ems.entity.LeaveRequest;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface LeaveRepository extends JpaRepository<LeaveRequest, Long> {
    List<LeaveRequest> findAllByOrderByIdDesc();
    List<LeaveRequest> findByEmployeeIdOrderByIdDesc(Long employeeId);
    long countByStatus(String status);
    long countByEmployeeIdAndStatus(Long employeeId, String status);
    void deleteByEmployeeId(Long employeeId);
}
