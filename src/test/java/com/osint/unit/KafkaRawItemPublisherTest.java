package com.osint.unit;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import com.osint.CollectorProperties;
import com.osint.ingestion.KafkaRawItemPublisher;
import com.osint.model.RawReport;
import com.osint.model.RequestedArea;
import com.osint.source.GeographicScope;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import reactor.test.StepVerifier;
import tools.jackson.databind.json.JsonMapper;
import static org.junit.jupiter.api.Assertions.*;

class KafkaRawItemPublisherTest {
    @Test
    void deferredPublicationUsesCountryTopicAndWaitsForBrokerAcknowledgement() throws Exception {
        var sent = new CountDownLatch(1);
        var ack = new CompletableFuture<SendResult<String, String>>();
        var json = JsonMapper.builder().build();
        var report = report("it");
        var template = new KafkaTemplate<String, String>(new DefaultKafkaProducerFactory<>(Map.of())) {
            @Override
            public CompletableFuture<SendResult<String, String>> send(String topic, String key, String value) {
                try {
                    assertEquals("eagle-eye.raw-reports.it", topic);
                    assertEquals("allnewsapi", key);
                    assertEquals(json.valueToTree(report), json.readTree(value));
                } catch (Throwable failure) {
                    ack.completeExceptionally(failure);
                } finally { sent.countDown(); }
                return ack;
            }
        };
        var publisher = new KafkaRawItemPublisher(template, json,
                new CollectorProperties("it", "eagle-eye.raw-reports.it", List.of()));
        var task = publisher.publish(report);
        assertEquals(1, sent.getCount());
        var result = task.toFuture();
        assertTrue(sent.await(2, TimeUnit.SECONDS));
        assertFalse(result.isDone());
        ack.complete(null);
        result.get(2, TimeUnit.SECONDS);
    }

    @Test
    void brokerFailurePropagatesWithoutAnApplicationRetry() {
        var failure = new IllegalStateException("broker unavailable");
        var calls = new java.util.concurrent.atomic.AtomicInteger();
        var template = new KafkaTemplate<String, String>(new DefaultKafkaProducerFactory<>(Map.of())) {
            @Override
            public CompletableFuture<SendResult<String, String>> send(String topic, String key, String value) {
                calls.incrementAndGet(); return CompletableFuture.failedFuture(failure);
            }
        };
        var publisher = new KafkaRawItemPublisher(template, JsonMapper.builder().build(),
                new CollectorProperties("pl", "eagle-eye.raw-reports.pl", List.of()));
        StepVerifier.create(publisher.publish(report("pl"))).expectErrorMatches(error -> error == failure)
                .verify(Duration.ofSeconds(2));
        assertEquals(1, calls.get());
    }

    @Test
    void crossCountryReportsNeverReachTheKafkaTemplate() {
        var template = new KafkaTemplate<String, String>(new DefaultKafkaProducerFactory<>(Map.of())) {
            @Override
            public CompletableFuture<SendResult<String, String>> send(String topic, String key, String value) {
                throw new AssertionError("must not publish a report to the wrong country");
            }
        };
        var publisher = new KafkaRawItemPublisher(template, JsonMapper.builder().build(),
                new CollectorProperties("pl", "eagle-eye.raw-reports.pl", List.of()));
        StepVerifier.create(publisher.publish(report("it"))).expectError(IllegalArgumentException.class)
                .verify(Duration.ofSeconds(2));
    }

    private RawReport report(String nation) {
        return RawReport.builder().messageId(UUID.randomUUID()).nationId(nation).sourceId("allnewsapi")
                .requestedArea(new RequestedArea(GeographicScope.NATION, nation, null, null))
                .collectedAt(java.time.Instant.parse("2026-12-13T10:00:00Z")).build();
    }
}
