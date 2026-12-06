package com.example.help_bridge.common.config;

import com.example.help_bridge.common.security.filter.BlockedAccountFilter;
import com.example.help_bridge.common.security.filter.JwtAuthenticationFilter;
import com.example.help_bridge.common.security.filter.JwtLoginFilter;
import com.example.help_bridge.common.security.service.JwtService;
import com.example.help_bridge.common.security.service.JwtValidatorService;
import com.example.help_bridge.common.web.WebLoginFailureHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AccountStatusUserDetailsChecker;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsChecker;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import tools.jackson.databind.ObjectMapper;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfiguration {

    private static final String API_PATHS = "/api/**";
    private static final String SYSTEM_ADMIN_ROLE = "SYSTEM_ADMIN";
    private static final String FUND_REPRESENTATIVE_ROLE = "FUND_REPRESENTATIVE";
    private static final String APPLICANT_ROLE = "APPLICANT";

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public UserDetailsChecker accountStatusChecker() {
        return new AccountStatusUserDetailsChecker();
    }

    @Bean
    @Order(1)
    public SecurityFilterChain actuatorFilterChain(HttpSecurity http,
                                                   UserDetailsService userDetailsService,
                                                   PasswordEncoder passwordEncoder) throws Exception {
        DaoAuthenticationProvider adminProvider = new DaoAuthenticationProvider(
                email -> userDetailsService.loadUserByUsername(SYSTEM_ADMIN_ROLE + ":" + email.trim()));
        adminProvider.setPasswordEncoder(passwordEncoder);
        AuthenticationManager actuatorAuthManager = new ProviderManager(adminProvider);

        return http
                .securityMatcher("/actuator/**")
                // The management POST accepts HTTP Basic without a token. Production exposes health only.
                .csrf(AbstractHttpConfigurer::disable)
                .cors(Customizer.withDefaults())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers("/actuator/health", "/actuator/health/**", "/actuator/info").permitAll()
                        .anyRequest().hasRole(SYSTEM_ADMIN_ROLE))
                .httpBasic(Customizer.withDefaults())
                .authenticationManager(actuatorAuthManager)
                .build();
    }

    @Bean
    @Order(2)
    public SecurityFilterChain securityFilterChain(HttpSecurity http,
                                                   JwtValidatorService jwtValidatorService,
                                                   JwtService jwtService,
                                                   UserDetailsService userDetailsService,
                                                   AuthenticationManager authenticationManager,
                                                   ObjectMapper objectMapper,
                                                   AuthenticationEntryPoint authenticationEntryPoint,
                                                   AccessDeniedHandler accessDeniedHandler,
                                                   UserDetailsChecker accountStatusChecker) throws Exception {
        JwtLoginFilter jwtLoginFilter = new JwtLoginFilter(authenticationManager, jwtService, objectMapper, authenticationEntryPoint);
        JwtAuthenticationFilter jwtAuthenticationFilter =
                new JwtAuthenticationFilter(jwtValidatorService, userDetailsService, authenticationEntryPoint, accountStatusChecker);
        return http
                .securityMatcher(API_PATHS, "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html")
                // API authentication uses a bearer header and does not read the browser session.
                .csrf(csrf -> csrf.ignoringRequestMatchers(API_PATHS))
                .cors(Customizer.withDefaults())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler))
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
                        .anyRequest().authenticated())
                .addFilterBefore(jwtLoginFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
                .build();
    }

    @Bean
    @Order(3)
    public SecurityFilterChain webFilterChain(HttpSecurity http,
                                              AuthenticationManager authenticationManager,
                                              UserDetailsService userDetailsService,
                                              org.springframework.beans.factory.ObjectProvider<com.example.help_bridge.fundraising.request.security.RequestAccessPolicy> requestAccessPolicy) throws Exception {
        return http
                .authenticationManager(authenticationManager)
                .addFilterAfter(new BlockedAccountFilter(userDetailsService),
                        org.springframework.security.web.context.SecurityContextHolderFilter.class)
                .addFilterAfter(new com.example.help_bridge.common.security.filter.UnapprovedFundFilter(requestAccessPolicy),
                        BlockedAccountFilter.class)
                .csrf(Customizer.withDefaults())
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers("/login", "/register", "/register/**", "/verify-email", "/resend-verification",
                                "/forgot-password", "/reset-password", "/css/**", "/js/**", "/error", "/error/**").permitAll()
                        .requestMatchers("/admin", "/admin/**").hasRole(SYSTEM_ADMIN_ROLE)
                        .requestMatchers("/system-admins", "/system-admins/**", "/fund-representatives",
                                "/fund-representatives/**", "/donors", "/donors/**", "/funds/new",
                                "/funds/*/status", "/funds/*/delete").hasRole(SYSTEM_ADMIN_ROLE)
                        .requestMatchers("/funds", "/funds/**").hasAnyRole(SYSTEM_ADMIN_ROLE, FUND_REPRESENTATIVE_ROLE)
                        .requestMatchers("/fundraisers/*/mail").hasRole(FUND_REPRESENTATIVE_ROLE)
                        .requestMatchers("/my/statistics").hasRole("VOLUNTEER")
                        .requestMatchers("/requests/new").hasRole(APPLICANT_ROLE)
                        .requestMatchers(HttpMethod.POST, "/requests").hasRole(APPLICANT_ROLE)
                        .requestMatchers(HttpMethod.POST, "/requests/*/review").hasRole(SYSTEM_ADMIN_ROLE)
                        .requestMatchers(HttpMethod.GET, "/requests")
                        .hasAnyRole(APPLICANT_ROLE, FUND_REPRESENTATIVE_ROLE, SYSTEM_ADMIN_ROLE)
                        .anyRequest().authenticated())
                .formLogin(form -> form
                        .loginPage("/login")
                        .defaultSuccessUrl("/home", true)
                        .failureHandler(new WebLoginFailureHandler()))
                .sessionManagement(session -> session.invalidSessionUrl("/login?expired"))
                .logout(logout -> logout
                        .deleteCookies("JSESSIONID")
                        .logoutSuccessUrl("/login?logout"))
                .build();
    }
}
