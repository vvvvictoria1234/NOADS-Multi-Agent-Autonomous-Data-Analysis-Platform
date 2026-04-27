package com.noads;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;

/**
 * NOADS Spring Boot gateway entrypoint.
 *
 * Layered against the Python AI engine per plan §3:
 *   browser -> Vue -> this Spring Boot service -> Python FastAPI
 *
 * This service owns: User / Project / Dataset / Session identity and
 * persistence, file uploads, JWT auth, SSE proxy. The Python layer remains
 * unaware of business semantics (per plan §5.4 / business-layer §7.3).
 */
@SpringBootApplication
@EnableAsync
public class NoadsApplication {

    public static void main(String[] args) {
        SpringApplication.run(NoadsApplication.class, args);
    }
}
