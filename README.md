# CampusConnect Pro

University management web portal for **students, teachers and admins**.
Built for the Web Technologies course: HTML5 + CSS3 + vanilla JavaScript on the frontend,
**Java Servlets + JSP + MySQL** on the backend, **WebSockets** for live notifications.

## Demo logins

| Role    | Email                      | Password     |
|---------|----------------------------|--------------|
| Admin   | admin@campus.edu           | Admin@123    |
| Teacher | ayesha.tariq@campus.edu    | Teacher@123  |
| Teacher | usman.raza@campus.edu      | Teacher@123  |
| Student | student@campus.edu         | Student@123  |
| Student | bilal.ahmed@campus.edu     | Student@123  |

(Passwords are stored as PBKDF2 hashes. Change them before any real use.)

## How to run

### Option A - Docker (easiest, nothing else to install)
```
docker compose up --build
```
Open **http://localhost:8080** (first start takes a few minutes: Maven build + MySQL init).

### Option B - Manual
Requirements: **JDK 17+, Maven 3.9+, MySQL 8, Apache Tomcat 10.1** (Jakarta EE 10 - not Tomcat 9).

1. Create the database:
   ```
   mysql -u root -p < database/schema.sql
   mysql -u root -p < database/seed.sql
   ```
2. Put your MySQL user/password in `src/main/resources/db.properties`
   (or set the environment variables `DB_URL`, `DB_USER`, `DB_PASSWORD`).
3. Build: `mvn clean package` -> creates `target/CampusConnectPro.war`
4. Copy the WAR into Tomcat's `webapps/` folder and start Tomcat.
5. Open **http://localhost:8080/CampusConnectPro/**

Using Eclipse / IntelliJ: import as a Maven project and run on a Tomcat 10.1 server.
If your lab uses Tomcat 9, replace every `jakarta.` import with `javax.` and use servlet-api 4.0 / websocket-api 1.1 in `pom.xml`.

Uploaded assignment files are stored outside the web folder in `~/campusconnect-uploads` (change with `UPLOAD_DIR`).

## What is implemented

| Page | Features |
|------|----------|
| Landing | Navigation, features, courses, login / register buttons, `status.jsp` (server-rendered JSP system status) |
| Login / Register | Role-based login, server-side session, validation (client + server), hashed passwords |
| Student dashboard | Enrolled courses, pending assignments, announcements, **live notifications** |
| Courses & Assignments | Course list, enroll in courses, assignment list with status, submit text + file |
| Teacher dashboard | Create assignments, view/download student submissions, mark graded, post announcements |
| Events & Announcements | Announcement filter (All/Academic/Campus), event registration |
| Admin dashboard | Statistics, delete users, add courses (assign instructor), create events, post announcements |

### REST/JSON API (all under `/api`)

| Endpoint | Who | Purpose |
|----------|-----|---------|
| `POST /login`, `/register`, `/logout`, `GET /me` | all | Authentication / session |
| `GET /courses`, `GET /courses?scope=available`, `POST /enroll` | student | My courses, enroll |
| `POST /courses` | admin | Create course |
| `GET/POST /assignments` | all / teacher | List, create |
| `POST /submissions`, `GET /submissions/file?id=` | student / owner | Submit work, download file |
| `GET /submissions`, `POST /submissions/grade` | teacher | Review, mark graded |
| `GET/POST /announcements` | all / teacher, admin | List, publish (pushed live by WebSocket) |
| `GET/POST /events`, `POST /events/register` | all / admin | Events and registration |
| `GET /admin/stats\|users\|teachers`, `POST /admin/users/delete` | admin | Administration |

WebSocket: `ws://host/ws/notifications` (logged-in users only).

## Project structure
```
CampusConnectPro/
├── pom.xml, Dockerfile, docker-compose.yml
├── database/            schema.sql (8 tables), seed.sql (demo data)
├── docs/ARCHITECTURE.md exam topics -> where they are in the project
└── src/main
    ├── java/com/campusconnect
    │   ├── servlet/     Login, Register, Courses, Assignments, Submissions, Events, Announcements, Admin ...
    │   ├── filter/      AuthFilter, SecurityHeadersFilter, GzipFilter
    │   ├── websocket/   NotificationEndpoint, NotificationHub
    │   ├── util/        DBConnection, Db (JDBC helper), PasswordUtil, Json, Http
    │   └── model/       SessionUser
    ├── resources/db.properties
    └── webapp/          index.html, pages/*.html, css/style.css, js/script.js, js/store.js, WEB-INF/web.xml
```

## Notes / limitations (good to mention in the viva)
* Login errors are generic and the password check is constant-time; sessions are renewed on login (session fixation protection).
* CSRF protection relies on the `SameSite=Lax` session cookie (see `META-INF/context.xml`); a CSRF-token would be the next step.
* Over HTTPS also enable the `Secure` cookie flag (commented in `web.xml`).
* There is no login rate limiting, e-mail verification or password reset.
* Deleting a teacher also deletes their courses (database `ON DELETE CASCADE`).
* The Redux part is a small hand-written store with the same API as Redux (`js/store.js`) because the CSP only allows our own scripts.
* Bootstrap was not used; the portal has its own responsive CSS (Flexbox + Grid + media queries).
