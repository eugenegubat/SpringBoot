package com.grocerypos.config;

import com.grocerypos.service.UserService;
import com.grocerypos.service.LoyaltyMemberService;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

@Configuration
public class SecurityConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public ApplicationRunner defaultAccountInitializer(UserService userService) {
        return args -> userService.ensureDefaultUsers();
    }

    @Bean
    public ApplicationRunner sampleLoyaltyMemberInitializer(LoyaltyMemberService loyaltyMemberService) {
        return args -> loyaltyMemberService.ensureSampleMembers();
    }
}
