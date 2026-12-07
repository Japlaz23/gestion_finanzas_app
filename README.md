# Gestión de finanzas

## Frontend web

El dashboard de pruebas está en [`frontend/`](frontend/). Para iniciarlo:

```text
cd frontend
npm install
npm run dev
```

Abre `http://localhost:5173`. Regístrate o inicia sesión; el backend genera el
UUID de la cuenta automáticamente y lo utiliza para asociar tus movimientos.
El backend debe estar iniciado en `http://localhost:8080`.

### Desarrollo local y publicación en Vercel

En local, el frontend usa por defecto:

```text
VITE_API_URL=http://localhost:8080/api/v1
```

Para publicar el frontend en Vercel:

1. Crea un proyecto en Vercel seleccionando la carpeta `frontend/` como raíz.
2. No configures `VITE_API_URL` en Vercel (o ponla a `/api/v1`). En
   producción el frontend llama a `/api/v1` en su propio dominio y
   `frontend/vercel.json` reenvía esas peticiones al backend de Render. Así las
   cookies de sesión y CSRF son de primera parte y el navegador siempre las
   envía; si el frontend llamara directamente a `onrender.com`, el navegador
   no enviaría las cookies (SameSite / bloqueo de cookies de terceros) y el
   inicio de sesión fallaría con 401.
3. Vercel ejecutará `npm run build` y publicará la carpeta `dist/`.

La URL de Vercel no puede conectarse a `localhost` del ordenador del
desarrollador. Por tanto, para que la versión publicada funcione, el backend
también debe estar desplegado en una URL pública. Configura entonces el CORS
del backend incluyendo el frontend local y el dominio de Vercel:

```text
APP_CORS_ALLOWED_ORIGINS=http://localhost:5173,https://tu-proyecto.vercel.app
```

Las plantillas de configuración están disponibles en
[`frontend/.env.example`](frontend/.env.example) y
[`frontend/.env.production.example`](frontend/.env.production.example).

Backend REST para gestionar ingresos, gastos, pagos programados y objetivos,
conectado a PostgreSQL de Supabase.

## Puesta en marcha

1. Configura las variables de entorno del backend:

```text
SUPABASE_DB_URL=jdbc:postgresql://<host>:5432/postgres?sslmode=require
SUPABASE_DB_USER=postgres
SUPABASE_DB_PASSWORD=<database-password>
APP_CORS_ALLOWED_ORIGINS=http://localhost:3000,http://localhost:5173
```

La plantilla está disponible en
[`backend/.env.example`](backend/.env.example). No subas un archivo `.env` con
la contraseña al repositorio.

En PowerShell, define las variables en la misma terminal desde la que arrancarás
Maven:

```powershell
$env:SUPABASE_DB_URL = "jdbc:postgresql://db.<project-ref>.supabase.co:5432/postgres?sslmode=require"
$env:SUPABASE_DB_USER = "postgres"
$env:SUPABASE_DB_PASSWORD = "tu-contraseña-de-base-de-datos"
```

3. Inicia la API conectada a Supabase desde `backend`:

```text
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=supabase"
```

Al arrancar con el perfil `supabase`, el backend ejecuta `schema.sql` antes de
validar las entidades JPA. El script es idempotente, por lo que también crea las
tablas bancarias que falten en una base existente. La API queda disponible en
`http://localhost:8080`.

### Publicar el backend en Render

Render es una opción sencilla para publicar esta API. Crea un **Web Service**
desde el repositorio y configura:

```text
Root Directory: backend
Runtime: Java
Build Command: ./mvnw clean package -DskipTests
Start Command: java -jar target/backend-0.0.1-SNAPSHOT.jar
```

Añade estas variables de entorno en Render:

```text
SPRING_PROFILES_ACTIVE=supabase
SUPABASE_DB_URL=jdbc:postgresql://<host>:5432/postgres?sslmode=require
SUPABASE_DB_USER=postgres
SUPABASE_DB_PASSWORD=<database-password>
JPA_DDL_AUTO=validate
APP_CORS_ALLOWED_ORIGINS=http://localhost:5173,https://tu-proyecto.vercel.app
JWT_SECRET=<base64-random-secret-at-least-32-bytes>
JWT_EXPIRATION=PT1H
COOKIE_SECURE=true
COOKIE_SAME_SITE=None
ENABLE_BANKING_APP_ID=<enable-banking-app-id>
ENABLE_BANKING_PRIVATE_KEY_PATH=<mounted-secret-file-path>
ENABLE_BANKING_REDIRECT_URL=https://<backend-host>/api/v1/banking/enablebanking/callback
ENABLE_BANKING_FRONTEND_RETURN_URL=https://<frontend-host>
BANK_DATA_ENCRYPTION_KEY=<base64-random-32-byte-key>
```

Render proporciona automáticamente la variable `PORT`; el backend ya está
preparado para escucharla y mantiene `8080` como puerto local por defecto.
Si cambias la URL de Render, actualiza el destino del `rewrite` en
`frontend/vercel.json`.

Genera `JWT_SECRET` como una clave aleatoria de al menos 32 bytes codificada
en Base64 y configúrala solo como variable secreta del servicio backend; no la
incluyas en el repositorio ni en variables `VITE_*`. `COOKIE_SECURE=true` y
`COOKIE_SAME_SITE=None` solo son necesarios si algún frontend llama al backend
directamente desde otro dominio; con el proxy de Vercel basta `Lax`, aunque se
recomienda `COOKIE_SECURE=true` en producción. Limita `APP_CORS_ALLOWED_ORIGINS` a los
orígenes exactos de los frontends autorizados.

### Enable Banking (solo lectura)

La app permite consultar entidades disponibles, iniciar el consentimiento en el
banco, mostrar cuentas/saldos y consultar movimientos recientes. El usuario
autoriza el acceso directamente con su entidad; la aplicación no recibe sus
credenciales bancarias. No se inician pagos. Con "Sincronizar"
(`POST /api/v1/banking/connections/<id>/sync`) se importan los movimientos
contabilizados de los últimos 90 días a la tabla `transactions` con origen
`BANK` (sin duplicar) y se guarda el saldo de las cuentas, para que las
estadísticas combinen efectivo y banco (`GET /api/v1/summary?source=CASH|BANK`).

1. Crea una aplicación en el [panel de Enable Banking](https://enablebanking.com/cp/applications)
   y registra el certificado público. Enable Banking proporciona el `app_id`.
   Para empezar, registra la aplicación en `SANDBOX`; el uso en producción
   requiere la activación del proveedor y cumplir sus requisitos de privacidad
   y contrato.
2. Desde un directorio seguro fuera del repositorio, genera una clave RSA
   privada y el certificado público. La clave privada debe permanecer
   únicamente en el backend:

   ```text
   openssl genrsa -out enablebanking-private.key 4096
   openssl req -new -x509 -days 365 -key enablebanking-private.key -out public.crt -subj "/CN=gestion-finanzas"
   openssl rand -base64 32
   ```

   Sube `public.crt` al panel. La última orden genera `BANK_DATA_ENCRYPTION_KEY`;
   guarda el resultado como secreto independiente de la contraseña de Supabase
   y de la clave privada.
3. Registra como URL de retorno la URL pública del backend terminada en
   `/api/v1/banking/enablebanking/callback`. Para desarrollo local usa
   `http://localhost:8080/api/v1/banking/enablebanking/callback` si el entorno
   del proveedor permite localhost.
4. Configura en el backend `ENABLE_BANKING_APP_ID`,
   `ENABLE_BANKING_PRIVATE_KEY_PATH`, `ENABLE_BANKING_REDIRECT_URL`,
   `ENABLE_BANKING_FRONTEND_RETURN_URL` y `BANK_DATA_ENCRYPTION_KEY`. En
   Render monta la clave privada como archivo secreto y configura su ruta; no
   pongas la clave privada ni `BANK_DATA_ENCRYPTION_KEY` en el frontend, en
   `VITE_*` ni en `frontend/.env`.
5. Al redeplegar, el backend ejecuta `schema.sql` y crea las tablas que falten
   antes de iniciar JPA. No es necesario ejecutar el script manualmente en
   Supabase.

El identificador de sesión de Enable Banking se guarda cifrado con AES-256-GCM;
la clave de cifrado se configura por separado de la base de datos. Cuentas,
saldos y movimientos se consultan en vivo y no se persisten en la aplicación.
En producción, las comunicaciones deben ir por HTTPS. Conserva una copia
segura y estable de `BANK_DATA_ENCRYPTION_KEY`: si se pierde o se cambia sin
volver a cifrar los datos, las sesiones guardadas no se podrán descifrar. Al
desconectar, se cierra la sesión del proveedor y se elimina el registro local.
El consentimiento solicitado dura 90 días; si el banco lo revoca o caduca, hay
que volver a enlazar la cuenta. Las solicitudes se firman en el backend con JWT
RS256, conforme a la
[documentación de Enable Banking](https://enablebanking.com/docs/api/reference/).

## App Android

El cliente Android está en [`mobile/`](mobile/). Ábrelo con Android Studio y
espera a que Gradle sincronice las dependencias. Para el emulador Android, la
app apunta por defecto a `http://10.0.2.2:8080`, que representa el
`localhost` del ordenador donde se ejecuta el backend. Si usas un teléfono
físico, conecta ambos dispositivos a la misma red Wi-Fi y genera la app pasando
la IP local del ordenador:

```powershell
cd mobile
.\gradlew.bat :app:installDebug -PapiBaseUrl=http://192.168.1.38:8080/api/v1/
```

Sustituye `192.168.1.38` por la IP local del ordenador. Si no conecta, permite
el puerto TCP `8080` en el firewall de Windows.

El perfil `supabase` ejecuta
[`backend/src/main/resources/schema.sql`](backend/src/main/resources/schema.sql)
antes de iniciar JPA y luego usa `ddl-auto=validate` para comprobar que las
entidades coinciden con la base de datos. El script es idempotente: crea las
tablas e índices que falten, normaliza el tipo de país de las conexiones
bancarias existentes y registra el saldo inicial de objetivos que todavía no
tengan movimientos.

## Autenticación y API

La API usa JWT con cuentas almacenadas en la tabla `public.users` (no
`auth.users` de Supabase). En web, `POST /api/v1/auth/register` y
`POST /api/v1/auth/login` aceptan JSON con `name`, `email` y `password`
(registro), o `email` y `password` (inicio de sesión), y establecen la cookie
`FINANCE_SESSION` como `HttpOnly`. El frontend obtiene el token CSRF de
`GET /api/v1/auth/csrf` y lo envía en `X-XSRF-TOKEN` al hacer escrituras;
`GET /api/v1/auth/me` devuelve la cuenta actual y `POST /api/v1/auth/logout`
borra la cookie.

Android usa `POST /api/v1/auth/mobile/register` o
`POST /api/v1/auth/mobile/login`; la respuesta incluye `accessToken`, que se
envía como `Authorization: Bearer <token>`. La app cifra el token localmente
con AES-GCM y Android Keystore.

Todas las rutas de datos requieren autenticación. El backend obtiene el UUID
del usuario del JWT y no acepta `userId` del cliente para determinar la
propiedad de los datos. Configura `JWT_SECRET` antes de iniciar el backend
local; debe ser Base64 con al menos 32 bytes decodificados. En local, las
cookies usan `COOKIE_SECURE=false` y `COOKIE_SAME_SITE=Lax`; en producción
configura los valores indicados en la sección de Render.

### Recuperar la contraseña

En la pantalla de inicio de sesión, "¿Olvidaste tu contraseña?" llama a
`POST /api/v1/auth/password/forgot` con `email`. Siempre responde `204` (exista o
no la cuenta) y, si existe, envía un enlace `APP_FRONTEND_URL/#reset=<token>` de
un solo uso que caduca en 30 minutos (máximo uno por minuto). La nueva contraseña
se guarda con `POST /api/v1/auth/password/reset` (`token`, `password`). En la
base de datos solo se guarda el hash del token.

El correo se envía con la API HTTP de [Brevo](https://www.brevo.com/): el plan
gratuito de Render bloquea los puertos SMTP. Configura en Render
`BREVO_API_KEY`, `MAIL_FROM_EMAIL` (un remitente verificado en Brevo),
`MAIL_FROM_NAME` y `APP_FRONTEND_URL` (la URL pública del frontend). En local,
sin Brevo, `MAIL_LOG_RESET_LINKS=true` escribe el enlace en el log; no lo
actives en producción.

### Avisos por correo

En **Ajustes** cada usuario activa (están desactivados por defecto):

- **Resumen diario** a las 8:00 (hora de España): gastos e ingresos de ayer,
  acumulado del mes (el día 1, el cierre del mes anterior), saldos y pagos
  vencidos o de los próximos 7 días. Antes de generarlo se sincroniza el banco.
- **Alertas de pagos programados**: N días antes (configurable, 3 por defecto),
  el mismo día y, en pagos únicos, el día después de vencer. Si el resumen está
  activado, las alertas van dentro del resumen.

Cada correo incluye un enlace de baja (`#unsubscribe=...`) que pide confirmar
con un botón. El envío lo lanza el workflow
`.github/workflows/daily-notifications.yml` (el plan gratuito de Render duerme
el servicio) llamando a `POST /api/v1/internal/jobs/daily-notifications` con la
cabecera `X-Jobs-Secret`. Configura:

- En Render: `JOBS_SECRET` (genérala con `openssl rand -base64 32`).
- En GitHub → Settings → Secrets and variables → Actions: `BACKEND_URL` (la URL
  de Render, sin `/api/v1`) y `JOBS_SECRET` (el mismo valor).

Para probarlo, ejecuta el workflow a mano desde la pestaña Actions marcando
"Enviar aunque no sean las 8:00". Cada correo se registra en `notification_log`,
así que repetir la ejecución el mismo día no duplica envíos.

La cookie se elimina al cerrar sesión, pero los JWT Bearer ya emitidos no se
revocan en el servidor: siguen siendo válidos hasta `JWT_EXPIRATION` (por
defecto, una hora). No habilites integraciones bancarias reales hasta definir
un mecanismo de revocación/renovación adecuado.

### Movimientos, categorías y resumen

- `GET /api/v1/transactions` lista los movimientos del usuario.
- `POST /api/v1/transactions` crea un movimiento con `type` (`INCOME` o
  `EXPENSE`), `amount`, `category`, `description` y `occurredAt` (ISO-8601).
- `DELETE /api/v1/transactions/<id>` elimina un movimiento propio.
- `GET /api/v1/categories` devuelve categorías generales y personalizadas;
  `POST /api/v1/categories` crea una categoría con `name`.
- `GET /api/v1/summary?from=<ISO-8601>&to=<ISO-8601>` devuelve ingresos,
  gastos, balance y totales agrupados por categoría. El intervalo incluye
  `from` y excluye `to`.

Las categorías generales iniciales son Coche, Facturas, Gasolina, Alimentación,
Ocio, Electrónicos y Otros. El esquema está en
[`backend/src/main/resources/schema.sql`](backend/src/main/resources/schema.sql).

### Pagos programados y objetivos

- `GET /api/v1/scheduled-payments` lista los próximos pagos.
- `POST /api/v1/scheduled-payments` crea un pago con `name`, `amount`,
  `category`, `nextDueDate` (`YYYY-MM-DD`) y `frequency` (`ONCE`, `WEEKLY` o
  `MONTHLY`).
- `DELETE /api/v1/scheduled-payments/<id>` elimina un pago propio.
- `GET /api/v1/goals` lista los objetivos.
- `POST /api/v1/goals` crea un objetivo con `name`, `targetAmount`,
  `savedAmount` y una `deadline` opcional (`YYYY-MM-DD`).
- `PUT /api/v1/goals/<id>` actualiza un objetivo.
- `GET /api/v1/goals/<id>/contributions` lista el historial de aportaciones
  ordenado de más reciente a más antiguo.
- `POST /api/v1/goals/<id>/contributions` añade una aportación con `amount`
  positivo y `note` opcional; el saldo y el registro se guardan juntos y no se
  permite superar el importe objetivo.
- `DELETE /api/v1/goals/<id>` elimina un objetivo propio.

### Cuentas bancarias

- `GET /api/v1/banking/aspsps?country=ES` devuelve entidades con soporte AIS
  para el país solicitado.
- `POST /api/v1/banking/authorizations` recibe `aspspName` y `country` y
  devuelve la URL a la que se redirige al usuario para dar su consentimiento.
- `GET /api/v1/banking/connections` consulta las cuentas y saldos de las
  conexiones propias.
- `GET /api/v1/banking/connections/<id>/transactions?accountUid=<uid>&from=<date>&to=<date>`
  devuelve movimientos del intervalo solicitado (por defecto, los últimos 30
  días).
- `DELETE /api/v1/banking/connections/<id>` revoca la sesión y desconecta la
  cuenta.

El callback de Enable Banking usa un `state` aleatorio de un solo uso y es la
única ruta bancaria pública; las demás requieren la sesión JWT del usuario.
Los movimientos de banco no se mezclan con el libro manual ni se guardan en la
base de datos.
