package com.example.help_bridge.support;

import org.junit.jupiter.api.extension.AfterEachCallback;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.context.ApplicationContext;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.test.context.junit.jupiter.SpringExtension;

/**
 * Notifications are queued by {@code @Async} listeners after a request has returned. Wait for them to finish
 * before the database is cleaned, otherwise a late write can deadlock with the TRUNCATE that resets the data.
 * Also clears in-memory caches because {@code reset-data.sql} truncates tables and restarts primary-key sequences.
 */
public class AsyncWorkSettledExtension implements AfterEachCallback {

    @Override
    public void afterEach(ExtensionContext context) throws Exception {
        ApplicationContext applicationContext = SpringExtension.getApplicationContext(context);
        waitForAsyncExecutor(applicationContext);
        clearCaches(applicationContext);
    }

    private static void waitForAsyncExecutor(ApplicationContext applicationContext) throws InterruptedException {
        if (!applicationContext.containsBean("applicationTaskExecutor")) {
            return;
        }
        Object bean = applicationContext.getBean("applicationTaskExecutor");
        if (!(bean instanceof ThreadPoolTaskExecutor executor)) {
            return;
        }
        long deadline = System.nanoTime() + 5_000_000_000L;
        while ((executor.getActiveCount() > 0 || !executor.getThreadPoolExecutor().getQueue().isEmpty())
                && System.nanoTime() < deadline) {
            Thread.sleep(20);
        }
    }

    private static void clearCaches(ApplicationContext applicationContext) {
        applicationContext.getBeanProvider(CacheManager.class).ifAvailable(cacheManager -> {
            for (String cacheName : cacheManager.getCacheNames()) {
                Cache cache = cacheManager.getCache(cacheName);
                if (cache != null) {
                    cache.clear();
                }
            }
        });
    }
}
