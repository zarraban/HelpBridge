package com.example.help_bridge.common.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@Profile("dev")
public class DevH2ConsoleSecurityConfiguration {

    private static final String CONSOLE_PATH = "/h2-console";
    private static final String CONSOLE_SUBPATHS = CONSOLE_PATH + "/**";

    @SuppressWarnings("java:S4502")
    @Bean
    @Order(0)
    public SecurityFilterChain h2ConsoleFilterChain(HttpSecurity http) throws Exception {
        return http
                .securityMatcher(CONSOLE_PATH, CONSOLE_SUBPATHS)
                .authorizeHttpRequests(authorize -> authorize.anyRequest().permitAll())
                .csrf(csrf -> csrf.ignoringRequestMatchers(CONSOLE_PATH, CONSOLE_SUBPATHS))
                .headers(headers -> headers.frameOptions(frame -> frame.sameOrigin()))
                .build();
    }
}
