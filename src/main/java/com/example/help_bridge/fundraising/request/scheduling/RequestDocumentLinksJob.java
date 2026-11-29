package com.example.help_bridge.fundraising.request.scheduling;

import com.example.help_bridge.fundraising.request.DocumentUrl;
import com.example.help_bridge.fundraising.request.repository.RequestDocumentRepository;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.event.Level;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Component
class RequestDocumentLinksJob {

    private final RequestDocumentRepository documentRepository;
    private final String instanceId;

    RequestDocumentLinksJob(RequestDocumentRepository documentRepository,
                            @Value("${helpbridge.scheduling.instance-id:${HOSTNAME:localhost}:${server.port:8080}}")
                            String instanceId) {
        this.documentRepository = documentRepository;
        this.instanceId = instanceId;
    }

    @Scheduled(cron = "${helpbridge.scheduling.document-links.cron:0 10 * * * *}", zone = "UTC")
    @Transactional(readOnly = true)
    public void checkLinks() {
        long checkedCount = 0;
        long invalidCount = 0;
        try (var urls = documentRepository.streamFileUrls()) {
            var iterator = urls.iterator();
            while (iterator.hasNext()) {
                checkedCount++;
                if (!DocumentUrl.isSafeWebUrl(iterator.next())) {
                    invalidCount++;
                }
            }
        }

        log.atLevel(invalidCount == 0 ? Level.INFO : Level.WARN)
                .log("job=request-document-links instance={} checkedCount={} invalidCount={}",
                        instanceId, checkedCount, invalidCount);
    }
}
