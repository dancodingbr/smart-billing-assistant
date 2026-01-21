# Gemini Project Context: Smart Billing Assistant

### Project Overview

This project, "Smart Billing Assistant," is designed to function as an AI-powered telecom customer support agent. It employs a polyglot architecture that combines a high-performance Java backend with a Python-based "Intelligence Layer" for Large Language Model (LLM) orchestration.

**Core Components:**

*   **Python Intelligence Layer (The "Brain"):** A FastAPI service built with LangChain that orchestrates tasks. It will use "Tools" that make REST calls to the Java microservices to retrieve information and perform actions.
*   **Java Microservices (The "Body"):**
    *   **Billing Service:** A Spring Boot application using Spring WebFlux for reactive handling of billing and invoice data, persisted in a PostgreSQL database.
    *   **(Future) Provisioning Service:** A Spring Boot app to handle plan upgrades/downgrades.
*   **Containerization:** Both the Python and Java services are intended to be containerized using Docker, facilitating a DevOps mindset and ensuring consistent deployment environments.

The system is designed for the agent to be the primary interface, coordinating with the backend services to fulfill user requests related to billing and account management.

### Building and Running

*TODO: This section contains inferred commands based on the project plan. These should be verified and updated as the services are implemented.*

The project consists of multiple services that need to be run, likely via Docker Compose for a complete end-to-end environment.

**1. Java Billing Service**

*   **Technology:** Spring Boot with Maven or Gradle.
*   **To Run Locally (example):**
    ```bash
    # Using Maven
    cd billing-service
    mvn spring-boot:run

    # Using Gradle
    cd billing-service
    ./gradlew bootRun
    ```
*   **To Build Docker Image:**
    ```bash
    cd billing-service
    docker build -t billing-service .
    ```

**2. Python AI Agent**

*   **Technology:** FastAPI with Uvicorn.
*   **To Run Locally:**
    ```bash
    cd python-agent
    # Assuming the main file is main.py and the app is named 'app'
    uvicorn main:app --reload
    ```
*   **To Build Docker Image:**
    ```bash
    cd python-agent
    docker build -t python-agent .
    ```

### Development Conventions

*   **API:** Services communicate via RESTful APIs. The Java services should expose a clean, well-documented API (e.g., using OpenAPI/Swagger) for the Python agent to consume.
*   **Reactive Programming:** The `billing-service` will use Spring WebFlux, indicating a preference for a reactive, non-blocking programming model on the Java side to handle high-volume requests efficiently.
*   **Agentic Workflow:** The AI component is built as a ReAct (Reasoning and Acting) agent using LangChain, which uses tools to interact with its environment (the Java APIs).
*   **Database:** The primary database is PostgreSQL.
*   **Observability:** The future plan includes integrating LangSmith for tracing the Python agent and Micrometer for metrics in the Java services.
