package com.osint.unit;

import com.osint.CollectorProperties;
import com.osint.ingestion.rss.RssFeedListener;
import com.osint.mapper.rss.RssReportMapper;
import com.osint.model.feed.RequestedArea;
import com.osint.source.DeliveryMode;
import com.osint.source.GeographicScope;
import com.osint.source.SourceChannel;
import com.osint.source.SourceRegistry;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.http.HttpStatus;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.dataformat.xml.XmlMapper;
import static org.junit.jupiter.api.Assertions.*;

class RssCollectionTest {
    @Test
    void polishRegistryHasUniqueRssSourcesAndParentScopedCoverage() throws Exception {
        var collector = new CollectorProperties("pl", "eagle-eye.raw-reports.pl", List.of());
        var sources = new SourceRegistry(collector, JsonMapper.builder().build(), new DefaultResourceLoader(),
                "classpath:config/sources/pl.json").sources();
        assertEquals(sources.size(), sources.stream().map(source -> source.sourceId()).distinct().count());
        assertEquals(sources.size(), sources.stream().map(source -> source.endpoint()).distinct().count());
        assertTrue(sources.stream().map(source -> source.sourceId()).collect(java.util.stream.Collectors.toSet())
                .containsAll(java.util.Set.of("tuba-chorzowa", "chorzowski", "bytomski", "rybnik-com-pl",
                        "petro-news", "plock-fm", "portel-elblag", "nowy-tydzien")));
        var regions = new HashSet<String>();
        for (var source : sources) {
            assertEquals(SourceChannel.RSS, source.channel(), source.sourceId());
            assertEquals(DeliveryMode.POLL, source.deliveryMode(), source.sourceId());
            assertEquals("https", source.endpoint().getScheme(), source.sourceId());
            var coverage = source.coverage();
            assertNotEquals(GeographicScope.GLOBAL, coverage.scope(), source.sourceId());
            assertEquals("pl", coverage.nationId(), source.sourceId());
            assertEquals(coverage.scope() == GeographicScope.NATION, coverage.regionId() == null, source.sourceId());
            assertEquals(coverage.scope() == GeographicScope.CITY, coverage.cityId() != null, source.sourceId());
            if (coverage.regionId() != null) {
                regions.add(coverage.regionId());
            }
        }
        assertEquals(16, regions.size());
    }

    @Test
    void italianRegistryHasUniqueFreeSourcesAndParentScopedCoverage() throws Exception {
        var collector = new CollectorProperties("it", "eagle-eye.raw-reports.it", List.of());
        var sources = new SourceRegistry(collector, JsonMapper.builder().build(), new DefaultResourceLoader(),
                "classpath:config/sources/it.json").sources();
        assertTrue(sources.size() >= 55);
        assertTrue(sources.stream().map(source -> source.sourceId()).collect(java.util.stream.Collectors.toSet())
                .containsAll(java.util.Set.of("ortica-ladispoli", "terzo-binario-ladispoli", "zerottonove-eboli")));
        var regions = new HashSet<String>();
        var institutions = java.util.Set.of("governo-news", "protezione-civile-news", "protezione-civile-press",
                "protezione-civile-criticity", "protezione-civile-weather", "ingv-news", "ferrara-comune",
                "ferrara-civil-protection", "toscana-notizie");
        var restricted = java.util.Set.of("il-post", "il-fatto", "internazionale-italia", "domani-news",
                "il-sole-italia", "il-sole-politica", "il-sole-parlamento", "il-sole-economia", "ansa");
        assertEquals(sources.size(), sources.stream().map(source -> source.sourceId()).distinct().count());
        assertEquals(sources.size(), sources.stream().map(source -> source.endpoint()).distinct().count());
        for (var source : sources) {
            assertEquals(SourceChannel.RSS, source.channel());
            assertEquals(DeliveryMode.POLL, source.deliveryMode());
            assertFalse(restricted.contains(source.sourceId()));
            assertEquals(institutions.contains(source.sourceId())
                    ? com.osint.source.PublisherClassification.OFFICIAL
                    : com.osint.source.PublisherClassification.UNOFFICIAL, source.publisherClassification());
            assertEquals("https", source.endpoint().getScheme());
            assertEquals("it", source.coverage().nationId());
            var coverage = source.coverage();
            assertEquals(coverage.scope() == GeographicScope.NATION, coverage.regionId() == null);
            assertEquals(coverage.scope() == GeographicScope.CITY, coverage.cityId() != null);
            if (coverage.regionId() != null) regions.add(coverage.regionId());
        }
        assertEquals(20, regions.size());
    }

    @Test
    void acceptsFreeLongFormRssLargerThanTheDefaultCodecBuffer() throws Exception {
        var description = "x".repeat(300 * 1024);
        var body = ("<rss><channel><item><title>Free long-form report</title><description>" + description
                + "</description><pubDate>Sun, 20 Dec 2026 10:00:00 +0000</pubDate></item></channel></rss>")
                .getBytes(java.nio.charset.StandardCharsets.UTF_8);
        var server = com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/feed", exchange -> {
            try (exchange) {
                exchange.getResponseHeaders().add("Content-Type", "application/rss+xml");
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
            }
        });
        server.start();
        try {
            var collector = new CollectorProperties("it", "eagle-eye.raw-reports.it", List.of());
            var source = com.osint.source.SourceMetadata.builder().sourceId("large-free-feed")
                    .endpoint(java.net.URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/feed"))
                    .channel(SourceChannel.RSS).deliveryMode(DeliveryMode.POLL).build();
            var listener = new RssFeedListener(WebClient.builder(), report -> Mono.empty(), collector,
                    Mappers.getMapper(RssReportMapper.class), XmlMapper.builder().build());
            var reports = listener.collectRss(List.of(source),
                    new RequestedArea(GeographicScope.NATION, "it", null, null)).block(Duration.ofSeconds(10));
            assertNotNull(reports);
            assertEquals(1, reports.size());
            assertEquals(description, reports.getFirst().rssItem().description());
        } finally {
            server.stop(0);
        }
    }

    @Test
    void packagedRegistryFeedsPublishAfterAcknowledgement() throws Exception {
        var collector = new CollectorProperties("pl", "eagle-eye.raw-reports.pl", List.of());
        var registry = new SourceRegistry(collector, JsonMapper.builder().build(), new DefaultResourceLoader(), "classpath:config/sources/pl.json");
        var radioPiekary = registry.sources().stream().filter(source -> "radio-piekary".equals(source.sourceId()))
                .findFirst().orElseThrow();
        var sent = new ArrayList<com.osint.model.feed.RawReport>();
        var gate = reactor.core.publisher.Sinks.<Void>empty();
        var client = WebClient.builder().exchangeFunction(request -> Mono.just(ClientResponse.create(HttpStatus.OK)
                .header("Content-Type", "application/rss+xml")
                .body("<rss><channel><item><title>News</title><pubDate>original</pubDate></item></channel></rss>").build()));
        var listener = new RssFeedListener(client, report -> { sent.add(report); return gate.asMono(); }, collector,
                Mappers.getMapper(RssReportMapper.class), XmlMapper.builder().build());
        var result = listener.collectRss(List.of(radioPiekary), new RequestedArea(GeographicScope.NATION, "pl", null, null)).toFuture();
        assertFalse(result.isDone());
        gate.tryEmitEmpty();
        var report = result.get(5, java.util.concurrent.TimeUnit.SECONDS).getFirst();
        assertEquals("radio-piekary", report.sourceId());
        assertEquals("original", report.rssItem().pubDate());
        assertNull(report.article());
        assertEquals(List.of(report), sent);
    }
}
