package dsh.web.plugin;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class BridgeConfig {
   public static final String PATH_PROPERTY = "dsh.bridge.path";
   private static final int PROBE_TIMEOUT_MS = 2500;
   private static final Pattern STRING_FIELD = Pattern.compile("\"([A-Za-z][A-Za-z0-9]*)\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"");
   private static final Pattern NUMBER_FIELD = Pattern.compile("\"([A-Za-z][A-Za-z0-9]*)\"\\s*:\\s*(-?\\d+)");

   private BridgeConfig() {
   }

   public static Path file() {
      String var0 = System.getProperty("dsh.bridge.path");
      if (var0 != null && !var0.isBlank()) {
         return Paths.get(var0);
      } else {
         String var1 = System.getenv("LOCALAPPDATA");
         Path var2 = var1 != null && !var1.isBlank() ? Paths.get(var1) : Paths.get(System.getProperty("user.home"), "AppData", "Local");
         return var2.resolve("dsh-ide-bridge").resolve("bridge.json");
      }
   }

   public static Result probe() {
      Path var0 = file();
      if (!Files.isRegularFile(var0, new LinkOption[0])) {
         return new Result(BridgeConfig.Health.MISSING, (Snapshot)null, "未找到 " + String.valueOf(var0));
      } else {
         long var1;
         long var3;
         String var5;
         try {
            var1 = Files.size(var0);
            var3 = Files.getLastModifiedTime(var0).toMillis();
            var5 = Files.readString(var0, StandardCharsets.UTF_8);
         } catch (IOException var12) {
            Health var10002 = BridgeConfig.Health.MALFORMED;
            String var10004 = String.valueOf(var0);
            return new Result(var10002, (Snapshot)null, "无法读取 " + var10004 + "：" + var12.getMessage());
         }

         String var6 = stringField(var5, "url");
         Long var7 = numberField(var5, "pid");
         Long var8 = numberField(var5, "updatedAt");
         String var9 = stringField(var5, "version");
         if (var6 != null && !var6.isBlank() && var7 != null) {
            Snapshot var10 = new Snapshot(var6, var7, var8 == null ? 0L : var8, var9 == null ? "" : var9, var1, var3);
            if (!isProcessAlive(var7)) {
               return new Result(BridgeConfig.Health.DEAD_PID, var10, "记录的进程 " + var7 + " 已不存在，桌面版可能崩溃退出了。");
            } else {
               Health var11 = httpProbe(var6);
               return var11 != BridgeConfig.Health.OK ? new Result(var11, var10, messageFor(var11)) : new Result(BridgeConfig.Health.OK, var10, "已连接。");
            }
         } else {
            return new Result(BridgeConfig.Health.MALFORMED, (Snapshot)null, "桥接文件缺少 url 或 pid 字段。");
         }
      }
   }

   private static boolean isProcessAlive(long var0) {
      return (Boolean)ProcessHandle.of(var0).map(ProcessHandle::isAlive).orElse(false);
   }

   public static Health probeManual(String var0) {
      return var0 != null && !var0.isBlank() ? httpProbe(var0) : BridgeConfig.Health.MISSING;
   }

   private static Health httpProbe(String var0) {
      HttpURLConnection var1 = null;

      Health var9;
      try {
         var1 = (HttpURLConnection)URI.create(var0).toURL().openConnection();
         var1.setInstanceFollowRedirects(false);
         var1.setConnectTimeout(2500);
         var1.setReadTimeout(2500);
         var1.setRequestMethod("GET");
         var1.setRequestProperty("Accept", "text/html");
         int var2 = var1.getResponseCode();
         if (var2 < 200 || var2 >= 400) {
            if (var2 != 401 && var2 != 403) {
               var9 = BridgeConfig.Health.UNREACHABLE;
               return var9;
            }

            var9 = BridgeConfig.Health.UNAUTHORIZED;
            return var9;
         }

         var9 = BridgeConfig.Health.OK;
      } catch (IOException | IllegalArgumentException var7) {
         var9 = BridgeConfig.Health.UNREACHABLE;
         return var9;
      } finally {
         if (var1 != null) {
            var1.disconnect();
         }

      }

      return var9;
   }

   private static String messageFor(Health var0) {
      switch (var0.ordinal()) {
         case 1 -> {
            return "桌面版未运行。";
         }
         case 2 -> {
            return "桥接文件内容无法识别。";
         }
         case 3 -> {
            return "桌面版进程已退出。";
         }
         case 4 -> {
            return "桌面版已重启，访问令牌已更换，需要重新连接。";
         }
         case 5 -> {
            return "连不上桌面版的服务端口，可能还在启动中。";
         }
         default -> {
            return "";
         }
      }
   }

   private static String stringField(String var0, String var1) {
      Matcher var2 = STRING_FIELD.matcher(var0);

      while(var2.find()) {
         if (var1.equals(var2.group(1))) {
            return unescape(var2.group(2));
         }
      }

      return null;
   }

   private static Long numberField(String var0, String var1) {
      Matcher var2 = NUMBER_FIELD.matcher(var0);

      while(var2.find()) {
         if (var1.equals(var2.group(1))) {
            try {
               return Long.parseLong(var2.group(2));
            } catch (NumberFormatException var4) {
               return null;
            }
         }
      }

      return null;
   }

   private static String unescape(String var0) {
      StringBuilder var1 = new StringBuilder(var0.length());

      for(int var2 = 0; var2 < var0.length(); ++var2) {
         char var3 = var0.charAt(var2);
         if (var3 == '\\' && var2 + 1 < var0.length()) {
            ++var2;
            char var4 = var0.charAt(var2);
            switch (var4) {
               case 'b':
                  var1.append('\b');
                  break;
               case 'c':
               case 'd':
               case 'e':
               case 'g':
               case 'h':
               case 'i':
               case 'j':
               case 'k':
               case 'l':
               case 'm':
               case 'o':
               case 'p':
               case 'q':
               case 's':
               default:
                  var1.append(var4);
                  break;
               case 'f':
                  var1.append('\f');
                  break;
               case 'n':
                  var1.append('\n');
                  break;
               case 'r':
                  var1.append('\r');
                  break;
               case 't':
                  var1.append('\t');
                  break;
               case 'u':
                  if (var2 + 4 < var0.length()) {
                     try {
                        var1.append((char)Integer.parseInt(var0.substring(var2 + 1, var2 + 5), 16));
                        var2 += 4;
                     } catch (NumberFormatException var6) {
                        var1.append('u');
                     }
                  } else {
                     var1.append('u');
                  }
            }
         } else {
            var1.append(var3);
         }
      }

      return var1.toString();
   }

   public static enum Health {
      OK,
      MISSING,
      MALFORMED,
      DEAD_PID,
      UNAUTHORIZED,
      UNREACHABLE;

      // $FF: synthetic method
      private static Health[] $values() {
         return new Health[]{OK, MISSING, MALFORMED, DEAD_PID, UNAUTHORIZED, UNREACHABLE};
      }
   }

   public static final class Snapshot {
      public final String url;
      public final long pid;
      public final long updatedAt;
      public final String version;
      public final long size;
      public final long modifiedAt;

      Snapshot(String var1, long var2, long var4, String var6, long var7, long var9) {
         this.url = var1;
         this.pid = var2;
         this.updatedAt = var4;
         this.version = var6;
         this.size = var7;
         this.modifiedAt = var9;
      }
   }

   public static final class Result {
      public final Health health;
      public final Snapshot snapshot;
      public final String message;

      Result(Health var1, Snapshot var2, String var3) {
         this.health = var1;
         this.snapshot = var2;
         this.message = var3;
      }

      public boolean isReady() {
         return this.health == BridgeConfig.Health.OK;
      }
   }
}
