package com.ems.controller;

import com.ems.entity.*;
import com.ems.repo.*;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import java.time.*;
import java.util.*;

@RestController @RequestMapping("/api/admin")
public class AdminController {
    private final UserRepository users;
    private final DepartmentRepository departments;
    private final LeaveRepository leaves;
    private final AttendanceRepository attendance;
    private final PayrollRepository payroll;
    private final AnnouncementRepository announcements;
    private final PasswordEncoder encoder;

    public AdminController(UserRepository users, DepartmentRepository departments, LeaveRepository leaves, AttendanceRepository attendance, PayrollRepository payroll, AnnouncementRepository announcements, PasswordEncoder encoder) { this.users = users; this.departments = departments; this.leaves = leaves; this.attendance = attendance; this.payroll = payroll; this.announcements = announcements; this.encoder = encoder; }

    private ResponseEntity<?> msg(int code, String m) { return ResponseEntity.status(code).body(Map.of("message", m)); }

    // ---------- Dashboard (live counts, recalculated on every request) ----------
    @GetMapping("/dashboard")
    public Map<String, Object> dashboard() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("employees", users.countByRoleAndStatus("EMPLOYEE", "APPROVED"));
        m.put("pendingSignups", users.countByRoleAndStatus("EMPLOYEE", "PENDING"));
        m.put("departments", departments.count());
        m.put("pendingLeaves", leaves.countByStatus("PENDING"));
        m.put("presentToday", attendance.countByDate(LocalDate.now()));
        m.put("payslipsThisMonth", payroll.countByMonth(YearMonth.now().toString()));
        m.put("announcements", announcements.count());
        return m;
    }

    // ---------- Employees ----------
    @GetMapping("/employees")
    public List<User> employees() { return users.findByRoleOrderByIdDesc("EMPLOYEE"); }

    @PostMapping("/employees")
    public ResponseEntity<?> addEmployee(@RequestBody User u) {
        if (users.findByEmail(u.getEmail()).isPresent()) return msg(400, "Email already exists");
        u.setId(null);
        u.setRole("EMPLOYEE");
        u.setStatus("APPROVED");
        u.setPassword(encoder.encode(u.getPassword() == null || u.getPassword().isBlank() ? "welcome123" : u.getPassword()));
        return ResponseEntity.ok(users.save(u));
    }

    @PutMapping("/employees/{id}")
    public ResponseEntity<?> updateEmployee(@PathVariable Long id, @RequestBody User in) {
        User u = users.findById(id).orElse(null);
        if (u == null) return msg(404, "Employee not found");
        u.setName(in.getName());
        u.setPhone(in.getPhone());
        u.setDesignation(in.getDesignation());
        u.setBasicSalary(in.getBasicSalary());
        u.setDepartment(in.getDepartment() == null || in.getDepartment().getId() == null ? null : in.getDepartment());
        if (in.getPassword() != null && !in.getPassword().isBlank()) u.setPassword(encoder.encode(in.getPassword()));
        return ResponseEntity.ok(users.save(u));
    }

    @PutMapping("/employees/{id}/{action}")
    public ResponseEntity<?> approveOrReject(@PathVariable Long id, @PathVariable String action) {
        User u = users.findById(id).orElse(null);
        if (u == null) return msg(404, "Employee not found");
        if (action.equals("approve")) u.setStatus("APPROVED");
        else if (action.equals("reject")) u.setStatus("REJECTED");
        else return msg(400, "Invalid action");
        return ResponseEntity.ok(users.save(u));
    }

    @Transactional
    @DeleteMapping("/employees/{id}")
    public ResponseEntity<?> deleteEmployee(@PathVariable Long id) {
        leaves.deleteByEmployeeId(id);
        attendance.deleteByEmployeeId(id);
        payroll.deleteByEmployeeId(id);
        users.deleteById(id);
        return msg(200, "Deleted");
    }

    // ---------- Departments ----------
    @GetMapping("/departments")
    public List<Department> departments() { return departments.findAll(); }

    @PostMapping("/departments")
    public ResponseEntity<?> addDepartment(@RequestBody Department d) {
        d.setId(null);
        try { return ResponseEntity.ok(departments.save(d)); }
        catch (Exception e) { return msg(400, "Department name must be unique"); }
    }

    @PutMapping("/departments/{id}")
    public ResponseEntity<?> updateDepartment(@PathVariable Long id, @RequestBody Department in) {
        Department d = departments.findById(id).orElse(null);
        if (d == null) return msg(404, "Not found");
        d.setName(in.getName());
        d.setDescription(in.getDescription());
        try { return ResponseEntity.ok(departments.save(d)); }
        catch (Exception e) { return msg(400, "Department name must be unique"); }
    }

    @Transactional
    @DeleteMapping("/departments/{id}")
    public ResponseEntity<?> deleteDepartment(@PathVariable Long id) {
        for (User u : users.findByDepartmentId(id)) { u.setDepartment(null); users.save(u); }
        departments.deleteById(id);
        return msg(200, "Deleted");
    }

    // ---------- Leaves ----------
    @GetMapping("/leaves")
    public List<LeaveRequest> allLeaves() { return leaves.findAllByOrderByIdDesc(); }

    @PutMapping("/leaves/{id}/{action}")
    public ResponseEntity<?> decideLeave(@PathVariable Long id, @PathVariable String action) {
        LeaveRequest l = leaves.findById(id).orElse(null);
        if (l == null) return msg(404, "Not found");
        if (action.equals("approve")) l.setStatus("APPROVED");
        else if (action.equals("reject")) l.setStatus("REJECTED");
        else return msg(400, "Invalid action");
        return ResponseEntity.ok(leaves.save(l));
    }

    // ---------- Attendance ----------
    @GetMapping("/attendance")
    public List<Attendance> allAttendance() { return attendance.findAllByOrderByDateDescIdDesc(); }

    // ---------- Payroll ----------
    record PayrollReq(Long employeeId, String month, double allowances, double deductions) {}

    @GetMapping("/payroll")
    public List<Payroll> allPayroll() { return payroll.findAllByOrderByIdDesc(); }

    @PostMapping("/payroll")
    public ResponseEntity<?> runPayroll(@RequestBody PayrollReq r) {
        User e = users.findById(r.employeeId()).orElse(null);
        if (e == null) return msg(404, "Employee not found");
        if (payroll.findByEmployeeIdAndMonth(e.getId(), r.month()).isPresent())
            return msg(400, "Payslip already generated for this employee and month");
        Payroll p = new Payroll();
        p.setEmployee(e);
        p.setMonth(r.month());
        p.setBasicSalary(e.getBasicSalary());
        p.setAllowances(r.allowances());
        p.setDeductions(r.deductions());
        p.setNetSalary(e.getBasicSalary() + r.allowances() - r.deductions());
        p.setGeneratedOn(LocalDate.now());
        return ResponseEntity.ok(payroll.save(p));
    }

    @DeleteMapping("/payroll/{id}")
    public ResponseEntity<?> deletePayroll(@PathVariable Long id) { payroll.deleteById(id); return msg(200, "Deleted"); }

    // ---------- Announcements ----------
    @PostMapping("/announcements")
    public Announcement post(@RequestBody Announcement a) {
        a.setId(null);
        a.setPostedOn(LocalDateTime.now());
        return announcements.save(a);
    }

    @DeleteMapping("/announcements/{id}")
    public ResponseEntity<?> deleteAnnouncement(@PathVariable Long id) { announcements.deleteById(id); return msg(200, "Deleted"); }
}
