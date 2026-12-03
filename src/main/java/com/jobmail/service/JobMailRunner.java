package com.jobmail.service;

import com.jobmail.exception.ConfigurationException;
import com.jobmail.exception.JobMailException;
import com.jobmail.model.AppSettings;
import com.jobmail.model.RunSummary;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.ExitCodeGenerator;
import org.springframework.stereotype.Component;

/** Console entry point: runs once on startup, prints a summary, and sets the process exit code. */
@Component
public class JobMailRunner implements ApplicationRunner, ExitCodeGenerator {

    private static final Logger log = LoggerFactory.getLogger(JobMailRunner.class);

    private final BulkMailService bulkMailService;
    private final AppSettings settings;
    private int exitCode;

    public JobMailRunner(BulkMailService bulkMailService, AppSettings settings) {
        this.bulkMailService = bulkMailService;
        this.settings = settings;
    }

    @Override
    public void run(ApplicationArguments args) {
        boolean dryRun = settings.dryRun() || args.containsOption("dry-run");
        try {
            RunSummary summary = bulkMailService.run(dryRun);
            printSummary(summary, dryRun);
            exitCode = summary.isSuccessful() ? 0 : 1;
        } catch (ConfigurationException e) {
            log.error("Configuration problem: {}", e.getMessage());
            exitCode = 2;
        } catch (JobMailException e) {
            log.error("Run stopped: {}", e.getMessage(), e);
            exitCode = 1;
        }
    }

    @Override
    public int getExitCode() {
        return exitCode;
    }

    private void printSummary(RunSummary s, boolean dryRun) {
        log.info("==================== SUMMARY ====================");
        log.info("Total rows : {}", s.getTotal());
        if (dryRun) {
            log.info("Previewed  : {}", s.getPreviewed());
        } else {
            log.info("Sent       : {}", s.getSent());
            log.info("Failed     : {}", s.getFailed());
        }
        log.info("Skipped    : {} (already in {})", s.getSkipped(), settings.sentFile());
        if (s.isAborted()) {
            log.error("Run aborted early - fix the error above and run again (sent emails are not repeated).");
        }
        log.info("=================================================");
    }
}
