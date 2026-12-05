package bg.assetmanager.config;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

import java.util.HashMap;
import java.util.Map;

/**
 * Converts a postgresql:// URL (injected by the university hosting platform via DB_Host)
 * into the jdbc:postgresql:// format that Spring/HikariCP expects.
 *
 * The platform sets DB_Host to a value like:
 *   postgresql://user:pass@10.10.108.51:5432/dbname
 *
 * This processor detects that format and builds SPRING_DATASOURCE_URL,
 * DB_USERNAME and DB_PASSWORD from it, so application.yml can read them normally.
 */
public class DatabaseUrlPostProcessor implements EnvironmentPostProcessor {

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        String dbHost = environment.getProperty("DB_Host", "");

        if (!dbHost.startsWith("postgresql://")) {
            return;
        }

        // postgresql://user:pass@host:port/dbname
        String withoutScheme = dbHost.substring("postgresql://".length());
        int atIdx = withoutScheme.lastIndexOf('@');
        if (atIdx < 0) return;

        String userInfo = withoutScheme.substring(0, atIdx);
        String hostAndDb = withoutScheme.substring(atIdx + 1);

        int colonIdx = userInfo.indexOf(':');
        String username = colonIdx >= 0 ? userInfo.substring(0, colonIdx) : userInfo;
        String password = colonIdx >= 0 ? userInfo.substring(colonIdx + 1) : "";

        String jdbcUrl = "jdbc:postgresql://" + hostAndDb;

        Map<String, Object> props = new HashMap<>();
        props.put("SPRING_DATASOURCE_URL", jdbcUrl);
        props.put("DB_USERNAME", username);
        props.put("DB_PASSWORD", password);

        environment.getPropertySources().addFirst(
            new MapPropertySource("universityDbUrl", props)
        );
    }
}
