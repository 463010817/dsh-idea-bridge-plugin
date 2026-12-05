package dsh.web.plugin;

import com.intellij.openapi.Disposable;
import com.intellij.openapi.application.Application;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.diagnostic.Logger;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

public final class BridgeWatcher implements Disposable {
   private static final Logger LOG = Logger.getInstance(BridgeWatcher.class);
   private static final long INTERVAL_SECONDS = 2L;
   private final Consumer<BridgeConfig.Result> listener;
   private final ScheduledExecutorService scheduler;
   private volatile boolean first = true;
   private volatile boolean lastExists;
   private volatile long lastSize = Long.MIN_VALUE;
   private volatile long lastModified = Long.MIN_VALUE;
   private volatile boolean isDisposed;

   public BridgeWatcher(Consumer<BridgeConfig.Result> var1) {
      this.listener = var1;
      this.scheduler = Executors.newSingleThreadScheduledExecutor((var0) -> {
         Thread var2 = new Thread(var0, "dsh-bridge-watcher");
         var2.setDaemon(true);
         return var2;
      });
   }

   public void start() {
      this.scheduler.scheduleWithFixedDelay(this::tick, 0L, 2L, TimeUnit.SECONDS);
   }

   private void tick() {
      try {
         boolean var1 = false;
         long var2 = -1L;
         long var4 = -1L;

         try {
            Path var6 = BridgeConfig.file();
            if (Files.isRegularFile(var6, new LinkOption[0])) {
               var1 = true;
               var2 = Files.size(var6);
               var4 = Files.getLastModifiedTime(var6).toMillis();
            }
         } catch (IOException var8) {
            LOG.debug("bridge file stat failed", var8);
         }

         boolean var10 = this.first || var1 != this.lastExists || var2 != this.lastSize || var4 != this.lastModified;
         if (!var10) {
            return;
         }

         this.first = false;
         this.lastExists = var1;
         this.lastSize = var2;
         this.lastModified = var4;
         BridgeConfig.Result var7 = BridgeConfig.probe();
         this.deliver(var7);
      } catch (Throwable var9) {
         LOG.warn("bridge watcher tick failed", var9);
      }

   }

   private void deliver(BridgeConfig.Result var1) {
      Application var2 = ApplicationManager.getApplication();
      if (var2 != null && !var2.isDisposed()) {
         var2.invokeLater(() -> {
            if (!this.isDisposed) {
               this.listener.accept(var1);
            }

         });
      }
   }

   public void dispose() {
      this.isDisposed = true;
      this.scheduler.shutdownNow();
   }
}
