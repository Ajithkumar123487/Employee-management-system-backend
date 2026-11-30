package com.ems.controller;

import com.ems.entity.*;
import com.ems.repo.*;
import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import org.springframework.http.*;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import java.io.ByteArrayOutputStream;
import java.time.*;
import java.util.*;

/** Endpoints available to any logged-in user (employee screens + shared announcements). */
@RestController @RequestMapping("/api")
public class EmployeeController {
    private final UserRepository users;
    private final LeaveRepository leaves;
    private final AttendanceRepository attendance;
    private final PayrollRepository payroll;
    private final AnnouncementRepository announcements;

    public EmployeeController(UserRepository users, LeaveRepository leaves, AttendanceRepository attendance, PayrollRepository payroll, AnnouncementRepository announcements) { this.users = users; this.leaves = leaves; this.attendance = attendance; this.payroll = payroll; this.announcements = announcements; }

    private User me(Authentication a) { return users.findByEmail(a.getName()).orElseThrow(); }
    private ResponseEntity<?> msg(int code, String m) { return ResponseEntity.status(code).body(Map.of("message", m)); }

    @GetMapping("/announcements")
    public List<Announcement> announcements() { return announcements.findAllByOrderByPostedOnDesc(); }

    @GetMapping("/me/dashboard")
    public Map<String, Object> dashboard(Authentication a) {
        User u = me(a);
        LocalDate first = LocalDate.now().withDayOfMonth(1);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("pendingLeaves", leaves.countByEmployeeIdAndStatus(u.getId(), "PENDING"));
        m.put("approvedLeaves", leaves.countByEmployeeIdAndStatus(u.getId(), "APPROVED"));
        m.put("daysPresentThisMonth", attendance.countByEmployeeIdAndDateBetween(u.getId(), first, LocalDate.now()));
        m.put("payslips", payroll.countByEmployeeId(u.getId()));
        return m;
    }

    // ---------- Leave ----------
    @GetMapping("/leaves/my")
    public List<LeaveRequest> myLeaves(Authentication a) { return leaves.findByEmployeeIdOrderByIdDesc(me(a).getId()); }

    @PostMapping("/leaves")
    public ResponseEntity<?> apply(@RequestBody LeaveRequest in, Authentication a) {
        if (in.getStartDate() == null || in.getEndDate() == null || in.getEndDate().isBefore(in.getStartDate()))
            return msg(400, "Please provide a valid date range");
        in.setId(null);
        in.setEmployee(me(a));
        in.setStatus("PENDING");
        return ResponseEntity.ok(leaves.save(in));
    }

    // ---------- Attendance ----------
    @GetMapping("/attendance/my")
    public List<Attendance> myAttendance(Authentication a) { return attendance.findByEmployeeIdOrderByDateDesc(me(a).getId()); }

    @GetMapping("/attendance/today")
    public ResponseEntity<?> today(Authentication a) {
        return ResponseEntity.ok(attendance.findByEmployeeIdAndDate(me(a).getId(), LocalDate.now()).orElse(null));
    }

    @PostMapping("/attendance/clock-in")
    public ResponseEntity<?> clockIn(Authentication a) {
        User u = me(a);
        if (attendance.findByEmployeeIdAndDate(u.getId(), LocalDate.now()).isPresent())
            return msg(400, "You have already clocked in today");
        Attendance at = new Attendance();
        at.setEmployee(u);
        at.setDate(LocalDate.now());
        at.setClockIn(LocalTime.now().withNano(0));
        return ResponseEntity.ok(attendance.save(at));
    }

    @PostMapping("/attendance/clock-out")
    public ResponseEntity<?> clockOut(Authentication a) {
        Attendance at = attendance.findByEmployeeIdAndDate(me(a).getId(), LocalDate.now()).orElse(null);
        if (at == null) return msg(400, "Clock in first");
        if (at.getClockOut() != null) return msg(400, "You have already clocked out today");
        at.setClockOut(LocalTime.now().withNano(0));
        return ResponseEntity.ok(attendance.save(at));
    }

    // ---------- Payslips ----------
    @GetMapping("/payroll/my")
    public List<Payroll> myPayroll(Authentication a) { return payroll.findByEmployeeIdOrderByIdDesc(me(a).getId()); }

    @GetMapping("/payroll/{id}/pdf")
    public ResponseEntity<?> pdf(@PathVariable Long id, Authentication a) throws Exception {
        User u = me(a);
        Payroll p = payroll.findById(id).orElse(null);
        if (p == null) return msg(404, "Payslip not found");
        if (!"ADMIN".equals(u.getRole()) && !p.getEmployee().getId().equals(u.getId()))
            return msg(403, "Not allowed");

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document doc = new Document(PageSize.A4, 50, 50, 50, 50);
        PdfWriter.getInstance(doc, out);
        doc.open();
        Font h1 = new Font(Font.HELVETICA, 22, Font.BOLD);
        Font bold = new Font(Font.HELVETICA, 11, Font.BOLD);
        Font norm = new Font(Font.HELVETICA, 11);

        Paragraph title = new Paragraph("PAYSLIP", h1);
        title.setAlignment(Element.ALIGN_CENTER);
        doc.add(title);
        Paragraph sub = new Paragraph("Employee Management System - Pay period " + p.getMonth(), norm);
        sub.setAlignment(Element.ALIGN_CENTER);
        sub.setSpacingAfter(20);
        doc.add(sub);

        User e = p.getEmployee();
        PdfPTable info = new PdfPTable(2);
        info.setWidthPercentage(100);
        info.setSpacingAfter(15);
        addRow(info, "Employee", e.getName(), bold, norm);
        addRow(info, "Email", e.getEmail(), bold, norm);
        addRow(info, "Designation", e.getDesignation() == null ? "-" : e.getDesignation(), bold, norm);
        addRow(info, "Department", e.getDepartment() == null ? "-" : e.getDepartment().getName(), bold, norm);
        addRow(info, "Generated on", String.valueOf(p.getGeneratedOn()), bold, norm);
        doc.add(info);

        PdfPTable pay = new PdfPTable(2);
        pay.setWidthPercentage(100);
        addRow(pay, "Basic Salary", String.format("%.2f", p.getBasicSalary()), bold, norm);
        addRow(pay, "Allowances (+)", String.format("%.2f", p.getAllowances()), bold, norm);
        addRow(pay, "Deductions (-)", String.format("%.2f", p.getDeductions()), bold, norm);
        addRow(pay, "NET SALARY", String.format("%.2f", p.getNetSalary()), bold, bold);
        doc.add(pay);
        doc.close();

        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.APPLICATION_PDF);
        h.setContentDispositionFormData("attachment", "payslip-" + p.getMonth() + ".pdf");
        return new ResponseEntity<>(out.toByteArray(), h, HttpStatus.OK);
    }

    private void addRow(PdfPTable t, String k, String v, Font kf, Font vf) {
        PdfPCell a = new PdfPCell(new Phrase(k, kf)); a.setPadding(7);
        PdfPCell b = new PdfPCell(new Phrase(v, vf)); b.setPadding(7);
        t.addCell(a); t.addCell(b);
    }
}
