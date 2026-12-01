package gradetrack.server;

import gradetrack.exception.DuplicateEntryException;
import gradetrack.exception.InvalidInputException;
import gradetrack.exception.NotFoundException;
import gradetrack.logic.Validator;
import gradetrack.service.GradeService;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.Map;

import static gradetrack.service.GradeService.map;

/**
 * The web server of GradeTrack, built on the JDK's own HTTP server (nothing to download). It
 *   1. serves the website files (index.html, sw.js, manifest, icons), and
 *   2. answers the JSON calls under /api/ by passing them to GradeService.
 *
 * API (every answer is JSON; errors look like {"error": "message"}):
 *   GET    /api/health
 *   GET    /api/state?q=&sort=added|name|grade
 *   POST   /api/courses                             {name, credits}
 *   DELETE /api/courses/{id}
 *   GET    /api/courses/{id}/items?q=&sort=entry|name|type|score
 *   POST   /api/courses/{id}/items                  {name, type, custom, score, max}
 *   PUT    /api/courses/{id}/items/{itemId}         {score}
 *   DELETE /api/courses/{id}/items/{itemId}
 *   PUT    /api/courses/{id}/weights                {category, weight}
 *   GET    /api/courses/{id}/type-check?type=
 *   GET    /api/target?course={id}&target=85
 *   GET    /api/gpa
 */
public class ApiServer implements HttpHandler {
    private HttpServer server;
    private GradeService service;
    private File webRoot;

    public ApiServer(int port, GradeService service, File webRoot) throws IOException {
        this.service = service;
        this.webRoot = webRoot;
        this.server = HttpServer.create(new InetSocketAddress(port), 0);
        server.createContext("/", this);   // every request comes to handle()
    }

    public void start() { server.start(); }
    public void stop() { server.stop(0); }
    public int getPort() { return server.getAddress().getPort(); }

    /** /api/... goes to the API, everything else is a website file. */
    @Override
    public void handle(HttpExchange ex) throws IOException {
        if (ex.getRequestURI().getPath().startsWith("/api/")) { handleApi(ex); } else { handleStatic(ex); }
    }

    // ------------------------------------------------------------------ the API

    private void handleApi(HttpExchange ex) throws IOException {
        int status = ex.getRequestMethod().equals("POST") ? 201 : 200;
        Object body;
        try {
            body = route(ex);
        } catch (NotFoundException e) {
            status = 404;
            body = map("error", e.getMessage());
        } catch (DuplicateEntryException e) {          // must come before InvalidInputException (its parent)
            status = 409;
            body = map("error", e.getMessage(), "existing", e.getExisting());
        } catch (InvalidInputException e) {
            status = 400;
            body = map("error", e.getMessage());
        } catch (IOException e) {
            status = 500;
            body = map("error", "The data could not be saved: " + e.getMessage());
        } catch (RuntimeException e) {
            status = 500;
            body = map("error", "Something went wrong on the server.");
        }
        ex.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        ex.getResponseHeaders().set("Cache-Control", "no-store");
        send(ex, status, Json.stringify(body).getBytes("UTF-8"));
    }

    /** Finds which API call this is and passes it to the service. */
    private Object route(HttpExchange ex) throws NotFoundException, InvalidInputException, IOException {
        String method = ex.getRequestMethod();
        String path = ex.getRequestURI().getPath().substring("/api/".length());
        String[] p = path.split("/");     // /api/courses/c1/items/a2 -> courses, c1, items, a2
        Map<String, String> q = parseQuery(ex.getRequestURI().getRawQuery());
        boolean get = method.equals("GET"), post = method.equals("POST"), put = method.equals("PUT"), del = method.equals("DELETE");

        if (get && path.equals("health")) { return map("ok", true, "app", "GradeTrack", "backend", "Java " + System.getProperty("java.version")); }
        if (get && path.equals("state")) { return service.state(q.get("q"), q.get("sort")); }
        if (get && path.equals("gpa")) { return service.gpa(); }
        if (get && path.equals("target")) { return service.target(q.get("course"), q.get("target")); }

        if (p[0].equals("courses")) {
            String sub = p.length >= 3 ? p[2] : "";    // items, weights or type-check
            if (p.length == 1 && post) {
                Map<String, Object> b = readBody(ex);
                return service.addCourse(Validator.asText(b.get("name")), b.get("credits"));
            }
            if (p.length == 2 && del) { return service.deleteCourse(p[1]); }
            if (p.length == 3 && sub.equals("items") && get) { return service.items(p[1], q.get("q"), q.get("sort")); }
            if (p.length == 3 && sub.equals("items") && post) {
                Map<String, Object> b = readBody(ex);
                return service.addItem(p[1], Validator.asText(b.get("type")), Boolean.TRUE.equals(b.get("custom")),
                        Validator.asText(b.get("name")), b.get("score"), b.get("max"));
            }
            if (p.length == 4 && sub.equals("items") && put) { return service.setScore(p[1], p[3], readBody(ex).get("score")); }
            if (p.length == 4 && sub.equals("items") && del) { return service.deleteItem(p[1], p[3]); }
            if (p.length == 3 && sub.equals("weights") && put) {
                Map<String, Object> b = readBody(ex);
                return service.setWeight(p[1], Validator.asText(b.get("category")), b.get("weight"));
            }
            if (p.length == 3 && sub.equals("type-check") && get) { return service.typeCheck(p[1], q.get("type")); }
            throw new NotFoundException("Unknown address or method.");
        }
        throw new NotFoundException("Unknown address: /api/" + path);
    }

    /** Reads the body of the request and turns the JSON text into a Map. */
    private static Map<String, Object> readBody(HttpExchange ex) throws IOException, InvalidInputException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        InputStream in = ex.getRequestBody();
        byte[] chunk = new byte[4096];
        int n;
        while ((n = in.read(chunk)) > 0) {
            buffer.write(chunk, 0, n);
            if (buffer.size() > 100000) { throw new InvalidInputException("The request is too large."); }
        }
        return Json.parseObject(buffer.toString("UTF-8"));
    }

    /** Turns "q=calc&sort=grade" into a Map: q -> calc, sort -> grade. */
    private static Map<String, String> parseQuery(String raw) throws IOException {
        Map<String, String> m = new HashMap<>();
        if (raw == null || raw.isEmpty()) { return m; }
        for (String pair : raw.split("&")) {
            String[] kv = pair.split("=", 2);
            m.put(URLDecoder.decode(kv[0], "UTF-8"), URLDecoder.decode(kv.length == 2 ? kv[1] : "", "UTF-8"));
        }
        return m;
    }

    // ------------------------------------------------------------------ the website files

    private void handleStatic(HttpExchange ex) throws IOException {
        String path = ex.getRequestURI().getPath();
        if (path.equals("/")) { path = "/index.html"; }
        File file = new File(webRoot, path.substring(1));
        if (!isWebsiteFile(path) || !file.isFile() || !ex.getRequestMethod().equals("GET")) {
            ex.getResponseHeaders().set("Content-Type", "text/plain; charset=utf-8");
            send(ex, 404, "Not found".getBytes("UTF-8"));
            return;
        }
        ex.getResponseHeaders().set("Content-Type", contentType(path));
        ex.getResponseHeaders().set("Cache-Control", "no-cache");
        send(ex, 200, Files.readAllBytes(file.toPath()));
    }

    /** Only these files may be downloaded. The Java source code and the data file are never served. */
    private static boolean isWebsiteFile(String path) {
        if (path.equals("/index.html") || path.equals("/sw.js") || path.equals("/manifest.webmanifest")) { return true; }
        return path.startsWith("/icons/") && path.substring(7).matches("[A-Za-z0-9_.-]+") && !path.contains("..");
    }

    private static String contentType(String path) {
        if (path.endsWith(".html")) { return "text/html; charset=utf-8"; }
        if (path.endsWith(".js")) { return "text/javascript; charset=utf-8"; }
        if (path.endsWith(".webmanifest")) { return "application/manifest+json; charset=utf-8"; }
        if (path.endsWith(".svg")) { return "image/svg+xml"; }
        return "application/octet-stream";
    }

    /** Sends the status code and the bytes, then closes the answer. */
    private static void send(HttpExchange ex, int status, byte[] bytes) throws IOException {
        ex.sendResponseHeaders(status, bytes.length);
        OutputStream out = ex.getResponseBody();
        out.write(bytes);
        out.close();
    }
}
