-- =====================================================================
-- CampusConnect Pro - demo data
-- Demo logins (change them before any real use):
--   admin@campus.edu          / Admin@123     (admin)
--   ayesha.tariq@campus.edu   / Teacher@123   (teacher)
--   usman.raza@campus.edu     / Teacher@123   (teacher)
--   student@campus.edu        / Student@123   (student)
--   bilal.ahmed@campus.edu    / Student@123   (student)
-- Passwords below are PBKDF2 hashes generated with the same algorithm as PasswordUtil.java.
-- =====================================================================
USE campusconnect_pro;

INSERT INTO Users (name, email, password, role) VALUES
('Admin User', 'admin@campus.edu', 'pbkdf2$120000$qTRJj5awNemOHT7uVUqgug==$F7Bpjegsb/Wj6EhpELu5Z+QCAovTMtvQi/7oL58yXNg=', 'admin'),
('Dr. Ayesha Tariq', 'ayesha.tariq@campus.edu', 'pbkdf2$120000$/d6bf2zL5U4RAKMaTgeFgA==$51Jjzusa5ALk93YtDw9fAh2IoXRQBuvpeOj1G31EjWQ=', 'teacher'),
('Dr. Usman Raza', 'usman.raza@campus.edu', 'pbkdf2$120000$/d6bf2zL5U4RAKMaTgeFgA==$51Jjzusa5ALk93YtDw9fAh2IoXRQBuvpeOj1G31EjWQ=', 'teacher'),
('Demo Student', 'student@campus.edu', 'pbkdf2$120000$kwG38fUxb2h/NaFaI/Q39g==$/qhoKewsLD8R/DYw10hiyyrPptRWxIv6LaJb3rl1/CY=', 'student'),
('Bilal Ahmed', 'bilal.ahmed@campus.edu', 'pbkdf2$120000$kwG38fUxb2h/NaFaI/Q39g==$/qhoKewsLD8R/DYw10hiyyrPptRWxIv6LaJb3rl1/CY=', 'student');

INSERT INTO Courses (course_name, description, teacher_id) VALUES
('Web Technologies', 'HTML5, CSS3, JavaScript, Fetch API, JSP & Servlets', 2),
('Database Systems', 'Relational schemas, SQL, normalization & MySQL', 2),
('Software Engineering', 'System architecture, requirements, testing & agile flow', 3);

INSERT INTO Enrollments (student_id, course_id) VALUES
(4, 1), (4, 2), (4, 3),
(5, 1), (5, 2);

INSERT INTO Assignments (course_id, title, description, deadline) VALUES
(1, 'Lab 04: Async Fetch & DOM', 'Build async requests and update UI dynamically', '2026-12-20 23:59:00'),
(2, 'ER Diagram & DDL Script', 'Design normalized schema and SQL tables', '2026-12-23 23:59:00'),
(3, 'Architecture & Sequence Notes', 'Document the system architecture with sequence diagrams', '2026-12-28 23:59:00');

INSERT INTO Submissions (assignment_id, student_id, submission_notes, status) VALUES
(3, 4, 'Architecture notes and sequence diagrams are in the shared drive link.', 'submitted'),
(1, 5, 'Lab 04 repository link: github.com/bilal/lab04', 'submitted');

INSERT INTO Events (title, category, event_date, description, created_by) VALUES
('Tech & Career Seminar', 'campus', '2026-12-20 10:00:00', 'Meet software engineers and explore internships, open-source, and careers.', 1),
('Coding & UI Sprint', 'campus', '2027-01-09 11:30:00', 'Team-based problem solving focused on clean interfaces and web architecture.', 1),
('Research & Project Expo', 'academic', '2027-01-22 14:00:00', 'Showcase semester projects and architecture designs to faculty and peers.', 1);

INSERT INTO Announcements (title, message, category, created_by) VALUES
('Midterm Schedule & Viva Guidelines', 'Finalized timetables and grading rubrics are posted for all sections.', 'academic', 1),
('Annual Tech & Career Seminar', 'Industry talks, portfolio reviews, and networking in the Main Auditorium.', 'campus', 1),
('Lab Submission & Demo Window', 'Ensure all project repositories and reports are uploaded before Friday.', 'academic', 2);

INSERT INTO EventRegistrations (event_id, user_id) VALUES (1, 4);
