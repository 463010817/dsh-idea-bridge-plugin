package dsh.web.plugin;

import com.intellij.icons.AllIcons.Actions;
import com.intellij.openapi.actionSystem.AnAction;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.project.Project;
import com.intellij.ui.jcef.JBCefBrowser;
import org.jetbrains.annotations.NotNull;

public final class ReloadPageAction extends AnAction {
   public ReloadPageAction() {
      super("Reload Page", "Reload the active DeepSeek Harness tab, bypassing the cache", Actions.Refresh);
   }

   public void actionPerformed(@NotNull AnActionEvent var1) {
      Project var2 = var1.getProject();
      if (var2 != null) {
         JBCefBrowser var3 = DshWebToolWindowFactory.activeBrowser(var2);
         if (var3 != null) {
            var3.getCefBrowser().reloadIgnoreCache();
         }

      }
   }

   public void update(@NotNull AnActionEvent var1) {
      Project var2 = var1.getProject();
      var1.getPresentation().setEnabled(var2 != null && DshWebToolWindowFactory.activeBrowser(var2) != null);
   }
}
