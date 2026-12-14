# Architecture and exam-topic mapping

```
 Browser (HTML + CSS + JS)
   |  Fetch API (JSON/form)            |  WebSocket (live notifications)
   v                                   v
 +---------------- Apache Tomcat 10.1 ------------------+
 | Filters:  SecurityHeaders -> Gzip -> Auth             |
 | Servlets: /api/*          WebSocket: /ws/notifications|
 +----------------------+--------------------------------+
                        | JDBC (PreparedStatement)
                        v
                     MySQL 8
```

Request flow: page loads -> JavaScript calls `fetch('/api/...')` -> `AuthFilter` checks the session ->
servlet validates input and runs a PreparedStatement -> JSON response -> JavaScript updates the DOM.
When a teacher publishes an announcement the servlet also calls `NotificationHub.broadcast()`,
which pushes the message to every open WebSocket.

## Where each topic is demonstrated

| Topic | Where |
|-------|-------|
| HTML5 semantic structure, ARIA, skip links | all pages (`<main>`, `aria-live`, `aria-label`, `.skip-link`) |
| Flexbox / Grid / media queries | `css/style.css` (navbar, `.dashboard-layout`, `.card-container`, `.course-grid`) |
| Hick's Law | Few clear choices: 3-4 sidebar links per role, one primary action per form |
| Fitts's Law | Large buttons (`min-height: 36px`, full-width submit buttons) |
| WCAG / keyboard | focus outlines, labels for every input, `aria-pressed` filters, reduced-motion media query |
| Async / await, Fetch API, JSON | `api()` in `js/script.js` |
| DOM manipulation | `h()` helper + render functions (no `innerHTML`) |
| WebSockets | `websocket/NotificationEndpoint`, `NotificationHub`; client `connectSocket()` |
| Redux (state management) | `js/store.js` (createStore / dispatch / reducer / subscribe) used for user + notifications |
| JSP / Servlet request processing | `status.jsp` (server-side page), `servlet/*` - `service()` in `ApiServlet` routes GET/POST, converts errors to JSON |
| Authentication | `LoginServlet`, PBKDF2 hashes (`PasswordUtil`), new session on login |
| Authorization | `AuthFilter` (page + API gate) and `Http.require(req, roles...)` in every servlet |
| Secure cookies | `web.xml` HttpOnly, `META-INF/context.xml` SameSite, `Secure` on HTTPS |
| Input validation | client side (`script.js`) and server side (every servlet); upload type/size checks |
| SQL injection | only PreparedStatements (`util/Db`) |
| XSS | output only through `textContent`; CSP blocks inline/foreign scripts |
| CSP / security headers | `filter/SecurityHeadersFilter` |
| SOP | no CORS headers are sent, so other origins cannot read API responses; WebSocket checks `Origin` |
| GZip compression | `filter/GzipFilter` (Brotli needs a reverse proxy such as nginx) |
| Minification | see below |

## Scaling and deployment (explained, not deployed)

* **Vertical scaling** - give the one server more CPU/RAM (bigger VM, `-Xmx` for Tomcat, more MySQL buffer pool). Simple, but has a ceiling and a single point of failure.
* **Horizontal scaling** - run several identical Tomcat instances behind a load balancer. The app is almost stateless: the only server state is the HttpSession and the WebSocket connections, so use *sticky sessions* (nginx `ip_hash`) or store sessions in Redis/DB. Uploaded files must move to shared storage (volume/NFS/S3) and a notification fan-out (Redis pub/sub) is needed so WebSocket broadcasts reach clients on other instances.
* **Load balancing** example (nginx):
  ```nginx
  upstream campus { ip_hash; server app1:8080; server app2:8080; }
  server {
    listen 80;
    gzip on; gzip_types text/css application/javascript application/json;
    location /ws/ { proxy_pass http://campus; proxy_http_version 1.1;
                    proxy_set_header Upgrade $http_upgrade; proxy_set_header Connection "upgrade"; }
    location /    { proxy_pass http://campus; proxy_set_header Host $host; }
  }
  ```
* **CDN** - `css/`, `js/` and `assets/` are static and cacheable; serve them from a CDN (CloudFront/Cloudflare) with a long `Cache-Control` and versioned file names. Dynamic `/api/*` responses stay `no-store`.
* **VMs vs containers** - a VM carries a full guest OS (heavy, slow boot, strong isolation); a container shares the host kernel (small, starts in seconds, identical everywhere). This project ships a `Dockerfile` + `docker-compose.yml` (Tomcat container + MySQL container).

## Minification (optional build step)
```
npx terser src/main/webapp/js/script.js -c -m -o script.min.js
npx csso-cli src/main/webapp/css/style.css -o style.min.css
```
Reference the `.min` files in the HTML for production; keep the readable files for development.
