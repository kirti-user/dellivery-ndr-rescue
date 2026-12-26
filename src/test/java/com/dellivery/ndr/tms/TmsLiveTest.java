package com.dellivery.ndr.tms;

import static org.junit.jupiter.api.Assertions.assertFalse;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

/** Read-only check against the real sandbox. Runs only when TMS_API_KEY is set. */
@EnabledIfEnvironmentVariable(named = "TMS_API_KEY", matches = ".+")
class TmsLiveTest {
    @Test
    void readsEveryPageOfOpenNdrs() {
        var base = System.getenv().getOrDefault("TMS_BASE_URL", "https://d2fx6o52qv8n2b.cloudfront.net");
        var tms = new TmsClientFactory(base, 30)
                .forKey(System.getenv("TMS_API_KEY"));
        var all = tms.openNdrs();
        System.out.println("Open NDRs read: " + all.size());
        assertFalse(all.isEmpty());
    }
}
