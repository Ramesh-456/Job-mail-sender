package com.jobmail;

import com.jobmail.exception.ConfigurationException;
import com.jobmail.model.AppSettings;
import com.jobmail.util.ConfigLoader;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.support.GenericApplicationContext;

import java.nio.file.Path;

/**
 * Usage:
 * <pre>
 *   java -jar target/job-mail-sender.jar              send emails
 *   java -jar target/job-mail-sender.jar --dry-run    preview only
 * </pre>
 * Run from the folder that contains config.properties (or pass -Djobmail.config=path\to\config.properties).
 */
@SpringBootApplication
public class Application {

    public static void main(String[] args) {
        AppSettings settings;
        try {
            settings = ConfigLoader.load(Path.of(System.getProperty("jobmail.config", "config.properties")));
        } catch (ConfigurationException e) {
            System.err.println("ERROR: " + e.getMessage());
            System.exit(2);
            return;
        }

        SpringApplication app = new SpringApplication(Application.class);
        app.addInitializers(context ->
                ((GenericApplicationContext) context).getBeanFactory().registerSingleton("appSettings", settings));
        System.exit(SpringApplication.exit(app.run(args)));
    }
}
