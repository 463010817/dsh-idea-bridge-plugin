package dsh.web.plugin;

import com.intellij.openapi.diagnostic.Logger;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.startup.StartupActivity;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public final class ProjectBridge {
   private static final Logger LOG = Logger.getInstance(ProjectBridge.class);
   private static final String DIRECTORY = "dsh-ide-bridge";
   private static final String FILE_NAME = "ide-project.json";
   static final String DEFAULT_MCP_PORT = "64342";

   private ProjectBridge() {
   }

   public static Path file() {
      String var0 = System.getenv("LOCALAPPDATA");
      Path var1 = var0 != null && !var0.isBlank() ? Paths.get(var0) : Paths.get(System.getProperty("user.home"), "AppData", "Local");
      return var1.resolve("dsh-ide-bridge").resolve("ide-project.json");
   }

   public static void publish(@Nullable Project var0) {
      if (var0 != null) {
         String var1 = var0.getBasePath();
         if (var1 != null && !var1.isBlank()) {
            String var2 = var1.replace('\\', '/');
            StringBuilder var3 = new StringBuilder(160);
            var3.append("{\n");
            var3.append("  \"projectPath\": \"").append(escape(var2)).append("\",\n");
            var3.append("  \"port\": \"").append(port()).append("\",\n");
            var3.append("  \"updatedAt\": ").append(System.currentTimeMillis()).append('\n');
            var3.append("}\n");
            Path var4 = file();

            try {
               Files.createDirectories(var4.getParent());
               Path var5 = var4.resolveSibling("ide-project.json.tmp");
               Files.writeString(var5, var3.toString(), StandardCharsets.UTF_8);
               Files.move(var5, var4, StandardCopyOption.REPLACE_EXISTING);
               LOG.info("published IDE project bridge: " + var2);
            } catch (IOException var6) {
               LOG.warn("cannot publish IDE project bridge to " + String.valueOf(var4), var6);
            }

         }
      }
   }

   public static void clear() {
      try {
         Files.deleteIfExists(file());
      } catch (IOException var1) {
         LOG.debug("cannot remove IDE project bridge", var1);
      }

   }

   private static String port() {
      String var0 = System.getProperty("dsh.bridge.idePort");
      if (var0 != null && !var0.isBlank()) {
         return var0.trim();
      } else {
         String var1 = System.getenv("IJ_MCP_SERVER_PORT");
         return var1 != null && !var1.isBlank() ? var1.trim() : "64342";
      }
   }

   private static String escape(String var0) {
      StringBuilder var1 = new StringBuilder(var0.length() + 8);

      for(int var2 = 0; var2 < var0.length(); ++var2) {
         char var3 = var0.charAt(var2);
         switch (var3) {
            case '\t':
               var1.append("\\t");
               break;
            case '\n':
               var1.append("\\n");
               break;
            case '\r':
               var1.append("\\r");
               break;
            case '"':
               var1.append("\\\"");
               break;
            case '\\':
               var1.append("\\\\");
               break;
            default:
               var1.append(var3);
         }
      }

      return var1.toString();
   }

   public static final class Startup implements StartupActivity {
      public void runActivity(@NotNull Project var1) {
         ProjectBridge.publish(var1);
         McpRelayServer.ensureStarted();
      }
   }
}
