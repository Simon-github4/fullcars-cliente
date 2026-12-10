package launcher;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileTime;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Decide que jar del cliente abrir y lo baja del backend si hace falta.
 *
 * <p>Lo que espera del backend:
 * <ul>
 * <li>{@code GET /client/version}: texto plano con el SHA-256 del jar del cliente, en hexadecimal.</li>
 * <li>{@code GET /client/download}: el jar del cliente.</li>
 * </ul>
 *
 * <p>Cada version se guarda como {@code cliente-<sha256>.jar}. Como el nombre cambia con cada
 * version, nunca se pisa un archivo: Windows no deja reemplazar un jar que esta abierto, y puede
 * haber otra ventana de FullCars usando la version anterior.
 */
final class ClientUpdater {

	static final String VERSION_PATH = "/client/version";
	static final String DOWNLOAD_PATH = "/client/download";

	private static final String JAR_PREFIX = "cliente-";
	private static final String JAR_SUFFIX = ".jar";
	private static final String PARTIAL_SUFFIX = ".part";
	private static final Pattern SHA256_HEX = Pattern.compile("[0-9a-f]{64}");

	private static final int CONNECT_TIMEOUT_MS = 4_000;
	private static final int VERSION_READ_TIMEOUT_MS = 10_000;
	private static final int DOWNLOAD_READ_TIMEOUT_MS = 30_000;
	/** Una descarga a medias mas vieja que esto quedo de un corte; las mas nuevas pueden ser de otra ventana. */
	private static final Duration STALE_PARTIAL_AGE = Duration.ofDays(1);

	private final String serverUrl;
	private final Path cacheDir;
	/** Jar del cliente que esta en la PC, al lado del lanzador. Se usa si no hay ninguna version bajada. */
	private final Path localJar;

	ClientUpdater(String serverUrl, Path cacheDir, Path localJar) {
		this.serverUrl = serverUrl;
		this.cacheDir = cacheDir;
		this.localJar = localJar;
	}

	/**
	 * Devuelve el jar a abrir, en este orden:
	 * <ol>
	 * <li>la version del servidor (bajandola si no esta);</li>
	 * <li>si el servidor no responde, no publica versiones o la descarga falla, la ultima version guardada;</li>
	 * <li>si no hay ninguna guardada, el jar del cliente que esta en la PC al lado del lanzador.</li>
	 * </ol>
	 *
	 * @throws IOException si no hay ninguna version disponible
	 */
	Path resolveJar() throws IOException {
		Files.createDirectories(cacheDir);

		Optional<String> serverVersion = fetchServerVersion();
		if (serverVersion.isPresent()) {
			Path target = jarFor(serverVersion.get());
			try {
				if (Files.isRegularFile(target)) {
					LauncherLog.info("Version al dia: " + target.getFileName());
				} else {
					download(serverVersion.get(), target);
				}
				deleteOtherVersions(target);
				return target;
			} catch (IOException e) {
				LauncherLog.error("No se pudo bajar la version " + serverVersion.get(), e);
			}
		}

		Optional<Path> saved = newestSavedJar();
		if (saved.isPresent()) {
			LauncherLog.info("Se abre la ultima version guardada: " + saved.get().getFileName());
			return saved.get();
		}
		if (localJar != null && Files.isRegularFile(localJar)) {
			LauncherLog.info("No hay versiones guardadas. Se abre el jar de esta PC: " + localJar);
			return localJar;
		}
		throw new IOException("No hay ninguna version del cliente guardada en " + cacheDir
				+ (localJar != null ? " ni en " + localJar : ""));
	}

	private Optional<String> fetchServerVersion() {
		try {
			HttpURLConnection connection = open(serverUrl + VERSION_PATH, VERSION_READ_TIMEOUT_MS);
			try {
				int status = connection.getResponseCode();
				if (status != HttpURLConnection.HTTP_OK) {
					LauncherLog.info("El servidor respondio " + status + " a " + VERSION_PATH);
					return Optional.empty();
				}
				String body;
				try (InputStream in = connection.getInputStream()) {
					body = new String(in.readNBytes(256), StandardCharsets.US_ASCII);
				}
				String version = body.replace("\"", "").trim().toLowerCase(Locale.ROOT);
				if (!SHA256_HEX.matcher(version).matches()) {
					LauncherLog.info("Respuesta invalida de " + VERSION_PATH + ": " + body);
					return Optional.empty();
				}
				return Optional.of(version);
			} finally {
				connection.disconnect();
			}
		} catch (IOException | IllegalArgumentException e) {
			LauncherLog.info("No se pudo consultar la version al servidor: " + e);
			return Optional.empty();
		}
	}

	private void download(String expectedSha256, Path target) throws IOException {
		LauncherLog.info("Bajando version nueva: " + target.getFileName());
		ProgressWindow progress = ProgressWindow.open("Descargando la nueva versión de FullCars...");
		Path partial = Files.createTempFile(cacheDir, "descarga-", PARTIAL_SUFFIX);
		try {
			HttpURLConnection connection = open(serverUrl + DOWNLOAD_PATH, DOWNLOAD_READ_TIMEOUT_MS);
			try {
				int status = connection.getResponseCode();
				if (status != HttpURLConnection.HTTP_OK) {
					throw new IOException("El servidor respondio " + status + " a " + DOWNLOAD_PATH);
				}
				long total = connection.getContentLengthLong();
				MessageDigest sha256 = sha256();
				try (InputStream in = connection.getInputStream(); OutputStream out = Files.newOutputStream(partial)) {
					byte[] buffer = new byte[64 * 1024];
					long done = 0;
					int read;
					while ((read = in.read(buffer)) != -1) {
						out.write(buffer, 0, read);
						sha256.update(buffer, 0, read);
						done += read;
						progress.update(done, total);
					}
				}
				String actual = HexFormat.of().formatHex(sha256.digest());
				if (!actual.equals(expectedSha256)) {
					// Descarga cortada, o el jar del servidor cambio entre la consulta y la descarga
					throw new IOException("Lo bajado no coincide con la version del servidor (sha256 " + actual + ")");
				}
			} finally {
				connection.disconnect();
			}

			try {
				Files.move(partial, target, StandardCopyOption.ATOMIC_MOVE);
			} catch (IOException e) {
				// Otra ventana de FullCars bajo la misma version al mismo tiempo y ya la tiene abierta
				if (!Files.isRegularFile(target)) {
					throw e;
				}
			}
			LauncherLog.info("Descarga completa: " + target.getFileName());
		} finally {
			Files.deleteIfExists(partial);
			progress.close();
		}
	}

	/** Borra las versiones anteriores. Las que estan abiertas en otra ventana no se pueden borrar y quedan para la proxima. */
	private void deleteOtherVersions(Path keep) {
		Instant staleBefore = Instant.now().minus(STALE_PARTIAL_AGE);
		try (DirectoryStream<Path> files = Files.newDirectoryStream(cacheDir)) {
			for (Path file : files) {
				String name = file.getFileName().toString();
				boolean oldVersion = isSavedJar(file) && !file.equals(keep);
				boolean stalePartial = name.endsWith(PARTIAL_SUFFIX)
						&& Files.getLastModifiedTime(file).toInstant().isBefore(staleBefore);
				if (oldVersion || stalePartial) {
					try {
						Files.delete(file);
						LauncherLog.info("Borrado " + name);
					} catch (IOException e) {
						LauncherLog.info("No se pudo borrar " + name + " (" + e + ")");
					}
				}
			}
		} catch (IOException e) {
			LauncherLog.error("No se pudo limpiar " + cacheDir, e);
		}
	}

	private Optional<Path> newestSavedJar() throws IOException {
		Path newest = null;
		FileTime newestTime = null;
		try (DirectoryStream<Path> files = Files.newDirectoryStream(cacheDir)) {
			for (Path file : files) {
				if (!isSavedJar(file)) {
					continue;
				}
				FileTime time = Files.getLastModifiedTime(file);
				if (newestTime == null || time.compareTo(newestTime) > 0) {
					newest = file;
					newestTime = time;
				}
			}
		}
		return Optional.ofNullable(newest);
	}

	private Path jarFor(String sha256) {
		return cacheDir.resolve(JAR_PREFIX + sha256 + JAR_SUFFIX);
	}

	private static boolean isSavedJar(Path file) {
		String name = file.getFileName().toString();
		return name.startsWith(JAR_PREFIX) && name.endsWith(JAR_SUFFIX) && Files.isRegularFile(file);
	}

	private static HttpURLConnection open(String url, int readTimeoutMs) throws IOException {
		HttpURLConnection connection = (HttpURLConnection) URI.create(url).toURL().openConnection();
		connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
		connection.setReadTimeout(readTimeoutMs);
		connection.setUseCaches(false);
		return connection;
	}

	private static MessageDigest sha256() {
		try {
			return MessageDigest.getInstance("SHA-256");
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}
}
