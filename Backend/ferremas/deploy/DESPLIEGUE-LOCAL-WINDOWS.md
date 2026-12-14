# Despliegue local (Windows 11 + XAMPP)

Backend como servicio de Windows (WinSW) y frontend servido por Apache de XAMPP en `http://localhost/sitio/`.
Para el VPS ver [DESPLIEGUE.md](DESPLIEGUE.md).

Resumen de la arquitectura local:

| Pieza | Ubicacion / puerto |
|---|---|
| API (Spring Boot, perfil por defecto, HTTP) | servicio `ferremas-api`, `C:\ferremas\api`, puerto **8082** |
| Base de datos | MariaDB/MySQL local, base `ferremas_db`, puerto 3306 |
| Frontend (Angular) | Apache de XAMPP, `C:\xampp\htdocs\sitio`, URL `http://localhost/sitio/` |

No se usa el perfil `prod` (exige HTTPS y keystore). Se usa el perfil por defecto y se ajusta con variables de entorno del servicio.

## Requisitos

- JDK 17 (Temurin 17). El `pom.xml` usa Java 17; JasperReports 6.21 no esta probado con JDK 25.
- MariaDB 10.5+ (el de XAMPP) o MySQL 8.
- Node 16/18 **solo en la PC de desarrollo** (Angular 14); la maquina destino no necesita Node ni Maven.

## 1. Backend

### 1.1 Compilar (PC de desarrollo)
```powershell
cd Backend\ferremas
.\mvnw.cmd clean package -DskipTests
```
Resultado: `target\ferremas-0.0.1-SNAPSHOT.jar`.

### 1.2 Carpetas y archivos (maquina destino)
```powershell
New-Item -ItemType Directory -Force C:\ferremas\api\uploads, C:\ferremas\api\logs
Copy-Item target\ferremas-0.0.1-SNAPSHOT.jar C:\ferremas\api\ferremas.jar
Copy-Item uploads\* C:\ferremas\api\uploads\
```
El jar **debe llamarse `ferremas.jar`** (si no, el servicio falla con `Unable to access jarfile`).
`uploads\` se resuelve relativo al directorio de trabajo del servicio (`C:\ferremas\api`).

### 1.3 Base de datos
`Db/script.sql` esta desactualizado (2023, sin `segundo_precio` ni otras columnas/tablas posteriores, y sin datos). **No usarlo.** Restaurar un volcado de la base real:

```powershell
# Exportar (origen)
& "C:\xampp\mysql\bin\mysqldump.exe" -u root -p --routines --triggers --single-transaction ferremas_db --result-file=C:\ferremas_db.sql
```
```sql
-- Destino: SIEMPRE partir de una base vacia (ver "Problemas conocidos")
DROP DATABASE IF EXISTS ferremas_db;
CREATE DATABASE ferremas_db CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
```
```powershell
# Importar (destino)
cmd /c '"C:\xampp\mysql\bin\mysql.exe" -u root -p ferremas_db < C:\ferremas\ferremas_db.sql'
```
Crear un usuario propio (no `root`) y darle permisos sobre `ferremas_db`.

### 1.4 Servicio con WinSW
1. Descargar `WinSW-x64.exe` de https://github.com/winsw/winsw/releases y renombrarlo a `C:\ferremas\api\ferremas-api.exe`.
2. Crear `C:\ferremas\api\ferremas-api.xml` (ajustar la ruta de `java.exe` y las claves):

```xml
<service>
  <id>ferremas-api</id>
  <name>Ferremas API</name>
  <description>Backend Ferremas (Spring Boot)</description>
  <executable>C:\Program Files\Eclipse Adoptium\jdk-17.0.13.11-hotspot\bin\java.exe</executable>
  <arguments>-Xmx512m -jar "C:\ferremas\api\ferremas.jar"</arguments>
  <workingdirectory>C:\ferremas\api</workingdirectory>
  <env name="SPRING_DATASOURCE_USERNAME" value="USUARIO_BD"/>
  <env name="SPRING_DATASOURCE_PASSWORD" value="CLAVE_BD"/>
  <env name="FERREMAS_ORIGINS" value="http://localhost"/>
  <env name="LOGGING_FILE_NAME" value="C:/ferremas/api/logs/ferremas-log"/>
  <startmode>Automatic</startmode>
  <onfailure action="restart" delay="10 sec"/>
  <log mode="roll-by-size"><sizeThreshold>10240</sizeThreshold><keepFiles>5</keepFiles></log>
</service>
```
- `FERREMAS_ORIGINS` es el **origen** del navegador (esquema + host + puerto), sin ruta: `http://localhost`, no `http://localhost/sitio`. Si Apache usa otro puerto, incluirlo (`http://localhost:8080`).
- El XML contiene la clave de BD: restringir sus permisos de acceso.
- Sin claves JWT configuradas, las sesiones se invalidan en cada reinicio del servicio.

3. Instalar y arrancar (PowerShell como administrador):
```powershell
cd C:\ferremas\api
.\ferremas-api.exe install
.\ferremas-api.exe start
Start-Sleep 30      # Spring Boot tarda ~15-30 s en levantar
Invoke-RestMethod http://localhost:8082/api/productos
```
Los logs de WinSW quedan junto al `.exe`: `ferremas-api.out.log`, `ferremas-api.err.log`, `ferremas-api.wrapper.log`. Los de la aplicacion, en `C:\ferremas\api\logs\`.

## 2. Frontend

### 2.1 Compilar (PC de desarrollo, **PowerShell**)
```powershell
cd Frontend
npx ng build --configuration local --base-href /sitio/
```
- La configuracion `local` usa `src/environments/environment.local.ts` (API en `http://localhost:8082`).
- `--base-href /sitio/` es obligatorio: la app vive en una subcarpeta.
- No compilar desde Git Bash: convierte `/sitio/` en una ruta de Windows (`C:/Program Files/Git/sitio/`) y rompe el `<base href>`. Si hay que hacerlo, anteponer `MSYS_NO_PATHCONV=1`.

### 2.2 Copiar a la maquina destino
Copiar el **contenido** de `dist\frontend\` (no la carpeta) a `C:\xampp\htdocs\sitio`, de modo que `index.html` quede directamente en esa carpeta.

```powershell
New-Item -ItemType Directory -Force C:\xampp\htdocs\sitio
Copy-Item -Recurse -Force .\dist\frontend\* C:\xampp\htdocs\sitio\
Remove-Item C:\xampp\htdocs\sitio\.htaccess -ErrorAction SilentlyContinue
```
Se elimina el `.htaccess` del build: el del repo fuerza HTTPS y usa `RewriteBase /`, pensado para el VPS.

### 2.3 Apache: fallback de rutas de Angular
Agregar al final de `C:\xampp\apache\conf\httpd.conf`:
```apache
<Directory "C:/xampp/htdocs/sitio">
    FallbackResource /sitio/index.html
</Directory>
```
`FallbackResource` devuelve `index.html` para cualquier ruta que no sea un archivo real (`/sitio/home`, etc.). Va en `httpd.conf` y no en un `.htaccess` para no depender de `mod_rewrite` ni de `AllowOverride`.

```powershell
& C:\xampp\apache\bin\httpd.exe -t     # debe decir "Syntax OK"
```
Reiniciar Apache desde el panel de XAMPP (marcar "Service" para que arranque con Windows).

### 2.4 Probar
- `http://localhost/sitio/` (**http** y barra final) muestra el login.
- Tras iniciar sesion redirige a `/sitio/home`.
- F5 en `/sitio/home` y en otras rutas internas recarga sin 404.

> Alternativa a `htdocs`: servir `C:\xampp\sitio` con `Alias /sitio "C:/xampp/sitio"` y un `<Directory "C:/xampp/sitio">` con `Require all granted` + el `FallbackResource` anterior. Con `htdocs` no hace falta el alias.

## 3. Actualizar una instalacion existente

- **Frontend**: repetir 2.1 y 2.2 (no hace falta tocar `httpd.conf`).
- **Backend**: copiar el jar nuevo como `ferremas.jar` y reiniciar:
```powershell
cd C:\ferremas\api
.\ferremas-api.exe stop
Copy-Item <ruta>\ferremas-0.0.1-SNAPSHOT.jar C:\ferremas\api\ferremas.jar -Force
.\ferremas-api.exe start
```
- Si el esquema de la BD cambio, aplicar el SQL correspondiente (p. ej. `SQL/despliegue_prod_proformas.sql`) antes de arrancar.

## 4. Acceso desde otros equipos de la red
Con `localhost` solo funciona en la misma maquina. Para otros equipos hay que compilar con `apiUrl`/`authUrl` apuntando a la IP del servidor en `environment.local.ts`, poner `FERREMAS_ORIGINS=http://IP_DEL_SERVIDOR` en el XML del servicio y abrir los puertos 80 y 8082 en el firewall de Windows.

## Problemas conocidos

| Sintoma | Causa | Solucion |
|---|---|---|
| `Invoke-RestMethod ... No es posible conectar` justo despues de `start` | Spring Boot aun arrancando | Esperar ~30 s |
| `ferremas-api.err.log`: `Unable to access jarfile` | El jar no existe o no se llama `ferremas.jar` | Renombrar/copiar a `C:\ferremas\api\ferremas.jar` |
| `Unknown column 'p1_0.segundo_precio'` | BD creada con `Db/script.sql` (obsoleto) | Restaurar el volcado de la base real (1.3) |
| Importacion: `errno 121 Duplicate key on write or update` en `cotizaciones` | La BD destino ya tenia tablas del `script.sql`; sus FK `fk_proformas_id_*` chocan con las del volcado | `DROP DATABASE` + `CREATE DATABASE` y reimportar |
| Importacion: `Unknown collation 'utf8mb4_0900_ai_ci'` | Volcado de MySQL 8 hacia MariaDB | Usar MySQL 8 en destino o reemplazar la collation por `utf8mb4_general_ci` en el `.sql` |
| `403 Forbidden` en `/sitio` | Un `Alias` apuntando a una carpeta que no existe, o `index.html` no esta en la raiz de `sitio` | Revisar la ruta y copiar el contenido de `dist\frontend` (no la carpeta) |
| `403` en `https://localhost/...` | Se uso HTTPS; el virtualhost 443 de XAMPP es independiente | Usar `http://localhost/sitio/` |
| `500 Internal Server Error` con `.htaccess` | `mod_rewrite` no cargado o `AllowOverride` insuficiente | No usar `.htaccess`: usar `FallbackResource` (2.3) |
| F5 en una ruta interna da 404 | Falta el fallback | Revisar el bloque `<Directory>` de 2.3 y reiniciar Apache |
| Login con error de red / CORS | `FERREMAS_ORIGINS` no coincide con el origen del navegador | Debe ser exactamente `http://localhost` (con puerto si no es el 80) |
| Tras iniciar sesion aterriza fuera de `/sitio/` | Build sin `--base-href /sitio/` | Recompilar con 2.1 |
