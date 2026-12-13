package com.osint.mapper.feed;

import java.time.Instant;
import com.osint.model.*;
import com.osint.model.feed.AllNewsApiSearchRequest;
import com.osint.model.feed.FeedSearchRequest;
import com.osint.model.feed.RawReport;
import com.osint.model.feed.RequestedArea;
import org.mapstruct.*;

/** Pure mapping only; HTTP requests and Kafka publication belong to ingestion. */
@Mapper(componentModel = MappingConstants.ComponentModel.SPRING, unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface FeedMapper {
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "q", source = "query")
    @Mapping(target = "attributes", constant = "title,description,content")
    AllNewsApiSearchRequest toAllNewsApiRequest(FeedSearchRequest request);

    @Mapping(target = "messageId", expression = "java(java.util.UUID.randomUUID())")
    @Mapping(target = "sourceId", constant = "allnewsapi")
    @Mapping(target = "channel", constant = "API")
    @Mapping(target = "publisherClassification", constant = "OFFICIAL")
    @Mapping(target = "article", source = "article")
    @Mapping(target = "rssItem", ignore = true)
    @Mapping(target = "nationId", source = "nationId")
    @Mapping(target = "requestedArea", source = "requestedArea")
    @Mapping(target = "collectedAt", source = "collectedAt")
    RawReport toRawReport(AllNewsApiArticle article, String nationId,
                          RequestedArea requestedArea, Instant collectedAt);
}
