package com.osint.ingestion;

import com.osint.CollectorProperties;
import com.osint.model.RawReport;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;
import tools.jackson.databind.json.JsonMapper;

/** Sends UTF-8 JSON without Java-specific type headers; does not provision topics. */
@Component
public class KafkaRawItemPublisher implements RawItemPublisher {
    private final KafkaTemplate<String, String> template;
    private final JsonMapper jsonMapper;
    private final CollectorProperties collector;

    public KafkaRawItemPublisher(KafkaTemplate<String, String> template, JsonMapper jsonMapper,
                                 CollectorProperties collector) {
        this.template = template;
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
                    .flatMap(payload -> Mono.fromFuture(() -> template.send(collector.topic(), report.sourceId(), payload)))
                    .then();
        // Kafka send may block awaiting metadata; keep it off WebClient's event loop.
        }).subscribeOn(Schedulers.boundedElastic());
    }
}
