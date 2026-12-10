package com.example.help_bridge.common.config;

import com.example.help_bridge.common.cache.CacheNames;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;
import java.util.List;

@Configuration(proxyBeanMethods = false)
@EnableCaching
class CacheConfiguration {

    @Bean
    CacheManager cacheManager(
            @Value("${helpbridge.cache.reports.ttl:PT10M}") Duration reportsTtl,
            @Value("${helpbridge.cache.reports.max-size:500}") long reportsMaxSize) {
        CaffeineCacheManager cacheManager = new CaffeineCacheManager();
        cacheManager.setAllowNullValues(false);
        cacheManager.setCaffeine(Caffeine.newBuilder()
                .expireAfterWrite(reportsTtl)
                .maximumSize(reportsMaxSize)
                .recordStats());
        cacheManager.setCacheNames(List.of(CacheNames.FUND_REPORTS, CacheNames.VOLUNTEER_REPORTS));
        return cacheManager;
    }
}
