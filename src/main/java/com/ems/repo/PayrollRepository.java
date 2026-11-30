package com.ems.repo;

import com.ems.entity.Payroll;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;

public interface PayrollRepository extends JpaRepository<Payroll, Long> {
    List<Payroll> findAllByOrderByIdDesc();
    List<Payroll> findByEmployeeIdOrderByIdDesc(Long employeeId);
    Optional<Payroll> findByEmployeeIdAndMonth(Long employeeId, String month);
    long countByMonth(String month);
    long countByEmployeeId(Long employeeId);
    void deleteByEmployeeId(Long employeeId);
}
