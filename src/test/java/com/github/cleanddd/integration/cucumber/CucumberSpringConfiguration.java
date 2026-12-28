package com.github.cleanddd.integration.cucumber;

import com.github.cleanddd.integration.AbstractPostgresIntegrationTest;
import io.cucumber.java.Before;
import io.cucumber.spring.CucumberContextConfiguration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

@CucumberContextConfiguration
public class CucumberSpringConfiguration extends AbstractPostgresIntegrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Before
    public void cleanDatabase() {
        jdbcTemplate.execute("truncate table enrollment, course, student");
    }

}
