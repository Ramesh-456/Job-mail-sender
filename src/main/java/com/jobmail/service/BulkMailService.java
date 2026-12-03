package com.jobmail.service;

import com.jobmail.exception.ConfigurationException;
import com.jobmail.exception.FatalMailException;
import com.jobmail.exception.JobMailException;
import com.jobmail.exception.NonRetryableMailException;
import com.jobmail.exception.RetryExhaustedException;
import com.jobmail.model.AppSettings;
import com.jobmail.model.Recruiter;
import com.jobmail.model.RunSummary;
import com.jobmail.model.SendStatus;
import com.jobmail.util.HtmlUtils;
import com.jobmail.util.RetryExecutor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.nio.file.Files;
import java.util.List;

/** Orchestrates a run: CSV -> duplicate check -> render -> send (with retry) -> log. */
@Service
public class BulkMailService {

    private static final Logger log = LoggerFactory.getLogger(BulkMailService.class);
    private static final int PREVIEW_CHARS = 400;

    private final AppSettings settings;
    private final CsvReaderService csvReader;
    private final TemplateService templates;
    private final MailService mailService;
    private final SentMailRegistry sentRegistry;
    private final MailLogService mailLog;

    public BulkMailService(AppSettings settings, CsvReaderService csvReader, TemplateService templates,
                           MailService mailService, SentMailRegistry sentRegistry, MailLogService mailLog) {
        this.settings = settings;
        this.csvReader = csvReader;
        this.templates = templates;
        this.mailService = mailService;
        this.sentRegistry = sentRegistry;
        this.mailLog = mailLog;
    }

    /** @param dryRun when true nothing is sent or written; each email is only previewed on the console */
    public RunSummary run(boolean dryRun) {
        if (!dryRun) {
            settings.validateForSending();
        }
        if (!Files.isRegularFile(settings.resumeFile())) {
            throw new ConfigurationException("Resume not found: " + settings.resumeFile().toAbsolutePath());
        }
        templates.load();
        sentRegistry.load();
        List<Recruiter> recruiters = csvReader.read(settings.csvFile());

        RunSummary summary = new RunSummary();
        summary.setTotal(recruiters.size());
        log.info("{} recruiter(s) to process{}", recruiters.size(), dryRun ? " [DRY RUN - nothing will be sent]" : "");

        RetryExecutor retry = new RetryExecutor(settings.retryAttempts(), settings.retryDelay());
        for (int i = 0; i < recruiters.size(); i++) {
            Recruiter recruiter = recruiters.get(i);
            String progress = "[" + (i + 1) + "/" + recruiters.size() + "] ";
            boolean attempted = process(recruiter, progress, dryRun, retry, summary);
            if (summary.isAborted()) {
                break;
            }
            if (attempted && !dryRun && i < recruiters.size() - 1) {
                pauseBetweenMails();
            }
        }
        return summary;
    }

    /** @return true when an email was actually sent or attempted (used to decide on the inter-mail pause) */
    private boolean process(Recruiter recruiter, String progress, boolean dryRun,
                            RetryExecutor retry, RunSummary summary) {
        String email = recruiter.email();

        if (sentRegistry.isAlreadySent(email)) {
            log.info("{}SKIPPED (already sent): {}", progress, email);
            summary.incrementSkipped();
            if (!dryRun) {
                mailLog.record(SendStatus.SKIPPED, email, "already sent");
            }
            return false;
        }

        String subject = templates.renderSubject(recruiter);
        String body = templates.renderBody(recruiter);

        if (dryRun) {
            preview(progress, recruiter, subject, body);
            summary.incrementPreviewed();
            return false;
        }

        log.info("{}Sending to {} ({}, {})", progress, email, recruiter.name(), recruiter.company());
        try {
            retry.execute("send to " + email,
                    () -> mailService.send(recruiter, subject, body),
                    e -> !(e instanceof JobMailException));
            sentRegistry.markSent(email);
            mailLog.record(SendStatus.SUCCESS, email, null);
            summary.incrementSent();
            log.info("{}SUCCESS: {}", progress, email);
        } catch (FatalMailException e) {
            fail(email, RetryExecutor.summarize(e), summary);
            log.error("Aborting run: {}", e.getMessage());
            summary.markAborted();
        } catch (NonRetryableMailException e) {
            fail(email, e.getMessage() + " - " + RetryExecutor.summarize(e), summary);
            log.error("{}FAILED: {} ({})", progress, email, e.getMessage());
        } catch (RetryExhaustedException e) {
            fail(email, RetryExecutor.summarize(e), summary);
            log.error("{}FAILED after {} attempts: {}", progress, settings.retryAttempts(), email);
        }
        return true;
    }

    private void fail(String email, String reason, RunSummary summary) {
        mailLog.record(SendStatus.FAILED, email, reason);
        summary.incrementFailed();
    }

    private void preview(String progress, Recruiter recruiter, String subject, String body) {
        String text = HtmlUtils.toPlainText(body);
        String excerpt = text.length() > PREVIEW_CHARS ? text.substring(0, PREVIEW_CHARS) + " ..." : text;
        log.info("{}DRY RUN -> To: {} | Subject: {} | Attachment: {}\n{}\n{}",
                progress, recruiter.email(), subject, settings.resumeFile().getFileName(),
                "-".repeat(60), excerpt);
    }

    private void pauseBetweenMails() {
        long millis = settings.delayBetweenMails().toMillis();
        if (millis <= 0) {
            return;
        }
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new JobMailException("Interrupted", e);
        }
    }
}
