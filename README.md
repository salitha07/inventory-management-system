# Bajaj Inventory Management System

A database-driven web application for managing
inventory, purchases, sales and customers
at a Bajaj spare parts shop.

## Technologies

### Frontend
- React
- Vite
- Axios
- React Router

### Backend
- Java 21
- Spring Boot
- Spring Data JPA
- Spring Security
- JWT Authentication

### Database
- PostgreSQL
- Flyway

## Project Structure

- frontend: React application
- backend: Spring Boot application
- database: Database documentation
- docs: Project documentation

## Local development login

Each developer uses their own PostgreSQL database, so registered users are not
shared between laptops. To create the same local development administrator on
each machine:

1. Create a PostgreSQL database named `inventory_db` and note the password for
   the local `postgres` user.
2. From the `backend` directory, activate the `dev` Spring profile and start
   the backend. On Windows PowerShell:

   ```powershell
   $env:DB_PASSWORD = "your-local-postgres-password"
   .\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=dev"
   ```

   On macOS or Linux:

   ```sh
   DB_PASSWORD="your-local-postgres-password" ./mvnw spring-boot:run \
     -Dspring-boot.run.profiles=dev
   ```

   Flyway applies the existing migrations, including the predefined `ADMIN`
   role. The dev-only bootstrap then creates the local administrator if that
   email is not already registered.
3. Start the frontend as usual (`npm install`, then `npm run dev` from
   `frontend`) and sign in with:

   - Email: `dev.admin@bajaj.example`
   - Password: `Bajaj-Local-Dev-Admin-2026!`

These credentials and the default JWT signing key are only loaded when the
explicit `dev` profile is active. The password is BCrypt-hashed before it is
stored. The bootstrap does not reset or replace an existing account's password.
To use different shared local credentials, set `DEV_ADMIN_EMAIL`,
`DEV_ADMIN_NAME`, and `DEV_ADMIN_PASSWORD` to the same values for each developer.
Do not use the dev profile or its credentials in production; production must
provide its own `JWT_SECRET` and initial administrator configuration.
