package com.github.cleanddd.infrastructure.adapter.db.course;

import lombok.*;

import javax.persistence.*;

@Getter
@Setter
@Entity
@Table(name = "course",
        uniqueConstraints = @UniqueConstraint(name = "uk_course_title", columnNames = "title"))
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CourseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.AUTO)
    private Integer id;

    @Column
    private String title;

    @Column
    private Integer numberOfStudents;

    // optimistic locking, default value is for the rows created before this column was added
    @Version
    @Column(columnDefinition = "integer default 0 not null")
    private Integer version;

}
