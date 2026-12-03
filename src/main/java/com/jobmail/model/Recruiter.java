package com.jobmail.model;

/** One CSV row. {@code email} is already trimmed and lower-cased. */
public record Recruiter(String name, String company, String email) {
}
