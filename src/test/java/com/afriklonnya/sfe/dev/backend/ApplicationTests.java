package com.afriklonnya.sfe.dev.backend;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ContextConfiguration;

@SpringBootTest
@ContextConfiguration(initializers = DotenvTestInitializer.class)
class ApplicationTests {

    @Test
    void contextLoads() {
    }
}
