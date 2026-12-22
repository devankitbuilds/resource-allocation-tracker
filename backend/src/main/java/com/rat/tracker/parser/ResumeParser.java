package com.rat.tracker.parser;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.stereotype.Service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.rat.tracker.entity.Skill;
import com.rat.tracker.repository.SkillRepository;

@Service
public class ResumeParser {

    private static final Pattern EMAIL_PATTERN = Pattern.compile(
            "(?i)[a-z0-9._%+-]+@[a-z0-9.-]+\\.[a-z]{2,}");
    private static final Pattern PHONE_PATTERN = Pattern.compile(
            "(?<![\\p{L}\\p{N}])\\+?\\d[\\d\\s().-]{6,}\\d(?![\\p{L}\\p{N}])");
    private static final Pattern EXPERIENCE_PATTERN = Pattern.compile(
            "(?i)\\b(\\d{1,2}(?:\\.\\d{1,2})?)\\s*\\+?\\s*(?:years?|yrs?)\\b");
    private static final Pattern LINK_PATTERN = Pattern.compile(
            "(?i)(?:https?://)?(?:www\\.)?(?:linkedin\\.com/\\S+|github\\.com/\\S+|"
                    + "[\\w.-]+\\.(?:dev|me|portfolio)/\\S*)");
    private static final Pattern SENSITIVE_SECTION_PATTERN = Pattern.compile(
            "(?i)\\b(personal|personal details|personal information|date of birth|birth date|dob|"
                    + "marital status|religion|nationality|"
                    + "passport|government id|social security|address|photo|photograph)\\b");
    private static final Pattern DESIGNATION_PATTERN = Pattern.compile(
            "(?i)\\b(engineer|developer|manager|analyst|architect|consultant|designer|"
                    + "team lead|technical lead|director|intern|administrator)\\b");
    private static final Pattern NAME_PATTERN = Pattern.compile(
            "^[\\p{L}][\\p{L}'’-]*(?:\\s+[\\p{L}][\\p{L}'’-]*){1,3}$");
    private static final Pattern KNOWN_SECTION_PATTERN = Pattern.compile(
            "(?i)^(skills?|technical skills?|core competencies|experience|work experience|"
                    + "professional experience|employment history|projects?|education|"
                    + "academic background|certifications?|certificates|summary|profile|contact|"
                    + "objective|career objective)\\s*:?$");
    private static final Pattern SECTION_LABEL_PATTERN = Pattern.compile(
            "^[\\p{L}][\\p{L} &/()-]{1,39}:?$");
    private static final Set<String> NON_NAME_LINES = Set.of(
            "resume", "curriculum vitae", "curriculum vitae (cv)", "cv", "profile", "summary");
    private static final int MAX_ADDITIONAL_DETAILS = 20;
    private static final int MAX_ADDITIONAL_VALUE_LENGTH = 500;

    private final SkillRepository skillRepository;
    private final ObjectMapper objectMapper;

    public ResumeParser(SkillRepository skillRepository, ObjectMapper objectMapper) {
        this.skillRepository = skillRepository;
        this.objectMapper = objectMapper;
    }

    public ParsedResume parse(String fileName, String text) {
        String source = text == null ? "" : text;
        List<String> lines = source.lines().map(String::trim).toList();
        Map<String, String> sections = extractKnownSections(lines);

        ObjectNode data = objectMapper.createObjectNode();
        ObjectNode confidence = objectMapper.createObjectNode();

        ParsedField<String> email = parseEmail(source);
        ParsedField<String> phone = parsePhone(source);
        ParsedField<String> name = parseName(fileName, lines, email.value());
        ParsedField<String> designation = parseDesignation(lines);
        ParsedField<BigDecimal> experience = parseExperience(source);
        List<Skill> skills = skillRepository.findAll();
        ParsedField<List<String>> parsedSkills = parseSkills(source, sections.get("skills"), skills);
        List<String> projects = nonEmptyLines(sections.get("projects"));
        List<String> education = nonEmptyLines(sections.get("education"));
        List<String> certifications = nonEmptyLines(sections.get("certifications"));
        List<AdditionalDetail> additionalDetails = parseAdditionalDetails(lines);

        data.put("name", name.value());
        data.putNull("employeeId");
        data.put("email", email.value());
        data.put("phone", phone.value());
        data.put("designation", designation.value());
        if (experience.value() == null) {
            data.putNull("experienceYears");
        } else {
            data.put("experienceYears", experience.value());
        }
        data.set("skills", stringArray(parsedSkills.value()));
        data.set("projects", stringArray(projects));
        data.set("education", stringArray(education));
        data.set("certifications", stringArray(certifications));
        data.set("additionalDetails", additionalDetailsArray(additionalDetails));

        confidence.put("name", name.confidence());
        confidence.put("employeeId", "MISSING");
        confidence.put("email", email.confidence());
        confidence.put("phone", phone.confidence());
        confidence.put("designation", designation.confidence());
        confidence.put("experienceYears", experience.confidence());
        confidence.put("skills", parsedSkills.confidence());
        confidence.put("projects", confidenceForList(projects));
        confidence.put("education", confidenceForList(education));
        confidence.put("certifications", confidenceForList(certifications));
        confidence.put("additionalDetails", "LOW");
        return new ParsedResume(data, confidence);
    }

    private Map<String, String> extractKnownSections(List<String> lines) {
        Map<String, StringBuilder> collected = new LinkedHashMap<>();
        String currentSection = null;
        for (String line : lines) {
            String heading = knownSection(line);
            if (heading != null) {
                currentSection = Set.of("skills", "experience", "projects", "education", "certifications")
                        .contains(heading) ? heading : null;
                if (currentSection != null) {
                    collected.computeIfAbsent(currentSection, ignored -> new StringBuilder());
                }
                continue;
            }
            if (isOtherSectionHeading(line) || KNOWN_SECTION_PATTERN.matcher(line).matches()) {
                currentSection = null;
                continue;
            }
            if (currentSection != null && !line.isBlank()) {
                collected.get(currentSection).append(line).append('\n');
            }
        }

        Map<String, String> result = new LinkedHashMap<>();
        collected.forEach((key, value) -> result.put(key, value.toString()));
        return result;
    }

    private ParsedField<String> parseEmail(String text) {
        Matcher matcher = EMAIL_PATTERN.matcher(text);
        List<String> matches = new ArrayList<>();
        while (matcher.find()) {
            matches.add(matcher.group());
        }
        if (matches.isEmpty()) {
            return ParsedField.missing(null);
        }
        return new ParsedField<>(matches.get(0), matches.size() == 1 ? "HIGH" : "LOW");
    }

    private ParsedField<String> parsePhone(String text) {
        Matcher matcher = PHONE_PATTERN.matcher(text);
        Set<String> phones = new LinkedHashSet<>();
        while (matcher.find()) {
            String phone = cleanPhone(matcher.group());
            if (phone.replaceAll("\\D", "").length() >= 7) {
                phones.add(phone);
            }
        }
        if (phones.isEmpty()) {
            return ParsedField.missing(null);
        }
        String phone = phones.iterator().next();
        boolean tooLong = phone.length() > 20;
        if (tooLong) {
            phone = phone.substring(0, 20).trim();
        }
        return new ParsedField<>(phone, phones.size() == 1 && !tooLong ? "HIGH" : "LOW");
    }

    private String cleanPhone(String value) {
        String cleaned = value.replaceAll("[^\\d+ ]", "")
                .replaceAll("(?<!^)\\+", "")
                .replaceAll("\\s+", " ")
                .trim();
        return cleaned;
    }

    private ParsedField<String> parseName(String fileName, List<String> lines, String email) {
        for (String line : lines.stream().limit(10).toList()) {
            String candidate = line.trim();
            if (candidate.isEmpty()
                    || candidate.contains("@")
                    || candidate.contains("://")
                    || NON_NAME_LINES.contains(candidate.toLowerCase(Locale.ROOT))
                    || isOtherSectionHeading(candidate)) {
                continue;
            }
            if (NAME_PATTERN.matcher(candidate).matches()) {
                return new ParsedField<>(candidate, "HIGH");
            }
        }

        if (email != null) {
            String prefix = email.substring(0, email.indexOf('@')).replaceAll("[._-]+", " ").trim();
            if (!prefix.isBlank()) {
                return new ParsedField<>(prefix, "LOW");
            }
        }
        if (fileName != null && !fileName.isBlank()) {
            String base = fileName.replaceFirst("(?i)\\.pdf$", "")
                    .replaceAll("[_-]+", " ")
                    .trim();
            if (!base.isBlank()) {
                return new ParsedField<>(base, "LOW");
            }
        }
        return ParsedField.missing(null);
    }

    private ParsedField<String> parseDesignation(List<String> lines) {
        for (String line : lines.stream().limit(10).toList()) {
            if (DESIGNATION_PATTERN.matcher(line).find()) {
                return new ParsedField<>(line, "LOW");
            }
        }
        return ParsedField.missing(null);
    }

    private ParsedField<BigDecimal> parseExperience(String text) {
        Matcher matcher = EXPERIENCE_PATTERN.matcher(text);
        List<BigDecimal> values = new ArrayList<>();
        while (matcher.find()) {
            values.add(new BigDecimal(matcher.group(1)));
        }
        if (values.isEmpty()) {
            return ParsedField.missing(null);
        }
        return new ParsedField<>(values.get(0), values.size() == 1 ? "HIGH" : "LOW");
    }

    private ParsedField<List<String>> parseSkills(
            String text,
            String skillsSection,
            List<Skill> skills) {
        Set<String> inSkillsSection = matchSkills(skillsSection == null ? "" : skillsSection, skills);
        Set<String> allMatches = matchSkills(text, skills);
        if (!inSkillsSection.isEmpty()) {
            return new ParsedField<>(List.copyOf(inSkillsSection), "HIGH");
        }
        if (!allMatches.isEmpty()) {
            return new ParsedField<>(List.copyOf(allMatches), "LOW");
        }
        return ParsedField.missing(List.of());
    }

    private Set<String> matchSkills(String text, List<Skill> skills) {
        Set<String> matches = new LinkedHashSet<>();
        for (Skill skill : skills) {
            if (containsWholePhrase(text, skill.getName())) {
                matches.add(skill.getName());
                continue;
            }
            String[] aliases = skill.getAliases();
            if (aliases != null) {
                for (String alias : aliases) {
                    if (alias != null && !alias.isBlank() && containsWholePhrase(text, alias)) {
                        matches.add(skill.getName());
                        break;
                    }
                }
            }
        }
        return matches;
    }

    private boolean containsWholePhrase(String text, String phrase) {
        if (phrase == null || phrase.isBlank()) {
            return false;
        }
        Pattern pattern = Pattern.compile(
                "(?iu)(?<![\\p{L}\\p{N}_])" + Pattern.quote(phrase.trim()) + "(?![\\p{L}\\p{N}_])");
        return pattern.matcher(text).find();
    }

    private List<AdditionalDetail> parseAdditionalDetails(List<String> lines) {
        List<AdditionalDetail> details = new ArrayList<>();
        String currentLabel = null;
        StringBuilder currentValue = new StringBuilder();
        for (String line : lines) {
            String candidate = line.trim();
            if (SENSITIVE_SECTION_PATTERN.matcher(candidate).find()) {
                addDetail(details, currentLabel, currentValue);
                currentLabel = null;
                currentValue.setLength(0);
                continue;
            }
            if (knownSection(candidate) != null || KNOWN_SECTION_PATTERN.matcher(candidate).matches()) {
                addDetail(details, currentLabel, currentValue);
                currentLabel = null;
                currentValue.setLength(0);
                continue;
            }
            if (isOtherSectionHeading(candidate)) {
                addDetail(details, currentLabel, currentValue);
                currentLabel = candidate.replaceFirst(":$", "").trim();
                currentValue.setLength(0);
            } else if (currentLabel != null && !candidate.isBlank()) {
                currentValue.append(candidate).append(' ');
            }
        }
        addDetail(details, currentLabel, currentValue);

        Matcher linkMatcher = LINK_PATTERN.matcher(String.join("\n", lines));
        while (linkMatcher.find() && details.size() < MAX_ADDITIONAL_DETAILS) {
            details.add(new AdditionalDetail("Link", trimValue(linkMatcher.group())));
        }
        return List.copyOf(details);
    }

    private void addDetail(List<AdditionalDetail> details, String label, StringBuilder value) {
        if (label == null || details.size() >= MAX_ADDITIONAL_DETAILS) {
            return;
        }
        String cleanValue = trimValue(value.toString());
        if (!cleanValue.isBlank()) {
            details.add(new AdditionalDetail(label, cleanValue));
        }
    }

    private String trimValue(String value) {
        String trimmed = value.trim();
        if (trimmed.length() <= MAX_ADDITIONAL_VALUE_LENGTH) {
            return trimmed;
        }
        return trimmed.substring(0, MAX_ADDITIONAL_VALUE_LENGTH - 12).trim() + " [trimmed]";
    }

    private boolean isOtherSectionHeading(String line) {
        String candidate = line.trim();
        if (candidate.isEmpty()
                || KNOWN_SECTION_PATTERN.matcher(candidate).matches()
                || SENSITIVE_SECTION_PATTERN.matcher(candidate).find()
                || candidate.length() > 41) {
            return false;
        }
        String withoutColon = candidate.replaceFirst(":$", "").trim();
        boolean uppercase = withoutColon.equals(
                withoutColon.toUpperCase(Locale.ROOT).replaceAll("[^\\p{L}]", ""));
        boolean titleCase = withoutColon.matches(
                "[\\p{Lu}][\\p{L}]+(?:\\s+[\\p{Lu}][\\p{L}]+){0,4}");
        return SECTION_LABEL_PATTERN.matcher(candidate).matches()
                && (candidate.endsWith(":") || uppercase || titleCase);
    }

    private String knownSection(String line) {
        String candidate = line.trim().replaceFirst(":$", "").toLowerCase(Locale.ROOT);
        if (candidate.matches("(skills?|technical skills?|core competencies)")) {
            return "skills";
        }
        if (candidate.matches("(experience|work experience|professional experience|employment history)")) {
            return "experience";
        }
        if (candidate.matches("(projects?)")) {
            return "projects";
        }
        if (candidate.matches("(education|academic background)")) {
            return "education";
        }
        if (candidate.matches("(certifications?|certificates)")) {
            return "certifications";
        }
        if (candidate.matches("contact")) {
            return "contact";
        }
        return null;
    }

    private List<String> nonEmptyLines(String section) {
        if (section == null) {
            return List.of();
        }
        return section.lines().map(String::trim).filter(line -> !line.isBlank()).toList();
    }

    private String confidenceForList(List<String> values) {
        return values.isEmpty() ? "MISSING" : "LOW";
    }

    private ArrayNode stringArray(List<String> values) {
        ArrayNode result = objectMapper.createArrayNode();
        values.forEach(result::add);
        return result;
    }

    private ArrayNode additionalDetailsArray(List<AdditionalDetail> details) {
        ArrayNode result = objectMapper.createArrayNode();
        for (AdditionalDetail detail : details) {
            ObjectNode node = objectMapper.createObjectNode();
            node.put("label", detail.label());
            node.put("value", detail.value());
            node.put("confidence", "LOW");
            result.add(node);
        }
        return result;
    }

    private record AdditionalDetail(String label, String value) {
    }

    private record ParsedField<T>(T value, String confidence) {

        private static <T> ParsedField<T> missing(T emptyValue) {
            return new ParsedField<>(emptyValue, "MISSING");
        }
    }
}
