# fullcars-launcher

Lanzador del cliente FullCars. Es lo que se instala en cada PC en lugar del cliente. Cada vez que se abre FullCars, baja del backend la última versión del cliente si hace falta y la abre. Para actualizar todas las PCs alcanza con cambiar el jar del cliente en el servidor.

## Qué hace al abrir el programa

1. Lee `server.url` de `config.properties`, que está al lado del jar del lanzador (en la carpeta `app\` de la instalación, como antes).
2. Pide `GET {server.url}/client/version` y recibe el SHA-256 del jar del cliente que tiene el servidor.
3. Si esta PC no tiene esa versión, la baja de `GET {server.url}/client/download`, revisa el SHA-256 y la guarda.
4. Abre el cliente en el mismo proceso y le pasa la ruta de `config.properties` en la propiedad `fullcars.config`.
5. Si el servidor no responde, todavía no publica versiones (404) o la descarga falla, abre la última versión guardada. Si no hay ninguna, abre el `Fullcarscliente.jar` que esté en la carpeta `app\` de la PC (al lado del lanzador). Si tampoco está, muestra un error.

## Qué tiene que responder el backend

| Endpoint | Respuesta |
|---|---|
| `GET /client/version` | Texto plano: el SHA-256 del jar del cliente, en hexadecimal (64 caracteres) |
| `GET /client/download` | El jar del cliente (conviene mandar `Content-Length` para que se vea el porcentaje) |

## Dónde quedan los archivos en cada PC

| Qué | Dónde |
|---|---|
| Lanzador, `FullCars.cfg` y `config.properties` | Carpeta `app\` de FullCars, al lado del `.exe` y del Java embebido (por ejemplo `C:\SoftwareFullCars\dist\FullCars\app\`) |
| Versiones bajadas del cliente | `%LOCALAPPDATA%\FullCars\cliente\cliente-<sha256>.jar` |
| Log del lanzador | `%LOCALAPPDATA%\FullCars\cliente\lanzador.log` |

Las versiones se guardan en la carpeta del usuario porque ahí siempre se puede escribir, aunque FullCars esté en una carpeta protegida como `Program Files`. Cada usuario de Windows que use FullCars en una PC baja su propia copia.

## En producción

En el servidor, el backend publica el jar que está en `C:\SoftwareFullCars\cliente\Fullcarscliente.jar`. El procedimiento completo (publicar una versión, pasar una PC al lanzador, volver atrás y qué revisar si algo falla) está en `fullcars-restapi/readme-infraestructura.md` del repo `fullcars-rest-api`, en la sección "Actualización de los clientes".

## Compilar

```bat
cd fullcars-launcher
mvn package
```

Genera `target\fullcars-launcher.jar`.

## Pasar una PC al lanzador

No hace falta volver a correr `jpackage`. `FullCars.exe` solo lee `app\FullCars.cfg` para saber qué jar y qué clase abrir, así que se cambia ese archivo. Una vez por PC, en la carpeta `app\` de la instalación:

1. Copiar `fullcars-launcher.jar`.
2. Reemplazar `FullCars.cfg` por:

   ```ini
   [Application]
   app.classpath=$APPDIR\fullcars-launcher.jar
   app.mainclass=launcher.Launcher

   [JavaOptions]
   java-options=-Djpackage.app-version=1.0.0
   ```

3. Dejar `Fullcarscliente.jar`: es el respaldo si el servidor no publica versiones y la PC no bajó ninguna.

`config.properties`, `FullCars.exe`, el runtime y el acceso directo quedan como están. Para volver atrás se restaura el `FullCars.cfg` anterior y se vuelve a poner `Fullcarscliente.jar`.

Se puede pasar una PC antes de que el backend tenga los endpoints: mientras tanto el lanzador abre el `Fullcarscliente.jar` de `app\`. Ese jar tiene que ser una versión que funcione con el backend que esté corriendo.

## Probar sin instalar

```bat
java -Dfullcars.config=C:\ruta\config.properties -Dfullcars.cache=C:\ruta\cache -jar target\fullcars-launcher.jar
```

- `fullcars.config`: qué `config.properties` usar.
- `fullcars.cache`: dónde guardar las versiones bajadas, para no tocar las de `%LOCALAPPDATA%`.
