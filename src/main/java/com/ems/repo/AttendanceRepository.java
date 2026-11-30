package com.ems.repo;

import com.ems.entity.Attendance;
import org.springframework.data.jpa.repository.JpaRepository;
import java.time.LocalDate;
import java.util.*;

public interface AttendanceRepository extends JpaRepository<Attendance, Long> {
    List<Attendance> findAllByOrderByDateDescIdDesc();
    List<Attendance> findByEmployeeIdOrderByDateDesc(Long employeeId);
    Optional<Attendance> findByEmployeeIdAndDate(Long employeeId, LocalDate date);
    long countByDate(LocalDate date);
    long countByEmployeeIdAndDateBetween(Long employeeId, LocalDate from, LocalDate to);
    void deleteByEmployeeId(Long employeeId);
}
