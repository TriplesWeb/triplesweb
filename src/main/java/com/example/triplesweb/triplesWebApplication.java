package com.example.triplesweb;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;

import java.net.URI;
import java.util.Locale;

/**
 * 트리플에스 웹 애플리케이션 Spring Boot 진입점.
 * 폼 로그인·HTTP Basic을 쓰지 않으므로 Spring 기본 인메모리 사용자(기동 로그에 비밀번호 출력)는 만들지 않는다.
 */
@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
public class triplesWebApplication {

	public static void main(String[] args) {
		useLocalProfileWhenLaunchedFromClasses();
		SpringApplication.run(triplesWebApplication.class, args);
	}

	/**
	 * 인텔리제이에서 이 클래스를 실행하면 bootRun과 같이 local 프로파일을 쓴다.
	 * 추가 영상 목록은 그 프로파일에서만 붙는다. 운영 WAR는 프로파일을 바꾸지 않는다.
	 */
	static void useLocalProfileWhenLaunchedFromClasses() {
		String profile = localProfileFor(codeSource(),
				System.getProperty("spring.profiles.active"),
				System.getenv("SPRING_PROFILES_ACTIVE"),
				System.getProperty("spring.profiles.default"),
				System.getenv("SPRING_PROFILES_DEFAULT"));
		if (profile != null) System.setProperty("spring.profiles.default", profile);
	}

	static URI codeSource() {
		try {
			var source = triplesWebApplication.class.getProtectionDomain().getCodeSource();
			if (source == null || source.getLocation() == null) return null;
			return source.getLocation().toURI();
		} catch (Exception ex) {
			return null;
		}
	}

	static String localProfileFor(URI codeSource, String activeProperty, String activeEnv,
								  String defaultProperty, String defaultEnv) {
		if (hasText(activeProperty) || hasText(activeEnv) || hasText(defaultProperty) || hasText(defaultEnv)) {
			return null;
		}
		return ideClasses(codeSource) ? "local" : null;
	}

	static boolean ideClasses(URI codeSource) {
		if (codeSource == null || codeSource.getScheme() == null) return false;
		if (!"file".equalsIgnoreCase(codeSource.getScheme())) return false;
		String path = codeSource.getSchemeSpecificPart().toLowerCase(Locale.ROOT);
		return !path.contains(".jar") && !path.contains(".war");
	}

	private static boolean hasText(String value) {
		return value != null && !value.isBlank();
	}

}
