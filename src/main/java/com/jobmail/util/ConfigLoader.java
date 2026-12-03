package com.jobmail.util;

import com.jobmail.exception.ConfigurationException;
import com.jobmail.model.AppSettings;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Properties;

/** Reads config.properties into an {@link AppSettings}. */
public final class ConfigLoader {

    private ConfigLoader() {
    }

    public static AppSettings load(Path file) {
        if (!Files.isRegularFile(file)) {
            throw new ConfigurationException("Config file not found: " + file.toAbsolutePath());
        }
        Properties props = new Properties();
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            props.load(reader);
        } catch (IOException e) {
            throw new ConfigurationException("Cannot read config file: " + file.toAbsolutePath(), e);
        }

        return new AppSettings(
                text(props, "mail.username", ""),
                text(props, "mail.password", ""),
                text(props, "mail.host", "smtp.gmail.com"),
                integer(props, "mail.port", 587, 1),
                text(props, "mail.from-name", ""),
                text(props, "mail.subject", "Application for Java Full Stack Developer Position"),
                Path.of(text(props, "app.csv-file", "recruiters.csv")),
                Path.of(text(props, "app.template-file", "email-template.html")),
                Path.of(text(props, "app.resume-file", "resume.pdf")),
                Path.of(text(props, "app.sent-file", "sent-mails.txt")),
                Path.of(text(props, "app.log-file", "logs/mail-log.txt")),
                Path.of(text(props, "app.failed-file", "logs/failed-mails.txt")),
                integer(props, "app.retry.attempts", 3, 1),
                Duration.ofSeconds(integer(props, "app.retry.delay-seconds", 10, 0)),
                Duration.ofSeconds(integer(props, "app.delay-between-mails-seconds", 3, 0)),
                Boolean.parseBoolean(text(props, "app.dry-run", "false")));
    }

    private static String text(Properties props, String key, String defaultValue) {
        String value = props.getProperty(key);
        return value == null || value.isBlank() ? defaultValue : value.trim();
    }

    private static int integer(Properties props, String key, int defaultValue, int min) {
        String raw = text(props, key, String.valueOf(defaultValue));
        try {
            int value = Integer.parseInt(raw);
            if (value < min) {
                throw new ConfigurationException("config.properties: '" + key + "' must be >= " + min);
            }
            return value;
        } catch (NumberFormatException e) {
            throw new ConfigurationException("config.properties: '" + key + "' is not a number: " + raw, e);
        }
    }
}
