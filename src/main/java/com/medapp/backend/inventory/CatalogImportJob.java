package com.medapp.backend.inventory;

import java.io.IOException;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Loads all medications authorised in Switzerland into the catalog, so that a scanned GTIN resolves to a name.
 * Swissmedic publishes new data once a month. Running it again, or on several instances at once, is harmless.
 */
@Component
class CatalogImportJob {

    private static final Logger log = LoggerFactory.getLogger(CatalogImportJob.class);
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
    private static final Duration READ_TIMEOUT = Duration.ofSeconds(60);

    private final CatalogProperties properties;
    private final MedicationCatalog catalog;
    private final RestClient client;

    /** Version of the last imported archive. Lost on restart, which only causes one more import. */
    private volatile String importedEtag;

    CatalogImportJob(CatalogProperties properties, MedicationCatalog catalog) {
        this.properties = properties;
        this.catalog = catalog;
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .connectTimeout(CONNECT_TIMEOUT)
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build());
        requestFactory.setReadTimeout(READ_TIMEOUT);
        this.client = RestClient.builder().requestFactory(requestFactory).build();
    }

    /** Fills the catalog shortly after the first start, without delaying the start. */
    @Scheduled(initialDelayString = "${app.catalog.initial-delay}")
    void runAfterStartup() {
        run();
    }

    @Scheduled(cron = "${app.catalog.cron}", zone = "Europe/Zurich")
    void run() {
        if (!properties.enabled()) {
            return;
        }
        try {
            client.get()
                    .uri(properties.url())
                    .headers(headers -> {
                        if (importedEtag != null) {
                            headers.setIfNoneMatch(importedEtag);
                        }
                    })
                    .exchange((request, response) -> {
                        importFrom(response);
                        return null;
                    });
        } catch (RuntimeException ex) {
            // The catalog keeps its data and the next run tries again.
            log.error("Medication catalog import failed", ex);
        }
    }

    private void importFrom(RestClient.RequestHeadersSpec.ConvertibleClientHttpResponse response) throws IOException {
        if (response.getStatusCode().isSameCodeAs(HttpStatus.NOT_MODIFIED)) {
            log.info("Medication catalog is up to date");
            return;
        }
        if (!response.getStatusCode().isSameCodeAs(HttpStatus.OK)) {
            throw new IOException("Unexpected status " + response.getStatusCode());
        }
        List<CatalogMedication> medications = SwissmedicArchive.read(response.getBody());
        int written = catalog.store(medications);
        importedEtag = response.getHeaders().getFirst(HttpHeaders.ETAG);
        log.info("Medication catalog imported: {} packs, {} new or changed", medications.size(), written);
    }
}
