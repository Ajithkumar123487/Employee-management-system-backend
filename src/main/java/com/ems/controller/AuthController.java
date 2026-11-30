package com.ems.controller;

import com.ems.entity.User;
import com.ems.repo.UserRepository;
import com.ems.security.JwtUtil;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;
import java.util.Map;

@RestController @RequestMapping("/api/auth")
public class AuthController {
    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final JwtUtil jwt;

    public AuthController(UserRepository users, PasswordEncoder encoder, JwtUtil jwt) { this.users = users; this.encoder = encoder; this.jwt = jwt; }

    record LoginReq(String email, String password) {}

    /** Employee sign-up: account is created as PENDING until admin approves. */
    @PostMapping("/register")
    public ResponseEntity<?> register(@RequestBody User u) {
        if (u.getEmail() == null || u.getPassword() == null || u.getName() == null)
            return ResponseEntity.badRequest().body(Map.of("message", "Name, email and password are required"));
        if (users.findByEmail(u.getEmail()).isPresent())
            return ResponseEntity.badRequest().body(Map.of("message", "Email already registered"));
        u.setId(null);
        u.setRole("EMPLOYEE");
        u.setStatus("PENDING");
        u.setDepartment(null);
        u.setBasicSalary(0);
        u.setPassword(encoder.encode(u.getPassword()));
        users.save(u);
        return ResponseEntity.ok(Map.of("message", "Registered successfully. Please wait for admin approval."));
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody LoginReq req) {
        User u = users.findByEmail(req.email()).orElse(null);
        if (u == null || !encoder.matches(req.password(), u.getPassword()))
            return ResponseEntity.status(401).body(Map.of("message", "Invalid email or password"));
        if ("PENDING".equals(u.getStatus()))
            return ResponseEntity.status(403).body(Map.of("message", "Your account is awaiting admin approval"));
        if ("REJECTED".equals(u.getStatus()))
            return ResponseEntity.status(403).body(Map.of("message", "Your sign-up request was rejected"));
        return ResponseEntity.ok(Map.of("token", jwt.generate(u.getEmail(), u.getRole()), "user", u));
    }
}
