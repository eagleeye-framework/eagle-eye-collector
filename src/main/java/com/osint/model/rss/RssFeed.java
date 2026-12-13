package com.osint.model.rss;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonRootName;

/** RSS document. Fields absent in the source remain null. */
@JsonRootName("rss")
@JsonIgnoreProperties(ignoreUnknown = true)
public record RssFeed(RssChannel channel) {
}
