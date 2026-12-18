# ecordel-restapi - AGENTS Guide

## Project Purpose
Spring Boot REST API that serves cordel and frontend data for web and mobile clients.

## Tech Stack
- Java 25
- Spring Boot 4
- Spring Web / Validation / Security / OAuth2 Resource Server
- Spring Data JPA
- Flyway
- PostgreSQL
- Maven
- Testcontainers (integration tests)

## Deployment
- Production deployment target: Heroku.
- Ensure environment variables and profile-specific settings match Heroku runtime expectations.
- New Relic agent artifacts are handled in build packaging.

## Logical Design
- Whenever possible related classes should be in the same java package.
- Package by feature/domain is preferred.
- If a new package should be crated, ask the user if it agrees and suggest a name.

## Key Commands
- Build: `mvn clean package`
- Run tests: `mvn test`
- Run local API (local profile):
  - `mvn spring-boot:run -Dspring-boot.run.profiles=local`

## Local Dependencies
- Java 25
- Maven 3.9+
- Docker 20+

## Local Database
- Start PostgreSQL via compose: `docker compose up -d`
- Development data can be seeded using `src/test/resources/db/data/data.sql`.
- Local DB state is persisted under `tmp` (delete folder to reset).

## API Contract
- OpenAPI spec: `openapi.yaml`
- Keep API contract updated when changing endpoints, payloads, status codes, or auth behavior.

## Consumer Repositories
- Web consumer: `../ecordel-frontend`
- Mobile consumer: `../ecordel-mobile`
- Coordinate breaking API changes with both consumers.

## Quality and Security
- Checkstyle uses Google Java Style.
- Dependency checks run in Maven verify phase.
- If there is duplicated code, eliminate it and reuse.
- If there is a simpler way to do something or the code could be written with fewer lines, rewrite it.

## New files

Everytime you craete a new file consider that all Java files created in this repo SHOULD have a license notice at the begining.
Here is an example of it.
```java
/*
 * Copyright <CURRENT-YEAR> Projeto e-cordel (http://ecordel.com.br)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *  http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 */
```
