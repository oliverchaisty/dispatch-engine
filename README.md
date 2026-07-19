# CityRescue Dispatch Engine

CityRescue is a deterministic simulation engine for emergency resource dispatch.
The engine models a city grid, response stations, response units, and incidents.
The engine assigns units to incidents. The engine advances the simulation in
discrete time steps. Each time step is called a tick.

## Why this project matters

Real operations teams must assign limited resources to competing demands.
Examples include emergency response, logistics, and infrastructure management.
Good decisions in these domains follow clear rules. The rules must produce
the same result every time, given the same input. This property is called
determinism. Determinism makes a system auditable. An auditable system lets
an operator trace each decision back to a specific rule.

This project shows a small, self-contained model of that kind of system.
The model separates three concerns:

1. **The domain model.** Stations, units, and incidents are distinct entities.
   Each entity has a clear set of valid states and valid transitions.
2. **The allocation logic.** The dispatch algorithm assigns the best available
   unit to each incident. The algorithm uses explicit, ordered tie-break rules.
3. **The simulation clock.** The tick method advances all entities by one time
   step, in a fixed and documented order.

This separation keeps the rules easy to test, easy to audit, and easy to extend.

## Domain model

The system tracks four kinds of entity.

| Entity | Description |
|---|---|
| **Station** | A fixed base location. A station houses units up to a set capacity. |
| **Unit** | A mobile resource. Each unit has a type: ambulance, fire engine, or police car. Each unit type can handle only one incident type. |
| **Incident** | A reported event at a location. Each incident has a type, a severity level, and a status. |
| **Grid** | A 2D map with optional obstacles. The grid governs valid locations and legal moves. |

Each entity type has a strict lifecycle. For example, a unit moves through the
states IDLE, EN_ROUTE, AT_SCENE, and OUT_OF_SERVICE. An incident moves through
the states REPORTED, DISPATCHED, IN_PROGRESS, RESOLVED, and CANCELLED. Invalid
transitions are rejected. The engine reports each rejection with a specific,
typed exception.

## Dispatch algorithm

The `dispatch()` method assigns idle units to reported incidents. The method
uses these rules, in this order:

1. The unit type must match the incident type. For example, only an ambulance
   can respond to a medical incident.
2. The unit must be IDLE and must not be OUT_OF_SERVICE.
3. Among eligible units, the engine selects the unit with the shortest
   Manhattan distance to the incident.
4. If two units have equal distance, the engine selects the unit with the
   lower unit ID.
5. If two units still tie, the engine selects the unit with the lower home
   station ID.

These rules remove ambiguity. Two runs with the same input always produce the
same assignment.

## Simulation loop

The `tick()` method advances the simulation by one time step. Each tick applies
five updates, in this fixed order:

1. The tick counter increases by one.
2. Every EN_ROUTE unit moves one grid cell toward its assigned incident.
3. Units that reach their incident location become AT_SCENE. The linked
   incident becomes IN_PROGRESS.
4. Every AT_SCENE unit's on-scene countdown decreases by one.
5. Incidents whose countdown reaches zero become RESOLVED. The engine
   releases the linked unit back to IDLE, at its current location.

Movement follows a fixed, documented rule. The engine checks four directions
in a fixed order: north, east, south, west. The engine picks the first legal
move that reduces distance to the target. If no such move exists, the engine
picks the first legal move in the fixed order. This rule is simple. This rule
does not perform full pathfinding. An obstacle can cause a unit to take a
longer route.

## Getting started

### Requirements

- Java 17 or later
- Maven 3.8 or later

### Build the project

```bash
mvn -q -DskipTests package
```

### Run the test suite

```bash
mvn test
```

### Run a single test class

```bash
mvn -q -Dtest=DispatchTest test
```

## Project structure

```
src/main/java/cityrescue/
  CityRescue.java         # Public interface for the engine
  CityRescueImpl.java      # Reference implementation
  CityMap.java             # Grid, bounds, and obstacle logic
  Station.java              # Station entity
  Unit.java                 # Abstract base for all unit types
  Ambulance.java             # Concrete unit: handles MEDICAL incidents
  FireEngine.java              # Concrete unit: handles FIRE incidents
  PoliceCar.java                 # Concrete unit: handles CRIME incidents
  Incident.java                   # Incident entity
  enums/                            # Status and type enumerations
  exceptions/                       # Typed, specific exception classes

src/test/java/
  BasicsTest.java           # Grid setup, station creation, validation
  DispatchTest.java          # Allocation tie-break rules
  TickLifecycleTest.java      # Full incident lifecycle over multiple ticks
  OutputFormatTest.java        # Stable, parseable output format
```

## Design principles

- **One interface, one implementation.** `CityRescue` defines the contract.
  `CityRescueImpl` provides the logic. This separation supports future
  alternative implementations, for example a persistence-backed version.
- **Typed exceptions.** Each failure mode has its own exception class, for
  example `InvalidLocationException` and `IDNotRecognisedException`. Callers
  can catch and handle each failure mode separately.
- **No hidden randomness.** Every decision follows an explicit, ordered rule.
  This makes the system fully testable and fully reproducible.
- **Small, focused classes.** Each class has one clear responsibility. The
  `CityMap` class only handles grid geometry. The `Station` class only
  tracks capacity and residency.

## Extending the system

The domain model supports new unit types and new incident types with small,
localized changes:

1. Add a new value to `UnitType` or `IncidentType`.
2. Create a new `Unit` subclass. Implement `canHandle()` and
   `getTicksToResolve()`.
3. Update `CityRescueImpl.addUnit()` to construct the new type.

No change to the dispatch algorithm or the simulation loop is required. The
existing tie-break rules and tick order apply to the new type without
modification.

## Testing approach

The test suite checks four areas: baseline setup and validation, dispatch tie
-break rules, the full tick lifecycle of an incident, and the stability of the
text output format. Each test is deterministic. Each test asserts on exact
state, not on approximate behavior.
