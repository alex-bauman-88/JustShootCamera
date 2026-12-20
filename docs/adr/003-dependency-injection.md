# ADR-003: Dependency Injection

* Status: Accepted
* Date: 2026-09-14

## Context

JustShootCamera is a Kotlin Multiplatform application. Android phones are the current product target. iOS is planned for a later release.

The application needs a consistent way to construct and connect dependencies across shared and platform-specific code.

The DI solution should:

* work with Kotlin Multiplatform;
* support Android and future iOS;
* keep dependencies explicit;
* keep business logic independent from the DI framework;
* remain easy to test;
* scale as the application grows.

## Decision

Use **Koin with Koin Compiler Plugin** as the dependency injection solution.

The following rules apply:

* use constructor injection by default;
* use explicit Koin `module { ... }` declarations;
* use Compiler Plugin DSL such as `single<SomeType>()` where appropriate;
* keep shared dependencies in common Koin modules;
* keep platform-specific implementations in platform-specific modules;
* compose the complete dependency graph at application entry points;
* domain and business logic must not depend on Koin APIs;
* do not use `KoinComponent` in business logic;
* do not use `get()` or `inject()` as a service locator inside use cases, repositories, or services;
* do not use Koin Annotations;
* do not use KSP for Koin;
* do not use component scanning or automatic discovery.

Koin is used as a **composition mechanism**, not as an application API.

Application classes should remain ordinary Kotlin classes:

```kotlin
class CapturePhotoUseCase(
    private val cameraGateway: CameraGateway,
)
```

Koin is responsible only for assembling such objects into the application graph.

## Rationale

### Why Koin

Koin provides a single DI approach that works across Kotlin Multiplatform targets and lets Android and future iOS use the same DI approach.

It also reduces manual object-graph wiring as the application grows.

### Why Koin Compiler Plugin

The Compiler Plugin provides compile-time analysis of dependency definitions and reduces DI boilerplate.

It allows concise declarations such as:

```kotlin
single<CameraRepositoryImpl>()
```

while still keeping registrations explicit inside Koin modules.

### Why constructor injection

Constructor injection makes dependencies visible in the class API, keeps classes easy to instantiate in tests, and avoids coupling application code to Koin.

### Why explicit modules

Explicit modules make the dependency graph easier to inspect and understand.

The project will not rely on annotations, component scanning, or automatic discovery because the added implicit behavior is not necessary for this application.

## Alternatives Considered

### Manual DI

Manual DI would provide maximum transparency and compile-time safety without an external framework.

It was rejected because the application is expected to grow beyond the MVP, making manual composition increasingly verbose.

### Classic Koin without Compiler Plugin

Classic Koin would also work, but more dependency errors would be detected at runtime and additional wiring would be required.

The Compiler Plugin provides a better balance of explicit configuration and compile-time validation.

### Platform-specific DI

Using Android-specific solutions such as Hilt would require a separate DI approach for future iOS.

This would unnecessarily fragment the architecture.

## Consequences

### Positive

* one DI approach across platforms;
* compile-time dependency analysis;
* less manual wiring;
* dependencies remain explicit through constructors;
* business logic stays independent from Koin;
* classes remain easy to unit test;
* future platform implementations can be substituted cleanly.

### Negative

* Koin becomes an external project dependency;
* the build uses an additional compiler plugin;
* developers need to understand both constructor injection and Koin module configuration.

## Revisit This Decision When

Reconsider this decision if:

* Koin causes significant multiplatform compatibility problems;
* DI configuration becomes difficult to maintain;
* the compiler plugin becomes unstable or incompatible with the project toolchain;
* another approach would materially simplify the architecture.
