package dsh.web.plugin;

import com.intellij.icons.AllIcons.Actions;
import com.intellij.openapi.actionSystem.AnAction;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.actionSystem.CommonDataKeys;
import com.intellij.openapi.editor.Document;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.ide.CopyPasteManager;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.vfs.VfsUtilCore;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.ui.jcef.JBCefBrowser;
import java.awt.datatransfer.StringSelection;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public final class SendSelectionAction extends AnAction {
   public SendSelectionAction() {
      super("发送选中代码到 DSH", "把当前选中的代码作为文件引用插入 DeepSeek Harness 输入框", Actions.Forward);
   }

   public void update(@NotNull AnActionEvent var1) {
      Editor var2 = (Editor)var1.getData(CommonDataKeys.EDITOR);
      Project var3 = (Project)var1.getData(CommonDataKeys.PROJECT);
      boolean var4 = var2 != null && var3 != null && var2.getSelectionModel().hasSelection() && DshWebToolWindowFactory.browserFor(var3) != null;
      var1.getPresentation().setEnabledAndVisible(var4);
   }

   public void actionPerformed(@NotNull AnActionEvent var1) {
      Project var2 = (Project)var1.getData(CommonDataKeys.PROJECT);
      Editor var3 = (Editor)var1.getData(CommonDataKeys.EDITOR);
      if (var2 != null && var3 != null) {
         String var4 = buildPayload(var2, var3, (VirtualFile)var1.getData(CommonDataKeys.VIRTUAL_FILE));
         if (var4 != null && !var4.isBlank()) {
            JBCefBrowser var5 = DshWebToolWindowFactory.browserFor(var2);
            if (var5 != null && var5.getCefBrowser() != null) {
               var5.getCefBrowser().executeJavaScript(insertionScript(var4), "about:blank", 0);
            } else {
               CopyPasteManager.getInstance().setContents(new StringSelection(var4));
            }
         }
      }
   }

   static @Nullable String buildPayload(@NotNull Project var0, @NotNull Editor var1, @Nullable VirtualFile var2) {
      Document var3 = var1.getDocument();
      int var4 = var1.getSelectionModel().getSelectionStart();
      int var5 = var1.getSelectionModel().getSelectionEnd();
      if (var5 <= var4) {
         return null;
      } else {
         int var6 = var3.getLineNumber(var4) + 1;
         int var7 = var3.getLineNumber(Math.max(var4, var5 - 1)) + 1;
         String var8 = relativePath(var0, var2);
         StringBuilder var9 = new StringBuilder();
         var9.append('@').append(var8).append("#L").append(var6);
         if (var7 != var6) {
            var9.append('-').append(var7);
         }

         var9.append(' ');
         return var9.toString();
      }
   }

   private static String relativePath(@NotNull Project var0, @Nullable VirtualFile var1) {
      if (var1 == null) {
         return "";
      } else {
         VirtualFile var2 = var0.getBaseDir();
         String var3 = VfsUtilCore.getRelativePath(var1, var2, '/');
         return var3 != null ? var3 : var1.getPath();
      }
   }

   private static String insertionScript(String var0) {
      return "(function(text){try{var el=document.querySelector('[contenteditable=\"true\"]')||document.querySelector('textarea');if(!el){document.title='dsh-send:no-input';return;}el.focus();if(el.isContentEditable){document.execCommand('insertText',false,text);}else{var proto=el.tagName==='TEXTAREA'?HTMLTextAreaElement.prototype:HTMLInputElement.prototype;var setter=Object.getOwnPropertyDescriptor(proto,'value').set;setter.call(el,(el.value||'')+text);el.dispatchEvent(new Event('input',{bubbles:true}));}document.title='dsh-send:ok';}catch(e){document.title='dsh-send:error';}})(" + quote(var0) + ")";
   }

   private static String quote(String var0) {
      StringBuilder var1 = (new StringBuilder(var0.length() + 16)).append('"');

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
            case '\u2028':
               var1.append("\\u2028");
               break;
            case '\u2029':
               var1.append("\\u2029");
               break;
            default:
               var1.append(var3);
         }
      }

      return var1.append('"').toString();
   }
}
