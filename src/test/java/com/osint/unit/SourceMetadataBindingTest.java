package com.osint.unit;

import java.net.URI;
import java.util.Map;

import com.osint.CollectorProperties;
import com.osint.source.GeographicScope;
import com.osint.source.PublisherClassification;
import com.osint.source.SourceChannel;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SourceMetadataBindingTest {
    @Test
    void sourceRegistryKeepsPublisherAndChannelIndependent() {
        var properties = new MapConfigurationPropertySource(Map.of(
                "eagle-eye.collector.sources[0].source-id", "municipality-social",
                "eagle-eye.collector.sources[0].display-name", "Municipality",
                "eagle-eye.collector.sources[0].endpoint", "https://example.test/municipality",
                "eagle-eye.collector.sources[0].publisher-classification", "OFFICIAL",
                "eagle-eye.collector.sources[0].channel", "SOCIAL",
                "eagle-eye.collector.sources[0].delivery-mode", "POLL",
                "eagle-eye.collector.sources[0].coverage.scope", "NATION",
                "eagle-eye.collector.sources[0].coverage.nation-id", "pl"));

        var bound = new Binder(properties).bind("eagle-eye.collector", Bindable.of(CollectorProperties.class)).get();
        var source = bound.sources().getFirst();

        assertEquals("municipality-social", source.sourceId());
        assertEquals(URI.create("https://example.test/municipality"), source.endpoint());
        assertEquals(PublisherClassification.OFFICIAL, source.publisherClassification());
        assertEquals(SourceChannel.SOCIAL, source.channel());
        assertEquals(GeographicScope.NATION, source.coverage().scope());
        assertEquals("pl", source.coverage().nationId());
    }
}
