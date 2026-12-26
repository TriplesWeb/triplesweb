package com.example.triplesweb;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import javax.sql.DataSource;
import java.sql.SQLException;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Spring 애플리케이션 컨텍스트 로드 smoke 테스트.
 * {@code test} 프로파일은 H2 인메모리 DB를 쓰므로 CI에서도 외부 MariaDB 없이 통과한다.
 */
@SpringBootTest
@ActiveProfiles("test")
class triplesWebApplicationTests {

	@Autowired
	DataSource dataSource;

	@Test
	void contextLoadsWithIsolatedTestConfiguration() throws SQLException {
		for (String name : new String[] {
				"UPLOAD_GRADLE_ENV_PROBE", "SPRING_JPA_HIBERNATE_DDL_AUTO",
				"UPLOAD_SYNC_ENABLED", "SPRING_DATASOURCE_URL"
		}) {
			assertThat(System.getenv().containsKey(name)).as(name).isFalse();
		}
		try (var connection = dataSource.getConnection()) {
			assertThat(connection.getMetaData().getDatabaseProductName()).isEqualTo("H2");
		}
	}

}
