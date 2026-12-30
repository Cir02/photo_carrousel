# Carrusel

App para Fire TV (Fire OS 6 y 7) que muestra en carrusel un álbum compartido de Synology Photos.
Habla directamente con el NAS; no hay que instalar nada en él.

## 1. Compartir el álbum

En Synology Photos: abre el álbum > Compartir > activa el enlace. Privacidad: cualquiera con el enlace,
mejor con contraseña. Del enlace solo hace falta el código final:

    https://…/mo/sharing/AbCdEfGh   →   código: AbCdEfGh

En los ajustes de la app:

- **Dirección del NAS:** pulsa *Buscar NAS en la red* (encuentra los Synology de la red local por el puerto 5000)
  o escribe su IP o dominio. Sin protocolo se usa `http` y el puerto 5000; con `https://` el 5001.
  Otro puerto se indica así: `nas.midominio.com:8080` o `https://fotos.midominio.com:443`.
- **Código del álbum:** el código del enlace. También vale pegar el enlace entero.

Si DSM redirige http a https, la app lo avisará. Esa opción está en el portal de inicio de sesión de DSM.

## 2. Generar el APK

**GitHub Actions:** en Actions > APK, descarga `carrusel-apk` y descomprímelo.

**Android Studio:** abre la carpeta y ejecuta `./gradlew assembleDebug` (JDK 17).
Resultado: `app/build/outputs/apk/debug/app-debug.apk`.

**Docker** (sin instalar JDK ni SDK):

    docker build -t carrusel-build docker
    docker run --rm -v "$PWD:/project" -v carrusel-gradle:/root/.gradle carrusel-build bash ./gradlew assembleDebug

### Firma

Para que cada versión nueva se instale encima de la anterior, todas deben firmarse con la misma clave.
La clave no está en el repositorio. Créala una vez y descríbela en `keystore.properties` (ignorado por git):

    keytool -genkeypair -keystore app/carrusel.keystore -alias carrusel -keyalg RSA -validity 10000

    storeFile=app/carrusel.keystore
    storePassword=…
    keyAlias=carrusel
    keyPassword=…

Sin ese archivo se usa la clave de depuración del SDK. En GitHub Actions, guarda la clave en los secrets
`KEYSTORE_BASE64` (`base64 -w0 app/carrusel.keystore`) y `KEYSTORE_PASSWORD`.

## 3. Instalarlo en el Fire Stick

1. Ajustes > Mi Fire TV > Acerca de: pulsa 7 veces sobre el nombre del dispositivo.
2. En Opciones para desarrolladores, activa la depuración ADB.
3. En el ordenador, con la IP del Fire Stick:

       adb connect 192.168.1.20
       adb install -r app-debug.apk

4. Al terminar, desactiva la depuración ADB.

La primera vez se abren los ajustes. Es más cómodo escribir el código con el teclado de la app Fire TV del móvil.

## Mando

| Botón | Acción |
|---|---|
| Izquierda / derecha | Foto anterior / siguiente |
| Centro | Abre la barra inferior: **Anterior**, **Pausa / Reanudar**, **Siguiente** y **Configuración**. Se cierra con Atrás o sola a los 8 s |
| Play / pausa | Pausa directamente |
| Menú (☰) | Configuración |

## Notas

- Los vídeos se omiten salvo que actives «Mostrar vídeos del álbum» en la configuración. Se ven enteros y, si el NAS
  no puede servir alguno, se muestra su miniatura como una foto más.
- El álbum se vuelve a leer cada hora.
- No subas nunca `app/carrusel.keystore` ni `keystore.properties`: ya están en `.gitignore`.
- La API de Synology Photos no es pública: una actualización del NAS podría obligar a retocar `SynoClient.java`.
- El aspecto del carrusel está en `app/src/main/assets/index.html`.
- El icono (`res/mipmap-*/ic_launcher.png`) y el banner (`res/drawable-xhdpi/banner.png`) son PNG; se generan con `python art/logo.py` a partir de `art/carrusel-noche.jpg` ([foto CC0 de Wikimedia Commons](https://commons.wikimedia.org/wiki/File:Carousel_Ride_Rathaus.jpg)). Los SVG y XML de `art/` son el dibujo anterior. Fire TV muestra el icono de 96×96 (xhdpi) en las apps instaladas por adb.
