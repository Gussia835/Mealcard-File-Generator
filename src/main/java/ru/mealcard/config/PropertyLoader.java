package ru.mealcard.config;

import lombok.Getter;
import ru.mealcard.Base;
import ru.mealcard.utils.config.PropertyKeys;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Map;
import java.util.Properties;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class PropertyLoader extends Base {

    @Getter
    private static final PropertyLoader instance = new PropertyLoader();

    private static final String EXTERNAL_FILE = "app.config";
    private static final String CLASSPATH_FILE = PropertyKeys.FILE_PROPERTY;
    private static final Pattern ENV_PATTERN = Pattern.compile("\\$\\{([^}]+)}");

    private PropertyLoader() {}

    public void load(Properties target) {
        loadLocal(target);
        applyConfigServer(target);
        resolveEnvVariables(target);
    }

    private void loadLocal(Properties target) {
        String external_path = System.getProperty(EXTERNAL_FILE);

        if (external_path != null && !external_path.trim().isBlank()) {
            Path external = Paths.get(external_path);

            if (Files.exists(external)) {
                try (InputStream in = Files.newInputStream(external)) {
                    target.load(in);
                    info("Loaded config from external file: {}", external.toAbsolutePath());
                    return;
                } catch (IOException e) {
                    warn("Failed to read external config, falling back to classpath: {}", e.getMessage());
                }
            }
        }

        try (InputStream in = PropertyLoader.class.getResourceAsStream(CLASSPATH_FILE)) {
            if (in == null) {
                throw new IllegalStateException("Property file not found: " + CLASSPATH_FILE);
            }
            target.load(in);
            info("Loaded config from classpath (defaults)");
        } catch (IOException e) {
            throw new IllegalStateException("Failed to load config", e);
        }
    }

    /**
     * Накладывает настройки из config-server поверх локального файла.
     * Переменные окружения и System.getProperty остаются выше по приоритету —
     * их читают геттеры {@link Config} и {@link #resolveEnvVariables(Properties)}.
     */
    private void applyConfigServer(Properties target) {
        Map<String, String> remote = ConfigServerBootstrap.load();
        if (remote.isEmpty()) {
            return;
        }
        remote.forEach(target::setProperty);
        info("Applied {} properties from config-server", remote.size());
    }

    private void resolveEnvVariables(Properties properties) {
        // Несколько проходов нужны для вложенных ссылок вида ${app.datasource.postgres.url}.
        int maxPasses = 10;
        for (int pass = 0; pass < maxPasses; pass++) {
            boolean changed = false;
            for (String key : properties.stringPropertyNames()) {
                String value = properties.getProperty(key);
                if (value == null || !value.contains("${")) continue;

                String resolved = resolveValue(value, properties);
                if (!resolved.equals(value)) {
                    properties.setProperty(key, resolved);
                    changed = true;
                }
            }
            if (!changed) break;
        }
    }

    private String resolveValue(String value, Properties properties) {
        Matcher matcher = ENV_PATTERN.matcher(value);
        StringBuilder sb = new StringBuilder();
        while (matcher.find()) {
            String expression = matcher.group(1);
            int separator = expression.indexOf(':');
            String name = separator >= 0 ? expression.substring(0, separator) : expression;
            String defaultValue = separator >= 0 ? expression.substring(separator + 1) : null;
            String resolved = System.getenv(name);
            if (resolved == null || resolved.isBlank()) {
                resolved = System.getProperty(name);
            }
            if (resolved == null || resolved.isBlank()) {
                resolved = properties.getProperty(name);
            }
            if (resolved == null || resolved.isBlank()) {
                resolved = defaultValue;
            }
            matcher.appendReplacement(sb, Matcher.quoteReplacement(resolved != null ? resolved : matcher.group(0)));
        }
        matcher.appendTail(sb);
        return sb.toString();
    }
}
