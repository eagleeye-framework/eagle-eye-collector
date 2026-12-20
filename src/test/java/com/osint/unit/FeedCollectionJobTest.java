package com.osint.unit;

import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

import com.osint.allnewsapi.AllNewsApiProperties;
import com.osint.model.feed.RawReport;
import com.osint.CollectorProperties;
import com.osint.ingestion.feed.FeedCollectionConfiguration;
import com.osint.ingestion.feed.FeedCollectionJob;
import com.osint.ingestion.feed.FeedCollectionProperties;
import com.osint.ingestion.feed.FeedListener;
import com.osint.mapper.feed.FeedMapper;
import com.osint.model.feed.FeedSearchRequest;
import com.osint.model.feed.RequestedArea;
import com.osint.source.GeographicScope;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.env.MapPropertySource;
import org.springframework.scheduling.annotation.ScheduledAnnotationBeanPostProcessor;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;
import reactor.core.publisher.Sinks;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.*;

class FeedCollectionJobTest {
    private final FeedSearchRequest city = new FeedSearchRequest(
            new RequestedArea(GeographicScope.CITY, "pl", "slaskie", "katowice"), "Katowice");
    private final FeedSearchRequest nation = new FeedSearchRequest(
            new RequestedArea(GeographicScope.NATION, "pl", null, null), "Polska");

    @Test
    void completionReleasesGuardBeforeDownstreamCanStartNextRun() {
        var calls = new ArrayList<FeedSearchRequest>();
        var job = new FeedCollectionJob(listener(target -> {
            calls.add(target);
            return Mono.just(List.of());
        }), properties(Duration.ofSeconds(1)), null, collector(), List.of());
        var task = job.collect();
        task.then(task).block(Duration.ofSeconds(2));
        assertEquals(List.of(city, nation, city, nation), calls);
    }

    @Test
    void defaultConfigurationCreatesNoScheduledJobWithoutCredentials() {
        try (var context = new AnnotationConfigApplicationContext(FeedCollectionConfiguration.class)) {
            assertTrue(context.getBeansOfType(FeedCollectionJob.class).isEmpty());
            assertTrue(context.getBeansOfType(ScheduledAnnotationBeanPostProcessor.class).isEmpty());
        }
    }

    @Test
    void enabledConfigurationBindsTargetsAndRegistersAnHourlyJobWithoutFetchingAtStartup() {
        var calls = new AtomicInteger();
        try (var context = configuredContext("test-key", calls)) {
            context.refresh();
            var properties = context.getBean(FeedCollectionProperties.class);
            assertEquals("0 0 * * * *", properties.cron());
            assertEquals("UTC", properties.zone());
            assertEquals(List.of(city), properties.targets());
            assertEquals(1, context.getBean(ScheduledAnnotationBeanPostProcessor.class).getScheduledTasks().size());
            assertEquals(0, calls.get());
        }
    }

    @Test
    void enabledCollectionWithoutAnApiKeyFailsBeforeAcquisition() {
        var calls = new AtomicInteger();
        try (var context = configuredContext("", calls)) {
            assertThrows(org.springframework.beans.BeansException.class, context::refresh);
            assertEquals(0, calls.get());
        }
    }

    @Test
    void resubscriptionCollectsFreshSequentialTargets() {
        var calls = new ArrayList<FeedSearchRequest>();
        var job = new FeedCollectionJob(listener(target -> {
            calls.add(target);
            return Mono.just(List.of());
        }), properties(Duration.ofSeconds(1)), null, collector(), List.of());
        var task = job.collect();
        assertTrue(calls.isEmpty());
        task.block(Duration.ofSeconds(2));
        task.block(Duration.ofSeconds(2));
        assertEquals(List.of(city, nation, city, nation), calls);
    }

    @Test
    void overlappingRunsAreSkippedUntilTheActiveRunCompletes() {
        var gate = Sinks.<List<RawReport>>one();
        var calls = new AtomicInteger();
        var properties = new FeedCollectionProperties(true, "0 0 * * * *", "UTC", Duration.ofSeconds(5), List.of(city));
        var job = new FeedCollectionJob(listener(target -> {
            calls.incrementAndGet();
            return gate.asMono();
        }), properties, null, collector(), List.of());
        var task = job.collect();
        var first = task.toFuture();
        task.block(Duration.ofSeconds(1));
        assertEquals(1, calls.get());
        assertFalse(first.isDone());
        gate.tryEmitValue(List.of());
        first.join();
        task.block(Duration.ofSeconds(1));
        assertEquals(2, calls.get());
    }

    @Test
    void failureOrTimeoutDoesNotPreventTheNextTargetOrTheNextRun() {
        for (boolean timeout : List.of(false, true)) {
            var calls = new ArrayList<FeedSearchRequest>();
            var job = new FeedCollectionJob(listener(target -> {
                calls.add(target);
                return target.equals(city) ? (timeout ? Mono.never() : Mono.error(new IllegalStateException("failure")))
                        : Mono.just(List.of());
            }), properties(Duration.ofMillis(30)), null, collector(), List.of());
            var task = job.collect();
            task.block(Duration.ofSeconds(2));
            task.block(Duration.ofSeconds(2));
            assertEquals(List.of(city, nation, city, nation), calls);
        }
    }

    @Test
    void cancellationReleasesTheOverlapGuard() {
        var calls = new AtomicInteger();
        var job = new FeedCollectionJob(listener(target -> {
            calls.incrementAndGet();
            return Mono.never();
        }), properties(Duration.ofSeconds(5)), null, collector(), List.of());
        var task = job.collect();
        var first = task.subscribe();
        first.dispose();
        var second = task.subscribe();
        assertEquals(2, calls.get());
        second.dispose();
    }

    @Test
    void enabledCollectionRejectsEmptyOrAmbiguousTargets() {
        var ambiguous = new FeedSearchRequest(new RequestedArea(GeographicScope.CITY, null, null, "katowice"), "Katowice");
        assertThrows(IllegalArgumentException.class, () -> new FeedCollectionProperties(true,
                "0 0 * * * *", "UTC", Duration.ofMinutes(5), List.of(ambiguous)));
    }

    @Test
    void rssOnlyConfigurationRunsEachSourceWithoutSearchOrApiKey() throws Exception {
        var registry = new com.osint.source.SourceRegistry(collector(), JsonMapper.builder().build(),
                new org.springframework.core.io.DefaultResourceLoader(), "classpath:config/sources/pl.json");
        var rss = org.mockito.Mockito.mock(com.osint.ingestion.rss.RssFeedListener.class);
        var collected = new ArrayList<String>();
        org.mockito.Mockito.when(rss.collectRss(org.mockito.ArgumentMatchers.anyList(), org.mockito.ArgumentMatchers.any()))
                .thenAnswer(call -> {
                    List<com.osint.source.SourceMetadata> sources = call.getArgument(0);
                    collected.add(sources.getFirst().sourceId());
                    return Mono.just(List.of());
                });
        try (var context = new AnnotationConfigApplicationContext()) {
            context.getEnvironment().getPropertySources().addFirst(new MapPropertySource("rss-only", Map.of(
                    "eagle-eye.collection.enabled", "true", "eagle-eye.collection.cron", "-")));
            context.registerBean(FeedListener.class, () -> listener(target -> { throw new AssertionError("unexpected search"); }));
            context.registerBean(AllNewsApiProperties.class, () -> new AllNewsApiProperties(URI.create("https://api.allnewsapi.com"), ""));
            context.registerBean(CollectorProperties.class, this::collector);
            context.registerBean(com.osint.source.SourceRegistry.class, () -> registry);
            context.registerBean(com.osint.ingestion.rss.RssFeedListener.class, () -> rss);
            context.register(FeedCollectionConfiguration.class);
            context.refresh();
            context.getBean(FeedCollectionJob.class).collect().block(Duration.ofSeconds(2));
            assertEquals(registry.sources().stream().map(source -> source.sourceId()).toList(), collected);
        }
    }

    private FeedCollectionProperties properties(Duration timeout) {
        return new FeedCollectionProperties(true, "0 0 * * * *", "UTC", timeout, List.of(city, nation));
    }

    private AnnotationConfigApplicationContext configuredContext(String key, AtomicInteger calls) {
        var context = new AnnotationConfigApplicationContext();
        context.registerBean("taskScheduler", org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler.class);
        context.getEnvironment().getPropertySources().addFirst(new MapPropertySource("collection", Map.of(
                "eagle-eye.collection.enabled", "true",
                "eagle-eye.collection.targets[0].query", "Katowice",
                "eagle-eye.collection.targets[0].requested-area.scope", "CITY",
                "eagle-eye.collection.targets[0].requested-area.nation-id", "pl",
                "eagle-eye.collection.targets[0].requested-area.region-id", "slaskie",
                "eagle-eye.collection.targets[0].requested-area.city-id", "katowice")));
        context.registerBean(FeedListener.class, () -> listener(target -> {
            calls.incrementAndGet();
            return Mono.just(List.of());
        }));
        context.registerBean(AllNewsApiProperties.class, () -> new AllNewsApiProperties(URI.create("https://api.allnewsapi.com"), key));
        context.registerBean(CollectorProperties.class,
                () -> new CollectorProperties("pl", "eagle-eye.raw-reports.pl", List.of()));
        context.registerBean(com.osint.ingestion.rss.RssFeedListener.class, () -> org.mockito.Mockito.mock(com.osint.ingestion.rss.RssFeedListener.class));
        context.registerBean(com.osint.source.SourceRegistry.class, () -> org.mockito.Mockito.mock(com.osint.source.SourceRegistry.class));
        context.register(FeedCollectionConfiguration.class);
        return context;
    }

    private CollectorProperties collector() { return new CollectorProperties("pl", "eagle-eye.raw-reports.pl", List.of()); }

    private FeedListener listener(Function<FeedSearchRequest, Mono<List<RawReport>>> action) {
        return new FeedListener(WebClient.builder(), new AllNewsApiProperties(URI.create("https://api.allnewsapi.com"), "test-key"),
                JsonMapper.builder().build(), Mappers.getMapper(FeedMapper.class), report -> Mono.empty(), new CollectorProperties("pl", "eagle-eye.raw-reports.pl", List.of())) {
            @Override
            public Mono<List<RawReport>> feedsUpdate(FeedSearchRequest target) {
                return action.apply(target);
            }
        };
    }
}
