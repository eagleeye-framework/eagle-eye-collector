package com.osint.unit;

import com.osint.model.rss.RssFeed;
import org.junit.jupiter.api.Test;
import tools.jackson.dataformat.xml.XmlMapper;

import static org.junit.jupiter.api.Assertions.*;

class RssXmlMappingTest {
    @Test
    void readsMultipleUnwrappedItemsAndIgnoresChannelMetadata() {
        String xml = """
                <?xml version="1.0" encoding="UTF-8"?>
                <rss version="2.0"><channel><title>Policja Śląska</title>
                  <generator>WebAdministrator</generator><ttl>30</ttl>
                  <image><url>https://example.org/logo.gif</url></image>
                  <item><title>Żywiec</title><link>https://example.org/1</link>
                    <description>Wiadomość</description><pubDate>Sun, 13 Dec 2026 07:00:00 +0100</pubDate></item>
                  <item><title>Gliwice</title><link>https://example.org/2</link></item>
                </channel></rss>
                """;
        RssFeed feed = XmlMapper.builder().build().readValue(xml, RssFeed.class);
        assertEquals("Policja Śląska", feed.channel().title());
        assertEquals(2, feed.channel().items().size());
        assertEquals("Wiadomość", feed.channel().items().get(0).description());
        assertEquals("Sun, 13 Dec 2026 07:00:00 +0100", feed.channel().items().get(0).pubDate());
        assertNull(feed.channel().items().get(0).guid());
        assertEquals("https://example.org/2", feed.channel().items().get(1).link());
    }
}
