# Gestión de finanzas

## Frontend web

El dashboard de pruebas está en [`frontend/`](frontend/). Para iniciarlo:

```text
cd frontend
npm install
npm run dev
```

Abre `http://localhost:5173`. El campo **ID de usuario** usa por defecto un UUID
de demostración; permite cambiarlo para probar usuarios distintos. El backend
debe estar iniciado en `http://localhost:8080`.

Backend REST para gestionar ingresos y gastos, conectado a PostgreSQL de Supabase.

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

El perfil `supabase` usa `ddl-auto=validate`: comprueba que las tablas existen,
pero no modifica la base de datos. Ejecuta primero
[`backend/src/main/resources/schema.sql`](backend/src/main/resources/schema.sql)
en el SQL Editor de Supabase.

## API inicial

Los movimientos pertenecen a un usuario de Supabase Auth mediante `userId`. En esta
primera versión se recibe como parámetro provisional; antes de publicar la API hay
que reemplazarlo por el `sub` del JWT validado por Spring Security.

- `GET /api/v1/transactions?userId=<uuid>` lista movimientos.
- `POST /api/v1/transactions` crea un movimiento:

```json
{
  "userId": "00000000-0000-0000-0000-000000000001",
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
