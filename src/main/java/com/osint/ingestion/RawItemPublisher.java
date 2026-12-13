package com.osint.ingestion;

import com.osint.model.feed.RawReport;
import reactor.core.publisher.Mono;

/** Completes only after the transport acknowledges the report, or propagates failure. */
public interface RawItemPublisher {
    Mono<Void> publish(RawReport report);
}
