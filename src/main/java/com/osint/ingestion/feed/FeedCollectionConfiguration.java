package com.osint.ingestion.feed;

import com.osint.allnewsapi.AllNewsApiProperties;
import com.osint.CollectorProperties;
import com.osint.ingestion.rss.RssFeedListener;
import com.osint.source.SourceRegistry;
import com.osint.source.SourceChannel;
import com.osint.source.DeliveryMode;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "eagle-eye.collection", name = "enabled", havingValue = "true")
@EnableScheduling
@EnableConfigurationProperties(FeedCollectionProperties.class)
public class FeedCollectionConfiguration {
    @Bean
    FeedCollectionJob feedCollectionJob(FeedListener listener, FeedCollectionProperties properties,
                                        AllNewsApiProperties provider, CollectorProperties collector, RssFeedListener rssFeedListener, SourceRegistry registry) {
        var rssSources = registry.sources().stream().filter(source -> source.channel() == SourceChannel.RSS && source.deliveryMode() == DeliveryMode.POLL).toList();
        if (properties.targets().isEmpty() && rssSources.isEmpty())
            throw new IllegalStateException("Enabled collection requires a search target or RSS source");
        for (var source : rssSources) {
            if (source.sourceId() == null || source.sourceId().isBlank() || source.endpoint() == null || source.publisherClassification() == null)
                throw new IllegalArgumentException("RSS sources require ID, endpoint and publisher classification");
        }
        if (!properties.targets().isEmpty() && (provider.apiKey() == null || provider.apiKey().isBlank()))
            throw new IllegalStateException("Enabled collection requires ALLNEWS_API_KEY");
        for (var target : properties.targets()) {
            if (target.requestedArea().scope() == com.osint.source.GeographicScope.GLOBAL
                    || !collector.nationId().equals(target.requestedArea().nationId()))
                throw new IllegalArgumentException("Every collection target must match collector nation");
        }
        return new FeedCollectionJob(listener, properties, rssFeedListener, collector, rssSources);
    }
}
