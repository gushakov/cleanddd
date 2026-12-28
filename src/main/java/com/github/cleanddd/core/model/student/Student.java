package com.github.cleanddd.core.model.student;

import com.github.cleanddd.core.model.InvalidDomainEntityError;
import com.github.cleanddd.core.model.enrollment.EnrollResult;
import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;

import java.util.Collections;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;

@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class Student {

    public static final int MAX_FULL_NAME_LENGTH = 255;

    @Getter
    @EqualsAndHashCode.Include
    private final Integer id;

    @Getter
    private final String fullName;

    @Getter
    private final Set<Integer> coursesIds;

    @Builder
    public Student(Integer id, String fullName, Set<Integer> coursesIds) {

        this.id = id;
        this.fullName = Optional.ofNullable(fullName)
                .filter(f -> !f.isBlank())
                .orElseThrow(() -> new InvalidDomainEntityError("Full name is null or empty"));
        if (this.fullName.codePointCount(0, this.fullName.length()) > MAX_FULL_NAME_LENGTH) {
            throw new InvalidDomainEntityError("Full name is longer than %d characters"
                    .formatted(MAX_FULL_NAME_LENGTH));
        }
        this.coursesIds = Optional.ofNullable(coursesIds)
                .map(Collections::unmodifiableSet).orElse(Set.of());
    }

    public EnrollResult enrollInCourse(Integer courseId) {
        final Set<Integer> ids = new HashSet<>(coursesIds);
        final boolean added = ids.add(courseId);
        return EnrollResult.builder()
                .student(newStudent().coursesIds(ids).build())
                .courseAdded(added)
                .build();
    }

    private StudentBuilder newStudent() {
        return Student.builder()
                .id(id)
                .fullName(fullName)
                .coursesIds(coursesIds);
    }

}
