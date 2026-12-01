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
2. Configura la variable de entorno `VITE_API_URL` para los entornos
   **Production** y **Preview** con la URL pública del backend, por ejemplo:
   `https://api.ejemplo.com/api/v1`.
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

1. En Supabase, abre el SQL Editor y ejecuta `backend/src/main/resources/schema.sql`.
2. Configura las variables de entorno del backend:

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

La API queda disponible en `http://localhost:8080`.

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
```

Render proporciona automáticamente la variable `PORT`; el backend ya está
preparado para escucharla y mantiene `8080` como puerto local por defecto.
Después del despliegue, usa la URL pública de Render terminada en
`/api/v1` como `VITE_API_URL` en Vercel.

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

El perfil `supabase` usa `ddl-auto=validate`: comprueba que las tablas existen,
pero no modifica la base de datos. Ejecuta primero
[`backend/src/main/resources/schema.sql`](backend/src/main/resources/schema.sql)
en el SQL Editor de Supabase. Si ya tenías una base de datos, vuelve a ejecutar
el script para crear el historial de aportaciones y registrar el saldo inicial
existente de los objetivos que todavía no tengan movimientos.

## API inicial

Los movimientos pertenecen a una cuenta de la tabla `users`. Las claves foráneas
de `transactions.user_id` y `categories.user_id` impiden guardar datos para un
usuario inexistente y eliminan sus datos asociados al borrar la cuenta.

- `GET /api/v1/transactions?userId=<uuid>` lista movimientos.
- `POST /api/v1/transactions` crea un movimiento:

```json
{
  "userId": "<id-generado-al-registrarse>",
  "type": "EXPENSE",
  "amount": 25.50,
  "category": "Alimentación",
  "description": "Comida",
  "occurredAt": "2026-11-08T10:00:00Z"
}
```

- `DELETE /api/v1/transactions/<id>?userId=<uuid>` elimina un movimiento.

`INCOME` representa un ingreso y `EXPENSE` un gasto. La autenticación con Supabase Auth y la obtención del `userId` desde el JWT deben añadirse antes de publicar la API; no se debe confiar en un `userId` enviado por un cliente no autenticado.

### Categorías y resumen

- `GET /api/v1/categories?userId=<uuid>` devuelve categorías generales y personalizadas.
- `POST /api/v1/categories` crea una categoría personalizada:

```json
{
  "userId": "00000000-0000-0000-0000-000000000001",
  "name": "Viajes"
}
```

- `GET /api/v1/summary?userId=<uuid>&from=<ISO-8601>&to=<ISO-8601>` devuelve
  ingresos, gastos, balance y totales agrupados por categoría para alimentar
  gráficas. El intervalo incluye `from` y excluye `to`.

Las categorías generales iniciales son Coche, Facturas, Gasolina, Alimentación,
Ocio, Electrónicos y Otros. El esquema está en
[`backend/src/main/resources/schema.sql`](backend/src/main/resources/schema.sql).

### Pagos programados y objetivos

- `GET /api/v1/scheduled-payments?userId=<uuid>` lista los próximos pagos.
- `POST /api/v1/scheduled-payments` crea un pago con `name`, `amount`,
  `category`, `nextDueDate` (`YYYY-MM-DD`) y `frequency` (`ONCE`, `WEEKLY` o
  `MONTHLY`).
- `DELETE /api/v1/scheduled-payments/<id>?userId=<uuid>` elimina un pago.
- `GET /api/v1/goals?userId=<uuid>` lista los objetivos.
- `POST /api/v1/goals` crea un objetivo con `name`, `targetAmount`,
  `savedAmount` y una `deadline` opcional (`YYYY-MM-DD`).
- `GET /api/v1/goals/<id>/contributions?userId=<uuid>` lista el historial de
  aportaciones del objetivo, ordenado de más reciente a más antiguo.
- `POST /api/v1/goals/<id>/contributions?userId=<uuid>` añade una aportación
  con `amount` positivo y `note` opcional; el saldo y el registro se guardan
  juntos y no se permite superar el importe objetivo. Después de crear un
  objetivo, el saldo solo se cambia mediante aportaciones para mantener
  coherente el historial.
- `DELETE /api/v1/goals/<id>?userId=<uuid>` elimina un objetivo.
