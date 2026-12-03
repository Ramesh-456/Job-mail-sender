# Job Mail Sender

A small, local, console-based tool that sends personalised job-application emails (HTML + resume attached) to many recruiters listed in a CSV file. Personal use only: no database, no login, no web UI.

**Stack:** Java 21, Spring Boot 3.3, Spring Mail, OpenCSV, Maven.

---

## Features

- Reads recruiters from `recruiters.csv`, one row at a time
- HTML template (`email-template.html`) with `{{recruiterName}}` and `{{companyName}}` placeholders
- Attaches `resume.pdf` to every email
- Gmail and Outlook SMTP
- Console progress (`[2/10] Sending to ...`) and a final summary
- Retry: 3 attempts, 10 seconds apart (configurable)
- Duplicate prevention via `sent-mails.txt`
- Dry-run mode: preview without sending or writing anything
- Logs: `logs/mail-log.txt` and `logs/failed-mails.txt`

---

## Project structure

```
job-mail-sender/
├── recruiters.csv          # your recruiter list
├── resume.pdf              # attached to every email
├── config.properties       # SMTP + app settings (keep private!)
├── email-template.html     # email body
├── sent-mails.txt          # auto-created: addresses already emailed
├── logs/
│   ├── mail-log.txt        # SUCCESS / FAILED / SKIPPED per recipient
│   └── failed-mails.txt    # failures with timestamp and reason
├── pom.xml
└── src/main/java/com/jobmail/
    ├── Application.java        # entry point
    ├── config/                 # SMTP (JavaMailSender) setup
    ├── model/                  # Recruiter, AppSettings, RunSummary, SendStatus
    ├── service/                # CsvReader, Template, Mail, Bulk, SentMailRegistry, MailLog, Runner
    ├── util/                   # ConfigLoader, RetryExecutor, EmailValidator, HtmlUtils
    └── exception/
```

---

## Prerequisites

- JDK 21 or newer
- Maven 3.9+

---

## Setup

### 1. SMTP credentials: `config.properties`

```properties
mail.username=yourmail@gmail.com
mail.password=YOUR_APP_PASSWORD
mail.host=smtp.gmail.com
mail.port=587
```

**Gmail:** you must use an *App Password*, not your normal password.
1. Turn on 2-Step Verification: https://myaccount.google.com/security
2. Create an App Password: https://myaccount.google.com/apppasswords
3. Paste the 16-character code into `mail.password` (no spaces).

**Outlook / Office 365:**
```properties
mail.host=smtp.office365.com
mail.port=587
```
(SMTP AUTH must be enabled for the mailbox. Use an app password if MFA is on.)

Optional settings (defaults shown in the file):

| Key | Default | Meaning |
|---|---|---|
| `mail.from-name` | _(empty)_ | Sender display name |
| `mail.subject` | Application for Java Full Stack Developer Position | Subject (supports placeholders) |
| `app.csv-file` / `app.template-file` / `app.resume-file` | recruiters.csv / email-template.html / resume.pdf | Input files |
| `app.sent-file` | sent-mails.txt | Duplicate-tracking file |
| `app.retry.attempts` | 3 | Attempts per email |
| `app.retry.delay-seconds` | 10 | Wait between attempts |
| `app.delay-between-mails-seconds` | 3 | Pause between emails (avoids spam flags) |
| `app.dry-run` | false | Preview mode by default |

### 2. Recruiter list: `recruiters.csv`

```csv
RecruiterName,CompanyName,Email
Ashish,TCS,ashish@tcs.com
Priya,Infosys,priya@infosys.com
```

- Header names are case-insensitive. A UTF-8 BOM from Excel is handled.
- Rows with an invalid or missing email are skipped with a warning.
- Emails are trimmed and lower-cased. Wrap values containing commas in quotes.

### 3. Template: `email-template.html`

Edit freely. Only `{{recruiterName}}` and `{{companyName}}` are supported; any other `{{...}}` stops the run before sending (typo protection). Values are HTML-escaped. If a CSV name or company is empty, "there" / "your company" is used.

### 4. Resume

Put your resume at `resume.pdf` (or change `app.resume-file`).

---

## Running

Run all commands from the `job-mail-sender` folder.

```powershell
# Build once (also runs tests)
mvn package

# 1. ALWAYS preview first: sends nothing, writes nothing
java -jar target\job-mail-sender.jar --dry-run

# 2. Send for real
java -jar target\job-mail-sender.jar
```

Use a different config file: `java -Djobmail.config=D:\path\config.properties -jar target\job-mail-sender.jar`

**Tip:** test with your own email address as the only CSV row first.

### Exit codes

| Code | Meaning |
|---|---|
| 0 | All good |
| 1 | At least one email failed, or the run was aborted |
| 2 | Configuration problem (missing file, placeholder credentials, bad template) |

---

## How it works

1. Validates config, resume and template; loads `sent-mails.txt`; reads the CSV.
2. For each row:
   - Already in `sent-mails.txt` → **SKIPPED**
   - Dry run → prints a preview (To, Subject, attachment, text excerpt)
   - Otherwise renders the template and sends, retrying up to 3 times with a 10 s delay
3. On success the address is appended to `sent-mails.txt` **immediately** (a crash won't cause duplicates) and `SUCCESS | email` is logged.
4. After the final failure, `FAILED | email | reason` is logged and the address is copied to `logs/failed-mails.txt`. It is **not** added to `sent-mails.txt`, so re-running retries it.
5. A summary is printed.

Special cases:
- **Authentication failure:** the run aborts immediately (every email would fail).
- **Invalid recipient address:** marked failed without retries.

### Log examples

`logs/mail-log.txt`
```
SUCCESS | ashish@tcs.com
SUCCESS | priya@infosys.com
FAILED | abc@test.com | MailSendException: Mail server connection failed
SKIPPED | raj@wipro.com | already sent
```

---

## Common tasks

| Goal | How |
|---|---|
| Resend to someone | Delete their line from `sent-mails.txt` |
| Start fresh | Delete `sent-mails.txt` |
| Retry only failures | Just run again; failed addresses were never marked as sent |
| New batch | Replace `recruiters.csv`, run `--dry-run`, then send |

---

## Troubleshooting

| Problem | Fix |
|---|---|
| `set a real 'mail.username'` / `mail.password` | Replace the sample values in `config.properties` |
| `SMTP authentication failed` | Use a Gmail App Password (needs 2-Step Verification); for Outlook, enable SMTP AUTH |
| `Mail server connection failed` / timeouts | Check internet/VPN/firewall; port 587 must be reachable (corporate networks often block it) |
| `CSV file not found` | Run from the project folder or set `app.csv-file` |
| `Unknown placeholder {{...}}` | Use only `{{recruiterName}}` and `{{companyName}}` |
| Gmail limits | ~500 emails/day for personal accounts; keep the 3 s delay and send in small batches |

---

## Security notes

- `config.properties` holds your password. It is listed in `.gitignore`; never commit or share it.
- The password is never printed or logged.
- Send only to recruiters who asked for resumes; avoid mass-mailing unsolicited contacts.

## Tests

```powershell
mvn test
```
Covers CSV parsing, template rendering, retry logic, duplicate skipping, dry-run, and MIME message (HTML + attachment) construction.
