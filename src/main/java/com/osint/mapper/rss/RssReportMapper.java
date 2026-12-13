package com.osint.mapper.rss;

import com.osint.model.feed.RawReport;
import com.osint.model.feed.RequestedArea;
import com.osint.model.rss.RssItem;
import com.osint.source.SourceMetadata;
import java.time.Instant;
import java.util.UUID;
import org.mapstruct.*;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING, unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface RssReportMapper {
    @Mapping(target = "requestedArea", source = "requestedArea")
    @Mapping(target = "nationId", source = "nationId")
    @Mapping(target = "messageId", source = "messageId")
    @Mapping(target = "collectedAt", source = "collectedAt")
    @Mapping(target = "sourceId", source = "source.sourceId")
    @Mapping(target = "channel", source = "source.channel")
    @Mapping(target = "publisherClassification", source = "source.publisherClassification")
    @Mapping(target = "rssItem", source = "item")
    @Mapping(target = "article", ignore = true)
    RawReport toRawReport(RssItem item, SourceMetadata source, RequestedArea requestedArea,
                          String nationId, UUID messageId, Instant collectedAt);
}
