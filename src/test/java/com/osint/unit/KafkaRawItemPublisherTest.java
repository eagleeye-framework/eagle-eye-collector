package com.osint.unit;

import java.lang.reflect.Proxy;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.BiFunction;
import com.osint.CollectorProperties;
import com.osint.ingestion.KafkaRawItemPublisher;
import com.osint.model.feed.RawReport;
import com.osint.model.feed.RequestedArea;
import com.osint.source.GeographicScope;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.stream.function.StreamOperations;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.Message;
import reactor.test.StepVerifier;
import tools.jackson.databind.json.JsonMapper;
import static org.junit.jupiter.api.Assertions.*;

class KafkaRawItemPublisherTest {
    @Test
    void deferredPublicationUsesCountryBindingAndWaitsForSynchronousSend() throws Exception {
        var sent = new CountDownLatch(1);
        var acknowledged = new CountDownLatch(1);
        var json = JsonMapper.builder().build();
        var report = report("it");
        var publisher = publisher("it", stream((destination, message) -> {
            assertEquals("eagle-eye.raw-reports.it", destination);
            assertEquals("allnewsapi", message.getHeaders().get(KafkaHeaders.KEY));
            assertEquals(json.valueToTree(report), json.readTree((String) message.getPayload()));
            sent.countDown();
            try {
                assertTrue(acknowledged.await(2, TimeUnit.SECONDS));
            } catch (InterruptedException error) {
                Thread.currentThread().interrupt(); throw new AssertionError(error);
            }
            return true;
        }));
        var task = publisher.publish(report);
        assertEquals(1, sent.getCount());
        var result = task.toFuture();
        try {
            assertTrue(sent.await(2, TimeUnit.SECONDS));
            assertFalse(result.isDone());
        } finally { acknowledged.countDown(); }
        result.get(2, TimeUnit.SECONDS);
    }

    @Test
    void binderFailurePropagatesWithoutAnApplicationRetry() {
        var failure = new IllegalStateException("broker unavailable");
        var calls = new java.util.concurrent.atomic.AtomicInteger();
        var publisher = publisher("pl", stream((destination, message) -> {
            calls.incrementAndGet(); throw failure;
        }));
        StepVerifier.create(publisher.publish(report("pl"))).expectErrorMatches(error -> error == failure)
                .verify(Duration.ofSeconds(2));
        assertEquals(1, calls.get());
    }

    @Test
    void rejectedSendIsNotReportedAsSuccessfulPublication() {
        var publisher = publisher("pl", stream((destination, message) -> false));
        StepVerifier.create(publisher.publish(report("pl"))).expectError(IllegalStateException.class)
                .verify(Duration.ofSeconds(2));
    }

    @Test
    void crossCountryReportsNeverReachTheStreamBinding() {
        var publisher = publisher("pl", stream((destination, message) -> {
            throw new AssertionError("must not publish to the wrong country");
        }));
        StepVerifier.create(publisher.publish(report("it"))).expectError(IllegalArgumentException.class)
                .verify(Duration.ofSeconds(2));
    }

    private KafkaRawItemPublisher publisher(String nation, StreamOperations stream) {
        return new KafkaRawItemPublisher(stream, JsonMapper.builder().build(),
                new CollectorProperties(nation, "eagle-eye.raw-reports." + nation, List.of()));
    }

    private StreamOperations stream(BiFunction<String, Message<?>, Boolean> send) {
        return (StreamOperations) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{StreamOperations.class}, (proxy, method, args) -> {
                    assertEquals("send", method.getName());
                    assertEquals(2, args.length);
                    return send.apply((String) args[0], (Message<?>) args[1]);
                });
    }

    private RawReport report(String nation) {
        return RawReport.builder().messageId(UUID.randomUUID()).nationId(nation).sourceId("allnewsapi")
                .requestedArea(new RequestedArea(GeographicScope.NATION, nation, null, null))
                .collectedAt(java.time.Instant.parse("2026-12-13T10:00:00Z")).build();
    }
}
