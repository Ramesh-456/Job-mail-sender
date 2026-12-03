package com.jobmail.service;

import com.jobmail.exception.FatalMailException;
import com.jobmail.model.AppSettings;
import com.jobmail.model.RunSummary;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mail.MailSendException;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

class BulkMailServiceTest {

    @TempDir
    Path dir;

    private MailService mailService;
    private AppSettings settings;
    private BulkMailService service;

    @BeforeEach
    void setUp() throws Exception {
        Path template = dir.resolve("email-template.html");
        Files.writeString(template, "<p>Hi {{recruiterName}} at {{companyName}}</p>");
        Files.writeString(dir.resolve("resume.pdf"), "pdf");
        Files.writeString(dir.resolve("recruiters.csv"),
                "RecruiterName,CompanyName,Email\nAshish,TCS,ashish@tcs.com\nPriya,Infosys,priya@infosys.com\n");
        Files.writeString(dir.resolve("sent-mails.txt"), "ASHISH@tcs.com\n");

        settings = TestSettings.with(dir, template);
        mailService = mock(MailService.class);
        service = new BulkMailService(settings, new CsvReaderService(), new TemplateService(settings),
                mailService, new SentMailRegistry(settings), new MailLogService(settings));
    }

    @Test
    void skipsDuplicatesAndLogsSuccess() throws Exception {
        RunSummary summary = service.run(false);

        assertEquals(1, summary.getSent());
        assertEquals(1, summary.getSkipped());
        verify(mailService, never()).send(argThat(r -> r.email().equals("ashish@tcs.com")), any(), any());
        verify(mailService, times(1)).send(argThat(r -> r.email().equals("priya@infosys.com")), any(), any());
        assertTrue(Files.readString(settings.logFile()).contains("SUCCESS | priya@infosys.com"));
        assertTrue(Files.readString(settings.sentFile()).contains("priya@infosys.com"));
    }

    @Test
    void retriesThreeTimesThenLogsFailureAndDoesNotMarkAsSent() throws Exception {
        doThrow(new MailSendException("smtp down")).when(mailService).send(any(), any(), any());

        RunSummary summary = service.run(false);

        assertEquals(1, summary.getFailed());
        verify(mailService, times(3)).send(any(), any(), any());
        assertTrue(Files.readString(settings.logFile()).contains("FAILED | priya@infosys.com"));
        assertFalse(Files.readString(settings.sentFile()).contains("priya@infosys.com"));
    }

    @Test
    void abortsOnAuthenticationFailure() throws Exception {
        Files.writeString(settings.sentFile(), "");
        doThrow(new FatalMailException("auth failed", null)).when(mailService).send(any(), any(), any());

        RunSummary summary = service.run(false);

        assertTrue(summary.isAborted());
        verify(mailService, times(1)).send(any(), any(), any());
    }

    @Test
    void dryRunSendsAndWritesNothing() throws Exception {
        RunSummary summary = service.run(true);

        assertEquals(1, summary.getPreviewed());
        verify(mailService, never()).send(any(), any(), any());
        assertFalse(Files.exists(settings.logFile()));
        assertEquals("ASHISH@tcs.com\n", Files.readString(settings.sentFile()));
    }
}
