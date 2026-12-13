package com.osint.model.rss;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Raw item fields; pubDate and links are retained exactly as supplied. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record RssItem(String title, String link, String description, String pubDate, String guid) {
}
