package launcher;

import java.net.MalformedURLException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Path;

/**
 * Class loader del cliente. Arranca vacio porque se crea antes de saber que jar se va a usar; el jar
 * se agrega despues de bajarlo.
 *
 * <p>El padre es el class loader de plataforma y no el del lanzador: el cliente ve las clases de
 * Java pero no las del lanzador.
 */
final class ClientClassLoader extends URLClassLoader {

	static {
		ClassLoader.registerAsParallelCapable();
	}

	ClientClassLoader() {
		super("fullcars-cliente", new URL[0], ClassLoader.getPlatformClassLoader());
	}

	void addJar(Path jar) throws MalformedURLException {
		addURL(jar.toUri().toURL());
	}
}
