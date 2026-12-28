--liquibase formatted sql

-- Add new change sets at the end of this file, never modify the ones already executed.

-- Schema as it was created by Hibernate before Liquibase was introduced. Nothing is
-- done for the objects which exist already.

--changeset cleanddd:001-initial-schema
create sequence if not exists hibernate_sequence start 1 increment 1;

create table if not exists course (
    id integer not null primary key,
    title varchar(255),
    number_of_students integer
);

create table if not exists student (
    id integer not null primary key,
    full_name varchar(255)
);

create table if not exists enrollment (
    student_id integer not null constraint fk_enrollment_student references student (id),
    course_id integer
);

-- Optimistic locking of courses

--changeset cleanddd:002-course-version
alter table course add column if not exists version integer default 0 not null;

-- Unique titles and names, foreign key to courses. If the existing data violates one of
-- these constraints, the application does not start and explains why.

--changeset cleanddd:003-check-existing-data splitStatements:false
do $$
begin
    if exists (select 1 from course group by title having title is not null and count(*) > 1) then
        raise exception 'Table course has several rows with the same title, remove the duplicates and restart';
    end if;
    if exists (select 1 from student group by full_name having full_name is not null and count(*) > 1) then
        raise exception 'Table student has several rows with the same full_name, remove the duplicates and restart';
    end if;
    if exists (select 1 from enrollment e where e.course_id is not null
                   and not exists (select 1 from course c where c.id = e.course_id)) then
        raise exception 'Table enrollment references courses which do not exist, remove these rows and restart';
    end if;
end
$$;

--changeset cleanddd:004-unique-course-title
alter table course drop constraint if exists uk_course_title;
alter table course add constraint uk_course_title unique (title);

--changeset cleanddd:005-unique-student-full-name
alter table student drop constraint if exists uk_student_full_name;
alter table student add constraint uk_student_full_name unique (full_name);

--changeset cleanddd:006-foreign-key-enrollment-course
alter table enrollment add constraint fk_enrollment_course foreign key (course_id) references course (id);
