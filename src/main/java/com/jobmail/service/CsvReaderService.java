package com.jobmail.service;

import com.jobmail.exception.ConfigurationException;
import com.jobmail.model.Recruiter;
import com.jobmail.util.EmailValidator;
import com.opencsv.CSVReaderHeaderAware;
import com.opencsv.exceptions.CsvValidationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Reads recruiters.csv (header: RecruiterName,CompanyName,Email) row by row. */
@Service
public class CsvReaderService {

    private static final Logger log = LoggerFactory.getLogger(CsvReaderService.class);
    private static final char BOM = '\uFEFF';

    /** Rows with a missing/invalid email are skipped with a warning. */
    public List<Recruiter> read(Path csvFile) {
        if (!Files.isRegularFile(csvFile)) {
            throw new ConfigurationException("CSV file not found: " + csvFile.toAbsolutePath());
        }

        List<Recruiter> recruiters = new ArrayList<>();
        try (BufferedReader reader = Files.newBufferedReader(csvFile, StandardCharsets.UTF_8);
             CSVReaderHeaderAware csv = new CSVReaderHeaderAware(skipBom(reader))) {

            Map<String, String> row;
            int rowNumber = 1; // header is row 1
            while ((row = csv.readMap()) != null) {
                rowNumber++;
                Map<String, String> fields = normalizeKeys(row);
                String email = fields.getOrDefault("email", "").trim().toLowerCase(Locale.ROOT);
                if (!EmailValidator.isValid(email)) {
                    log.warn("CSV row {} skipped: invalid or missing email '{}'", rowNumber, email);
                    continue;
                }
                recruiters.add(new Recruiter(
                        fields.getOrDefault("recruitername", "").trim(),
                        fields.getOrDefault("companyname", "").trim(),
                        email));
            }
        } catch (IOException | CsvValidationException e) {
            throw new ConfigurationException("Cannot read CSV file " + csvFile.toAbsolutePath()
                    + " (expected header: RecruiterName,CompanyName,Email): " + e.getMessage(), e);
        }
        return recruiters;
    }

    /** Excel's "CSV UTF-8" prefixes a byte-order mark that would otherwise corrupt the first header. */
    private static BufferedReader skipBom(BufferedReader reader) throws IOException {
        reader.mark(1);
        if (reader.read() != BOM) {
            reader.reset();
        }
        return reader;
    }

    /** Header matching is case-insensitive and ignores spaces/underscores ("Recruiter Name" == "recruitername"). */
    private static Map<String, String> normalizeKeys(Map<String, String> row) {
        Map<String, String> normalized = new HashMap<>();
        row.forEach((key, value) -> {
            if (key != null) {
                normalized.put(key.toLowerCase(Locale.ROOT).replaceAll("[\\s_]", ""), value == null ? "" : value);
            }
        });
        return normalized;
    }
}
