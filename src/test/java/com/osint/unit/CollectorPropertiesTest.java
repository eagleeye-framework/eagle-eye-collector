package com.osint.unit;

import java.util.List;
import java.util.Map;
import com.osint.CollectorProperties;
import com.osint.ingestion.FeedCollectionConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;
import static org.junit.jupiter.api.Assertions.*;

class CollectorPropertiesTest {
    @Test
    void defaultsArePolandAndItalyOverridesBindWithoutChangingCode() {
        var defaults = new Binder(new MapConfigurationPropertySource(Map.of()))
                .bindOrCreate("eagle-eye.collector", Bindable.of(CollectorProperties.class));
        assertEquals("pl", defaults.nationId());
        assertEquals("eagle-eye.raw-reports.pl", defaults.topic());
        assertTrue(defaults.sources().isEmpty());
        var italy = new Binder(new MapConfigurationPropertySource(Map.of(
                "eagle-eye.collector.nation-id", "it", "eagle-eye.collector.topic", "eagle-eye.raw-reports.it")))
                .bind("eagle-eye.collector", Bindable.of(CollectorProperties.class)).get();
        assertEquals("it", italy.nationId());
        assertEquals("eagle-eye.raw-reports.it", italy.topic());
    }

    @Test
    void countryAndTopicMustMatchWithoutNormalizingInput() {
        for (String country : List.of("PL", "poland", "zz", "")) {
            assertThrows(IllegalArgumentException.class,
                    () -> new CollectorProperties(country, "eagle-eye.raw-reports." + country, List.of()));
        }
        assertThrows(IllegalArgumentException.class,
                () -> new CollectorProperties("pl", "eagle-eye.raw-reports.it", List.of()));
    }

    @Test
    void enabledCollectionRejectsACrossCountryTargetBeforeCreatingAJob() {
        // Exercise the Spring bean factory method through a context, without any real client.
        try (var context = new org.springframework.context.annotation.AnnotationConfigApplicationContext()) {
            context.getEnvironment().getPropertySources().addFirst(new org.springframework.core.env.MapPropertySource(
                    "enabled", Map.of("eagle-eye.collection.enabled", "true",
                            "eagle-eye.collection.targets[0].query", "Italia",
                            "eagle-eye.collection.targets[0].requested-area.scope", "NATION",
                            "eagle-eye.collection.targets[0].requested-area.nation-id", "it")));
            context.registerBean(CollectorProperties.class,
                    () -> new CollectorProperties("pl", "eagle-eye.raw-reports.pl", List.of()));
            context.registerBean(com.osint.allnewsapi.AllNewsApiProperties.class,
                    () -> new com.osint.allnewsapi.AllNewsApiProperties(java.net.URI.create("https://example.test"), "key"));
            context.registerBean(com.osint.ingestion.FeedListener.class, () -> new com.osint.ingestion.FeedListener(
                    org.springframework.web.reactive.function.client.WebClient.builder(),
                    new com.osint.allnewsapi.AllNewsApiProperties(java.net.URI.create("https://example.test"), "key"),
                    tools.jackson.databind.json.JsonMapper.builder().build(),
                    org.mapstruct.factory.Mappers.getMapper(com.osint.mapper.FeedMapper.class),
                    report -> reactor.core.publisher.Mono.empty(), new CollectorProperties("pl", "eagle-eye.raw-reports.pl", List.of())));
            context.register(FeedCollectionConfiguration.class);
            assertThrows(org.springframework.beans.BeansException.class, context::refresh);
        }
    }
}
