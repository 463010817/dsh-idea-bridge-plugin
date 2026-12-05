package dsh.web.plugin;

import com.intellij.openapi.Disposable;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.diagnostic.Logger;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.project.ProjectManager;
import com.intellij.openapi.util.Disposer;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpClient.Redirect;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

public final class McpRelayServer implements Disposable {
   private static final Logger LOG = Logger.getInstance(McpRelayServer.class);
   static final int LISTEN_PORT = 64343;
   private static final String UPSTREAM = "http://127.0.0.1:64342/stream";
   private static final String PROJECT_HEADER = "IJ_MCP_SERVER_PROJECT_PATH";
   private static final String PATH = "/mcp";
   private static final AtomicBoolean STARTED = new AtomicBoolean();
   private final HttpClient client;
   private HttpServer server;
   private ExecutorService executor;

   public McpRelayServer() {
      this.client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5L)).followRedirects(Redirect.NEVER).build();
   }

   public static void ensureStarted() {
      if (STARTED.compareAndSet(false, true)) {
         McpRelayServer var0 = new McpRelayServer();
         if (var0.start()) {
            Disposer.register(ApplicationManager.getApplication(), var0);
         } else {
            STARTED.set(false);
         }

      }
   }

   private boolean start() {
      try {
         this.server = HttpServer.create(new InetSocketAddress("127.0.0.1", 64343), 0);
         this.executor = Executors.newCachedThreadPool((var0) -> {
            Thread var1 = new Thread(var0, "dsh-mcp-relay");
            var1.setDaemon(true);
            return var1;
         });
         this.server.setExecutor(this.executor);
         this.server.createContext("/mcp", this::handle);
         this.server.start();
         LOG.info("DSH MCP relay listening on http://127.0.0.1:64343/mcp");
         return true;
      } catch (IOException var2) {
         LOG.warn("cannot start DSH MCP relay on port 64343", var2);
         return false;
      }
   }

   private void handle(HttpExchange var1) throws IOException {
      try {
         this.forward(var1);
      } catch (Throwable var9) {
         Throwable var2 = var9;
         LOG.warn("DSH MCP relay failed to forward a request", var9);

         try {
            sendError(var1, 502, "relay failure: " + var2.getMessage());
         } catch (IOException var8) {
         }
      } finally {
         var1.close();
      }

   }

   private void forward(HttpExchange var1) throws IOException {
      byte[] var2 = var1.getRequestBody().readAllBytes();
      String var3 = var1.getRequestMethod();
      HttpRequest.Builder var4 = HttpRequest.newBuilder(URI.create("http://127.0.0.1:64342/stream")).timeout(Duration.ofMinutes(5L)).method(var3, var2.length == 0 ? BodyPublishers.noBody() : BodyPublishers.ofByteArray(var2));
      copyRequestHeaders(var1, var4);
      var4.header("IJ_MCP_SERVER_PROJECT_PATH", currentProjectPath());

      HttpResponse var5;
      try {
         var5 = this.client.send(var4.build(), BodyHandlers.ofInputStream());
      } catch (InterruptedException var14) {
         Thread.currentThread().interrupt();
         return;
      } catch (IOException var15) {
         sendError(var1, 502, "IDE MCP endpoint unreachable: " + var15.getMessage());
         return;
      }

      var5.headers().map().forEach((var1x, var2x) -> {
         if (!isHopByHop(var1x) && !var1x.equalsIgnoreCase("content-length")) {
            for(String var4x : var2x) {
               var1.getResponseHeaders().add(var1x, var4x);
            }

         }
      });
      int var6 = var5.statusCode();
      boolean var7 = var6 == 204 || var6 == 304 || var6 < 200;
      var1.sendResponseHeaders(var6, var7 ? -1L : 0L);
      if (!var7) {
         InputStream var8 = (InputStream)var5.body();

         try {
            OutputStream var9 = var1.getResponseBody();

            try {
               var8.transferTo(var9);
            } catch (Throwable var16) {
               if (var9 != null) {
                  try {
                     var9.close();
                  } catch (Throwable var13) {
                     var16.addSuppressed(var13);
                  }
               }

               throw var16;
            }

            if (var9 != null) {
               var9.close();
            }
         } catch (Throwable var17) {
            if (var8 != null) {
               try {
                  var8.close();
               } catch (Throwable var12) {
                  var17.addSuppressed(var12);
               }
            }

            throw var17;
         }

         if (var8 != null) {
            var8.close();
         }

      }
   }

   private static void copyRequestHeaders(HttpExchange var0, HttpRequest.Builder var1) {
      for(Map.Entry var3 : var0.getRequestHeaders().entrySet()) {
         String var4 = (String)var3.getKey();
         if (var4 != null && !isHopByHop(var4) && !var4.equalsIgnoreCase("content-length")) {
            for(String var6 : (List<String>)var3.getValue()) {
               var1.header(var4, var6);
            }
         }
      }

   }

   private static boolean isHopByHop(String var0) {
      return var0.equalsIgnoreCase("host") || var0.equalsIgnoreCase("connection") || var0.equalsIgnoreCase("transfer-encoding") || var0.equalsIgnoreCase("upgrade") || var0.equalsIgnoreCase("keep-alive") || var0.equalsIgnoreCase("proxy-authenticate") || var0.equalsIgnoreCase("proxy-authorization") || var0.equalsIgnoreCase("te") || var0.equalsIgnoreCase("trailer");
   }

   private static String currentProjectPath() {
      for(Project var3 : ProjectManager.getInstance().getOpenProjects()) {
         String var4 = var3.getBasePath();
         if (var4 != null && !var4.isBlank()) {
            return var4.replace('\\', '/');
         }
      }

      return "";
   }

   private static void sendError(HttpExchange var0, int var1, String var2) throws IOException {
      String var10000 = var2.replace("\\", "\\\\");
      String var3 = "{\"error\":\"" + var10000.replace("\"", "\\\"") + "\"}";
      byte[] var4 = var3.getBytes(StandardCharsets.UTF_8);
      var0.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
      var0.sendResponseHeaders(var1, (long)var4.length);
      OutputStream var5 = var0.getResponseBody();

      try {
         var5.write(var4);
      } catch (Throwable var9) {
         if (var5 != null) {
            try {
               var5.close();
            } catch (Throwable var8) {
               var9.addSuppressed(var8);
            }
         }

         throw var9;
      }

      if (var5 != null) {
         var5.close();
      }

   }

   public void dispose() {
      if (this.server != null) {
         this.server.stop(0);
         this.server = null;
      }

      if (this.executor != null) {
         this.executor.shutdownNow();
         this.executor = null;
      }

      LOG.info("DSH MCP relay stopped");
   }
}
