package com.dellivery.ndr.conversation;

import com.dellivery.ndr.tms.TmsClient;
import com.dellivery.ndr.tms.TmsClientFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

/** Starts a conversation for every open NDR. Enabled with POLL_ENABLED=true. */
@Component
@ConditionalOnProperty(name = "app.poll-enabled", havingValue = "true")
public class NdrPoller {
    private static final Logger log = LoggerFactory.getLogger(NdrPoller.class);

    private final TmsClientFactory factory;
    private final ConversationService conversations;
    private final String apiKey;

    public NdrPoller(TmsClientFactory factory, ConversationService conversations,
                     @Value("${app.tms.api-key}") String apiKey) {
        this.factory = factory;
        this.conversations = conversations;
        this.apiKey = apiKey;
    }

    @Scheduled(fixedDelay = 120_000, initialDelay = 5_000)
    public void poll() {
        if (apiKey.isBlank()) return;
        try {
            TmsClient tms = factory.forKey(apiKey);
            for (JsonNode event : tms.openNdrs()) {
                try {
                    conversations.startFromEvent(tms, event.path("awb").asString(""), event);
                } catch (RuntimeException e) {
                    // only the type: messages can contain customer data
                    log.warn("Skipped one NDR: {}", e.getClass().getSimpleName());
                }
            }
        } catch (RuntimeException e) {
            log.warn("NDR poll failed: {}", e.getClass().getSimpleName());
        }
    }
}
