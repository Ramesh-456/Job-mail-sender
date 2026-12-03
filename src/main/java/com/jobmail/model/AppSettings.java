package com.jobmail.model;

import com.jobmail.exception.ConfigurationException;

import java.nio.file.Path;
import java.time.Duration;

/** Immutable application configuration, loaded from config.properties. */
public record AppSettings(
        String username,
        String password,
        String host,
        int port,
        String fromName,
        String subject,
        Path csvFile,
        Path templateFile,
        Path resumeFile,
        Path sentFile,
        Path logFile,
        Path failedFile,
        int retryAttempts,
        Duration retryDelay,
        Duration delayBetweenMails,
        boolean dryRun) {

    private static final String PLACEHOLDER_USERNAME = "yourmail@gmail.com";
    private static final String PLACEHOLDER_PASSWORD = "YOUR_APP_PASSWORD";

    public AppSettings withDryRun(boolean value) {
        return new AppSettings(username, password, host, port, fromName, subject, csvFile, templateFile,
                resumeFile, sentFile, logFile, failedFile, retryAttempts, retryDelay, delayBetweenMails, value);
    }

    /** Fails fast when SMTP details are missing or still contain the sample placeholders. */
    public void validateForSending() {
        if (isBlank(username) || !username.contains("@") || PLACEHOLDER_USERNAME.equalsIgnoreCase(username)) {
            throw new ConfigurationException("config.properties: set a real 'mail.username'");
        }
        if (isBlank(password) || PLACEHOLDER_PASSWORD.equals(password)) {
            throw new ConfigurationException("config.properties: set 'mail.password' (use an App Password)");
        }
        if (isBlank(host)) {
            throw new ConfigurationException("config.properties: set 'mail.host'");
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    /** Never prints the password. */
    @Override
    public String toString() {
        return "AppSettings[username=" + username + ", host=" + host + ", port=" + port
                + ", csvFile=" + csvFile + ", dryRun=" + dryRun + "]";
    }
}
