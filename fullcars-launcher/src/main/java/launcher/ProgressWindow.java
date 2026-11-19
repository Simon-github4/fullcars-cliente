package launcher;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.GraphicsEnvironment;

import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.WindowConstants;
import javax.swing.border.EmptyBorder;

/**
 * Ventana con la barra de progreso de la descarga. Sin ella, en una conexion lenta parece que el
 * programa no abre y se lo vuelve a abrir varias veces.
 */
final class ProgressWindow {

	private final boolean enabled;
	private JFrame frame;
	private JProgressBar bar;
	private int shownPercent = -1;

	private ProgressWindow(boolean enabled) {
		this.enabled = enabled;
	}

	static ProgressWindow open(String message) {
		ProgressWindow window = new ProgressWindow(!GraphicsEnvironment.isHeadless());
		if (window.enabled) {
			SwingUtilities.invokeLater(() -> window.build(message));
		}
		return window;
	}

	private void build(String message) {
		try {
			UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
		} catch (Exception e) {
			// Se queda con el aspecto por defecto de Swing
		}
		bar = new JProgressBar(0, 100);
		bar.setIndeterminate(true);

		JPanel panel = new JPanel(new BorderLayout(0, 10));
		panel.setBorder(new EmptyBorder(16, 20, 16, 20));
		panel.add(new JLabel(message), BorderLayout.NORTH);
		panel.add(bar, BorderLayout.CENTER);

		frame = new JFrame("FullCars");
		frame.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
		frame.setResizable(false);
		frame.setContentPane(panel);
		frame.setMinimumSize(new Dimension(380, 0));
		frame.pack();
		frame.setLocationRelativeTo(null);
		frame.setVisible(true);
	}

	/** Se llama desde el hilo de la descarga. Si el servidor no informa el tamaño, la barra queda en movimiento sin porcentaje. */
	void update(long done, long total) {
		if (!enabled || total <= 0) {
			return;
		}
		int percent = (int) Math.min(100, done * 100 / total);
		if (percent == shownPercent) {
			return;
		}
		shownPercent = percent;
		SwingUtilities.invokeLater(() -> {
			if (bar != null) {
				bar.setIndeterminate(false);
				bar.setStringPainted(true);
				bar.setValue(percent);
				bar.setString(percent + "%");
			}
		});
	}

	void close() {
		if (enabled) {
			SwingUtilities.invokeLater(() -> {
				if (frame != null) {
					frame.dispose();
				}
			});
		}
	}
}
