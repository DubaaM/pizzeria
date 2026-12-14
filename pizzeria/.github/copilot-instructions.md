# Project rules: Slovak pizzeria (Spring Boot MVC + Thymeleaf)

## Stack
Java 21, Maven, Spring Boot (use the version in pom.xml and no APIs deprecated or removed in it), Spring MVC, Thymeleaf, Spring Data JPA, Spring Security (session + cookie), Bean Validation, MySQL. No Lombok, no REST-only SPA, no new dependencies without asking.

## Architecture
- Base package: sk.ukf.pizzeria, with config, controller, service, repository, entity, dto, mapper, exception.
- Controller -> Service -> Repository. Business rules and @Transactional only in services. Constructor injection.
- Forms bind to DTOs with Bean Validation, never to entities.
- spring.jpa.open-in-view=false: services return DTOs; load relations with fetch joins or @EntityGraph.

## Database
- db/create_script.sql is the single source of truth. Never change the schema and keep ddl-auto=validate. If the schema seems wrong, stop and tell me.
- Money is BigDecimal (HALF_UP, 2 decimals). Enums use EnumType.STRING. Relations are LAZY. No cascade towards Pizza, AppUser or Ingredient.

## Language
- Code, comments and database names in English. Every UI text and validation message in Slovak.

## Security
- Scope: roles CUSTOMER, COOK (also manager), COURIER. No admin, guest ordering, e-mail, upload or pagination.
- Never trust the client for price, role, status or user id. Take the user from the session.
- Ownership checks in the query (findByIdAndUserId), foreign resources give 404.
- URL rules in SecurityFilterChain AND @PreAuthorize on services.
- CSRF stays enabled. State changes are POST only. Use th:text, never th:utext.

## How to work
- Do only the step I ask for. First list the files you will create or change and wait for my OK.
- No TODOs or placeholder code. The project must compile and start after every step.
- After the step, explain in Hungarian what you did and how I can test it.
