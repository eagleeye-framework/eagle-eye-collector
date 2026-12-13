package com.osint.ingestion.rss;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.dataformat.xml.XmlMapper;

@Configuration(proxyBeanMethods = false)
public class RssConfiguration {
    @Bean
    XmlMapper rssXmlMapper() {
        return XmlMapper.builder().build();
    }
}
