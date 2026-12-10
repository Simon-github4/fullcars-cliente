package launcher;

import java.awt.GraphicsEnvironment;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import java.util.jar.Attributes;
import java.util.jar.JarFile;
import java.util.jar.Manifest;

import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;

/**
 * Punto de entrada del instalador de FullCars.
 *
 * <p>Cada vez que se abre el programa: lee {@code server.url} de {@code config.properties}, le
 * pregunta al backend cual es la version actual del cliente, la baja si esta PC no la tiene y la
 * ejecuta en este mismo proceso. Si el backend no responde (o todavia no publica versiones), abre la
 * ultima version que ya tenia y, si no tiene ninguna, el {@code Fullcarscliente.jar} que este al lado
 * de este jar.
 *
 * <p>Propiedades del sistema (solo para pruebas, el instalador no las usa):
 * <ul>
 * <li>{@code fullcars.config}: ruta de config.properties. Por defecto, al lado de este jar.</li>
 * <li>{@code fullcars.cache}: carpeta donde se guardan las versiones bajadas. Por defecto
 * {@code %LOCALAPPDATA%\FullCars\cliente}.</li>
 * </ul>
 */
public final class Launcher {

	/** Ruta de config.properties. El cliente (Initializr) la lee de esta misma propiedad. */
	static final String CONFIG_PROPERTY = "fullcars.config";
	static final String CACHE_PROPERTY = "fullcars.cache";

	private static final String DEFAULT_SERVER_URL = "http://localhost:8080";
	/** Se usa solo si el jar del cliente no trae Main-Class en el manifest. */
	private static final String DEFAULT_MAIN_CLASS = "InitClass.Initializr";
	/** Jar del cliente que puede quedar en la carpeta app\ de la PC, como antes del lanzador. */
	private static final String LOCAL_CLIENT_JAR = "Fullcarscliente.jar";

	private Launcher() {
	}

	public static void main(String[] args) {
		// Tiene que ir antes de cualquier uso de Swing. Los hilos que se crean despues, incluido el de
		// Swing, heredan este class loader, y librerias como POI o Jackson buscan clases por ahi.
		ClientClassLoader loader = new ClientClassLoader();
		Thread.currentThread().setContextClassLoader(loader);

		Path cacheDir = cacheDir();
		LauncherLog.init(cacheDir.resolve("lanzador.log"));
		Path configFile = configFile();
		String serverUrl = serverUrl(configFile);
		LauncherLog.info("Inicio. config=" + configFile + " server.url=" + serverUrl + " cache=" + cacheDir);

		Path jar;
		try {
			jar = new ClientUpdater(serverUrl, cacheDir, configFile.resolveSibling(LOCAL_CLIENT_JAR)).resolveJar();
		} catch (IOException e) {
			LauncherLog.error("No hay version del cliente para abrir", e);
			showError("No se pudo abrir FullCars.\n\n"
					+ "No hay conexión con el servidor (" + serverUrl + ") y en esta PC\n"
					+ "no hay ninguna versión del programa guardada\n"
					+ "(ni " + LOCAL_CLIENT_JAR + " en la carpeta de FullCars).\n\n"
					+ "Revisá que la PC del servidor esté prendida y que la dirección\n"
					+ "del servidor sea la correcta en:\n" + configFile);
			System.exit(1);
			return;
		}

		try {
			launch(loader, jar, configFile, args);
		} catch (Exception e) {
			Throwable cause = e instanceof InvocationTargetException ite && ite.getCause() != null ? ite.getCause() : e;
			LauncherLog.error("Fallo al arrancar el cliente " + jar, cause);
			showError("No se pudo abrir FullCars.\n\n" + cause + "\n\nDetalle en:\n" + LauncherLog.file());
			System.exit(1);
		}
	}

	private static void launch(ClientClassLoader loader, Path jar, Path configFile, String[] args) throws Exception {
		String mainClassName = mainClassOf(jar);
		loader.addJar(jar);
		System.setProperty(CONFIG_PROPERTY, configFile.toString());
		LauncherLog.info("Abriendo " + jar.getFileName() + " (" + mainClassName + ")");

		Class<?> mainClass = Class.forName(mainClassName, true, loader);
		Method main = mainClass.getMethod("main", String[].class);
		main.invoke(null, (Object) args);
	}

	private static String mainClassOf(Path jar) throws IOException {
		try (JarFile jarFile = new JarFile(jar.toFile())) {
			Manifest manifest = jarFile.getManifest();
			String mainClass = manifest == null ? null : manifest.getMainAttributes().getValue(Attributes.Name.MAIN_CLASS);
			return mainClass == null || mainClass.isBlank() ? DEFAULT_MAIN_CLASS : mainClass.trim();
		}
	}

	/** config.properties va en la carpeta de instalacion, al lado de este jar (igual que antes del lanzador). */
	private static Path configFile() {
		String override = System.getProperty(CONFIG_PROPERTY);
		if (override != null && !override.isBlank()) {
			return Path.of(override).toAbsolutePath();
		}
		try {
			Path self = Path.of(Launcher.class.getProtectionDomain().getCodeSource().getLocation().toURI());
			return self.resolveSibling("config.properties");
		} catch (Exception e) {
			LauncherLog.error("No se pudo ubicar la carpeta del lanzador", e);
			return Path.of("config.properties").toAbsolutePath();
		}
	}

	private static String serverUrl(Path configFile) {
		Properties properties = new Properties();
		try (InputStream input = Files.newInputStream(configFile)) {
			properties.load(input);
		} catch (IOException e) {
			LauncherLog.info("No se pudo leer " + configFile + " (" + e + "). Se usa " + DEFAULT_SERVER_URL);
		}
		String url = properties.getProperty("server.url", DEFAULT_SERVER_URL).trim();
		while (url.endsWith("/")) {
			url = url.substring(0, url.length() - 1);
		}
		return url;
	}

	/** En la carpeta del usuario porque en Program Files no se puede escribir sin ser administrador. */
	private static Path cacheDir() {
		String override = System.getProperty(CACHE_PROPERTY);
		if (override != null && !override.isBlank()) {
			return Path.of(override).toAbsolutePath();
		}
		String localAppData = System.getenv("LOCALAPPDATA");
		Path base = localAppData != null && !localAppData.isBlank()
				? Path.of(localAppData)
				: Path.of(System.getProperty("user.home"), "AppData", "Local");
		return base.resolve("FullCars").resolve("cliente");
	}

	private static void showError(String message) {
		if (GraphicsEnvironment.isHeadless()) {
			return;
		}
		try {
			SwingUtilities.invokeAndWait(() -> JOptionPane.showMessageDialog(null, message, "FullCars", JOptionPane.ERROR_MESSAGE));
		} catch (Exception e) {
			LauncherLog.error("No se pudo mostrar el mensaje de error", e);
		}
	}
}
