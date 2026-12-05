package dsh.web.plugin;

import com.intellij.openapi.Disposable;
import com.intellij.openapi.actionSystem.AnAction;
import com.intellij.openapi.actionSystem.DefaultActionGroup;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.diagnostic.Logger;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.Disposer;
import com.intellij.openapi.wm.ToolWindow;
import com.intellij.openapi.wm.ToolWindowContentUiType;
import com.intellij.openapi.wm.ToolWindowFactory;
import com.intellij.openapi.wm.ToolWindowManager;
import com.intellij.ui.content.Content;
import com.intellij.ui.content.ContentFactory;
import com.intellij.ui.jcef.JBCefBrowser;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.JComponent;
import javax.swing.JPanel;
import org.cef.browser.CefBrowser;
import org.cef.browser.CefFrame;
import org.cef.handler.CefLoadHandlerAdapter;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public final class DshWebToolWindowFactory implements ToolWindowFactory {
   private static final Logger LOG = Logger.getInstance(DshWebToolWindowFactory.class);
   public static final String TOOL_WINDOW_ID = "DeepSeek Harness Bridge";
   public static final String URL_PROPERTY = "dsh.web.url";
   public static final String CHAT_URL = "https://chat.deepseek.com/";
   public static final String CHAT_TAB_NAME = "DeepSeek Chat";
   private static final Map<Project, JBCefBrowser> BROWSERS = new ConcurrentHashMap();
   private static final Map<Project, JBCefBrowser> CHAT_BROWSERS = new ConcurrentHashMap();

   public static @Nullable JBCefBrowser browserFor(@Nullable Project var0) {
      return var0 == null ? null : (JBCefBrowser)BROWSERS.get(var0);
   }

   public static @Nullable JBCefBrowser activeBrowser(@NotNull Project var0) {
      ToolWindow var1 = ToolWindowManager.getInstance(var0).getToolWindow("DeepSeek Harness Bridge");
      if (var1 != null) {
         Content var2 = var1.getContentManager().getSelectedContent();
         JBCefBrowser var3 = (JBCefBrowser)CHAT_BROWSERS.get(var0);
         if (var2 != null && var3 != null && var2.getComponent() == var3.getComponent()) {
            return var3;
         }
      }

      return (JBCefBrowser)BROWSERS.get(var0);
   }

   public void createToolWindowContent(@NotNull Project var1, @NotNull ToolWindow var2) {
      Controller var3 = new Controller(var1);
      Disposer.register(var1, var3);
      Content var4 = ContentFactory.getInstance().createContent(var3.component(), "DeepSeek Harness", false);
      var2.getContentManager().addContent(var4);
      JBCefBrowser var5 = new JBCefBrowser("https://chat.deepseek.com/");
      CHAT_BROWSERS.put(var1, var5);
      Disposer.register(var1, var5);
      Disposer.register(var1, () -> CHAT_BROWSERS.remove(var1));
      Content var6 = ContentFactory.getInstance().createContent(var5.getComponent(), "DeepSeek Chat", false);
      var6.setCloseable(false);
      var2.getContentManager().addContent(var6);
      var2.setContentUiType(ToolWindowContentUiType.COMBO, () -> {
      });
      ReloadPageAction var7 = new ReloadPageAction();
      var2.setTitleActions(List.of(var7));
      var2.setAdditionalGearActions(new DefaultActionGroup(new AnAction[]{var7}));
      ProjectBridge.publish(var1);
      var3.start();
   }

   private static final class Controller implements Disposable {
      private static final String CARD_STATUS = "status";
      private static final String CARD_BROWSER = "browser";
      private final Project project;
      private final CardLayout cards = new CardLayout();
      private final JPanel root;
      private final JPanel browserHolder;
      private final BridgeStatusPanel status;
      private final AtomicReference<JBCefBrowser> browser;
      private final AtomicBoolean panelNavigationPending;
      private BridgeWatcher watcher;
      private String loadedUrl;

      Controller(Project var1) {
         this.root = new JPanel(this.cards);
         this.browserHolder = new JPanel(new BorderLayout());
         this.status = new BridgeStatusPanel();
         this.browser = new AtomicReference();
         this.panelNavigationPending = new AtomicBoolean();
         this.project = var1;
         this.root.add(this.status.component(), "status");
         this.root.add(this.browserHolder, "browser");
         this.cards.show(this.root, "status");
         this.status.setAction(this::retry);
      }

      JComponent component() {
         return this.root;
      }

      void start() {
         this.status.showBusy();
         this.watcher = new BridgeWatcher(this::refresh);
         this.watcher.start();
         Disposer.register(this, this.watcher);
      }

      private void retry() {
         this.status.showBusy();
         ApplicationManager.getApplication().executeOnPooledThread(() -> {
            BridgeConfig.Result var1 = BridgeConfig.probe();
            ApplicationManager.getApplication().invokeLater(() -> this.refresh(var1));
         });
      }

      private void refresh(BridgeConfig.Result var1) {
         if (!var1.isReady()) {
            String var2 = manualUrl();
            if (var2 != null && BridgeConfig.probeManual(var2) == BridgeConfig.Health.OK) {
               this.load(var2);
            } else {
               this.showStatus(var1);
            }
         } else {
            this.load(var1.snapshot.url);
         }
      }

      private void load(String var1) {
         JBCefBrowser var2 = (JBCefBrowser)this.browser.get();
         if (var2 == null) {
            try {
               JBCefBrowser var3 = new JBCefBrowser();
               PanelTheme.install(this, var3);
               this.attachPanelNavigation(var3);
               this.panelNavigationPending.set(true);
               var3.loadURL(var1);
               this.browser.set(var3);
               this.loadedUrl = var1;
               this.browserHolder.removeAll();
               this.browserHolder.add(var3.getComponent(), "Center");
               this.browserHolder.revalidate();
               DshWebToolWindowFactory.BROWSERS.put(this.project, var3);
               this.cards.show(this.root, "browser");
            } catch (Throwable var4) {
               DshWebToolWindowFactory.LOG.warn("cannot create JCEF browser for " + var1, var4);
               this.status.show(new BridgeConfig.Result(BridgeConfig.Health.UNREACHABLE, (BridgeConfig.Snapshot)null, "内嵌浏览器初始化失败：" + var4.getMessage()));
            }

         } else {
            if (!var1.equals(this.loadedUrl)) {
               this.loadedUrl = var1;
               this.panelNavigationPending.set(true);
               var2.loadURL(var1);
            }

            this.cards.show(this.root, "browser");
         }
      }

      private void attachPanelNavigation(final JBCefBrowser var1) {
         var1.getJBCefClient().addLoadHandler(new CefLoadHandlerAdapter() {
            public void onLoadEnd(CefBrowser var1x, CefFrame var2, int var3) {
               if (var2 != null && var2.isMain()) {
                  String var4 = var1x.getURL();
                  if (var4 != null) {
                     if (Controller.this.panelNavigationPending.compareAndSet(true, false)) {
                        String var5 = Controller.this.panelUrl(var4);
                        DshWebToolWindowFactory.LOG.info("switching to DSH panel: " + var5);
                        var1x.loadURL(var5);
                     } else {
                        if (var4.contains("/api/ide-panel")) {
                           PanelTheme.apply(var1);
                        }

                     }
                  }
               }
            }
         }, var1.getCefBrowser());
      }

      private String panelUrl(String var1) {
         String var2 = var1;
         int var3 = var1.indexOf(63);
         if (var3 >= 0) {
            var2 = var1.substring(0, var3);
         }

         while(var2.endsWith("/")) {
            var2 = var2.substring(0, var2.length() - 1);
         }

         String var4 = this.project.getBasePath();
         String var5 = var4 == null ? "" : var4.replace('\\', '/');
         return var2 + "/api/ide-panel?cwd=" + URLEncoder.encode(var5, StandardCharsets.UTF_8);
      }

      private void showStatus(BridgeConfig.Result var1) {
         JBCefBrowser var2 = (JBCefBrowser)this.browser.get();
         if (var2 != null) {
            DshWebToolWindowFactory.BROWSERS.remove(this.project, var2);
         }

         this.loadedUrl = null;
         this.status.show(var1);
         this.cards.show(this.root, "status");
      }

      public void dispose() {
         JBCefBrowser var1 = (JBCefBrowser)(JBCefBrowser)(Object)this.browser.getAndSet(null);
         if (var1 != null) {
            DshWebToolWindowFactory.BROWSERS.remove(this.project, var1);
            Disposer.dispose(var1);
         }

      }

      private static @Nullable String manualUrl() {
         String var0 = System.getProperty("dsh.web.url");
         return var0 != null && !var0.isBlank() ? var0.trim() : null;
      }
   }
}
