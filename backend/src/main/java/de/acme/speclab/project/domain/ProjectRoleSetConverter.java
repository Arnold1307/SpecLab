package de.acme.speclab.project.domain;

import de.acme.speclab.project.ProjectRole;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;
import java.util.stream.Collectors;

@Converter
public class ProjectRoleSetConverter implements AttributeConverter<Set<ProjectRole>, String> {

    @Override
    public String convertToDatabaseColumn(Set<ProjectRole> attribute) {
        if (attribute == null || attribute.isEmpty()) {
            return "";
        }
        return attribute.stream().map(Enum::name).sorted().collect(Collectors.joining(","));
    }

    @Override
    public Set<ProjectRole> convertToEntityAttribute(String dbData) {
        if (dbData == null || dbData.isBlank()) {
            return Collections.emptySet();
        }
        return Arrays.stream(dbData.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .map(ProjectRole::valueOf)
                .collect(Collectors.toCollection(() -> EnumSet.noneOf(ProjectRole.class)));
    }
}
