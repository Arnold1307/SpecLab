package de.acme.speclab;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

@SpringBootTest
@Import(TestcontainersConfig.class)
@ActiveProfiles("demo")
@TestPropertySource(properties = {"speclab.ai.api-key-present=", "spring.ai.anthropic.api-key=missing"})
class ApplicationStartsTest {
    @Test
    void contextLoadsWithoutApiKey() { }
}
