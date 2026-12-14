# Despliegue del backend (AlmaLinux 9 + Virtualmin)

## 1. Compilar (en local)
```powershell
cd Backend/ferremas
./mvnw clean package -DskipTests
```
Resultado: `target/ferremas-0.0.1-SNAPSHOT.jar`.

## 2. Preparar el servidor
```bash
sudo dnf install -y java-17-openjdk-headless
sudo useradd -r -s /sbin/nologin ferremas
sudo mkdir -p /var/apps/apis/ferremas-api/app/{uploads,logs,jwt,tls}
sudo chown -R ferremas:ferremas /var/apps/apis/ferremas-api
```
Copiar el jar a `/var/apps/apis/ferremas-api/app/ferremas.jar` y restaurar las imágenes en `.../app/uploads/`.

## 3. Claves JWT (OPCIONAL: el perfil prod no las exige; sin ellas las sesiones se pierden en cada reinicio)
Si se usan, hay que añadir `ferremas.auth.private-key` y `public-key` (`file:/ruta/pem`) al perfil prod.
```bash
cd /var/apps/apis/ferremas-api/app/jwt
sudo openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out jwt-private.pem
sudo openssl rsa -pubout -in jwt-private.pem -out jwt-public.pem
sudo chown ferremas:ferremas *.pem && sudo chmod 600 jwt-private.pem
```
(`genpkey` ya genera PKCS#8, formato que exige la app.)

## 4. Base de datos
Crear `ferremas_db` y un usuario propio (no root). Aplicar `SQL/despliegue_prod_proformas.sql` (respaldar `facturas` antes).

## 5. Keystore HTTPS (.p12) de aglayatech.com
Generarlo desde el certificado de certbot (`/etc/letsencrypt/live/aglayatech.com/`):
```bash
openssl pkcs12 -export -in fullchain.pem -inkey privkey.pem -name ferremas -out /var/apps/apis/ferremas-api/app/tls/ferremas.p12 -passout pass:TU_CLAVE
chmod 600 /var/apps/apis/ferremas-api/app/tls/ferremas.p12
```
El `.p12` no se renueva solo: regenerarlo y reiniciar el servicio tras cada renovación de Let's Encrypt (~60-90 días).

## 6. Servicio
Crear `ferremas-api.service` con `SPRING_PROFILES_ACTIVE=prod` y estas variables (`Environment=`):

| Variable | Obligatoria |
|---|---|
| `FERREMAS_PROD_API_PORT` (8092), `FERREMAS_PROD_DB_HOST`, `FERREMAS_PROD_DB_PORT`, `FERREMAS_PROD_DB_NAME` | por defecto: 8092 / localhost / 3306 / ferremas_db |
| `FERREMAS_PROD_DB_USERNAME`, `FERREMAS_PROD_DB_PASSWORD` | sí |
| `FERREMAS_PROD_LOG_FILENAME` | no (por defecto `/var/apps/apis/ferremas-api/app/logs/spring.log`) |
| `FERREMAS_PROD_ORIGINS` | no (por defecto `https://ferremas.aglayatech.com`) |
| `FERREMAS_PROD_SSL_KEYSTORE_PASSWORD` | sí |
| `FERREMAS_PROD_SSL_KEYSTORE` | no (por defecto `file:/var/apps/apis/ferremas-api/app/tls/ferremas.p12`) |
| `FERREMAS_PROD_AUTH_CLIENT_SECRET` | sí |

El `.service` contiene la contraseña de BD: `chmod 600`. `WorkingDirectory` debe ser `/var/apps/apis/ferremas-api/app` (`uploads/` es relativo).
```bash
sudo systemctl daemon-reload && sudo systemctl enable --now ferremas-api
sudo firewall-cmd --permanent --add-port=8092/tcp && sudo firewall-cmd --reload
journalctl -u ferremas-api -f
```
SELinux: si bloquea el puerto, `sudo semanage port -a -t http_port_t -p tcp 8092`.

## 7. Verificar
`curl -i https://aglayatech.com:8092/api/productos`
