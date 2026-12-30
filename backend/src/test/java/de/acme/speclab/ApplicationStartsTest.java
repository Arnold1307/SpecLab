package de.acme.speclab;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;

@SpringBootTest
@Import(TestcontainersConfig.class)
@TestPropertySource(properties = {"speclab.ai.api-key-present=test-key"})
class ApplicationStartsTest {
    @Test
    void contextLoads() { }
}
