package de.acme.speclab.shared;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.assertj.core.api.Assertions.assertThat;

class JsonListConverterTest {
    private final JsonListConverter converter = new JsonListConverter();

    @Test
    void roundTripsUmlautsAndQuotes() {
        List<String> in = List.of("Größe „groß“", "a\"b", "#Titel");
        assertThat(converter.convertToEntityAttribute(converter.convertToDatabaseColumn(in))).isEqualTo(in);
    }

    @Test
    void nullAndEmptyBecomeEmptyList() {
        assertThat(converter.convertToEntityAttribute(null)).isEmpty();
        assertThat(converter.convertToDatabaseColumn(null)).isEqualTo("[]");
    }
}
