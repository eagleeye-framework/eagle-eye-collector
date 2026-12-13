package com.osint.ingestion.feed;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import com.osint.CollectorProperties;
import com.osint.model.feed.RequestedArea;
import com.osint.source.GeographicScope;
import com.osint.source.SourceChannel;
import com.osint.source.SourceMetadata;

import com.osint.ingestion.rss.RssFeedListener;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** A reusable deferred publisher; Spring subscribes at each scheduled firing. */
@Slf4j
public class FeedCollectionJob {
    private final FeedListener listener;
    private final RssFeedListener rssFeedListener;
    private final FeedCollectionProperties properties;
    private final CollectorProperties collector;
    private final List<SourceMetadata> sources;
    private final AtomicBoolean running = new AtomicBoolean();

    public FeedCollectionJob(FeedListener listener, FeedCollectionProperties properties,
                             RssFeedListener rssFeedListener, CollectorProperties collector, List<SourceMetadata> sources) {
        this.listener = listener;
        this.properties = properties;
        this.rssFeedListener = rssFeedListener;
        this.collector = collector;
        this.sources = List.copyOf(sources);
    }

    @Scheduled(cron = "${eagle-eye.collection.cron:0 0 * * * *}", zone = "${eagle-eye.collection.zone:UTC}")
    public Mono<Void> collect() {
        return Mono.using(() -> running.compareAndSet(false, true), acquired -> {
            if (!acquired) {
                log.info("Skipping collection because the previous run is still active");
                return Mono.empty();
            }
            var nation = new RequestedArea(GeographicScope.NATION, collector.nationId(), null, null);
            Mono<Void> search = Flux.fromIterable(properties.targets())
                    .concatMap(target -> Mono.defer(() -> listener.feedsUpdate(target))
                            .timeout(properties.timeout())
                            .doOnNext(reports -> log.info("Published {} reports for {}", reports.size(), target.requestedArea()))
                            .onErrorResume(error -> {
                                log.warn("Collection failed for {} ({})", target.requestedArea(), error.getClass().getSimpleName());
                                return Mono.empty();
                            }))
                    .then();
            Mono<Void> rss = Flux.fromIterable(sources)
                    .filter(source -> source.channel() == SourceChannel.RSS)
                    .concatMap(source -> Mono.defer(() -> rssFeedListener.collectRss(List.of(source), nation))
                            .timeout(properties.timeout())
                            .doOnNext(reports -> log.info("Published {} reports for RSS source {}", reports.size(), source.sourceId()))
                            .onErrorResume(error -> {
                                log.warn("RSS collection failed for source {} ({})", source.sourceId(), error.getClass().getSimpleName());
                                return Mono.empty();
                            }))
                    .then();
            return search.then(rss);
        }, acquired -> {
            if (acquired) running.set(false);
        }, true); // Release before downstream observes completion, including immediate resubscriptions.
    }
}
