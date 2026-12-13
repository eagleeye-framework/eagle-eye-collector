package com.osint.unit;

import com.osint.CollectorProperties;
import com.osint.ingestion.rss.RssFeedListener;
import com.osint.mapper.rss.RssReportMapper;
import com.osint.model.feed.RequestedArea;
import com.osint.source.GeographicScope;
import com.osint.source.SourceRegistry;
import java.time.Duration;
import java.util.ArrayList;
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
    void packagedRegistryFeedsPublishAfterAcknowledgement() throws Exception {
        var collector = new CollectorProperties("pl", "eagle-eye.raw-reports.pl", List.of());
        var registry = new SourceRegistry(collector, JsonMapper.builder().build(), new DefaultResourceLoader(), "classpath:config/sources/pl.json");
        assertEquals(List.of("radio-piekary", "slaska-policja"), registry.sources().stream().map(s -> s.sourceId()).toList());
        var sent = new ArrayList<com.osint.model.feed.RawReport>();
        var gate = reactor.core.publisher.Sinks.<Void>empty();
        var client = WebClient.builder().exchangeFunction(request -> Mono.just(ClientResponse.create(HttpStatus.OK)
                .header("Content-Type", "application/rss+xml")
                .body("<rss><channel><item><title>News</title><pubDate>original</pubDate></item></channel></rss>").build()));
        var listener = new RssFeedListener(client, report -> { sent.add(report); return gate.asMono(); }, collector,
                Mappers.getMapper(RssReportMapper.class), XmlMapper.builder().build());
        var result = listener.collectRss(List.of(registry.sources().getFirst()), new RequestedArea(GeographicScope.NATION, "pl", null, null)).toFuture();
        assertFalse(result.isDone());
        gate.tryEmitEmpty();
        var report = result.get(5, java.util.concurrent.TimeUnit.SECONDS).getFirst();
        assertEquals("radio-piekary", report.sourceId());
        assertEquals("original", report.rssItem().pubDate());
        assertNull(report.article());
        assertEquals(List.of(report), sent);
    }
}
