package com.osint.integration;

import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.*;
import com.osint.CollectorProperties;
import com.osint.allnewsapi.AllNewsApiProperties;
import com.osint.ingestion.FeedListener;
import com.osint.ingestion.KafkaRawItemPublisher;
import com.osint.mapper.FeedMapper;
import com.osint.model.FeedSearchRequest;
import com.osint.model.RequestedArea;
import com.osint.source.GeographicScope;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.stream.function.StreamOperations;
import org.springframework.cloud.stream.config.BindingServiceProperties;
import org.springframework.cloud.stream.binder.BinderFactory;
import org.springframework.cloud.stream.binder.kafka.KafkaMessageChannelBinder;
import org.springframework.messaging.MessageChannel;
import org.springframework.kafka.test.EmbeddedKafkaBroker;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.http.HttpStatus;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;
import tools.jackson.databind.json.JsonMapper;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {"spring.config.import=", "eagle-eye.collection.enabled=false",
        "eagle-eye.allnewsapi.api-key=", "spring.main.keep-alive=false"})
@EmbeddedKafka(partitions = 1, topics = {"eagle-eye.raw-reports.pl", "eagle-eye.raw-reports.it"},
        brokerProperties = "auto.create.topics.enable=false", bootstrapServersProperty = "spring.cloud.stream.kafka.binder.brokers")
@DirtiesContext
class AllNewsApiKafkaIntegrationTest {
    @Autowired EmbeddedKafkaBroker broker;
    @Autowired StreamOperations stream;
    @Autowired BindingServiceProperties bindings;
    @Autowired BinderFactory binderFactory;
    @Autowired JsonMapper json;
    @Autowired FeedMapper mapper;

    @Test
    void fetchedArticlesReachOnlyTheirCountryTopicWithOriginalFields() throws Exception {
        String sample = Files.readString(Path.of("docs/examples/allnewsapi-news-search-response.json"));
        var original = json.readTree(sample).get("articles");
        var emittedIds = new HashSet<String>();
        var kafkaBinder = (KafkaMessageChannelBinder) binderFactory.getBinder("kafka", MessageChannel.class);
        for (String nation : List.of("pl", "it")) {
            var properties = new CollectorProperties(nation, "eagle-eye.raw-reports." + nation, List.of());
            assertTrue(bindings.getProducerProperties(properties.topic()).isUseNativeEncoding());
            assertTrue(kafkaBinder.getExtendedProducerProperties(properties.topic()).isSync());
            var listener = new FeedListener(WebClient.builder().exchangeFunction(request -> Mono.just(
                    ClientResponse.create(HttpStatus.OK).header("Content-Type", "application/json").body(sample).build())),
                    new AllNewsApiProperties(URI.create("https://example.test"), "test-key"), json, mapper,
                    new KafkaRawItemPublisher(stream, json, properties), properties);
            var published = listener.feedsUpdate(new FeedSearchRequest(
                    new RequestedArea(GeographicScope.NATION, nation, null, null), nation))
                    .block(Duration.ofSeconds(30));
            assertNotNull(published);
            assertEquals(original.size(), published.size());
            published.forEach(report -> emittedIds.add(report.messageId().toString()));
        }
        var config = Map.<String, Object>of("bootstrap.servers", broker.getBrokersAsString(),
                "group.id", "collector-test-" + UUID.randomUUID(), "auto.offset.reset", "earliest",
                "enable.auto.commit", false);
        try (var consumer = new KafkaConsumer<>(config, new StringDeserializer(), new StringDeserializer())) {
            consumer.subscribe(List.of("eagle-eye.raw-reports.pl", "eagle-eye.raw-reports.it"));
            var observedIds = new HashSet<String>();
            var counts = new HashMap<String, Integer>();
            long deadline = System.nanoTime() + Duration.ofSeconds(30).toNanos();
            while (observedIds.size() < emittedIds.size() && System.nanoTime() < deadline) {
                for (var record : consumer.poll(Duration.ofSeconds(1))) {
                    var report = json.readTree(record.value());
                    String nation = report.get("nationId").asString();
                    assertEquals("eagle-eye.raw-reports." + nation, record.topic());
                    assertEquals("allnewsapi", record.key());
                    assertEquals(nation, report.get("requestedArea").get("nationId").asString());
                    assertEquals("API", report.get("channel").asString());
                    assertEquals("OFFICIAL", report.get("publisherClassification").asString());
                    int index = counts.getOrDefault(nation, 0);
                    assertEquals(original.get(index), report.get("article"));
                    counts.put(nation, index + 1);
                    observedIds.add(report.get("messageId").asString());
                    assertNull(record.headers().lastHeader("__TypeId__"));
                }
            }
            assertEquals(Map.of("pl", 10, "it", 10), counts);
            assertEquals(emittedIds, observedIds);
        }
    }
}
