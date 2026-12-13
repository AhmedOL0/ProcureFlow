package com.procureflow;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * ProcureFlow backend entry point: an AI-powered multi-tenant B2B
 * procurement and supplier management API, built as a modular monolith.
 * Scheduling drives background backstops only (approval escalation and the
 * audit outbox retry sweep); every read and write path also handles its own
 * case lazily.
 */
@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
@EnableScheduling
public class ProcureFlowApplication {

    public static void main(String[] args) {
        SpringApplication.run(ProcureFlowApplication.class, args);
    }
}
