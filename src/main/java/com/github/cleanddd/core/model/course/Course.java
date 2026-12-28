package com.github.cleanddd.core.model.course;

import com.github.cleanddd.core.model.InvalidDomainEntityError;
import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;

import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class Course {

    public static final int MAX_TITLE_LENGTH = 255;

    @Getter
    @EqualsAndHashCode.Include
    private final Integer id;

    @Getter
    private final String title;

    private final AtomicInteger numberOfStudents;

    /**
     * Version of the course when it was obtained, {@code null} for a new course. Allows
     * to detect concurrent modifications of the number of students.
     */
    @Getter
    private final Integer version;

    @Builder
    public Course(Integer id, String title, Integer numberOfStudents, Integer version) {
        this.id = id;
        this.title = Optional.ofNullable(title)
                .filter(t -> !t.isBlank())
                .orElseThrow(() -> new InvalidDomainEntityError("Title is null or empty"));
        if (this.title.codePointCount(0, this.title.length()) > MAX_TITLE_LENGTH) {
            throw new InvalidDomainEntityError("Title is longer than %d characters"
                    .formatted(MAX_TITLE_LENGTH));
        }
        this.numberOfStudents = Optional.ofNullable(numberOfStudents)
                .map(AtomicInteger::new).orElse(new AtomicInteger(0));
        this.version = version;
    }

    public Integer getNumberOfStudents() {
        return numberOfStudents.intValue();
    }

    public Course enrollStudent() {
        // notice that we are not mutating the instance counter here
        return newCourse().numberOfStudents(numberOfStudents.get() + 1).build();
    }

    private CourseBuilder newCourse() {
        return Course.builder()
                .id(id)
                .title(title)
                .numberOfStudents(numberOfStudents.get())
                .version(version);
    }

}
