<%@ page contentType="text/html;charset=UTF-8" language="java"
         import="java.sql.Connection,com.campusconnect.util.DBConnection,com.campusconnect.websocket.NotificationHub" %>
<%--
  JSP = server-side page: Tomcat runs the Java code below on every request and sends plain HTML to the browser.
  This page shows live system information (database connection, WebSocket clients, server time).
--%>
<%
    String dbStatus;
    try (Connection con = DBConnection.getConnection()) {
        dbStatus = "Connected (MySQL " + con.getMetaData().getDatabaseProductVersion() + ")";
    } catch (Exception e) {
        dbStatus = "Unavailable";
    }
    request.setAttribute("dbStatus", dbStatus);
    request.setAttribute("serverTime", new java.util.Date());
    request.setAttribute("liveClients", NotificationHub.connectedCount());
%>
<!DOCTYPE html>
<html lang="en">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>System Status | CampusConnect Pro</title>
    <link rel="stylesheet" href="css/style.css">
</head>
<body class="login-page">
    <main class="login-container">
        <div class="login-header">
            <h1>CampusConnect</h1>
            <p>System Status</p>
            <span>Rendered on the server by JSP</span>
        </div>
        <ul class="data-list">
            <li class="list-item"><div><strong>Web application</strong></div><span class="status-tag">Running</span></li>
            <li class="list-item"><div><strong>Database</strong><p>${dbStatus}</p></div>
                <span class="status-tag">${dbStatus == 'Unavailable' ? 'Down' : 'OK'}</span></li>
            <li class="list-item"><div><strong>Live WebSocket clients</strong></div><span class="status-tag info">${liveClients}</span></li>
            <li class="list-item"><div><strong>Server time</strong><p>${serverTime}</p></div></li>
        </ul>
        <div class="login-footer"><a href="index.html">Back to Home</a></div>
    </main>
</body>
</html>
