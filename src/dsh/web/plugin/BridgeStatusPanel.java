package dsh.web.plugin;

import com.intellij.icons.AllIcons.General;
import com.intellij.icons.AllIcons.Process;
import com.intellij.ide.BrowserUtil;
import com.intellij.ui.JBColor;
import com.intellij.ui.components.JBLabel;
import com.intellij.ui.components.labels.LinkLabel;
import com.intellij.util.ui.JBUI;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagLayout;
import java.awt.RenderingHints;
import java.awt.event.ActionListener;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.Timer;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * The card shown while the panel connects or after a failed hand-off.
 *
 * <p>Kept deliberately close to the DSH desktop look (rounded card, quiet
 * border, single filled primary button) instead of the default Swing stack of
 * a bare icon, a label and a square button.
 */
public final class BridgeStatusPanel {
    private final JPanel root = new JPanel(new GridBagLayout());
    private final RoundedCard card = new RoundedCard();
    private final JBLabel iconLabel = new JBLabel();
    private final JBLabel headline = new JBLabel();
    private final JBLabel detail = new JBLabel();
    private final JButton action = new PrimaryButton("重试");
    private final Icon[] spinFrames = {Process.Step_1, Process.Step_2, Process.Step_3, Process.Step_4};
    private int spinFrame = 0;
    private final Timer spinTimer = new Timer(120, event -> {
        this.spinFrame = (this.spinFrame + 1) % this.spinFrames.length;
        this.iconLabel.setIcon(this.spinFrames[this.spinFrame]);
    });
    private final LinkLabel<Object> openBridge = new LinkLabel<>("查看交接文件", null,
        (link, data) -> browse(dataDir().resolve("bridge.json")));
    private final LinkLabel<Object> openLog = new LinkLabel<>("打开日志", null,
        (link, data) -> browse(dataDir().resolve("dsh-mcp.log")));

    public BridgeStatusPanel() {
        this.root.setOpaque(false);
        this.card.setOpaque(false);
        this.card.setLayout(new BoxLayout(this.card, BoxLayout.Y_AXIS));
        this.card.setBorder(JBUI.Borders.empty(28, 36));
        this.card.setPreferredSize(new Dimension(JBUI.scale(380), JBUI.scale(240)));

        this.spinTimer.setRepeats(true);
        this.iconLabel.setAlignmentX(0.5F);
        this.iconLabel.setHorizontalAlignment(JBLabel.CENTER);
        this.headline.setAlignmentX(0.5F);
        this.headline.setHorizontalAlignment(JBLabel.CENTER);
        this.headline.setFont(JBUI.Fonts.label().deriveFont(Font.BOLD, JBUI.scale(16f)));
        this.detail.setAlignmentX(0.5F);
        this.detail.setHorizontalAlignment(JBLabel.CENTER);
        this.detail.setForeground(JBColor.GRAY);
        this.detail.setFont(JBUI.Fonts.label().deriveFont(JBUI.scale(12.5f)));

        JPanel links = new JPanel(new FlowLayout(FlowLayout.CENTER, JBUI.scale(18), 0));
        links.setOpaque(false);
        links.add(this.openBridge);
        links.add(this.openLog);

        this.card.add(this.iconLabel);
        this.card.add(Box.createVerticalStrut(JBUI.scale(12)));
        this.card.add(this.headline);
        this.card.add(Box.createVerticalStrut(JBUI.scale(6)));
        this.card.add(this.detail);
        this.card.add(Box.createVerticalStrut(JBUI.scale(20)));
        this.card.add(this.action);
        this.card.add(Box.createVerticalStrut(JBUI.scale(14)));
        this.card.add(links);
        this.root.add(this.card);
    }

    public JComponent component() {
        return this.root;
    }

    public void setAction(@Nullable Runnable runnable) {
        for (ActionListener listener : this.action.getActionListeners()) {
            this.action.removeActionListener(listener);
        }
        this.action.setEnabled(runnable != null);
        this.action.addActionListener((event) -> {
            if (runnable != null) {
                runnable.run();
            }
        });
    }

    public void showBusy() {
        this.spinFrame = 0;
        this.iconLabel.setIcon(this.spinFrames[0]);
        this.spinTimer.restart();
        this.headline.setText("正在连接 DeepSeek Harness…");
        this.detail.setText("读取桌面版交接文件");
        this.action.setEnabled(false);
    }

    public void show(BridgeConfig.@NotNull Result result) {
        this.spinTimer.stop();
        switch (result.health) {
            case MISSING:
                this.iconLabel.setIcon(General.Information);
                this.headline.setText("桌面版未运行");
                this.detail.setText("请先启动 DeepSeek Harness 桌面版，插件会自动连接。");
                break;
            case DEAD_PID:
                this.iconLabel.setIcon(General.Warning);
                this.headline.setText("桌面版已退出");
                this.detail.setText(result.message);
                break;
            case UNAUTHORIZED:
                this.iconLabel.setIcon(General.Warning);
                this.headline.setText("需要重新连接");
                this.detail.setText(result.message);
                break;
            case MALFORMED:
                this.iconLabel.setIcon(General.Error);
                this.headline.setText("交接文件无法识别");
                this.detail.setText(result.message);
                break;
            case UNREACHABLE:
                this.iconLabel.setIcon(General.Warning);
                this.headline.setText("连接失败");
                this.detail.setText(result.message);
                break;
            default:
                this.iconLabel.setIcon(General.Information);
                this.headline.setText("已连接");
                this.detail.setText(result.message);
        }
        this.action.setEnabled(true);
    }

    public void setIcon(@Nullable Icon icon) {
        this.iconLabel.setIcon(icon);
    }

    /** Opens a hand-off file (or its folder when the file does not exist yet). */
    private static void browse(Path path) {
        Path target = Files.exists(path) ? path : path.getParent();
        if (target != null) {
            BrowserUtil.browse(target.toUri().toString());
        }
    }

    private static Path dataDir() {
        String base = System.getenv("LOCALAPPDATA");
        if (base == null || base.isEmpty()) {
            base = Paths.get(System.getProperty("user.home"), "AppData", "Local").toString();
        }
        return Paths.get(base, "dsh-ide-bridge");
    }

    /** Rounded card that follows the IDE theme instead of a flat rectangle. */
    private static final class RoundedCard extends JPanel {
        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int arc = JBUI.scale(14);
            g.setColor(JBColor.namedColor("Panel.background",
                new JBColor(new Color(0xFFFFFF), new Color(0x2B2D30))));
            g.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, arc, arc);
            g.setColor(new JBColor(new Color(0xE6E8EB), new Color(0x3C3F41)));
            g.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, arc, arc);
            g.dispose();
            super.paintComponent(graphics);
        }
    }

    /** Filled, rounded primary button (matches the desktop app's accent button). */
    private static final class PrimaryButton extends JButton {
        PrimaryButton(@NotNull String text) {
            super(text);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setOpaque(false);
            setForeground(Color.WHITE);
            setFont(JBUI.Fonts.label().deriveFont(Font.BOLD, JBUI.scale(13f)));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setPreferredSize(new Dimension(JBUI.scale(132), JBUI.scale(34)));
            setMaximumSize(getPreferredSize());
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            Color fill = JBColor.namedColor("Button.default.startBackground",
                new JBColor(new Color(0x2F6FEB), new Color(0x3574F0)));
            if (!isEnabled()) {
                fill = JBColor.GRAY;
            } else if (getModel().isPressed()) {
                fill = fill.darker();
            } else if (getModel().isRollover()) {
                fill = fill.brighter();
            }
            g.setColor(fill);
            g.fillRoundRect(0, 0, getWidth(), getHeight(), JBUI.scale(10), JBUI.scale(10));
            g.dispose();
            super.paintComponent(graphics);
        }
    }
}
