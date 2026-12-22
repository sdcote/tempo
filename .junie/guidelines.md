## Operational Guidelines
* Only generate code in this project directory.
* Follow this project's existing conventions and patterns.

## Design Goals
* This project is designed to run continually in a Docker container.
* This project builds a Docker image that is designed to run on any host operating system that supports Docker.
* This project will be built using GitHub Actions.

## External Dependencies and Utilities
* This project relies on a local shared utility library located at the relative path: `../commons/`
* Before generating any new helper methods, string formatters, or UI component factories, analyze the source files located in `../commons/src/main/java/`.
* Reuse existing utility classes from that directory instead of writing redundant logic.
* Refer to the `../commons/docs/` directory for more insights how to use the classes in the Commons project.

## Architectural and Coding Style Models

### Design Patterns & Design Principles
* Use the Singleton pattern for managing database connections.
* Implement the Repository pattern for encapsulating database access logic.
* Use the Factory pattern for creating database objects.
* Use the Builder pattern for constructing complex objects.
* Use the Observer pattern for notifying observers of changes to the database.
* Do not use positional command line arguments. Use one of the `ArgumentParser` implementations (e.g., `PosixParser`) in the `coyote.commons.cli` package of the `commons` repository to parse command line arguments.

### Code Style and Conventions
* Mimic the naming conventions, logging configurations, and Java 26 idiomatic patterns established in the `../commons/` repository.
* Use Clean Code principles and practices as published by Robert C. Martin.
* Create static constants whenever possible for string literals and other values that are used multiple times throughout the code.
* Generate Javadoc for all methods public and private
* Generate comments within the code to explain complex logic or non-obvious decisions.

### Unit Testing
* All generated code must contain full unit testing coverage
* All unit tests must be written in JUnit 6
* Use Mockito 5 in Unit tests when appropriate.

## Documentation
* Generate usage (operator/user) documentation for all configurable elements of the application.
* Write clear and concise documentation for all configurable elements of the application.
* Use Markdown format for documentation.
* Include examples and usage instructions wherever possible.
* Use the conventions and style guidelines established in the `../commons/` repository (`docs/` subdirectory) for documentation.
