-- PostgreSQL initialization script for DPP system
-- This runs automatically on first container start

-- Enable UUID extension (used as primary keys)
CREATE EXTENSION IF NOT EXISTS "uuid-ossp";

-- Grant all privileges to the app user
GRANT ALL PRIVILEGES ON DATABASE dpp_db TO dpp_user;
GRANT ALL PRIVILEGES ON ALL TABLES IN SCHEMA public TO dpp_user;
GRANT ALL PRIVILEGES ON ALL SEQUENCES IN SCHEMA public TO dpp_user;

-- Note: Spring Boot (Hibernate) creates the actual tables automatically
-- via spring.jpa.hibernate.ddl-auto=update
