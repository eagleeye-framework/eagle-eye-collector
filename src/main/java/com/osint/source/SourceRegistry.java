package com.osint.source;

import com.osint.CollectorProperties;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** Configured sources, with an optional JSON registry. */
@Component
public class SourceRegistry {
    private final List<SourceMetadata> sources;

    public SourceRegistry(CollectorProperties collector, JsonMapper mapper, ResourceLoader resources,
                          @Value("${eagle-eye.collector.source-file:}") String location) throws IOException {
        var configured = new ArrayList<>(collector.sources());
        if (!location.isBlank()) {
            try (var input = resources.getResource(location).getInputStream()) {
                var registry = mapper.readValue(input, RegistryFile.class);
                if (registry.sources() == null) throw new IllegalArgumentException("Source registry requires sources");
                configured.addAll(registry.sources());
            }
        }
        this.sources = List.copyOf(configured);
    }

    public List<SourceMetadata> sources() { return sources; }

    private record RegistryFile(List<SourceMetadata> sources) { }
}
