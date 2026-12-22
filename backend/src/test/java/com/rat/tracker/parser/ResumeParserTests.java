package com.rat.tracker.parser;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rat.tracker.entity.Skill;
import com.rat.tracker.repository.SkillRepository;

class ResumeParserTests {

    private final SkillRepository skillRepository = mock(SkillRepository.class);
    private final ResumeParser parser = new ResumeParser(skillRepository, new ObjectMapper());

    @Test
    void resolvesSkillsFromDatabaseNamesAndAliasesWithoutSubstringMatches() {
        Skill react = skill("React", "ReactJS", "React.js");
        Skill java = skill("Java");
        when(skillRepository.findAll()).thenReturn(List.of(react, java));

        ParsedResume parsed = parser.parse(
                "candidate.pdf",
                "Example Candidate\ncandidate@example.invalid\nSkills\nReactJS, JavaScript\n");

        assertEquals(1, parsed.extractedData().withArray("skills").size());
        assertEquals("React", parsed.extractedData().withArray("skills").get(0).asText());
        assertEquals("HIGH", parsed.confidence().path("skills").asText());
    }

    @Test
    void excludesSensitiveSectionsFromAdditionalDetails() {
        when(skillRepository.findAll()).thenReturn(List.of());

        ParsedResume parsed = parser.parse(
                "candidate.pdf",
                "Sample Candidate\nLanguages:\nEnglish, Hindi\nPersonal Details:\n"
                        + "Date of Birth: 01/01/1990\nHome Address: Private\n");

        assertEquals(1, parsed.extractedData().withArray("additionalDetails").size());
        assertEquals(
                "Languages",
                parsed.extractedData().withArray("additionalDetails").get(0).path("label").asText());
        assertEquals(
                "LOW",
                parsed.extractedData().withArray("additionalDetails").get(0).path("confidence").asText());
        assertFalse(parsed.extractedData().toString().contains("1990"));
        assertFalse(parsed.extractedData().toString().contains("Private"));
    }

    @Test
    void reportsMissingFieldsAndUsesFileNameOnlyAsLowConfidenceFallback() {
        when(skillRepository.findAll()).thenReturn(List.of());

        ParsedResume parsed = parser.parse("sample-candidate.pdf", "No contact information included.");

        assertEquals("sample candidate", parsed.extractedData().path("name").asText());
        assertEquals("LOW", parsed.confidence().path("name").asText());
        assertEquals("MISSING", parsed.confidence().path("email").asText());
        assertTrue(parsed.extractedData().path("skills").isArray());
    }

    private Skill skill(String name, String... aliases) {
        Skill skill = new Skill();
        skill.setName(name);
        skill.setAliases(aliases);
        return skill;
    }
}
