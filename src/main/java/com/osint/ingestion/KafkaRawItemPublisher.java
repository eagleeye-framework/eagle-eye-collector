package com.osint.ingestion;

import com.osint.CollectorProperties;
import com.osint.model.feed.RawReport;
import org.springframework.cloud.stream.function.StreamOperations;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.MessageHeaders;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.util.MimeTypeUtils;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;
import tools.jackson.databind.json.JsonMapper;

/** Sends UTF-8 JSON without Java-specific type headers; does not provision topics. */
@Component
public class KafkaRawItemPublisher implements RawItemPublisher {
    private final StreamOperations stream;
    private final JsonMapper jsonMapper;
    private final CollectorProperties collector;

    public KafkaRawItemPublisher(StreamOperations stream, JsonMapper jsonMapper,
                                 CollectorProperties collector) {
        this.stream = stream;
        this.jsonMapper = jsonMapper;
        this.collector = collector;
    }

    @Override
    public Mono<Void> publish(RawReport report) {
        return Mono.defer(() -> {
            if (!collector.nationId().equals(report.nationId()) || report.requestedArea() == null
                    || !collector.nationId().equals(report.requestedArea().nationId())) {
                return Mono.error(new IllegalArgumentException("Report collection context must match collector nation"));
            }
            return Mono.fromCallable(() -> jsonMapper.writeValueAsString(report))
                    .doOnNext(payload -> {
                        var message = MessageBuilder.withPayload(payload)
                                .setHeader(KafkaHeaders.KEY, report.sourceId())
                                .setHeader(MessageHeaders.CONTENT_TYPE, MimeTypeUtils.APPLICATION_JSON)
                                .build();
                        // The binder's synchronous producer waits for Kafka's acknowledgement.
                        if (!stream.send(collector.topic(), message)) {
                            throw new IllegalStateException("Kafka binding did not accept the report");
                        }
                    })
                    .then();
        // Binding setup and synchronous send can block; keep them off WebClient's event loop.
        }).subscribeOn(Schedulers.boundedElastic());
    }
}
