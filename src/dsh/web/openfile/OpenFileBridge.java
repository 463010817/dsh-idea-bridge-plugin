package dsh.web.openfile;

import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.fileEditor.OpenFileDescriptor;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.project.ProjectManager;
import com.intellij.openapi.vfs.LocalFileSystem;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.psi.search.FilenameIndex;
import com.intellij.psi.search.GlobalSearchScope;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;

/**
 * Local HTTP bridge that opens a file at a line in this IDE.
 *
 * <p>The panel runs inside JCEF, whose JavaScript cannot call IntelliJ APIs.
 * The dsh-ide-bridge plugin only exposes MCP tools, and its
 * {@code open_file_in_editor} has no line parameter. This plugin is the missing
 * piece: one tiny HTTP endpoint per IDE instance, bound to a private port, that
 * uses {@link OpenFileDescriptor#navigate(boolean)} so the caret lands on the
 * requested line.
 *
 * <p>Ports are probed from {@link #FIRST_PORT}, so several IDE windows can each
 * run one instance; the chosen port and project paths are written to
 * {@code %LOCALAPPDATA%\dsh-ide-bridge\openfile-bridge.json} for discovery.
 */
public final class OpenFileBridge {

    private static final int FIRST_PORT = 64350;
    private static final int LAST_PORT = 64370;
    private static final String STATE_PREFIX = "openfile-bridge-";

    private static HttpServer server;
    private static int port = -1;

    private OpenFileBridge() {
    }

    /** Idempotent: several projects start up per IDE session. */
    public static synchronized void start() {
        if (server != null) {
            return;
        }
        for (int candidate = FIRST_PORT; candidate <= LAST_PORT; candidate++) {
            try {
                HttpServer next = HttpServer.create(new InetSocketAddress("127.0.0.1", candidate), 0);
                next.createContext("/open", OpenFileBridge::handle);
                next.setExecutor(Executors.newCachedThreadPool());
                next.start();
                server = next;
                port = candidate;
                break;
            } catch (IOException busy) {
                // 端口被别的 IDE 实例占用，换下一个
            }
        }
        if (server != null) {
            writeState();
        }
    }

    public static synchronized void stop() {
        if (server != null) {
            server.stop(0);
            server = null;
        }
        port = -1;
        try {
            Files.deleteIfExists(stateFile());
        } catch (IOException ignored) {
            // 退出时删不掉也无妨，下次启动会覆盖
        }
    }

    private static Path stateFile() {
        String base = System.getenv("LOCALAPPDATA");
        if (base == null || base.isEmpty()) {
            base = Paths.get(System.getProperty("user.home"), "AppData", "Local").toString();
        }
        return Paths.get(base, "dsh-ide-bridge", STATE_PREFIX + ProcessHandle.current().pid() + ".json");
    }

    private static void writeState() {
        List<String> projects = new ArrayList<>();
        for (Project project : ProjectManager.getInstance().getOpenProjects()) {
            String path = project.getBasePath();
            if (path != null) {
                projects.add(path.replace('\\', '/'));
            }
        }
        StringBuilder json = new StringBuilder();
        json.append("{\"port\":").append(port).append(",\"pid\":")
            .append(ProcessHandle.current().pid()).append(",\"projects\":[");
        for (int i = 0; i < projects.size(); i++) {
            if (i > 0) {
                json.append(',');
            }
            json.append('"').append(projects.get(i).replace("\\", "\\\\")).append('"');
        }
        json.append("]}");
        try {
            Path file = stateFile();
            Files.createDirectories(file.getParent());
            Files.write(file, json.toString().getBytes(StandardCharsets.UTF_8));
        } catch (IOException ignored) {
            // 写状态失败不应影响服务
        }
    }

    private static void handle(HttpExchange exchange) throws IOException {
        addCors(exchange);
        if ("OPTIONS".equalsIgnoreCase(exchange.getRequestMethod())) {
            exchange.sendResponseHeaders(204, -1);
            exchange.close();
            return;
        }
        String response;
        int status = 200;
        try {
            Map<String, String> query = parseQuery(exchange.getRequestURI().getRawQuery());
            String path = query.getOrDefault("path", "").trim();
            String cwd = query.getOrDefault("cwd", "").trim();
            int line = parseLine(query.get("line"));
            if (path.isEmpty()) {
                status = 400;
                response = "{\"ok\":false,\"error\":\"path required\"}";
            } else {
                String opened = open(path, line, cwd);
                if (opened == null) {
                    status = 404;
                    response = "{\"ok\":false,\"error\":\"not found in any open project\"}";
                } else {
                    response = "{\"ok\":true,\"file\":\"" + escape(opened) + "\",\"line\":" + Math.max(line, 1) + "}";
                }
            }
        } catch (RuntimeException error) {
            status = 500;
            response = "{\"ok\":false,\"error\":\"" + escape(String.valueOf(error.getMessage())) + "\"}";
        }
        byte[] bytes = response.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
        exchange.close();
    }

    private static void addCors(HttpExchange exchange) {
        exchange.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
        exchange.getResponseHeaders().set("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
        exchange.getResponseHeaders().set("Access-Control-Allow-Headers", "content-type");
    }

    /**
     * Finds the file and navigates to the line.
     *
     * @return the absolute path that was opened, or null when nothing matched.
     */
    private static String open(String rawPath, int line, String cwd) {
        Project project = findProject(rawPath, cwd);
        if (project == null) {
            return null;
        }
        String basePath = project.getBasePath();
        if (basePath == null) {
            return null;
        }
        VirtualFile file = resolveFile(rawPath, project, basePath);
        if (file == null) {
            return null;
        }
        ApplicationManager.getApplication().invokeLater(() -> {
            int target = Math.max(line, 1) - 1;
            new OpenFileDescriptor(project, file, target, 0).navigate(true);
        });
        return file.getPath();
    }

    private static Project findProject(String rawPath, String cwd) {
        Project[] projects = ProjectManager.getInstance().getOpenProjects();
        if (projects.length == 0) {
            return null;
        }
        String normalizedCwd = normalize(cwd);
        for (Project project : projects) {
            String base = normalize(project.getBasePath());
            if (!base.isEmpty() && !normalizedCwd.isEmpty() && normalizedCwd.equals(base)) {
                return project;
            }
        }
        for (Project project : projects) {
            String base = normalize(project.getBasePath());
            String target = normalize(rawPath);
            if (!base.isEmpty() && (target.equals(base) || target.startsWith(base + "/"))) {
                return project;
            }
        }
        return projects[0];
    }

    private static VirtualFile resolveFile(String rawPath, Project project, String basePath) {
        String cleaned = rawPath.replace('\\', '/');
        if (cleaned.matches("^[A-Za-z]:/.*") || cleaned.startsWith("//")) {
            return LocalFileSystem.getInstance().findFileByPath(cleaned);
        }
        String absolute = normalize(basePath) + "/" + cleaned;
        VirtualFile direct = LocalFileSystem.getInstance().findFileByPath(absolute);
        if (direct != null) {
            return direct;
        }
        String name = cleaned.substring(cleaned.lastIndexOf('/') + 1);
        if (!name.isEmpty()) {
            Collection<VirtualFile> found = FilenameIndex.getVirtualFilesByName(
                name, GlobalSearchScope.projectScope(project));
            for (VirtualFile candidate : found) {
                if (candidate.getPath().replace('\\', '/').endsWith(cleaned)) {
                    return candidate;
                }
            }
            for (VirtualFile candidate : found) {
                return candidate;
            }
        }
        return null;
    }

    private static String normalize(String value) {
        if (value == null) {
            return "";
        }
        String result = value.replace('\\', '/');
        while (result.endsWith("/")) {
            result = result.substring(0, result.length() - 1);
        }
        return result;
    }

    private static int parseLine(String value) {
        if (value == null || value.isEmpty()) {
            return 1;
        }
        try {
            return Math.max(1, Integer.parseInt(value.trim()));
        } catch (NumberFormatException ignored) {
            return 1;
        }
    }

    private static Map<String, String> parseQuery(String raw) {
        Map<String, String> result = new HashMap<>();
        if (raw == null || raw.isEmpty()) {
            return result;
        }
        for (String pair : raw.split("&")) {
            int split = pair.indexOf('=');
            if (split < 0) {
                continue;
            }
            String key = URLDecoder.decode(pair.substring(0, split), StandardCharsets.UTF_8);
            String value = URLDecoder.decode(pair.substring(split + 1), StandardCharsets.UTF_8);
            result.put(key, value);
        }
        return result;
    }

    private static String escape(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    /** Startup hook: one per project, guarded so only one server is created. */
    public static final class Startup implements com.intellij.openapi.startup.StartupActivity {
        @Override
        public void runActivity(Project project) {
            start();
        }
    }
}
