package launcher;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

/**
 * Log del lanzador en {@code lanzador.log}, dentro de la carpeta de versiones. Hace falta porque con
 * el .exe no hay consola donde ver los mensajes.
 */
final class LauncherLog {

	private static final long MAX_SIZE_BYTES = 512 * 1024;

	private static Path file;

	private LauncherLog() {
	}

	static synchronized void init(Path logFile) {
		try {
			Files.createDirectories(logFile.getParent());
			if (Files.isRegularFile(logFile) && Files.size(logFile) > MAX_SIZE_BYTES) {
				Files.move(logFile, logFile.resolveSibling(logFile.getFileName() + ".anterior"), StandardCopyOption.REPLACE_EXISTING);
			}
			file = logFile;
		} catch (IOException e) {
			System.err.println("No se pudo preparar el log " + logFile + ": " + e);
		}
	}

	static synchronized Path file() {
		return file;
	}

	static void info(String message) {
		write(message, null);
	}

	static void error(String message, Throwable error) {
		write(message, error);
	}

	private static synchronized void write(String message, Throwable error) {
		StringWriter text = new StringWriter();
		text.append(LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS).toString())
				.append(' ').append(message).append(System.lineSeparator());
		if (error != null) {
			error.printStackTrace(new PrintWriter(text, true));
		}
		System.err.print(text);
		if (file != null) {
			try {
				Files.writeString(file, text.toString(), StandardCharsets.UTF_8,
						StandardOpenOption.CREATE, StandardOpenOption.APPEND);
			} catch (IOException e) {
				// Si no se puede escribir el log, el programa igual tiene que abrir
			}
		}
	}
}
