package com.portal.learningportal.service;

import com.portal.learningportal.dto.BulkEnrollmentResponse;
import com.portal.learningportal.dto.BulkEnrollmentResponse.Outcome;
import com.portal.learningportal.dto.BulkEnrollmentResponse.Row;
import com.portal.learningportal.entity.Batch;
import com.portal.learningportal.entity.Enrollment;
import com.portal.learningportal.entity.EnrollmentStatus;
import com.portal.learningportal.entity.Role;
import com.portal.learningportal.entity.User;
import com.portal.learningportal.exception.BadRequestException;
import com.portal.learningportal.exception.ResourceNotFoundException;
import com.portal.learningportal.repository.BatchRepository;
import com.portal.learningportal.repository.EnrollmentRepository;
import com.portal.learningportal.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Enrolls many students into one batch from a CSV file, optionally creating accounts for students
 * who don't have one yet.
 *
 * <p>Accepted formats:
 * <ul>
 *   <li>One username or email per line, no header.</li>
 *   <li>A header row with any of: {@code username}, {@code email}, {@code name} (full name),
 *       {@code first name}, {@code last name}. Other columns (roll no, phone, ...) are ignored.</li>
 * </ul>
 * Blank lines and lines starting with {@code #} are skipped. Problem rows are reported, never thrown,
 * so one bad row does not block the rest of the class.
 *
 * <p>With {@code createMissing=true}, rows that match no account but have a valid email get a new
 * STUDENT account (username from the CSV, or derived from the email) with a random temporary password
 * that is returned once in the response so the admin can share it.
 */
@Service
public class BulkEnrollmentService {

    static final int MAX_ROWS = 1000;
    static final long MAX_FILE_BYTES = 1024 * 1024;

    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final String PASSWORD_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz23456789";
    private static final int PASSWORD_LENGTH = 10;

    private final EnrollmentRepository enrollmentRepository;
    private final UserRepository userRepository;
    private final BatchRepository batchRepository;
    private final CurrentUserService currentUserService;
    private final PasswordEncoder passwordEncoder;
    private final SecureRandom random = new SecureRandom();

    public BulkEnrollmentService(
            EnrollmentRepository enrollmentRepository,
            UserRepository userRepository,
            BatchRepository batchRepository,
            CurrentUserService currentUserService,
            PasswordEncoder passwordEncoder
    ) {
        this.enrollmentRepository = enrollmentRepository;
        this.userRepository = userRepository;
        this.batchRepository = batchRepository;
        this.currentUserService = currentUserService;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public BulkEnrollmentResponse enrollFromCsv(Long batchId, MultipartFile file, boolean dryRun, boolean createMissing) {
        currentUserService.requireRole(Role.ADMIN);
        Batch batch = batchRepository.findByIdWithCourse(batchId)
                .orElseThrow(() -> new ResourceNotFoundException("Batch not found"));
        List<CsvValue> values = parse(readFile(file));

        RunState state = new RunState(batch, dryRun, createMissing);
        List<Row> rows = new ArrayList<>();
        int enrolled = 0;
        int created = 0;
        int reactivated = 0;
        int skipped = 0;
        int errors = 0;

        for (CsvValue v : values) {
            Row row = processRow(v, state);
            rows.add(row);
            switch (row.outcome()) {
                case ENROLLED -> enrolled++;
                case CREATED -> created++;
                case REACTIVATED -> reactivated++;
                case ALREADY_ENROLLED, DUPLICATE_IN_FILE -> skipped++;
                default -> errors++;
            }
        }

        return new BulkEnrollmentResponse(
                batch.getId(),
                batch.getName(),
                batch.getCourse().getCode(),
                dryRun,
                createMissing,
                rows.size(),
                enrolled,
                created,
                reactivated,
                skipped,
                errors,
                rows
        );
    }

    /** Per-upload bookkeeping: what we've already seen or (in a dry run) pretended to create. */
    private static final class RunState {
        final Batch batch;
        final boolean dryRun;
        final boolean createMissing;
        final Set<Long> seenStudentIds = new HashSet<>();
        /** Lower-cased usernames/emails of accounts created (or to be created) in this upload. */
        final Set<String> newKeys = new HashSet<>();

        RunState(Batch batch, boolean dryRun, boolean createMissing) {
            this.batch = batch;
            this.dryRun = dryRun;
            this.createMissing = createMissing;
        }
    }

    private Row processRow(CsvValue v, RunState state) {
        if (state.newKeys.contains(lower(v.username())) || state.newKeys.contains(lower(v.email()))) {
            return new Row(v.line(), v.value(), null, v.username(), Outcome.DUPLICATE_IN_FILE,
                    "Listed earlier in the file", null);
        }

        Optional<User> found = findExisting(v);
        if (found.isEmpty()) {
            return state.createMissing ? createStudent(v, state) : new Row(v.line(), v.value(), null, null,
                    Outcome.NOT_FOUND, "No account yet — tick \"Create missing student accounts\" to add it", null);
        }

        User user = found.get();
        if (user.getRole() != Role.STUDENT) {
            return row(v, user, Outcome.NOT_A_STUDENT, "User is a " + user.getRole().name().toLowerCase(Locale.ROOT));
        }
        if (!Boolean.TRUE.equals(user.getIsActive())) {
            return row(v, user, Outcome.INACTIVE_ACCOUNT, "Student account is inactive");
        }
        if (!state.seenStudentIds.add(user.getId())) {
            return row(v, user, Outcome.DUPLICATE_IN_FILE, "Listed earlier in the file");
        }

        Optional<Enrollment> existing = enrollmentRepository.findByStudentIdAndBatchId(user.getId(), state.batch.getId());
        if (existing.isPresent()) {
            Enrollment enrollment = existing.get();
            if (enrollment.getStatus() == EnrollmentStatus.ACTIVE) {
                return row(v, user, Outcome.ALREADY_ENROLLED, "Already enrolled");
            }
            if (!state.dryRun) {
                enrollment.setStatus(EnrollmentStatus.ACTIVE);
                enrollmentRepository.save(enrollment);
            }
            return row(v, user, Outcome.REACTIVATED, "Dropped enrollment reactivated");
        }

        if (!state.dryRun) {
            enroll(user, state.batch);
        }
        return row(v, user, Outcome.ENROLLED, state.dryRun ? "Will be enrolled" : "Enrolled");
    }

    private Optional<User> findExisting(CsvValue v) {
        Optional<User> byUsername = v.username() != null ? userRepository.findByUsername(v.username()) : Optional.empty();
        return byUsername.isPresent() || v.email() == null ? byUsername : userRepository.findByEmail(v.email());
    }

    private Row createStudent(CsvValue v, RunState state) {
        String email = v.email();
        if (email == null) {
            return new Row(v.line(), v.value(), null, null, Outcome.CANNOT_CREATE,
                    "No account found and no email given — add an Email column to create it", null);
        }
        if (!EMAIL.matcher(email).matches() || email.length() > 255) {
            return new Row(v.line(), v.value(), null, null, Outcome.CANNOT_CREATE, "Invalid email address", null);
        }

        String username;
        if (v.username() != null) {
            username = sanitizeUsername(v.username());
            if (username.isEmpty() || !username.equals(v.username().trim().toLowerCase(Locale.ROOT))) {
                return new Row(v.line(), v.value(), null, null, Outcome.CANNOT_CREATE,
                        "Username may only contain letters, digits, '.', '_' and '-' (max 50)", null);
            }
            if (userRepository.existsByUsername(username)) {
                return new Row(v.line(), v.value(), null, null, Outcome.CANNOT_CREATE,
                        "Username is taken by a different email address", null);
            }
        } else {
            username = uniqueUsername(email, state);
        }

        String firstName = v.firstName() != null ? v.firstName() : username;
        String lastName = v.lastName() != null ? v.lastName() : "";
        state.newKeys.add(lower(username));
        state.newKeys.add(lower(email));

        if (state.dryRun) {
            return new Row(v.line(), v.value(), null, username, Outcome.CREATED,
                    "New account will be created and enrolled", null);
        }

        String password = temporaryPassword();
        User user = userRepository.save(User.builder()
                .username(username)
                .email(email)
                .passwordHash(passwordEncoder.encode(password))
                .role(Role.STUDENT)
                .firstName(truncate(firstName, 100))
                .lastName(truncate(lastName, 100))
                .isActive(true)
                .build());
        state.seenStudentIds.add(user.getId());
        enroll(user, state.batch);
        return new Row(v.line(), v.value(), user.getId(), username, Outcome.CREATED,
                "Account created and enrolled", password, email);
    }

    private void enroll(User user, Batch batch) {
        enrollmentRepository.save(Enrollment.builder()
                .student(user)
                .batch(batch)
                .status(EnrollmentStatus.ACTIVE)
                .build());
    }

    /** Username from the email's local part, made unique against the DB and this upload. */
    private String uniqueUsername(String email, RunState state) {
        String base = sanitizeUsername(email.substring(0, email.indexOf('@')));
        if (base.isEmpty()) {
            base = "student";
        }
        base = truncate(base, 45);
        String candidate = base;
        for (int n = 2; userRepository.existsByUsername(candidate) || state.newKeys.contains(lower(candidate)); n++) {
            candidate = base + n;
        }
        return candidate;
    }

    static String sanitizeUsername(String raw) {
        String s = raw.trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9._-]", "");
        return s.length() > 50 ? "" : s;
    }

    private String temporaryPassword() {
        StringBuilder sb = new StringBuilder(PASSWORD_LENGTH);
        for (int i = 0; i < PASSWORD_LENGTH; i++) {
            sb.append(PASSWORD_CHARS.charAt(random.nextInt(PASSWORD_CHARS.length())));
        }
        return sb.toString();
    }

    private static Row row(CsvValue v, User user, Outcome outcome, String message) {
        return new Row(v.line(), v.value(), user.getId(), user.getUsername(), outcome, message, null);
    }

    private static String lower(String s) {
        return s == null ? "\u0000" : s.toLowerCase(Locale.ROOT);
    }

    private static String truncate(String s, int max) {
        return s.length() > max ? s.substring(0, max) : s;
    }

    private static String readFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("CSV file is empty");
        }
        if (file.getSize() > MAX_FILE_BYTES) {
            throw new BadRequestException("CSV file must be 1 MB or smaller");
        }
        try {
            return new String(file.getBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new BadRequestException("Could not read CSV file");
        }
    }

    // ---------------------------------------------------------------- CSV parsing

    /** One student row. Any field may be null; at least one of username/email is set. */
    record CsvValue(int line, String username, String email, String firstName, String lastName) {
        /** What the admin typed, for display: username if present, else email. */
        String value() {
            return username != null ? username : email;
        }
    }

    /** Column positions found in the header row; -1 = absent. */
    private record Columns(int username, int email, int fullName, int firstName, int lastName) {
        static final Columns NO_HEADER = new Columns(0, -1, -1, -1, -1);

        boolean isHeader() {
            return username >= 0 || email >= 0;
        }
    }

    /** Package-private for unit tests. */
    static List<CsvValue> parse(String text) {
        if (!text.isEmpty() && text.charAt(0) == (char) 0xFEFF) {
            text = text.substring(1); // Excel UTF-8 BOM
        }
        String[] lines = text.split("\\r\\n|\\r|\\n", -1);
        List<CsvValue> out = new ArrayList<>();
        Columns cols = Columns.NO_HEADER;
        char delimiter = ',';
        boolean headerChecked = false;

        for (int i = 0; i < lines.length; i++) {
            String raw = lines[i].trim();
            if (raw.isEmpty() || raw.startsWith("#")) {
                continue;
            }
            if (!headerChecked) {
                delimiter = detectDelimiter(raw);
            }
            List<String> cells = splitCells(raw, delimiter);

            if (!headerChecked) {
                headerChecked = true;
                Columns header = findHeader(cells);
                if (header.isHeader()) {
                    cols = header;
                    continue;
                }
            }

            CsvValue value = toValue(i + 1, cells, cols);
            if (value == null) {
                continue;
            }
            out.add(value);
            if (out.size() > MAX_ROWS) {
                throw new BadRequestException("CSV has more than " + MAX_ROWS + " students; split it into smaller files");
            }
        }
        if (out.isEmpty()) {
            throw new BadRequestException("CSV contains no usernames or emails");
        }
        return out;
    }

    private static CsvValue toValue(int line, List<String> cells, Columns cols) {
        String username = cell(cells, cols.username());
        String email = cell(cells, cols.email());
        // An email typed into the username column (or a header-less list of emails).
        if (username != null && username.contains("@") && email == null) {
            email = username;
            username = null;
        }
        if (username == null && email == null) {
            return null;
        }
        String first = cell(cells, cols.firstName());
        String last = cell(cells, cols.lastName());
        String full = cell(cells, cols.fullName());
        if (first == null && full != null) {
            int space = full.indexOf(' ');
            first = space < 0 ? full : full.substring(0, space).trim();
            if (last == null && space >= 0) {
                last = full.substring(space + 1).trim();
            }
        }
        return new CsvValue(line, username, email, first, last);
    }

    private static String cell(List<String> cells, int index) {
        if (index < 0 || index >= cells.size()) {
            return null;
        }
        String s = cells.get(index).trim();
        return s.isEmpty() ? null : s;
    }

    private static Columns findHeader(List<String> cells) {
        int username = -1, email = -1, fullName = -1, firstName = -1, lastName = -1;
        for (int c = 0; c < cells.size(); c++) {
            String name = cells.get(c).trim().toLowerCase(Locale.ROOT).replaceAll("[\\s_-]+", "");
            switch (name) {
                case "username", "user", "login", "userid", "student", "studentid" -> username = first(username, c);
                case "email", "emailid", "emailaddress", "mail" -> email = first(email, c);
                case "name", "fullname", "studentname" -> fullName = first(fullName, c);
                case "firstname", "givenname" -> firstName = first(firstName, c);
                case "lastname", "surname", "familyname" -> lastName = first(lastName, c);
                default -> {
                }
            }
        }
        return new Columns(username, email, fullName, firstName, lastName);
    }

    private static int first(int current, int candidate) {
        return current >= 0 ? current : candidate;
    }

    /** Semicolon if the line has semicolons but no commas outside quotes (Excel in some locales), else comma. */
    private static char detectDelimiter(String line) {
        boolean inQuotes = false;
        boolean comma = false;
        boolean semicolon = false;
        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (ch == '"') {
                inQuotes = !inQuotes;
            } else if (!inQuotes && ch == ',') {
                comma = true;
            } else if (!inQuotes && ch == ';') {
                semicolon = true;
            }
        }
        return semicolon && !comma ? ';' : ',';
    }

    /** Minimal CSV cell split: double quotes with "" escapes. */
    private static List<String> splitCells(String line, char delimiter) {
        List<String> cells = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (inQuotes) {
                if (ch == '"' && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    cur.append('"');
                    i++;
                } else if (ch == '"') {
                    inQuotes = false;
                } else {
                    cur.append(ch);
                }
            } else if (ch == '"') {
                inQuotes = true;
            } else if (ch == delimiter) {
                cells.add(cur.toString());
                cur.setLength(0);
            } else {
                cur.append(ch);
            }
        }
        cells.add(cur.toString());
        return cells;
    }
}
