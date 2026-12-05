package dsh.web.plugin;

import com.intellij.ide.ui.LafManager;
import com.intellij.ide.ui.LafManagerListener;
import com.intellij.ide.ui.laf.UIThemeLookAndFeelInfo;
import com.intellij.openapi.Disposable;
import com.intellij.openapi.application.Application;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.diagnostic.Logger;
import com.intellij.openapi.editor.colors.EditorColorsListener;
import com.intellij.openapi.editor.colors.EditorColorsManager;
import com.intellij.openapi.editor.colors.EditorColorsScheme;
import com.intellij.ui.JBColor;
import com.intellij.ui.jcef.JBCefBrowser;
import com.intellij.util.ui.UIUtil;
import java.awt.Color;
import java.awt.Font;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import javax.swing.UIManager;

final class PanelTheme {
   private static final Logger LOG = Logger.getInstance(PanelTheme.class);
   private static final int MIN_CONTRAST_DISTANCE = 8;

   private PanelTheme() {
   }

   static void install(Disposable var0, JBCefBrowser var1) {
      Application var2 = ApplicationManager.getApplication();
      if (var2 != null) {
         var2.getMessageBus().connect(var0).subscribe(LafManagerListener.TOPIC, (LafManagerListener)(var1x) -> apply(var1));
         var2.getMessageBus().connect(var0).subscribe(EditorColorsManager.TOPIC, (EditorColorsListener)(var1x) -> apply(var1));
      }
   }

   static void apply(JBCefBrowser var0) {
      if (var0 != null) {
         Application var1 = ApplicationManager.getApplication();
         Runnable var2 = () -> {
            try {
               Theme var1x = sample();
               var0.runJavaScript(script(var1x.vars, var1x.dark, var1x.contrast));
               boolean var10001 = var1x.dark;
               LOG.info("panel theme: dark=" + var10001 + ", contrast=" + var1x.contrast + ", colors=" + String.valueOf(var1x.vars));
            } catch (Throwable var2x) {
               LOG.warn("cannot apply panel theme", var2x);
            }

         };
         if (var1 != null && !var1.isDispatchThread()) {
            var1.invokeLater(var2);
         } else {
            var2.run();
         }

      }
   }

   private static Theme sample() {
      boolean var0 = isDark();
      boolean var1 = isHighContrast();
      Color var2 = firstColor(named("ToolWindow.background", "Panel.background", "Viewport.background"), safeWindowColor());
      if (var2 == null) {
         var2 = var0 ? new Color(1974050) : new Color(16777215);
      }

      Color var3 = firstColor(named("Label.foreground", "Panel.foreground", "Component.foreground"), safeActiveTextColor());
      if (var3 == null) {
         var3 = var0 ? new Color(14672357) : new Color(2040616);
      }

      Color var4 = firstColor(named("Label.disabledForeground", "Component.infoForeground", "Label.infoForeground"), safeInactiveTextColor());
      if (var4 == null) {
         var4 = blend(var2, var3, 0.45);
      }

      Color var5 = firstColor(named("Component.borderColor", "Separator.separatorColor", "Borders.color", "ToolWindow.borderColor"));
      if (var5 == null) {
         var5 = blend(var2, var3, 0.16);
      }

      Color var6 = firstColor(named("Link.activeForeground", "Component.focusColor"), safeFocusedBorderColor());
      if (var6 == null) {
         var6 = var0 ? new Color(7252222) : new Color(2450411);
      }

      Color var7 = firstColor(named("Button.default.startBackground", "Button.default.background", "Button.default.endBackground"), var6);
      Color var8 = named("Button.default.foreground");
      if (var8 == null || contrastRatio(var7, var8) < (double)3.0F) {
         var8 = readableOn(var7);
      }

      Color var9 = named("Notification.Warning.foreground", "Label.warningForeground");
      if (var9 == null) {
         var9 = var0 ? new Color(16498468) : new Color(11817737);
      }

      Color var10 = named("TextField.background", "TextArea.background", "EditorPane.background");
      Color var11 = var10 != null && distance(var10, var2) >= 8 ? var10 : blend(var2, var3, 0.06);
      LinkedHashMap var12 = new LinkedHashMap();
      put(var12, "--bg", var2);
      put(var12, "--bg-soft", blend(var2, var3, 0.04));
      put(var12, "--bg-raised", var11);
      put(var12, "--border", var5);
      put(var12, "--text", var3);
      put(var12, "--text-dim", var4);
      put(var12, "--accent", var6);
      put(var12, "--accent-fill", var7);
      put(var12, "--on-accent", var8);
      put(var12, "--accent-soft", blend(var2, var6, var0 ? 0.24 : 0.12));
      put(var12, "--tool-bg", blend(var2, var3, 0.07));
      put(var12, "--user-bg", blend(var2, var6, var0 ? 0.18 : 0.1));
      put(var12, "--warn", var9);
      put(var12, "--warn-soft", blend(var2, var9, var0 ? 0.16 : 0.1));
      put(var12, "--warn-border", var9);
      String var13 = family(UIManager.getFont("Label.font"));
      if (var13 != null) {
         var12.put("--ui-font", quoteFamily(var13, "sans-serif"));
      }

      String var14 = editorFontFamily();
      if (var14 != null) {
         var12.put("--mono", quoteFamily(var14, "monospace"));
      }

      return new Theme(var12, var0, var1);
   }

   private static boolean isDark() {
      try {
         return !JBColor.isBright();
      } catch (Throwable var1) {
         return false;
      }
   }

   private static boolean isHighContrast() {
      try {
         Application var0 = ApplicationManager.getApplication();
         if (var0 == null) {
            return false;
         } else {
            LafManager var1 = (LafManager)var0.getService(LafManager.class);
            if (var1 == null) {
               return false;
            } else {
               UIThemeLookAndFeelInfo var2 = var1.getCurrentUIThemeLookAndFeel();
               if (var2 == null) {
                  return false;
               } else {
                  String var3 = (String.valueOf(var2.getName()) + " " + String.valueOf(var2.getId())).toLowerCase(Locale.ROOT);
                  return var3.contains("contrast");
               }
            }
         }
      } catch (Throwable var4) {
         return false;
      }
   }

   private static String editorFontFamily() {
      try {
         Application var0 = ApplicationManager.getApplication();
         if (var0 == null) {
            return null;
         } else {
            EditorColorsManager var1 = (EditorColorsManager)var0.getService(EditorColorsManager.class);
            if (var1 == null) {
               return null;
            } else {
               EditorColorsScheme var2 = var1.getGlobalScheme();
               if (var2 == null) {
                  return null;
               } else {
                  String var3 = var2.getEditorFontName();
                  return usableFamily(var3);
               }
            }
         }
      } catch (Throwable var4) {
         return null;
      }
   }

   private static Color named(String... var0) {
      for(String var4 : var0) {
         Object var5 = null;

         try {
            var5 = UIManager.getColor(var4);
         } catch (Throwable var8) {
         }

         if (var5 == null) {
            try {
               var5 = JBColor.namedColorOrNull(var4);
            } catch (Throwable var7) {
            }
         }

         if (var5 != null && ((Color)var5).getAlpha() >= 255) {
            return new Color(((Color)var5).getRGB());
         }
      }

      return null;
   }

   private static Color firstColor(Color... var0) {
      for(Color var4 : var0) {
         if (var4 != null) {
            return opaque(var4);
         }
      }

      return null;
   }

   private static Color safeWindowColor() {
      try {
         return UIUtil.getWindowColor();
      } catch (Throwable var1) {
         return null;
      }
   }

   private static Color safeActiveTextColor() {
      try {
         return UIUtil.getActiveTextColor();
      } catch (Throwable var1) {
         return null;
      }
   }

   private static Color safeInactiveTextColor() {
      try {
         return UIUtil.getInactiveTextColor();
      } catch (Throwable var1) {
         return null;
      }
   }

   private static Color safeFocusedBorderColor() {
      try {
         return UIUtil.getFocusedBorderColor();
      } catch (Throwable var1) {
         return null;
      }
   }

   private static Color opaque(Color var0) {
      return new Color(var0.getRGB());
   }

   private static Color blend(Color var0, Color var1, double var2) {
      double var4 = (double)1.0F - var2;
      return new Color(clamp((double)var0.getRed() * var4 + (double)var1.getRed() * var2), clamp((double)var0.getGreen() * var4 + (double)var1.getGreen() * var2), clamp((double)var0.getBlue() * var4 + (double)var1.getBlue() * var2));
   }

   private static int clamp(double var0) {
      return (int)Math.max(0L, Math.min(255L, Math.round(var0)));
   }

   private static int distance(Color var0, Color var1) {
      return Math.max(Math.abs(var0.getRed() - var1.getRed()), Math.max(Math.abs(var0.getGreen() - var1.getGreen()), Math.abs(var0.getBlue() - var1.getBlue())));
   }

   private static Color readableOn(Color var0) {
      return relativeLuminance(var0) > 0.45 ? Color.BLACK : Color.WHITE;
   }

   private static double relativeLuminance(Color var0) {
      return 0.2126 * linear(var0.getRed()) + 0.7152 * linear(var0.getGreen()) + 0.0722 * linear(var0.getBlue());
   }

   private static double linear(int var0) {
      double var1 = (double)var0 / (double)255.0F;
      return var1 <= 0.04045 ? var1 / 12.92 : Math.pow((var1 + 0.055) / 1.055, 2.4);
   }

   private static double contrastRatio(Color var0, Color var1) {
      double var2 = relativeLuminance(var0);
      double var4 = relativeLuminance(var1);
      return (Math.max(var2, var4) + 0.05) / (Math.min(var2, var4) + 0.05);
   }

   private static void put(Map<String, String> var0, String var1, Color var2) {
      var0.put(var1, css(var2));
   }

   private static String css(Color var0) {
      return String.format(Locale.ROOT, "#%02x%02x%02x", var0.getRed(), var0.getGreen(), var0.getBlue());
   }

   private static String family(Font var0) {
      return var0 == null ? null : usableFamily(var0.getFamily());
   }

   private static String usableFamily(String var0) {
      if (var0 != null && !var0.isBlank()) {
         String var10000;
         switch (var0.toLowerCase(Locale.ROOT)) {
            case "dialog":
            case "dialoginput":
            case "sansserif":
            case "serif":
            case "monospaced":
               var10000 = null;
               break;
            default:
               var10000 = var0;
         }

         return var10000;
      } else {
         return null;
      }
   }

   private static String quoteFamily(String var0, String var1) {
      String var10000 = var0.replace("\\", "\\\\").replace("\"", "\\\"");
      return "\"" + var10000 + "\", " + var1;
   }

   static String script(Map<String, String> var0, boolean var1, boolean var2) {
      StringBuilder var3 = new StringBuilder(512);
      var3.append("(function(p){var r=document.documentElement;");
      var3.append("r.dataset.theme=p.dark?'dark':'light';");
      var3.append("if(p.contrast){r.dataset.contrast='high';}else{delete r.dataset.contrast;}");
      var3.append("var s=r.style;for(var k in p.vars){s.setProperty(k,p.vars[k]);}");
      var3.append("try{localStorage.setItem('dsh-ide-theme',JSON.stringify(p));}catch(e){}");
      var3.append("})({");
      var3.append("\"dark\":").append(var1);
      var3.append(",\"contrast\":").append(var2);
      var3.append(",\"vars\":{");
      boolean var4 = true;

      for(Map.Entry var6 : var0.entrySet()) {
         if (!var4) {
            var3.append(',');
         }

         var4 = false;
         var3.append(quote((String)var6.getKey())).append(':').append(quote((String)var6.getValue()));
      }

      var3.append("}});");
      return var3.toString();
   }

   private static String quote(String var0) {
      StringBuilder var1 = new StringBuilder(var0.length() + 2);
      var1.append('"');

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
               if (var3 < ' ') {
                  var1.append(String.format(Locale.ROOT, "\\u%04x", var3));
               } else {
                  var1.append(var3);
               }
         }
      }

      var1.append('"');
      return var1.toString();
   }

   private static final class Theme {
      final Map<String, String> vars;
      final boolean dark;
      final boolean contrast;

      Theme(Map<String, String> var1, boolean var2, boolean var3) {
         this.vars = var1;
         this.dark = var2;
         this.contrast = var3;
      }
   }
}
