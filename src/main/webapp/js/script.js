/*
 * CampusConnect Pro - client-side logic (vanilla JavaScript)
 *
 *  - Fetch API + async/await talk to the Java Servlets (JSON over HTTP)
 *  - WebSocket receives live notifications
 *  - store.js (Redux pattern) keeps the shared user / notification state
 *  - Everything is written to the page with textContent / DOM methods (never innerHTML),
 *    so text typed by users can never run as script (XSS protection).
 *
 * Each HTML page sets <body data-page="..."> and this file runs the matching function at the bottom.
 */
(function () {
    "use strict";

    // ---------------------------------------------------------------- basics
    const page = document.body.dataset.page || "index";

    /** Context path of the web app ("" when deployed as ROOT, "/CampusConnectPro" otherwise). */
    const ctx = (function () {
        const p = window.location.pathname;
        const i = p.indexOf("/pages/");
        return i >= 0 ? p.slice(0, i) : p.replace(/\/[^\/]*$/, "");
    })();

    /** Calls the backend. Returns parsed JSON or throws Error(message). */
    async function api(path, options) {
        const opts = options || {};
        const init = {
            method: opts.method || "GET",
            credentials: "same-origin",
            headers: { "Accept": "application/json" }
        };
        if (opts.data) {
            // FormData (file upload) is sent as multipart, plain objects as form-urlencoded.
            init.body = opts.data instanceof FormData ? opts.data : new URLSearchParams(opts.data);
        }
        let response;
        try {
            response = await fetch(ctx + "/api" + path, init);
        } catch (networkError) {
            throw new Error("Cannot reach the server. Is it running?");
        }
        let body = null;
        try { body = await response.json(); } catch (ignored) { /* no JSON body */ }

        if (response.status === 401 && page !== "login" && page !== "register") {
            window.location.href = "login.html"; // session expired
            throw new Error("Please log in.");
        }
        if (!response.ok) {
            throw new Error((body && body.error) || "Request failed (" + response.status + ").");
        }
        return body;
    }

    /** Creates a DOM element: h("p", {class: "x", text: "hi"}, child1, child2). */
    function h(tag, attrs) {
        const el = document.createElement(tag);
        const a = attrs || {};
        Object.keys(a).forEach(function (key) {
            const value = a[key];
            if (value === null || value === undefined || value === false) { return; }
            if (key === "class") { el.className = value; }
            else if (key === "text") { el.textContent = value; }
            else if (key.indexOf("on") === 0) { el.addEventListener(key.slice(2), value); }
            else { el.setAttribute(key, value === true ? "" : value); }
        });
        for (let i = 2; i < arguments.length; i++) {
            const children = Array.isArray(arguments[i]) ? arguments[i] : [arguments[i]];
            children.forEach(function (child) {
                if (child === null || child === undefined || child === false) { return; }
                el.append(child);
            });
        }
        return el;
    }

    const $ = function (id) { return document.getElementById(id); };

    function setText(id, value) {
        const el = $(id);
        if (el) { el.textContent = String(value); }
    }

    function showMessage(el, text, ok) {
        if (!el) { return; }
        el.textContent = text;
        el.className = "form-message " + (ok ? "ok" : "error");
    }

    function clear(el) {
        while (el && el.firstChild) { el.removeChild(el.firstChild); }
    }

    function emptyState(text) {
        return h("li", { class: "empty-state", text: text });
    }

    function pluralize(n, word) {
        return n + " " + word + (n === 1 ? "" : "s");
    }

    function fmtDate(iso) {
        const d = new Date(iso);
        return isNaN(d) ? "" : d.toLocaleDateString("en-GB", { day: "2-digit", month: "short", year: "numeric" });
    }

    function fmtDateTime(iso) {
        const d = new Date(iso);
        return isNaN(d) ? "" : fmtDate(iso) + " \u2022 " + d.toLocaleTimeString("en-US", { hour: "2-digit", minute: "2-digit" });
    }

    function dueText(iso) {
        const days = Math.ceil((new Date(iso) - new Date()) / 86400000);
        if (isNaN(days)) { return ""; }
        if (days < 0) { return "Overdue (" + fmtDate(iso) + ")"; }
        if (days === 0) { return "Due today"; }
        if (days === 1) { return "Due tomorrow"; }
        return "Due in " + days + " days (" + fmtDate(iso) + ")";
    }

    /** One <li class="list-item"> row: title + subtitle on the left, status tag (+ actions) on the right. */
    function listItem(title, subtitle, tagText, tagClass, actions) {
        return h("li", { class: "list-item" },
            h("div", {}, h("strong", { text: title }), h("p", { text: subtitle })),
            h("div", { class: "item-actions" },
                tagText ? h("span", { class: "status-tag" + (tagClass ? " " + tagClass : ""), text: tagText }) : null,
                actions || null));
    }

    const STATUS_LABEL = { pending: "Pending", submitted: "Submitted", graded: "Graded" };
    const STATUS_CLASS = { pending: "pending", submitted: "", graded: "info" };

    // ------------------------------------------------- shared state (Redux pattern)
    function reducer(state, action) {
        switch (action.type) {
            case "USER_LOADED":
                return Object.assign({}, state, { user: action.user });
            case "SOCKET_STATUS":
                return Object.assign({}, state, { socket: action.status });
            case "NOTIFICATIONS_SET":
                return Object.assign({}, state, { notifications: action.items });
            case "NOTIFICATION_ADDED":
                return Object.assign({}, state, { notifications: [action.item].concat(state.notifications).slice(0, 20) });
            default:
                return state;
        }
    }

    const store = window.CCStore.createStore(reducer, { user: null, notifications: [], socket: "offline" });

    const TYPE_LABEL = { announcement: "Announcement", assignment: "Assignment", event: "Event", submission: "Submission", graded: "Graded" };

    function renderLiveStatus() {
        const el = $("liveStatus");
        if (!el) { return; }
        const online = store.getState().socket === "online";
        el.textContent = online ? "Live" : "Offline";
        el.className = "live-status " + (online ? "online" : "offline");
    }

    function renderNotifications() {
        const list = $("notificationsList");
        if (!list) { return; }
        const items = store.getState().notifications;
        clear(list);
        if (items.length === 0) { list.append(emptyState("No notifications yet.")); }
        items.forEach(function (n) {
            list.append(listItem(n.title, n.message, n.live ? "Live" : (TYPE_LABEL[n.type] || "Update"), "info"));
        });
        setText("notifCount", items.length);
    }

    store.subscribe(renderLiveStatus);
    store.subscribe(renderNotifications);

    // ----------------------------------------------------- shell (sidebar, header, logout)
    let refreshPage = null; // set by a page; called when a live notification arrives

    async function startPortal() {
        const data = await api("/me");
        const user = data.user;
        store.dispatch({ type: "USER_LOADED", user: user });

        document.querySelectorAll("[data-welcome]").forEach(function (el) {
            el.textContent = "Welcome back, " + user.name + " (" + user.email + ")";
        });
        document.querySelectorAll("[data-portal]").forEach(function (el) {
            el.textContent = { student: "Student Portal", teacher: "Teacher Portal", admin: "Admin Portal" }[user.role];
        });
        const dashboard = document.querySelector("[data-nav='dashboard']");
        if (dashboard) {
            dashboard.setAttribute("href", { student: "student-dashboard.html", teacher: "teacher-dashboard.html", admin: "admin-dashboard.html" }[user.role]);
            dashboard.textContent = { student: "Dashboard", teacher: "Teacher Dashboard", admin: "Admin Dashboard" }[user.role];
        }
        const coursesLink = document.querySelector("[data-nav='courses']");
        if (coursesLink && user.role === "admin") { coursesLink.textContent = "Courses Overview"; }

        document.querySelectorAll(".logout-link").forEach(function (link) {
            link.addEventListener("click", async function (event) {
                event.preventDefault();
                try { await api("/logout", { method: "POST" }); } catch (ignored) { /* leave anyway */ }
                window.location.href = "login.html";
            });
        });

        connectSocket();
        return user;
    }

    // ------------------------------------------------------- WebSocket live notifications
    let socket = null;
    let retryDelay = 1000;
    let leaving = false;
    window.addEventListener("beforeunload", function () { leaving = true; });

    function connectSocket() {
        const scheme = window.location.protocol === "https:" ? "wss:" : "ws:";
        socket = new WebSocket(scheme + "//" + window.location.host + ctx + "/ws/notifications");

        socket.addEventListener("open", function () {
            retryDelay = 1000;
            store.dispatch({ type: "SOCKET_STATUS", status: "online" });
        });
        socket.addEventListener("message", function (event) {
            let msg;
            try { msg = JSON.parse(event.data); } catch (e) { return; }
            if (msg.type === "connected" || msg.type === "pong") { return; }
            store.dispatch({ type: "NOTIFICATION_ADDED", item: { type: msg.type, title: msg.title, message: msg.message, live: true } });
            showToast(msg.title + ": " + msg.message);
            if (refreshPage) { refreshPage(msg); }
        });
        socket.addEventListener("close", function () {
            store.dispatch({ type: "SOCKET_STATUS", status: "offline" });
            if (!leaving) {
                setTimeout(connectSocket, retryDelay);
                retryDelay = Math.min(retryDelay * 2, 10000);
            }
        });
    }
    setInterval(function () {
        if (socket && socket.readyState === WebSocket.OPEN) { socket.send("ping"); } // keep-alive
    }, 30000);

    function showToast(text) {
        const toast = $("toast");
        if (!toast) { return; }
        toast.textContent = text;
        toast.classList.add("show");
        clearTimeout(showToast.timer);
        showToast.timer = setTimeout(function () { toast.classList.remove("show"); }, 5000);
    }

    // ------------------------------------------------------------------ login / register
    function loginPage() {
        const form = $("loginForm");
        const message = $("loginMessage");
        form.addEventListener("submit", async function (event) {
            event.preventDefault();
            const role = $("role").value;
            const email = $("email").value.trim();
            const password = $("password").value;
            if (!role || !email || !password) {
                showMessage(message, "Please fill all fields.", false);
                return;
            }
            const button = form.querySelector("button[type='submit']");
            button.disabled = true;
            try {
                const result = await api("/login", { method: "POST", data: { role: role, email: email, password: password } });
                showMessage(message, "Login successful! Redirecting to your portal...", true);
                window.location.href = result.redirect;
            } catch (error) {
                showMessage(message, error.message, false);
                button.disabled = false;
            }
        });
    }

    function registerPage() {
        const form = $("registerForm");
        const message = $("registerMessage");
        form.addEventListener("submit", async function (event) {
            event.preventDefault();
            const name = $("name").value.trim();
            const email = $("regEmail").value.trim();
            const role = $("regRole").value;
            const password = $("regPassword").value;
            const confirm = $("confirmPassword").value;

            if (!name || !email || !role || !password || !confirm) {
                return showMessage(message, "Please fill all fields.", false);
            }
            if (password.length < 8 || !/[A-Za-z]/.test(password) || !/\d/.test(password)) {
                return showMessage(message, "Password must have at least 8 characters, with letters and numbers.", false);
            }
            if (password !== confirm) {
                return showMessage(message, "Passwords do not match.", false);
            }
            const button = form.querySelector("button[type='submit']");
            button.disabled = true;
            try {
                const result = await api("/register", { method: "POST", data: { name: name, email: email, role: role, password: password } });
                showMessage(message, result.message + " Redirecting to login...", true);
                setTimeout(function () { window.location.href = "login.html"; }, 1500);
            } catch (error) {
                showMessage(message, error.message, false);
                button.disabled = false;
            }
        });
    }

    // ------------------------------------------------------------------ student dashboard
    async function studentPage() {
        await startPortal();

        async function load() {
            const results = await Promise.all([api("/courses"), api("/assignments"), api("/events")]);
            const courses = results[0].courses;
            const assignments = results[1].assignments;
            const events = results[2].events;
            const pending = assignments.filter(function (a) { return a.status === "pending"; });
            const upcoming = events.filter(function (e) { return new Date(e.eventDate) >= new Date(); });

            const courseList = $("enrolledCoursesList");
            clear(courseList);
            if (courses.length === 0) { courseList.append(emptyState("You are not enrolled in any course yet.")); }
            courses.forEach(function (c) { courseList.append(listItem(c.name, c.description || "", "Active")); });

            const pendingList = $("pendingAssignmentsList");
            clear(pendingList);
            if (pending.length === 0) { pendingList.append(emptyState("No pending assignments. Great job!")); }
            pending.forEach(function (a) { pendingList.append(listItem(a.title, a.courseName + " \u2022 " + dueText(a.deadline), "Pending", "pending")); });

            setText("courseCount", courses.length);
            setText("pendingCount", pending.length);
            setText("eventCount", upcoming.length);
        }

        refreshPage = function () { load().catch(function () { }); };
        await load();

        // Start the notification list with the latest announcements; live ones are added on top later.
        const news = await api("/announcements");
        store.dispatch({
            type: "NOTIFICATIONS_SET",
            items: news.announcements.slice(0, 5).map(function (n) { return { type: "announcement", title: n.title, message: n.message, live: false }; })
        });
    }

    // ------------------------------------------------------------------ courses & assignments
    async function coursesPage() {
        const user = await startPortal();
        const isStudent = user.role === "student";

        if (user.role === "teacher") { setText("coursesSubtitle", "Your courses and the assignments you published."); }
        if (user.role === "admin") {
            setText("pageTitle", "Courses Overview");
            setText("coursesSubtitle", "Every course and assignment in the system.");
        }
        if (!isStudent) { $("submitPanel").hidden = true; $("availablePanel").hidden = true; }

        async function loadCourses() {
            const data = await api("/courses");
            const grid = $("courseGrid");
            clear(grid);
            if (data.courses.length === 0) { grid.append(h("p", { class: "empty-state", text: "No courses to show." })); }
            data.courses.forEach(function (c) {
                const tag = isStudent ? pluralize(c.assignmentCount, "Assignment") : pluralize(c.studentCount, "student");
                grid.append(h("article", { class: "course-card" },
                    h("h3", { text: c.name }),
                    h("p", { text: c.description || "" }),
                    h("p", { text: "Instructor: " + c.teacherName }),
                    h("span", { class: "status-tag", text: tag })));
            });
        }

        async function loadAssignments() {
            const data = await api("/assignments");
            const list = $("assignmentsList");
            clear(list);
            if (data.assignments.length === 0) { list.append(emptyState("No assignments yet.")); }
            data.assignments.forEach(function (a) {
                const sub = a.courseName + " \u2022 " + dueText(a.deadline);
                if (isStudent) {
                    list.append(listItem(a.title, sub, STATUS_LABEL[a.status], STATUS_CLASS[a.status]));
                } else {
                    list.append(listItem(a.title, sub, a.submissionCount + "/" + a.studentCount + " submitted", a.submissionCount > 0 ? "" : "pending"));
                }
            });
            if (isStudent) {
                const select = $("assignmentSelect");
                clear(select);
                select.append(h("option", { value: "", text: "Choose an assignment" }));
                data.assignments.forEach(function (a) {
                    select.append(h("option", { value: a.id, text: a.title + " (" + STATUS_LABEL[a.status] + ")" }));
                });
            }
        }

        async function loadAvailable() {
            const data = await api("/courses?scope=available");
            const list = $("availableList");
            clear(list);
            if (data.courses.length === 0) { list.append(emptyState("You are enrolled in every available course.")); }
            data.courses.forEach(function (c) {
                const button = h("button", { type: "button", class: "small-btn", text: "Enroll", "aria-label": "Enroll in " + c.name });
                button.addEventListener("click", async function () {
                    button.disabled = true;
                    try {
                        await api("/enroll", { method: "POST", data: { courseId: c.id } });
                        await Promise.all([loadCourses(), loadAssignments(), loadAvailable()]);
                    } catch (error) {
                        showMessage($("enrollMessage"), error.message, false);
                        button.disabled = false;
                    }
                });
                list.append(listItem(c.name, "Instructor: " + c.teacherName, null, null, button));
            });
        }

        await Promise.all([loadCourses(), loadAssignments()]);
        refreshPage = function () { loadAssignments().catch(function () { }); };

        if (isStudent) {
            loadAvailable().catch(function () { });
            const form = $("assignmentForm");
            const message = $("submissionMessage");
            form.addEventListener("submit", async function (event) {
                event.preventDefault();
                const data = new FormData(form);
                if (!data.get("assignmentId") || !String(data.get("notes")).trim()) {
                    return showMessage(message, "Please choose an assignment and enter submission notes.", false);
                }
                const file = data.get("file");
                if (file && file.size > 5 * 1024 * 1024) {
                    return showMessage(message, "File is too large (max 5 MB).", false);
                }
                const button = form.querySelector("button[type='submit']");
                button.disabled = true;
                try {
                    const result = await api("/submissions", { method: "POST", data: data });
                    showMessage(message, result.message, true);
                    form.reset();
                    await loadAssignments();
                } catch (error) {
                    showMessage(message, error.message, false);
                } finally {
                    button.disabled = false;
                }
            });
        }
    }

    // ------------------------------------------------------------------ events & announcements
    async function eventsPage() {
        const user = await startPortal();
        let filter = "all";

        async function loadAnnouncements() {
            const data = await api("/announcements" + (filter === "all" ? "" : "?category=" + filter));
            const list = $("eventsAnnouncementsList");
            clear(list);
            if (data.announcements.length === 0) { list.append(emptyState("No announcements.")); }
            data.announcements.forEach(function (n) {
                const item = listItem(n.title, n.message, n.category === "academic" ? "Academic" : "Campus", n.category === "academic" ? "info" : "");
                item.dataset.category = n.category;
                list.append(item);
            });
        }

        async function loadEvents() {
            const data = await api("/events");
            const grid = $("eventGrid");
            clear(grid);
            if (data.events.length === 0) { grid.append(h("p", { class: "empty-state", text: "No events scheduled." })); }
            data.events.forEach(function (e) {
                const registered = Number(e.registered) > 0;
                const button = h("button", {
                    type: "button",
                    class: "small-btn event-register-btn" + (registered ? " registered" : ""),
                    text: registered ? "Registered" : "Register",
                    disabled: registered,
                    "aria-label": (registered ? "Registered for " : "Register for ") + e.title
                });
                button.addEventListener("click", async function () {
                    button.disabled = true;
                    try {
                        const result = await api("/events/register", { method: "POST", data: { eventId: e.id } });
                        $("eventRegisterStatus").textContent = result.message;
                        await loadEvents();
                    } catch (error) {
                        $("eventRegisterStatus").textContent = error.message;
                        button.disabled = false;
                    }
                });
                grid.append(h("article", { class: "event-card" },
                    h("div", {},
                        h("span", { class: "event-date", text: fmtDateTime(e.eventDate) }),
                        h("h3", { text: e.title }),
                        h("p", { text: e.description || "" }),
                        h("p", { text: pluralize(Number(e.registrations), "person") + " registered" })),
                    button));
            });
        }

        document.querySelectorAll(".filter-btn").forEach(function (btn) {
            btn.addEventListener("click", function () {
                filter = btn.dataset.filter;
                document.querySelectorAll(".filter-btn").forEach(function (b) {
                    b.classList.toggle("active", b === btn);
                    b.setAttribute("aria-pressed", b === btn ? "true" : "false");
                });
                loadAnnouncements().catch(function () { });
            });
        });

        refreshPage = function () { loadAnnouncements().catch(function () { }); loadEvents().catch(function () { }); };
        await Promise.all([loadAnnouncements(), loadEvents()]);
        return user;
    }

    // ------------------------------------------------------------------ teacher dashboard
    async function teacherPage() {
        await startPortal();

        async function load() {
            const results = await Promise.all([api("/courses"), api("/assignments"), api("/submissions"), api("/announcements")]);
            const courses = results[0].courses;
            const assignments = results[1].assignments;
            const submissions = results[2].submissions;
            const announcements = results[3].announcements.filter(function (n) { return Number(n.mine) === 1; });

            setText("teacherCourseCount", courses.length);
            setText("teacherAssignmentCount", assignments.length);
            setText("teacherReviewCount", submissions.filter(function (s) { return s.status === "submitted"; }).length);
            setText("teacherNoticeCount", announcements.length);

            const select = $("teacherCourse");
            const chosen = select.value;
            clear(select);
            select.append(h("option", { value: "", text: "Select course" }));
            courses.forEach(function (c) { select.append(h("option", { value: c.id, text: c.name })); });
            select.value = chosen;

            const aList = $("teacherAssignmentsList");
            clear(aList);
            if (assignments.length === 0) { aList.append(emptyState("No assignments published yet.")); }
            assignments.forEach(function (a) {
                aList.append(listItem(a.title, a.courseName + " \u2022 " + dueText(a.deadline),
                    a.submissionCount + " Submitted", a.submissionCount > 0 ? "" : "pending"));
            });

            const sList = $("teacherSubmissionsList");
            clear(sList);
            if (submissions.length === 0) { sList.append(emptyState("No submissions yet.")); }
            submissions.forEach(function (s) {
                const actions = [];
                if (s.fileName) {
                    actions.push(h("a", { class: "small-btn", href: ctx + "/api/submissions/file?id=" + s.id, text: "Download", "aria-label": "Download file of " + s.studentName }));
                }
                if (s.status === "submitted") {
                    const grade = h("button", { type: "button", class: "small-btn", text: "Mark graded", "aria-label": "Mark " + s.studentName + " submission as graded" });
                    grade.addEventListener("click", async function () {
                        grade.disabled = true;
                        try {
                            await api("/submissions/grade", { method: "POST", data: { id: s.id } });
                            await load();
                        } catch (error) {
                            showMessage($("submissionsMsg"), error.message, false);
                            grade.disabled = false;
                        }
                    });
                    actions.push(grade);
                }
                const notes = s.notes.length > 80 ? s.notes.slice(0, 80) + "\u2026" : s.notes;
                sList.append(listItem(s.studentName + " \u2013 " + s.assignmentTitle,
                    s.courseName + " \u2022 " + fmtDate(s.submittedAt) + " \u2022 " + notes + (s.fileName ? " \u2022 " + s.fileName : ""),
                    STATUS_LABEL[s.status], STATUS_CLASS[s.status], h("span", { class: "btn-row" }, actions)));
            });

            const nList = $("teacherAnnouncementsList");
            clear(nList);
            if (announcements.length === 0) { nList.append(emptyState("You have not posted announcements yet.")); }
            announcements.forEach(function (n) { nList.append(listItem(n.title, n.message, "Published", "info")); });
        }

        refreshPage = function (msg) { if (msg.type === "submission") { load().catch(function () { }); } };
        await load();

        const assignmentForm = $("createAssignmentForm");
        assignmentForm.addEventListener("submit", async function (event) {
            event.preventDefault();
            const msg = $("teacherAssignmentMsg");
            const title = $("assignmentTitle").value.trim();
            const data = {
                courseId: $("teacherCourse").value,
                title: title,
                description: $("assignmentDescription").value.trim(),
                deadline: $("assignmentDeadline").value
            };
            if (!data.courseId || !title || !data.deadline) { return showMessage(msg, "Course, title and deadline are required.", false); }
            try {
                await api("/assignments", { method: "POST", data: data });
                showMessage(msg, 'Published "' + title + '".', true);
                assignmentForm.reset();
                await load();
            } catch (error) { showMessage(msg, error.message, false); }
        });

        const noticeForm = $("announcementForm");
        noticeForm.addEventListener("submit", async function (event) {
            event.preventDefault();
            const msg = $("announcementMsg");
            const text = $("announcementText").value.trim();
            if (!text) { return showMessage(msg, "Write a message first.", false); }
            try {
                await api("/announcements", { method: "POST", data: { message: text } });
                showMessage(msg, "Announcement posted and sent live to everyone online.", true);
                noticeForm.reset();
                await load();
            } catch (error) { showMessage(msg, error.message, false); }
        });
    }

    // ------------------------------------------------------------------ admin dashboard
    async function adminPage() {
        const me = await startPortal();

        async function load() {
            const results = await Promise.all([api("/admin/stats"), api("/admin/users"), api("/admin/teachers"), api("/courses"), api("/events")]);
            const stats = results[0];
            setText("adminUserCount", stats.users);
            setText("adminCourseCount", stats.courses);
            setText("adminEventCount", stats.events);
            setText("adminStatus", stats.status);
            setText("adminStatusNote", stats.liveConnections + " live connection(s)");

            const uList = $("adminUsersList");
            clear(uList);
            results[1].users.forEach(function (u) {
                let remove = null;
                if (u.id !== me.id) {
                    remove = h("button", { type: "button", class: "small-btn danger", text: "Delete", "aria-label": "Delete user " + u.name });
                    remove.addEventListener("click", async function () {
                        if (!window.confirm("Delete " + u.name + "? Their courses, enrollments and submissions are deleted too.")) { return; }
                        try {
                            await api("/admin/users/delete", { method: "POST", data: { userId: u.id } });
                            await load();
                        } catch (error) { showMessage($("adminUsersMsg"), error.message, false); }
                    });
                }
                uList.append(listItem(u.name, u.email + " \u2022 " + u.role.charAt(0).toUpperCase() + u.role.slice(1),
                    u.role === "admin" ? "Admin" : (u.role === "teacher" ? "Faculty" : "Active"), u.role === "student" ? "" : "info", remove));
            });

            const select = $("newCourseInstructor");
            const chosen = select.value;
            clear(select);
            select.append(h("option", { value: "", text: "Select instructor" }));
            results[2].teachers.forEach(function (t) { select.append(h("option", { value: t.id, text: t.name })); });
            select.value = chosen;

            const cList = $("adminCoursesList");
            clear(cList);
            results[3].courses.forEach(function (c) { cList.append(listItem(c.name, "Instructor: " + c.teacherName, "Active")); });

            const eList = $("adminEventsList");
            clear(eList);
            if (results[4].events.length === 0) { eList.append(emptyState("No events yet.")); }
            results[4].events.forEach(function (e) {
                eList.append(listItem(e.title, fmtDateTime(e.eventDate) + " \u2022 " + pluralize(Number(e.registrations), "registration"),
                    e.category === "academic" ? "Academic" : "Campus", e.category === "academic" ? "info" : ""));
            });
        }

        refreshPage = function () { load().catch(function () { }); };
        await load();

        function bindForm(formId, msgId, buildData, path, okText) {
            const form = $(formId);
            form.addEventListener("submit", async function (event) {
                event.preventDefault();
                const msg = $(msgId);
                try {
                    await api(path, { method: "POST", data: buildData() });
                    showMessage(msg, okText, true);
                    form.reset();
                    await load();
                } catch (error) { showMessage(msg, error.message, false); }
            });
        }

        bindForm("addCourseForm", "adminCourseMsg", function () {
            return { name: $("newCourseName").value.trim(), description: $("newCourseDescription").value.trim(), teacherId: $("newCourseInstructor").value };
        }, "/courses", "Course added.");

        bindForm("addEventForm", "adminEventMsg", function () {
            return { title: $("eventTitle").value.trim(), category: $("eventCategory").value, eventDate: $("eventDate").value, description: $("eventDescription").value.trim() };
        }, "/events", "Event created and announced live.");

        bindForm("adminAnnouncementForm", "adminAnnouncementMsg", function () {
            return { title: $("adminAnnouncementTitle").value.trim(), message: $("adminAnnouncementText").value.trim(), category: $("adminAnnouncementCategory").value };
        }, "/announcements", "Announcement posted and sent live to everyone online.");
    }

    // ------------------------------------------------------------------ start the right page
    const pages = {
        login: loginPage,
        register: registerPage,
        student: studentPage,
        courses: coursesPage,
        events: eventsPage,
        teacher: teacherPage,
        admin: adminPage
    };
    if (pages[page]) {
        Promise.resolve(pages[page]()).catch(function (error) {
            console.error(error);
            showToast(error.message || "Something went wrong.");
        });
    }
})();
