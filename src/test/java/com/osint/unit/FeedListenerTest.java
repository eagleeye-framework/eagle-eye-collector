package com.osint.unit;

import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.io.IOException;
import javax.net.ssl.SSLHandshakeException;
import com.osint.CollectorProperties;
import com.osint.allnewsapi.AllNewsApiProperties;
import com.osint.ingestion.feed.FeedListener;
import com.osint.ingestion.RawItemPublisher;
import com.osint.mapper.feed.FeedMapper;
import com.osint.model.*;
import com.osint.model.feed.AllNewsApiSearchRequest;
import com.osint.model.feed.FeedSearchRequest;
import com.osint.model.feed.RawReport;
import com.osint.model.feed.RequestedArea;
import com.osint.source.*;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import org.springframework.http.*;
import org.springframework.web.reactive.function.client.*;
import reactor.core.publisher.Mono;
import reactor.core.publisher.Sinks;
import reactor.test.StepVerifier;
import tools.jackson.databind.json.JsonMapper;
import static org.junit.jupiter.api.Assertions.*;

class FeedListenerTest {
    private final JsonMapper jsonMapper = JsonMapper.builder().build();
    private final FeedMapper mapper = Mappers.getMapper(FeedMapper.class);
    private final RequestedArea pl = new RequestedArea(GeographicScope.CITY, "pl", "slaskie", "katowice");

    @Test
    void pageIsPreservedAndPublicationIsDeferredUntilSubscription() throws Exception {
        String json = Files.readString(Path.of("docs/examples/allnewsapi-news-search-response.json"));
        var published = new ArrayList<RawReport>();
        var calls = new AtomicInteger();
        var listener = listener("pl", request -> {
            calls.incrementAndGet();
            var uri = request.url().toString();
            assertTrue(uri.contains("/search?"));
            assertTrue(uri.contains("apikey=secret%2B%26"));
            assertTrue(uri.contains("q=Katowice%20%26%20Gliwice"));
            assertFalse(uri.contains("country="));
            assertFalse(uri.contains("region="));
            assertFalse(uri.contains("city="));
            return ok(json);
        }, report -> Mono.fromRunnable(() -> published.add(report)));
        var task = listener.feedsUpdate(new FeedSearchRequest(pl, "Katowice & Gliwice"));
        assertEquals(0, calls.get());
        assertTrue(published.isEmpty());
        var results = task.block(Duration.ofSeconds(2));
        assertNotNull(results);
        assertEquals(10, results.size());
        assertEquals(results, published);
        var upstream = jsonMapper.readValue(json, AllNewsApiSearchResponse.class);
        assertEquals(upstream.articles(), results.stream().map(RawReport::article).toList());
        assertEquals(10, results.stream().map(RawReport::messageId).distinct().count());
        assertEquals(1, results.stream().map(RawReport::collectedAt).distinct().count());
        for (var report : results) {
            assertEquals("pl", report.nationId());
            assertEquals(pl, report.requestedArea());
            assertEquals("allnewsapi", report.sourceId());
            assertEquals(SourceChannel.API, report.channel());
            assertEquals(PublisherClassification.OFFICIAL, report.publisherClassification());
        }
        assertEquals(1, calls.get(), "nextPage is deliberately not followed in this extraction");
    }

    @Test
    void advancedRequestUsesConfiguredKeyAndRejectsCrossCountryContextBeforeHttp() {
        var calls = new AtomicInteger();
        var listener = listener("it", request -> {
            calls.incrementAndGet();
            assertTrue(request.url().toString().contains("apikey=secret%2B%26"));
            assertFalse(request.url().toString().contains("caller-key"));
            assertTrue(request.url().toString().contains("lang=it"));
            assertTrue(request.url().toString().contains("page=2"));
            return ok("{\"articles\":[]}");
        }, report -> Mono.empty());
        var request = AllNewsApiSearchRequest.builder().apiKey("caller-key").q("Roma").lang("it").page(2).build();
        var italy = new RequestedArea(GeographicScope.NATION, "it", null, null);
        assertEquals(List.of(), listener.feedsUpdate(request, italy).block(Duration.ofSeconds(2)));
        StepVerifier.create(listener.feedsUpdate(request, pl)).expectError(IllegalArgumentException.class).verify();
        assertEquals(1, calls.get());
    }

    @Test
    void missingKeyFailsWithoutFetchingAndRequestDiagnosticsRedactKeys() {
        var calls = new AtomicInteger();
        var provider = new AllNewsApiProperties(URI.create("https://example.test"), "");
        var listener = new FeedListener(WebClient.builder().exchangeFunction(request -> {
            calls.incrementAndGet(); return ok("{\"articles\":[]}");
        }), provider, jsonMapper, mapper, report -> Mono.empty(), country("pl"));
        StepVerifier.create(listener.feedsUpdate(new FeedSearchRequest(pl, "Katowice")))
                .expectError(IllegalStateException.class).verify();
        assertEquals(0, calls.get());
        assertFalse(AllNewsApiSearchRequest.builder().apiKey("private-key").build().toString().contains("private-key"));
        assertFalse(new AllNewsApiProperties(URI.create("https://example.test"), "private-key").toString().contains("private-key"));
    }

    @Test
    void completionWaitsForPublicationAndFailureDoesNotRefetchThePage() {
        var calls = new AtomicInteger();
        var gate = Sinks.<Void>empty();
        var task = listener("pl", request -> { calls.incrementAndGet(); return ok("{\"articles\":[{\"title\":\"Report\"}]}"); },
                report -> gate.asMono()).feedsUpdate(new FeedSearchRequest(pl, "Katowice")).toFuture();
        assertFalse(task.isDone());
        var failure = new IllegalStateException("Kafka unavailable");
        gate.tryEmitError(failure);
        assertSame(failure, assertThrows(java.util.concurrent.CompletionException.class, task::join).getCause());
        assertEquals(1, calls.get());
    }

    @Test
    void transientHttpFailuresRetryOnceAndCanRecover() {
        for (int status : List.of(408, 500, 502, 503, 504)) {
            var calls = new AtomicInteger();
            StepVerifier.withVirtualTime(() -> listener("pl", request -> calls.incrementAndGet() == 1
                    ? response(status) : ok("{\"articles\":[]}"), report -> Mono.empty())
                    .feedsUpdate(new FeedSearchRequest(pl, "Katowice")))
                    .thenAwait(Duration.ofSeconds(101)).expectNextMatches(List::isEmpty)
                    .expectComplete().verify(Duration.ofSeconds(2));
            assertEquals(2, calls.get());
        }
    }

    @Test
    void permanentHttpAndDecodeFailuresAreNotRetried() {
        for (int status : List.of(400, 401, 403, 404, 422, 429, 501, 505, 200)) {
            var calls = new AtomicInteger();
            StepVerifier.create(listener("pl", request -> {
                calls.incrementAndGet(); return status == 200 ? ok("invalid-json") : response(status);
            }, report -> Mono.empty()).feedsUpdate(new FeedSearchRequest(pl, "Katowice")))
                    .expectError().verify(Duration.ofSeconds(2));
            assertEquals(1, calls.get());
        }
    }

    @Test
    void exhaustionPreservesTheHttpFailureAndDoesNotPublish() {
        var calls = new AtomicInteger();
        StepVerifier.withVirtualTime(() -> listener("pl", request -> {
            calls.incrementAndGet(); return response(503);
        }, report -> Mono.error(new AssertionError("must not publish")))
                .feedsUpdate(new FeedSearchRequest(pl, "Katowice")))
                .thenAwait(Duration.ofSeconds(101)).expectErrorMatches(error -> error instanceof WebClientResponseException ex
                        && ex.getStatusCode().value() == 503).verify(Duration.ofSeconds(2));
        assertEquals(2, calls.get());
    }

    @Test
    void networkIoRetriesButTlsFailsImmediately() {
        var calls = new AtomicInteger();
        StepVerifier.withVirtualTime(() -> listener("pl", request -> {
            calls.incrementAndGet(); return Mono.error(new WebClientRequestException(new IOException("reset"),
                    HttpMethod.GET, URI.create("https://example.test/search"), HttpHeaders.EMPTY));
        }, report -> Mono.empty()).feedsUpdate(new FeedSearchRequest(pl, "Katowice")))
                .thenAwait(Duration.ofSeconds(101)).expectError(WebClientRequestException.class).verify(Duration.ofSeconds(2));
        assertEquals(2, calls.get());
        calls.set(0);
        StepVerifier.create(listener("pl", request -> {
            calls.incrementAndGet(); return Mono.error(new WebClientRequestException(new SSLHandshakeException("certificate"),
                    HttpMethod.GET, URI.create("https://example.test/search"), HttpHeaders.EMPTY));
        }, report -> Mono.empty()).feedsUpdate(new FeedSearchRequest(pl, "Katowice")))
                .expectError(WebClientRequestException.class).verify(Duration.ofSeconds(2));
        assertEquals(1, calls.get());
    }

    private CollectorProperties country(String nation) {
        return new CollectorProperties(nation, "eagle-eye.raw-reports." + nation, List.of());
    }
    private FeedListener listener(String nation, ExchangeFunction exchange, RawItemPublisher publisher) {
        return new FeedListener(WebClient.builder().exchangeFunction(exchange),
                new AllNewsApiProperties(URI.create("https://api.allnewsapi.com"), "secret+&"),
                jsonMapper, mapper, publisher, country(nation));
    }
    private Mono<ClientResponse> ok(String json) {
        return Mono.just(ClientResponse.create(HttpStatus.OK).header("Content-Type", "application/json").body(json).build());
    }
    private Mono<ClientResponse> response(int status) {
        return Mono.just(ClientResponse.create(HttpStatusCode.valueOf(status)).build());
    }
}
