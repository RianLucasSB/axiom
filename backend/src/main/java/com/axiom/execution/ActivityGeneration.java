package com.axiom.execution;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Brings the Activities in line with the curriculum on every start, after the {@code ApplicationRunner}s. So a
 * curriculum import that runs as a command is picked up at the end of that same process.
 */
@Component
class ActivityGeneration {

    private static final Logger log = LoggerFactory.getLogger(ActivityGeneration.class);

    private final ActivityCatalog catalog;

    ActivityGeneration(ActivityCatalog catalog) {
        this.catalog = catalog;
    }

    @EventListener(ApplicationReadyEvent.class)
    void generate() {
        log.info("Activities created or updated from primary resources: {}", catalog.generateFromPrimaryResources());
    }
}
