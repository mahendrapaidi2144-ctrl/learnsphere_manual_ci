# LearnSphere

A small online-course platform (Java 21, Servlet 6, WAR) built to teach CI/CD **by hand**:
Git → Maven → Trivy → SonarQube Quality Gate → Nexus → Tomcat, with no Jenkins or GitHub Actions.

👉 **Start here: [docs/LAB-GUIDE.md](docs/LAB-GUIDE.md)**

## Quick facts

| | |
|---|---|
| Build | `mvn clean verify` → `target/learnsphere.war` |
| Runs on | Tomcat **10.1+** on **Java 21** |
| URL | `http://<server>:8080/learnsphere/` |
| Health | `/learnsphere/health` → status, version, build number, Git commit |
| API | `/learnsphere/api/courses?q=&category=&level=`, `/api/courses/{id}`, `/api/stats` |
| Tests | JUnit 6, JaCoCo coverage ≈ 98% |
| Runtime dependencies | none (the servlet API is provided by Tomcat) |

## Scripts

| Script | Runs on | Purpose |
|---|---|---|
| `scripts/maven-settings.xml` | Server1 | template for `~/.m2/settings.xml` (Nexus credentials from env vars) |
| `scripts/deploy-to-tomcat.sh <version>` | Server2 | deploy or roll back a version from Nexus |
| `scripts/pipeline.sh` | Server1 | the full pipeline, stage by stage, stopping at the first failure |
