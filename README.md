# IntelliQuery — Intelligent SQL Query Analyzer & Optimization Assistant

## Stack
Java 17, Spring Boot, Maven, REST API, HTML/CSS/JavaScript, SQL.

## What it does
IntelliQuery statically analyzes SELECT/WITH SQL queries and detects common performance anti-patterns such as SELECT *, subqueries, multi-JOIN complexity, potentially expensive filters, ORDER BY without LIMIT, and complex WHERE clauses.

It calculates a transparent 0–100 performance score and produces optimization recommendations.

## Run

### Requirements
- JDK 17+
- Maven 3.9+

Check:
```bash
java -version
mvn -version
```

### Start
From the project root:
```bash
mvn spring-boot:run
```

Open:
```text
http://localhost:8080
```

The default application uses an embedded H2 database for future persistence-ready development, so MySQL is NOT required just to run the analyzer.

## Build JAR
```bash
mvn clean package
java -jar target/intelliquery-1.0.0.jar
```

## MySQL
`database/schema.sql` contains a sample MySQL schema and data. The current analyzer does not execute user SQL against the database; this is intentional to keep the demo safe.

## Interview explanation
"I built IntelliQuery, a Java Spring Boot based static SQL analyzer. It tokenizes and inspects query patterns using a rule engine, extracts metrics such as joins, subqueries and predicates, calculates a weighted performance score, and provides optimization suggestions. I deliberately separated static analysis from real execution because actual query cost depends on the database optimizer, indexes, statistics and data distribution."

## Important limitation
The score is a heuristic, not an actual benchmark. For production-grade performance analysis, integrate EXPLAIN/EXPLAIN ANALYZE and an SQL AST parser.

## Future scope
- JSqlParser / AST-based parsing
- MySQL/PostgreSQL EXPLAIN integration
- Automatic index recommendations
- Query plan visualization
- Query benchmark module
- Authentication and saved projects
