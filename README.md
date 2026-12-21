# Tempo

Containerized Java 21 background service and job runner supervised by `supervisord`.

## Build and run

Run `mvn package` to build the executable fat JAR, then start it with:

```bash
java -jar target/tempo.jar
```

## Open in IntelliJ IDEA
1. Unzip `tempo.zip`.
2. In IntelliJ IDEA, select **Open** and choose the `tempo/pom.xml` file (or the `tempo` folder).
3. Select **Open as Project** and ensure JDK 21 is configured under **File > Project Structure**.

## Build and Push via GitHub Actions
1. Create a new GitHub repository and push this folder to the `main` branch.
2. GitHub Actions will run `.github/workflows/docker-build.yml`, build `target/tempo.jar`, and push the container image to `ghcr.io/<owner>/<repo>:latest`.

## Test in GitHub Codespaces (Without Local Docker)
1. On GitHub, open **Code > Codespaces > Create codespace on main**.
2. Run:
   ```bash
   mvn package -DskipTests
   docker compose up -d --build
   docker compose logs -f
   ```
3. Test automatic restart:
   ```bash
   docker exec tempo pkill -9 -f tempo.jar
   docker compose logs --tail=20
   ```
