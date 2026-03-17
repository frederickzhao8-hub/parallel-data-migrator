package com.parallel.datamigrator.config;

import com.zaxxer.hikari.HikariDataSource;
import javax.sql.DataSource;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

@Configuration
public class DataSourceConfig {

    @Bean(name = "sourceDataSource")
    public DataSource sourceDataSource(MigrationProperties properties) {
        return buildDataSource(properties.getSource(), properties.getWorkerThreads());
    }

    @Bean(name = "targetDataSource")
    public DataSource targetDataSource(MigrationProperties properties) {
        return buildDataSource(properties.getTarget(), properties.getWorkerThreads());
    }

    @Bean(name = "sourceJdbcTemplate")
    public JdbcTemplate sourceJdbcTemplate(@Qualifier("sourceDataSource") DataSource sourceDataSource) {
        return new JdbcTemplate(sourceDataSource);
    }

    @Bean(name = "targetJdbcTemplate")
    public JdbcTemplate targetJdbcTemplate(@Qualifier("targetDataSource") DataSource targetDataSource) {
        return new JdbcTemplate(targetDataSource);
    }

    private DataSource buildDataSource(MigrationProperties.DatabaseProperties properties, int workerThreads) {
        HikariDataSource dataSource = new HikariDataSource();
        dataSource.setJdbcUrl(properties.getUrl());
        dataSource.setUsername(properties.getUsername());
        dataSource.setPassword(properties.getPassword());
        dataSource.setMaximumPoolSize(Math.max(4, workerThreads + 2));
        dataSource.setMinimumIdle(1);
        return dataSource;
    }
}
