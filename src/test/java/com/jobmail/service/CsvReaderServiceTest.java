package com.jobmail.service;

import com.jobmail.model.Recruiter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CsvReaderServiceTest {

    @TempDir
    Path dir;

    @Test
    void readsRowsHandlesBomAndSkipsInvalidEmails() throws Exception {
        Path csv = dir.resolve("r.csv");
        Files.writeString(csv, "\uFEFFRecruiterName,CompanyName,Email\n"
                + "Ashish,TCS, Ashish@TCS.com \n"
                + "Bad,Foo,not-an-email\n"
                + "Priya,\"Infosys, Ltd\",priya@infosys.com\n");

        List<Recruiter> rows = new CsvReaderService().read(csv);

        assertEquals(List.of(
                new Recruiter("Ashish", "TCS", "ashish@tcs.com"),
                new Recruiter("Priya", "Infosys, Ltd", "priya@infosys.com")), rows);
    }
}
