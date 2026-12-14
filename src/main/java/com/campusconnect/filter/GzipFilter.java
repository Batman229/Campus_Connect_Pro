package com.campusconnect.filter;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletOutputStream;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.WriteListener;
import jakarta.servlet.annotation.WebFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpServletResponseWrapper;
import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.util.zip.GZIPOutputStream;

/**
 * HTTP response compression (GZip) for HTML, CSS, JS and JSON API responses.
 * Only used when the browser sends "Accept-Encoding: gzip". Smaller responses = faster page loads.
 */
@WebFilter(urlPatterns = {"*.html", "*.css", "*.js", "/api/*"})
public class GzipFilter implements Filter {

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest req = (HttpServletRequest) request;
        HttpServletResponse resp = (HttpServletResponse) response;

        String acceptEncoding = req.getHeader("Accept-Encoding");
        boolean canGzip = acceptEncoding != null && acceptEncoding.contains("gzip");
        boolean isDownload = req.getRequestURI().endsWith("/file"); // uploaded files are sent as-is
        if (!canGzip || isDownload || "HEAD".equals(req.getMethod())) {
            chain.doFilter(request, response);
            return;
        }

        GzipResponse wrapper = new GzipResponse(resp);
        try {
            chain.doFilter(request, wrapper);
        } finally {
            wrapper.finish();
        }
    }

    /** Response wrapper that compresses everything written to it (lazily, on the first byte). */
    private static class GzipResponse extends HttpServletResponseWrapper {
        private GzipStream stream;
        private PrintWriter writer;

        GzipResponse(HttpServletResponse response) {
            super(response);
        }

        // The compressed size is unknown, so the original Content-Length must be dropped.
        @Override public void setContentLength(int len) { }
        @Override public void setContentLengthLong(long len) { }
        @Override public void setHeader(String name, String value) {
            if (!"Content-Length".equalsIgnoreCase(name)) {
                super.setHeader(name, value);
            }
        }
        @Override public void addHeader(String name, String value) {
            if (!"Content-Length".equalsIgnoreCase(name)) {
                super.addHeader(name, value);
            }
        }

        @Override
        public ServletOutputStream getOutputStream() throws IOException {
            if (writer != null) {
                throw new IllegalStateException("getWriter() already called");
            }
            if (stream == null) {
                stream = new GzipStream((HttpServletResponse) getResponse());
            }
            return stream;
        }

        @Override
        public PrintWriter getWriter() throws IOException {
            if (writer == null) {
                if (stream != null) {
                    throw new IllegalStateException("getOutputStream() already called");
                }
                stream = new GzipStream((HttpServletResponse) getResponse());
                writer = new PrintWriter(new OutputStreamWriter(stream, getCharacterEncoding()));
            }
            return writer;
        }

        @Override
        public void flushBuffer() throws IOException {
            if (writer != null) {
                writer.flush();
            } else if (stream != null) {
                stream.flush();
            }
        }

        void finish() throws IOException {
            if (writer != null) {
                writer.flush();
            }
            if (stream != null) {
                stream.finish();
            }
        }
    }

    private static class GzipStream extends ServletOutputStream {
        private final HttpServletResponse target;
        private GZIPOutputStream gzip;
        private boolean finished;

        GzipStream(HttpServletResponse target) {
            this.target = target;
        }

        private OutputStream out() throws IOException {
            if (gzip == null) {
                target.setHeader("Content-Encoding", "gzip");
                target.addHeader("Vary", "Accept-Encoding");
                gzip = new GZIPOutputStream(target.getOutputStream());
            }
            return gzip;
        }

        @Override public void write(int b) throws IOException { out().write(b); }
        @Override public void write(byte[] b, int off, int len) throws IOException { out().write(b, off, len); }
        @Override public void flush() throws IOException { if (gzip != null && !finished) { gzip.flush(); } }
        @Override public void close() throws IOException { finish(); }
        @Override public boolean isReady() { return true; }
        @Override public void setWriteListener(WriteListener listener) { }

        void finish() throws IOException {
            if (gzip != null && !finished) {
                finished = true;
                gzip.finish();
                gzip.flush();
            }
        }
    }
}
