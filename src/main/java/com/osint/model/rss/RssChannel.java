package com.osint.model.rss;

import java.util.List;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import tools.jackson.dataformat.xml.annotation.JacksonXmlElementWrapper;
import tools.jackson.dataformat.xml.annotation.JacksonXmlProperty;

/** Feed metadata and its unwrapped list of items. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record RssChannel(String title, String link, String description, String pubDate,
        @JacksonXmlElementWrapper(useWrapping = false)
        @JacksonXmlProperty(localName = "item") List<RssItem> items) {
}
