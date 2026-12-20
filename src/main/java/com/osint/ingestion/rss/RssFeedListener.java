package com.osint.ingestion.rss;

import com.osint.CollectorProperties;
import com.osint.ingestion.RawItemPublisher;
import com.osint.mapper.rss.RssReportMapper;
import com.osint.model.feed.RawReport;
import com.osint.model.feed.RequestedArea;
import com.osint.model.rss.RssFeed;
import com.osint.source.SourceMetadata;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import tools.jackson.core.JacksonException;
import tools.jackson.dataformat.xml.XmlMapper;

/** Fetches RSS observations and publishes them after mapping. */
@Slf4j
@Component
public class RssFeedListener {

    private final WebClient webClient;

    private final RawItemPublisher publisher;
    private final CollectorProperties collector;
    private final RssReportMapper mapper;
    private final XmlMapper xmlMapper;

    public RssFeedListener(WebClient.Builder builder, RawItemPublisher publisher,
                           CollectorProperties collector, RssReportMapper mapper,
                           XmlMapper xmlMapper) {
        // Free long-form feeds can exceed WebClient's default 256 KiB buffer.
        this.webClient = builder.clone()
                .codecs(codecs -> codecs.defaultCodecs().maxInMemorySize(1024 * 1024))
                .build();
        this.publisher = publisher;
        this.collector = collector;
        this.mapper = mapper;
        this.xmlMapper = xmlMapper;
    }


    /**
     * Collect the supplied sources in the requested context.
     */
    public Mono<List<RawReport>> collectRss(List<SourceMetadata> sources, RequestedArea requestedArea) {
        return Mono.defer(() -> {
            if (sources == null || sources.isEmpty()) {
                return Mono.error(new IllegalArgumentException("There are no sources"));
            }
            return Flux.fromIterable(sources)
                    .concatMap(source -> fetchFeed(source)
                            .map(this::parseFeed)
                            .flatMap(feed -> publishFeed(feed, source, requestedArea)))
                    .flatMapIterable(reports -> reports)
                    .collectList();
        });
    }

    /**
     * Fetch the original XML bytes for one source.
     */
    private Mono<byte[]> fetchFeed(SourceMetadata source) {
        return webClient.get()
                .uri(source.endpoint())
                .accept(MediaType.APPLICATION_RSS_XML)
                .retrieve()
                .bodyToMono(byte[].class);
    }

    /**
     * Parse the XML bytes while honoring the feed's encoding.
     */
    private RssFeed parseFeed(byte[] xml) {
        try{
            return xmlMapper.readValue(xml, RssFeed.class);
        } catch (JacksonException e) {
            log.error("Error during parsing");
            throw new RuntimeException(e);
        }
    }

    /**
     * Map the items of one feed and publish them using the existing publisher.
     */
    private Mono<List<RawReport>> publishFeed(RssFeed feed, SourceMetadata source,
                                              RequestedArea requestedArea) {
        return Mono.defer(() -> {
            if (feed.channel() == null) {
                return Mono.error(new IllegalArgumentException("RSS feed has no channel"));
            }
            var items = feed.channel().items();
            if (items == null) {
                return Mono.just(List.of());
            }
            Instant collectedAt = Instant.now();
            return Flux.fromIterable(items)
                    .map(item -> mapper.toRawReport(item, source, requestedArea,
                            collector.nationId(), UUID.randomUUID(), collectedAt))
                    .concatMap(report -> publisher.publish(report).thenReturn(report))
                    .collectList();
        });
    }
}
