package com.example.miniloadbalancer.config;

import java.net.URI;

import javax.sql.DataSource;

import org.springframework.boot.jdbc.DataSourceBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.util.StringUtils;

@Configuration
public class DataSourceConfiguration {

    @Bean
    DataSource dataSource(Environment environment) {
        String jdbcUrl = environment.getProperty("SPRING_DATASOURCE_URL");
        String username = environment.getProperty("SPRING_DATASOURCE_USERNAME");
        String password = environment.getProperty("SPRING_DATASOURCE_PASSWORD");

        if (!StringUtils.hasText(jdbcUrl)) {
            String databaseUrl = environment.getProperty("DATABASE_URL");
            if (StringUtils.hasText(databaseUrl)) {
                URI uri = URI.create(databaseUrl.replaceFirst("^postgres://", "postgresql://"));
                String authority = uri.getRawAuthority();
                int credentialsSeparator = authority.lastIndexOf('@');
                if (credentialsSeparator >= 0) {
                    authority = authority.substring(credentialsSeparator + 1);
                }
                jdbcUrl = "jdbc:postgresql://" + authority + uri.getRawPath();
                if (StringUtils.hasText(uri.getRawQuery())) {
                    jdbcUrl += "?" + uri.getRawQuery();
                }
                String[] credentials = uri.getUserInfo() == null ? new String[0] : uri.getUserInfo().split(":", 2);
                if (credentials.length > 0) {
                    username = credentials[0];
                }
                if (credentials.length > 1) {
                    password = credentials[1];
                }
            }
        }

        if (!StringUtils.hasText(jdbcUrl)) {
            jdbcUrl = "jdbc:postgresql://localhost:5432/minilb";
        }

        return DataSourceBuilder.create()
                .driverClassName(jdbcUrl.startsWith("jdbc:h2:")
                        ? "org.h2.Driver"
                        : "org.postgresql.Driver")
                .url(jdbcUrl)
                .username(StringUtils.hasText(username) ? username : "postgres")
                .password(StringUtils.hasText(password) ? password : "postgres")
                .build();
    }
}
