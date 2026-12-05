package dsh.web.plugin;

import com.intellij.icons.AllIcons.General;
import com.intellij.icons.AllIcons.Process;
import com.intellij.ui.JBColor;
import com.intellij.ui.components.JBLabel;
import com.intellij.util.ui.JBUI;
import com.intellij.util.ui.JBUI.Borders;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridBagLayout;
import java.awt.event.ActionListener;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JPanel;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public final class BridgeStatusPanel {
   private final JPanel root = new JPanel(new GridBagLayout());
   private final JBLabel iconLabel;
   private final JBLabel headline;
   private final JBLabel detail;
   private final JButton action;

   public BridgeStatusPanel() {
      JPanel var1 = new JPanel();
      var1.setLayout(new BoxLayout(var1, 1));
      var1.setOpaque(false);
      var1.setBorder(Borders.empty(24));
      this.iconLabel = new JBLabel();
      this.iconLabel.setAlignmentX(0.5F);
      this.iconLabel.setHorizontalAlignment(0);
      this.headline = new JBLabel();
      this.headline.setAlignmentX(0.5F);
      this.headline.setHorizontalAlignment(0);
      Font var2 = this.headline.getFont();
      this.headline.setFont(var2.deriveFont(1, var2.getSize2D() + 1.5F));
      this.detail = new JBLabel();
      this.detail.setAlignmentX(0.5F);
      this.detail.setHorizontalAlignment(0);
      this.detail.setForeground(JBColor.GRAY);
      this.action = new JButton("重试");
      this.action.setAlignmentX(0.5F);
      var1.add(this.iconLabel);
      var1.add(Box.createVerticalStrut(JBUI.scale(8)));
      var1.add(this.headline);
      var1.add(Box.createVerticalStrut(JBUI.scale(6)));
      var1.add(this.detail);
      var1.add(Box.createVerticalStrut(JBUI.scale(14)));
      var1.add(this.action);
      Dimension var3 = new Dimension(JBUI.scale(120), JBUI.scale(30));
      this.action.setMaximumSize(var3);
      this.action.setPreferredSize(var3);
      this.root.add(var1);
   }

   public JComponent component() {
      return this.root;
   }

   public void setAction(@Nullable Runnable var1) {
      for(ActionListener var5 : this.action.getActionListeners()) {
         this.action.removeActionListener(var5);
      }

      this.action.setEnabled(var1 != null);
      this.action.addActionListener((var1x) -> {
         if (var1 != null) {
            var1.run();
         }

      });
   }

   public void showBusy() {
      this.iconLabel.setIcon(Process.Step_1);
      this.headline.setText("正在连接 DeepSeek Harness…");
      this.detail.setText("读取桌面版交接文件");
      this.action.setEnabled(false);
   }

   public void show(BridgeConfig.@NotNull Result var1) {
      switch (var1.health) {
         case MISSING:
            this.iconLabel.setIcon(General.Information);
            this.headline.setText("桌面版未运行");
            this.detail.setText("请先启动 DeepSeek Harness 桌面版，插件会自动连接。");
            break;
         case DEAD_PID:
            this.iconLabel.setIcon(General.Warning);
            this.headline.setText("桌面版已退出");
            this.detail.setText(var1.message);
            break;
         case UNAUTHORIZED:
            this.iconLabel.setIcon(General.Warning);
            this.headline.setText("需要重新连接");
            this.detail.setText(var1.message);
            break;
         case MALFORMED:
            this.iconLabel.setIcon(General.Error);
            this.headline.setText("交接文件无法识别");
            this.detail.setText(var1.message);
            break;
         case UNREACHABLE:
            this.iconLabel.setIcon(General.Warning);
            this.headline.setText("连接失败");
            this.detail.setText(var1.message);
            break;
         default:
            this.iconLabel.setIcon(General.Information);
            this.headline.setText("已连接");
            this.detail.setText(var1.message);
      }

      this.action.setEnabled(true);
   }

   public void setIcon(@Nullable Icon var1) {
      this.iconLabel.setIcon(var1);
   }
}
