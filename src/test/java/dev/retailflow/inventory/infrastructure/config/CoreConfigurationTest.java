package dev.retailflow.inventory.infrastructure.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.Test;

class CoreConfigurationTest {

  @Test
  void configuresJacksonTwoWithJavaTimeSupport() throws Exception {
    ObjectMapper objectMapper = new CoreConfiguration().jackson2ObjectMapper();

    String json = objectMapper.writeValueAsString(Map.of("occurredAt", Instant.EPOCH));

    assertThat(json).isEqualTo("{\"occurredAt\":\"1970-01-01T00:00:00Z\"}");
  }
}
