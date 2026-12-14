-- =====================================================================
-- CampusConnect Pro - MySQL schema
-- Original 6 tables + 2 helper tables (Announcements, EventRegistrations)
-- Run this file first, then seed.sql.
-- =====================================================================
CREATE DATABASE IF NOT EXISTS campusconnect_pro CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE campusconnect_pro;

-- 1. Users (Student, Teacher, Admin)
-- password column stores a PBKDF2 hash (pbkdf2$iterations$salt$hash), never plain text.
CREATE TABLE Users (
    user_id INT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    email VARCHAR(120) NOT NULL UNIQUE,
    password VARCHAR(255) NOT NULL,
    role ENUM('student', 'teacher', 'admin') NOT NULL DEFAULT 'student',
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

-- 2. Courses
CREATE TABLE Courses (
    course_id INT AUTO_INCREMENT PRIMARY KEY,
    course_name VARCHAR(120) NOT NULL,
    description TEXT,
    teacher_id INT NOT NULL,
    CONSTRAINT fk_courses_teacher
        FOREIGN KEY (teacher_id) REFERENCES Users(user_id)
        ON DELETE CASCADE
);

-- 3. Enrollments
CREATE TABLE Enrollments (
    enrollment_id INT AUTO_INCREMENT PRIMARY KEY,
    student_id INT NOT NULL,
    course_id INT NOT NULL,
    enrolled_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uq_student_course (student_id, course_id),
    CONSTRAINT fk_enrollments_student
        FOREIGN KEY (student_id) REFERENCES Users(user_id)
        ON DELETE CASCADE,
    CONSTRAINT fk_enrollments_course
        FOREIGN KEY (course_id) REFERENCES Courses(course_id)
        ON DELETE CASCADE
);

-- 4. Assignments
CREATE TABLE Assignments (
    assignment_id INT AUTO_INCREMENT PRIMARY KEY,
    course_id INT NOT NULL,
    title VARCHAR(150) NOT NULL,
    description TEXT,
    deadline DATETIME NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_assignments_course
        FOREIGN KEY (course_id) REFERENCES Courses(course_id)
        ON DELETE CASCADE
);

-- 5. Submissions
CREATE TABLE Submissions (
    submission_id INT AUTO_INCREMENT PRIMARY KEY,
    assignment_id INT NOT NULL,
    student_id INT NOT NULL,
    submission_notes TEXT,
    file_path VARCHAR(255),
    status ENUM('pending', 'submitted', 'graded') NOT NULL DEFAULT 'pending',
    submitted_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uq_assignment_student (assignment_id, student_id),
    CONSTRAINT fk_submissions_assignment
        FOREIGN KEY (assignment_id) REFERENCES Assignments(assignment_id)
        ON DELETE CASCADE,
    CONSTRAINT fk_submissions_student
        FOREIGN KEY (student_id) REFERENCES Users(user_id)
        ON DELETE CASCADE
);

-- 6. Events
CREATE TABLE Events (
    event_id INT AUTO_INCREMENT PRIMARY KEY,
    title VARCHAR(150) NOT NULL,
    category ENUM('academic', 'campus') NOT NULL DEFAULT 'campus',
    event_date DATETIME NOT NULL,
    description TEXT,
    created_by INT,
    CONSTRAINT fk_events_creator
        FOREIGN KEY (created_by) REFERENCES Users(user_id)
        ON DELETE SET NULL
);

-- 7. Announcements (published by teachers/admins, shown on dashboards and pushed live over WebSocket)
CREATE TABLE Announcements (
    announcement_id INT AUTO_INCREMENT PRIMARY KEY,
    title VARCHAR(150) NOT NULL,
    message VARCHAR(500) NOT NULL,
    category ENUM('academic', 'campus') NOT NULL DEFAULT 'campus',
    created_by INT,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_announcements_creator
        FOREIGN KEY (created_by) REFERENCES Users(user_id)
        ON DELETE SET NULL
);

-- 8. EventRegistrations (who registered for which event)
CREATE TABLE EventRegistrations (
    registration_id INT AUTO_INCREMENT PRIMARY KEY,
    event_id INT NOT NULL,
    user_id INT NOT NULL,
    registered_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uq_event_user (event_id, user_id),
    CONSTRAINT fk_eventreg_event
        FOREIGN KEY (event_id) REFERENCES Events(event_id)
        ON DELETE CASCADE,
    CONSTRAINT fk_eventreg_user
        FOREIGN KEY (user_id) REFERENCES Users(user_id)
        ON DELETE CASCADE
);
