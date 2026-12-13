package com.osint;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import com.osint.source.SourceMetadata;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** A deployment's collection context, never a resolved event location. */
@ConfigurationProperties("eagle-eye.collector")
public record CollectorProperties(
        @DefaultValue("pl") String nationId,
        @DefaultValue("eagle-eye.raw-reports.pl") String topic,
        @DefaultValue List<SourceMetadata> sources) {
    public CollectorProperties {
        if (nationId == null || !nationId.matches("[a-z]{2}")
                || !Arrays.asList(Locale.getISOCountries()).contains(nationId.toUpperCase(Locale.ROOT))) {
            throw new IllegalArgumentException("Collector nation ID must be a lowercase ISO 3166-1 alpha-2 code");
        }
        if (!("eagle-eye.raw-reports." + nationId).equals(topic)) {
            throw new IllegalArgumentException("Collector topic must match its configured nation ID");
        }
        sources = sources == null ? List.of() : List.copyOf(sources);
    }
}
