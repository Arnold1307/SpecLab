package de.acme.speclab.spec.application;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Structural compatibility check for the shared Factory-Spec v1 Markdown contract. */
public class StructuralFactorySpecValidator implements FactorySpecValidator {

    private static final int MAX_GOAL_CHARS = 500;
    private static final int MAX_PART_CHARS = 300;
    private static final int MAX_NON_GOALS = 8;
    private static final int MAX_CRITERIA = 8;
    private static final Pattern CRITERION = Pattern.compile("^### AK-(\\d+)$");
    private static final Map<String, Pattern> PARTS = Map.of(
            "given", Pattern.compile("^- \\*\\*Gegeben\\*\\*\\s*(.*)$"),
            "when", Pattern.compile("^- \\*\\*Wenn\\*\\*\\s*(.*)$"),
            "then", Pattern.compile("^- \\*\\*Dann\\*\\*\\s*(.*)$"));
    private static final List<String> REQUIRED_SECTIONS = List.of(
            "## Ziel", "## Nicht-Ziele", "## Akzeptanzkriterien", "## Hintergrund");

    @Override
    public ValidationOutcome validate(String markdown) {
        if (markdown == null || markdown.isBlank()) {
            return invalid("", "Das Dokument fehlt oder ist leer.");
        }

        String[] lines = markdown.replace("\r\n", "\n").replace('\r', '\n').split("\n", -1);
        List<Problem> errors = new ArrayList<>();
        int frontmatterEnd = parseFrontmatter(lines, errors);
        if (frontmatterEnd < 0) return new Invalid(List.copyOf(errors));

        Map<String, String> frontmatter = readFrontmatter(lines, frontmatterEnd, errors);
        requireFrontmatter(frontmatter, errors);

        int[] sectionPositions = sectionPositions(lines, frontmatterEnd, errors);
        if (sectionPositions[0] >= 0) validateGoal(lines, sectionPositions, errors);
        if (sectionPositions[1] >= 0) validateNonGoals(lines, sectionPositions, errors);
        if (sectionPositions[2] >= 0) validateCriteria(lines, sectionPositions, errors);

        return errors.isEmpty() ? new Valid() : new Invalid(List.copyOf(errors));
    }

    private static int parseFrontmatter(String[] lines, List<Problem> errors) {
        if (lines.length == 0 || !lines[0].trim().equals("---")) {
            errors.add(new Problem("/frontmatter", "Das Dokument muss mit YAML-Frontmatter beginnen."));
            return -1;
        }
        for (int i = 1; i < lines.length; i++) {
            if (lines[i].trim().equals("---")) return i;
        }
        errors.add(new Problem("/frontmatter", "Das schließende Frontmatter-'---' fehlt."));
        return -1;
    }

    private static Map<String, String> readFrontmatter(String[] lines, int end, List<Problem> errors) {
        Map<String, String> values = new HashMap<>();
        for (int i = 1; i < end; i++) {
            String line = lines[i].trim();
            if (line.isEmpty() || line.startsWith("#")) continue;
            int colon = line.indexOf(':');
            if (colon < 1) {
                errors.add(new Problem("/frontmatter/line/" + (i + 1), "Ungültige Frontmatter-Zeile."));
                continue;
            }
            String key = line.substring(0, colon).trim();
            String value = unquote(line.substring(colon + 1).trim());
            values.put(key, value);
        }
        return values;
    }

    private static void requireFrontmatter(Map<String, String> values, List<Problem> errors) {
        if (!FactorySpecDocument.FORMAT.equals(values.get("format"))) {
            errors.add(new Problem("/frontmatter/format", "Muss 'factory-spec/v1' sein."));
        }
        requireValue(values, "ref", errors);
        requireValue(values, "title", errors);
        requireValue(values, "state", errors);
        String version = values.get("version");
        try {
            if (version == null || !version.matches("\\d+") || Integer.parseInt(version) < 1) {
                throw new NumberFormatException();
            }
        } catch (NumberFormatException e) {
            errors.add(new Problem("/frontmatter/version", "Muss eine positive Ganzzahl sein."));
        }
        String state = values.get("state");
        if (state != null && !state.equals("approved") && !state.equals("draft")) {
            errors.add(new Problem("/frontmatter/state", "Muss 'approved' oder 'draft' sein."));
        }
    }

    private static void requireValue(Map<String, String> values, String key, List<Problem> errors) {
        if (values.get(key) == null || values.get(key).isBlank()) {
            errors.add(new Problem("/frontmatter/" + key, "Pflichtfeld fehlt oder ist leer."));
        }
    }

    private static int[] sectionPositions(String[] lines, int from, List<Problem> errors) {
        int[] positions = new int[REQUIRED_SECTIONS.size()];
        int previous = from;
        for (int section = 0; section < REQUIRED_SECTIONS.size(); section++) {
            String heading = REQUIRED_SECTIONS.get(section);
            positions[section] = indexOf(lines, heading, from);
            if (positions[section] < 0) {
                errors.add(new Problem("/sections/" + heading.substring(3), "Pflichtabschnitt fehlt."));
            } else if (positions[section] < previous) {
                errors.add(new Problem("/sections/" + heading.substring(3), "Abschnittsreihenfolge ist ungültig."));
            } else {
                previous = positions[section];
            }
        }
        return positions;
    }

    private static void validateGoal(String[] lines, int[] sections, List<Problem> errors) {
        String goal = sectionText(lines, sections[0] + 1, nextSection(lines, sections[0] + 1));
        if (goal.isBlank()) errors.add(new Problem("/goal", "Ziel darf nicht leer sein."));
        if (goal.length() > MAX_GOAL_CHARS) {
            errors.add(new Problem("/goal", "Ziel darf maximal " + MAX_GOAL_CHARS + " Zeichen enthalten."));
        }
    }

    private static void validateNonGoals(String[] lines, int[] sections, List<Problem> errors) {
        int count = 0;
        int end = nextSection(lines, sections[1] + 1);
        for (int i = sections[1] + 1; i < end; i++) {
            String line = lines[i].trim();
            if (line.startsWith("- ") || line.startsWith("* ")) {
                count++;
                if (line.substring(2).trim().length() > MAX_PART_CHARS) {
                    errors.add(new Problem("/nonGoals/" + (count - 1), "Nicht-Ziel darf maximal " + MAX_PART_CHARS + " Zeichen enthalten."));
                }
            }
        }
        if (count > MAX_NON_GOALS) errors.add(new Problem("/nonGoals", "Maximal " + MAX_NON_GOALS + " Nicht-Ziele sind erlaubt."));
    }

    private static void validateCriteria(String[] lines, int[] sections, List<Problem> errors) {
        int end = nextSection(lines, sections[2] + 1);
        List<int[]> blocks = new ArrayList<>();
        List<Integer> numbers = new ArrayList<>();
        int start = -1;
        for (int i = sections[2] + 1; i < end; i++) {
            String line = lines[i].trim();
            if (!line.startsWith("### ")) continue;
            Matcher matcher = CRITERION.matcher(line);
            if (!matcher.matches()) {
                errors.add(new Problem("/acceptanceCriteria", "Kriterien-Kopf muss '### AK-n' entsprechen."));
                continue;
            }
            if (start >= 0) blocks.add(new int[] {start, i});
            start = i + 1;
            try {
                numbers.add(Integer.parseInt(matcher.group(1)));
            } catch (NumberFormatException e) {
                numbers.add(-1);
                errors.add(new Problem("/acceptanceCriteria", "Kriterien-ID ist zu groß."));
            }
        }
        if (start >= 0) blocks.add(new int[] {start, end});
        if (blocks.isEmpty()) errors.add(new Problem("/acceptanceCriteria", "Mindestens ein Akzeptanzkriterium ist erforderlich."));
        if (blocks.size() > MAX_CRITERIA) errors.add(new Problem("/acceptanceCriteria", "Maximal " + MAX_CRITERIA + " Kriterien sind erlaubt."));

        for (int i = 0; i < numbers.size(); i++) {
            if (numbers.get(i) != i + 1) {
                errors.add(new Problem("/acceptanceCriteria/" + i, "Kriterien-IDs müssen fortlaufend mit AK-1 beginnen."));
            }
        }
        for (int i = 0; i < blocks.size(); i++) validateCriterion(lines, blocks.get(i), i, errors);
    }

    private static void validateCriterion(String[] lines, int[] block, int index, List<Problem> errors) {
        Map<String, String> values = new HashMap<>();
        for (int i = block[0]; i < block[1]; i++) {
            String line = lines[i].trim();
            for (Map.Entry<String, Pattern> part : PARTS.entrySet()) {
                Matcher matcher = part.getValue().matcher(line);
                if (matcher.matches()) {
                    if (values.putIfAbsent(part.getKey(), matcher.group(1).trim()) != null) {
                        errors.add(new Problem("/acceptanceCriteria/" + index + "/" + part.getKey(), "Feld darf nur einmal vorkommen."));
                    }
                }
            }
        }
        for (String part : List.of("given", "when", "then")) {
            String value = values.get(part);
            if (value == null || value.isBlank()) {
                errors.add(new Problem("/acceptanceCriteria/" + index + "/" + part, "Pflichtfeld fehlt."));
            } else if (value.length() > MAX_PART_CHARS) {
                errors.add(new Problem("/acceptanceCriteria/" + index + "/" + part,
                        "Darf maximal " + MAX_PART_CHARS + " Zeichen enthalten."));
            }
        }
    }

    private static int indexOf(String[] lines, String heading, int from) {
        for (int i = from; i < lines.length; i++) if (lines[i].trim().equals(heading)) return i;
        return -1;
    }

    private static int nextSection(String[] lines, int from) {
        for (int i = from; i < lines.length; i++) {
            if (lines[i].startsWith("## ") && !lines[i].startsWith("### ")) return i;
        }
        return lines.length;
    }

    private static String sectionText(String[] lines, int from, int to) {
        return String.join("\n", java.util.Arrays.copyOfRange(lines, from, to)).trim();
    }

    private static String unquote(String value) {
        if (value.length() >= 2 && value.startsWith("'") && value.endsWith("'")) {
            return value.substring(1, value.length() - 1).replace("''", "'");
        }
        if (value.length() >= 2 && value.startsWith("\"") && value.endsWith("\"")) {
            return value.substring(1, value.length() - 1);
        }
        int comment = value.indexOf(" #");
        if (comment >= 0) value = value.substring(0, comment).trim();
        return value;
    }

    private static Invalid invalid(String path, String message) {
        return new Invalid(List.of(new Problem(path, message)));
    }
}
