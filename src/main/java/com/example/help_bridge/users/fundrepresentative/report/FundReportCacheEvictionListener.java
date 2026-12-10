package com.example.help_bridge.users.fundrepresentative.report;

import com.example.help_bridge.common.cache.CacheNames;
import com.example.help_bridge.fundraising.fundraiser.event.FundraiserClosedEvent;
import com.example.help_bridge.users.volunteer.event.VolunteerRegisteredEvent;
import com.example.help_bridge.users.volunteer.event.VolunteerRemovedEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
@Slf4j
class FundReportCacheEvictionListener {

    @TransactionalEventListener(
            classes = {FundraiserClosedEvent.class, VolunteerRegisteredEvent.class, VolunteerRemovedEvent.class},
            fallbackExecution = true)
    @CacheEvict(cacheNames = {CacheNames.FUND_REPORTS, CacheNames.VOLUNTEER_REPORTS}, allEntries = true)
    public void evictReportCaches() {
        log.debug("Evicted fund and volunteer report caches after domain change");
    }
}
