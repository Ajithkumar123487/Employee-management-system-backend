package com.ems;

import com.ems.entity.User;
import com.ems.repo.UserRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.security.crypto.password.PasswordEncoder;

@SpringBootApplication
public class EmsApplication {
    public static void main(String[] args) { SpringApplication.run(EmsApplication.class, args); }

    /** Creates the default admin on first run: admin@ems.com / admin123 */
    @Bean
    CommandLineRunner seed(UserRepository users, PasswordEncoder enc) {
        return args -> {
            if (users.findByEmail("admin@ems.com").isEmpty()) {
                User a = new User();
                a.setName("System Admin"); a.setEmail("admin@ems.com");
                a.setPassword(enc.encode("admin123"));
                a.setRole("ADMIN"); a.setStatus("APPROVED"); a.setDesignation("HR Manager");
                users.save(a);
            }
        };
    }
}
