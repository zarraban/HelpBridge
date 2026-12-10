package com.example.help_bridge.common.audit;

import lombok.RequiredArgsConstructor;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.stereotype.Component;

import java.time.Instant;

@Aspect
@Component
@RequiredArgsConstructor
public class LoginAuditAspect {

    public static final String LOGIN_ACTION = "LOGIN";
    private static final String METHOD_NAME = "HelpBridgeAuthenticationManager.authenticate";

    private final AuditLogService auditLogService;

    @Around("execution(* com.example.help_bridge.common.security.service.HelpBridgeAuthenticationManager.authenticate(..)) && args(authentication)")
    public Object auditLogin(ProceedingJoinPoint joinPoint, Authentication authentication) throws Throwable {
        try {
            Object result = joinPoint.proceed();
            save(authentication, null);
            return result;
        } catch (AuthenticationException failure) {
            save(authentication, failure);
            throw failure;
        }
    }

    private void save(Authentication authentication, AuthenticationException failure) {
        String username = authentication.getName() == null ? "anonymous" : authentication.getName();
        auditLogService.save(new AuditLogCommand(
                LOGIN_ACTION,
                username,
                METHOD_NAME,
                null,
                null,
                Instant.now(),
                failure == null,
                failure == null ? null : failure.getClass().getName(),
                failure == null ? null : failure.getMessage()));
    }
}
