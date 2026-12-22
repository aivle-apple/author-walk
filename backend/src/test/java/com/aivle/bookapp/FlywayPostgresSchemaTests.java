package com.aivle.bookapp;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.io.UncheckedIOException;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 빈 PostgreSQL 에 Flyway 마이그레이션을 적용하고, ddl-auto: validate 가 엔티티와 일치하는지 확인
 *
 * 엔티티를 바꾸고 마이그레이션 SQL 을 빠뜨리면 컨텍스트 기동 단계에서 실패합니다.
 * embedded-postgres 가 실제 PostgreSQL 을 띄우므로 Docker 가 필요 없습니다.
 *
 * PostgreSQL 은 root 로 실행할 수 없어, root 로 도는 CodeBuild 에서는 건너뛰고 로컬에서 검증합니다.
 */
@SpringBootTest
@ActiveProfiles("postgres")
@DisabledIfSystemProperty(named = "user.name", matches = "root", disabledReason = "PostgreSQL 은 root 로 실행할 수 없음 (CodeBuild)")
class FlywayPostgresSchemaTests {

    private static EmbeddedPostgres postgres;

    @Autowired
    Flyway flyway;

    // 컨텍스트가 만들어지기 전에 호출되므로 여기서 DB 를 띄우고 접속 정보를 넘김
    @DynamicPropertySource
    static void postgresProperties(DynamicPropertyRegistry registry) {
        if (postgres == null) {
            try {
                postgres = EmbeddedPostgres.start();
            } catch (IOException e) {
                throw new UncheckedIOException("embedded PostgreSQL 시작 실패", e);
            }
        }
        registry.add("spring.datasource.url", () -> postgres.getJdbcUrl("postgres", "postgres"));
        registry.add("spring.datasource.username", () -> "postgres");
        registry.add("spring.datasource.password", () -> "");
    }

    @AfterAll
    static void stopPostgres() throws IOException {
        if (postgres != null) {
            postgres.close();
        }
    }

    @Test
    void 빈_PostgreSQL_에_마이그레이션을_적용하면_엔티티_검증을_통과() {
        // 컨텍스트가 떴다는 것 자체가 Flyway 적용 + validate 통과를 뜻함
        assertThat(flyway.info().current()).isNotNull();
        assertThat(flyway.info().current().getVersion().getVersion()).isEqualTo("1");
        assertThat(flyway.info().pending()).isEmpty();
    }
}
