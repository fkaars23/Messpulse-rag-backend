package com.messpulse.rag;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;

/**
 * Entry point. The DataSource auto-configuration is excluded so the service boots with zero
 * configuration in in-memory mode; {@link com.messpulse.rag.config.RagConfiguration} builds a
 * DataSource only when pgvector is selected.
 */
@SpringBootApplication(exclude = DataSourceAutoConfiguration.class)
public class RagApplication {

    public static void main(String[] args) {
        SpringApplication.run(RagApplication.class, args);
    }
}
