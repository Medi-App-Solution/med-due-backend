package com.medapp.backend.inventory;

import java.net.URI;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Settings of the {@link CatalogImportJob}. */
@ConfigurationProperties(prefix = "app.catalog")
record CatalogProperties(boolean enabled, URI url) {}
