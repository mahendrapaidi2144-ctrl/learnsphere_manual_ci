# LearnSphere CI/CD Lab: a pipeline built by hand

Students take a Java web app from Git to a running Tomcat. Every step is a command they type
themselves, with no Jenkins and no GitHub Actions. Once they have done each step by hand, a
CI/CD tool reads as "the same commands, run for you on every commit".

```
                         ┌──────────────── Azure VNet ───────────────────────────────────┐
  GitHub repo            │  Server1 (build)                    Server2 (artifacts + run) │
  learnsphere  ──clone──►│  Git · Java 21 · Maven · Trivy      Nexus  (Docker, :8081)    │
                         │  SonarQube (Docker, :9000)  ──WAR──► Tomcat (service, :8080)  │
                         └───────────────────────────────────────────────────────────────┘
```

**The pipeline you will run by hand**

| # | Stage | Where | Tool | Stops the pipeline when… |
|---|-------|-------|------|--------------------------|
| 1 | Checkout | Server1 | git | the repo or branch can't be cloned |
| 2 | Version | Server1 | mvn versions:set | — |
| 3 | Build & unit tests | Server1 | mvn verify | a test fails |
| 4 | Source & dependency scan | Server1 | trivy fs | a HIGH/CRITICAL CVE or a secret is found |
| 5 | Code quality | Server1 → SonarQube | mvn sonar:sonar | **the Quality Gate fails** |
| 6 | Artifact scan | Server1 | trivy rootfs | the WAR contains a vulnerable library |
| 7 | Publish | Server1 → Nexus | mvn deploy | upload rejected (auth, or the version already exists) |
| 8 | Deploy | Nexus → Tomcat | curl / Tomcat Manager | Tomcat rejects the WAR |
| 9 | Smoke test | anywhere | curl /health | the new version doesn't answer |

**The app:** *LearnSphere* is a small online-course platform: a course catalogue with search,
filters, course details and enrolment. It is a plain Java 21 servlet app packaged as a **WAR**,
with no runtime dependencies. Its footer and its `/health` endpoint show the **version, build
number and Git commit** that is running, so students can see each deployment land.

---

## Contents

0. [Before you start](#0-before-you-start)
1. [Put the code on GitHub](#1-put-the-code-on-github)
2. [SonarQube on Server1](#2-sonarqube-on-server1)
3. [Nexus on Server2](#3-nexus-on-server2)
4. [Prepare Tomcat on Server2](#4-prepare-tomcat-on-server2)
5. [Run the pipeline by hand](#5-run-the-pipeline-by-hand-server1)
6. [Break it on purpose](#6-break-it-on-purpose)
7. [Automate it: one script](#7-automate-it-one-script)
8. [The "aha": this is what Jenkins and GitHub Actions do](#8-the-aha-this-is-what-jenkins-and-github-actions-do)
9. [Troubleshooting](#9-troubleshooting)

Placeholders used throughout. Replace them with your own values:

| Placeholder | Meaning |
|---|---|
| `<SERVER1_PUBLIC_IP>` / `<SERVER2_PUBLIC_IP>` | for your browser |
| `<SERVER1_PRIVATE_IP>` / `<SERVER2_PRIVATE_IP>` | for server-to-server traffic inside the VNet |
| `<TOMCAT_HOME>` | Tomcat's install folder, e.g. `/opt/tomcat` |
| `<your-account>` | your GitHub user or organisation |

---

## 0. Before you start

### 0.1 Check the tools

**Server1**

```bash
git --version
java -version          # must say 21
mvn -v                 # must show Java 21 as the runtime
trivy --version
docker --version && sudo docker ps
```

**Server2**

```bash
docker --version && sudo docker ps
sudo systemctl status tomcat --no-pager      # the service name may differ, e.g. tomcat10
<TOMCAT_HOME>/bin/version.sh                 # must be Tomcat 10.1.x or 11.x
```

> ⚠️ **Two checks that save hours**
> * **Tomcat 10.1 or newer.** The app uses `jakarta.servlet`. Tomcat 9 uses `javax.servlet` and will not run it.
> * **Tomcat must run on Java 21.** The code is compiled for Java 21. If Tomcat starts with Java 17
>   you get `UnsupportedClassVersionError`. Check which Java it uses:
>   `ps -ef | grep [c]atalina` or `sudo systemctl cat tomcat | grep JAVA_HOME`.

### 0.2 Open the ports (Azure NSG)

| Port | On | Allow from | Why |
|---|---|---|---|
| 22 | both | your IP | SSH |
| 9000 | Server1 | your IP | SonarQube UI |
| 8081 | Server2 | your IP **and Server1** | Nexus UI, Maven uploads |
| 8080 | Server2 | your IP **and Server1** | the app, Tomcat Manager |

Servers in the same VNet can usually reach each other already. Use **private IPs** between servers.

Test from Server1 (after Phase 3 and 4 these should answer):

```bash
curl -I http://<SERVER2_PRIVATE_IP>:8081
curl -I http://<SERVER2_PRIVATE_IP>:8080
```

---

## 1. Put the code on GitHub

*Instructor, once.* Create an empty repository `learnsphere` on GitHub (public is simplest for a class) and push this project:

```bash
cd learnsphere
git init -b main
git add .
git commit -m "LearnSphere: initial version"
git remote add origin https://github.com/<your-account>/learnsphere.git
git push -u origin main
```

Students can fork it, so each one has their own repo to push changes to in Phase 6.

**What's in the repo**

```
pom.xml                         build, coverage (JaCoCo), Sonar, Nexus settings
src/main/java/…                 servlet app (model, repository, service, web)
src/main/webapp/                UI: index.html, css/, js/
src/test/java/…                 JUnit tests (≈98% coverage)
scripts/maven-settings.xml      Nexus credentials template for ~/.m2/settings.xml
scripts/deploy-to-tomcat.sh     Server2: deploy or roll back a version from Nexus
scripts/pipeline.sh             Phase 7: the whole pipeline in one script
scripts/pipeline.env.example    settings for pipeline.sh
```

---

## 2. SonarQube on Server1

### 2.1 Kernel settings (SonarQube's Elasticsearch needs them)

```bash
sudo sysctl -w vm.max_map_count=524288
sudo sysctl -w fs.file-max=131072
# Keep them after a reboot
echo -e "vm.max_map_count=524288\nfs.file-max=131072" | sudo tee /etc/sysctl.d/99-sonarqube.conf
```

### 2.2 Run SonarQube on the host network

```bash
sudo docker run -d --name sonarqube \
  --network host \
  --restart unless-stopped \
  -v sonarqube_data:/opt/sonarqube/data \
  -v sonarqube_extensions:/opt/sonarqube/extensions \
  -v sonarqube_logs:/opt/sonarqube/logs \
  sonarqube:community
```

* `--network host` means no `-p` mapping: SonarQube listens on the VM's own port **9000**.
* The named volumes keep projects, settings and tokens when the container is recreated.

Wait until it reports `UP` (1–2 minutes):

```bash
watch -n5 'curl -s http://localhost:9000/api/system/status'
```

### 2.3 First login

Open `http://<SERVER1_PUBLIC_IP>:9000`, log in as **admin / admin**, and set a new password.

### 2.4 Create the project

**Projects → Create project → Local project**
* Display name: `LearnSphere`, Project key: **`learnsphere`** (must match `pom.xml`), Main branch: `main`
* New code: *Use the global setting* → **Create project**

### 2.5 Create a token

**My Account (top-right avatar) → Security → Generate Tokens**
* Name: `pipeline`, Type: **Project Analysis Token**, Project: `LearnSphere` → **Generate**
* Copy it now (`sqp_…`). It is shown only once.

### 2.6 Create a Quality Gate that actually checks this code

> 💡 **Why not the default "Sonar way"?** It checks only *new code*. On a project's first analysis nothing counts
> as new, so the gate always passes. For a lab we want a gate on the **overall code**, so students can
> make it fail on purpose.

**Quality Gates → Create** → name it `LearnSphere Gate` → **Add Condition → On Overall Code**:

| Metric | Operator | Value |
|---|---|---|
| Coverage | is less than | **70** |
| Reliability Rating | is worse than | **A** |
| Security Rating | is worse than | **A** |
| Maintainability Rating | is worse than | **A** |
| Duplicated Lines (%) | is greater than | **3** |

Then attach it: **Projects → LearnSphere → Project Settings → Quality Gate → Always use a specific Quality Gate → LearnSphere Gate**.

---

## 3. Nexus on Server2

### 3.1 Run Nexus on the host network

```bash
sudo docker run -d --name nexus \
  --network host \
  --restart unless-stopped \
  -v nexus-data:/nexus-data \
  sonatype/nexus3
```

Nexus takes **2–4 minutes** to start the first time:

```bash
watch -n5 'curl -s -o /dev/null -w "%{http_code}\n" http://localhost:8081/service/rest/v1/status/writable'   # wait for 200
sudo docker exec nexus cat /nexus-data/admin.password; echo   # the first admin password
```

### 3.2 Setup wizard

Open `http://<SERVER2_PUBLIC_IP>:8081`, **Sign in** as `admin` with that password. The wizard asks you to:

1. Set a new admin password.
2. **Accept the Community Edition EULA.** ⚠️ Current Nexus versions refuse **every** upload
   (HTTP 403, even for admin) until it is accepted.
3. **Disable anonymous access**, so only logged-in users can read or publish artifacts.

### 3.3 A least-privilege user for the pipeline

Pipelines should never use `admin`.

**Settings (⚙) → Security → Roles → Create Role**
* Type: Nexus role, Role ID / Name: `ci-deploy`
* Privileges: `nx-repository-view-maven2-maven-releases-*`, `nx-repository-view-maven2-maven-snapshots-*`

**Security → Users → Create local user**
* ID: `ci-deployer`, a password, status Active, role **`ci-deploy`**

The repositories `maven-releases` and `maven-snapshots` already exist. Browse them at
**Browse → maven-releases** to watch WARs appear later.

> 💡 `maven-releases` has **Deployment policy: Disable redeploy**. A release version, once published,
> can never be overwritten. Remember this for Phase 6.

---

## 4. Prepare Tomcat on Server2

Two of the deployment methods in Phase 5 need nothing here. The **Tomcat Manager** method (5.8 B, and
the Phase 7 script) needs a user and network access.

### 4.1 A deploy-only Tomcat user

Edit `<TOMCAT_HOME>/conf/tomcat-users.xml` and add, inside `<tomcat-users>`:

```xml
<role rolename="manager-script"/>
<user username="ci-deployer" password="CHANGE-ME" roles="manager-script"/>
```

`manager-script` allows the text API (`/manager/text/*`) only. It cannot log in to the HTML Manager UI.

### 4.2 Let Server1 reach the Manager

By default the Manager only accepts requests from localhost. Edit
`<TOMCAT_HOME>/webapps/manager/META-INF/context.xml` and add Server1's private IP to the `allow` regex
(escape the dots):

```xml
<Valve className="org.apache.catalina.valves.RemoteAddrValve"
       allow="127\.\d+\.\d+\.\d+|::1|0:0:0:0:0:0:0:1|10\.0\.0\.4" />
<!--                                               ^^^^^^^^^^ <SERVER1_PRIVATE_IP> -->
```

```bash
sudo systemctl restart tomcat
```

Test **from Server1**:

```bash
curl -u ci-deployer:CHANGE-ME http://<SERVER2_PRIVATE_IP>:8080/manager/text/list
# OK - Listed applications for virtual host [localhost] ...
```

---

## 5. Run the pipeline by hand (Server1)

This is the heart of the lab. Run every command yourself and read the output.

### Stage 1: Checkout

```bash
cd ~
git clone https://github.com/<your-account>/learnsphere.git
cd learnsphere
git log --oneline -3
GIT_COMMIT=$(git rev-parse --short HEAD); echo $GIT_COMMIT
```

### Stage 2: Version

Every build that may reach production needs a **unique, immutable** version.

```bash
BUILD_NUMBER=1                                   # increase this on every run
mvn -q versions:set -DnewVersion=1.0.$BUILD_NUMBER -DgenerateBackupPoms=false
grep -m1 "<version>" pom.xml                     # → 1.0.1  (the first <version> is the project's)
```

> 🧠 Notice you have to remember and bump `BUILD_NUMBER` yourself. Jenkins and GitHub Actions give you one automatically.

### Stage 3: Build & unit tests

```bash
mvn clean verify -Dbuild.number=$BUILD_NUMBER -Dgit.commit=$GIT_COMMIT
```

Look at what it produced:

```bash
ls target/*.war                                  # target/learnsphere.war
ls target/surefire-reports/                      # test results
ls target/site/jacoco/                           # coverage report (jacoco.xml is what Sonar reads)
unzip -p target/learnsphere.war WEB-INF/classes/app.properties   # version, build and commit baked in
```

### Stage 4: Trivy source and dependency scan ("shift left")

```bash
trivy fs --scanners vuln,secret --severity HIGH,CRITICAL --exit-code 1 .
echo "exit code: $?"          # 0 = clean, 1 = findings → a pipeline stops here
```

Trivy reads `pom.xml`, resolves every dependency, and checks them against its CVE database. It also
looks for leaked secrets (keys, tokens) in the files. The first run downloads the database.

### Stage 5: SonarQube analysis and Quality Gate

```bash
export SONAR_TOKEN=sqp_paste_your_token_here
mvn sonar:sonar \
  -Dsonar.host.url=http://localhost:9000 \
  -Dsonar.projectVersion=1.0.$BUILD_NUMBER \
  -Dsonar.qualitygate.wait=true
```

* `-Dsonar.qualitygate.wait=true` is what **stops the pipeline**: Maven waits for SonarQube to compute
  the gate, then ends with `QUALITY GATE STATUS: PASSED` (exit 0) or `FAILED` (BUILD FAILURE, exit 1).
* Open the dashboard: `http://<SERVER1_PUBLIC_IP>:9000/dashboard?id=learnsphere`. Explore Issues, Coverage and the gate.

### Stage 6: Trivy scan of the packaged WAR

```bash
trivy rootfs --scanners vuln --severity HIGH,CRITICAL --exit-code 1 target/learnsphere
```

`target/learnsphere/` is the exploded WAR: exactly the files Tomcat will run, including any JARs in
`WEB-INF/lib`. Stage 4 checks what you *declared*; this stage checks what you *ship*.

### Stage 7: Publish to Nexus

One-time: give Maven the Nexus credentials. The template reads them from environment variables, so no
password is stored in the file:

```bash
mkdir -p ~/.m2
cp scripts/maven-settings.xml ~/.m2/settings.xml
export NEXUS_USER=ci-deployer
export NEXUS_PASSWORD='your-ci-deployer-password'
```

Publish:

```bash
mvn deploy -DskipTests \
  -Dnexus.url=http://<SERVER2_PRIVATE_IP>:8081 \
  -Dbuild.number=$BUILD_NUMBER -Dgit.commit=$GIT_COMMIT
```

Look for `Uploaded to nexus-releases: …/learnsphere-1.0.1.war`, then find it in the Nexus UI under
**Browse → maven-releases → com/learnsphere/learnsphere/1.0.1**.

> 🧠 Why publish at all, when the WAR is right there in `target/`? Nexus is the **single source of truth**:
> what was tested is exactly what gets deployed, any server can fetch it, and every old version stays
> available for rollback.

### Stage 8: Deploy to Tomcat

Deploy **the WAR from Nexus**, not the one in `target/`. Pick one method. Doing A and then B is a good exercise.

**A. Pull from Nexus on Server2** (simplest; teaches what Tomcat's auto-deploy does)

On **Server2**:

```bash
VERSION=1.0.1
TOMCAT_HOME=/opt/tomcat           # adjust
URL=http://localhost:8081/repository/maven-releases/com/learnsphere/learnsphere/$VERSION/learnsphere-$VERSION.war

# 1. download into Tomcat's temp folder
sudo curl -fSL -u ci-deployer:'your-password' -o $TOMCAT_HOME/temp/learnsphere.war "$URL"

# 2. check integrity against the checksum Nexus stored
curl -fsS -u ci-deployer:'your-password' "$URL.sha1"; echo
sha1sum $TOMCAT_HOME/temp/learnsphere.war

# 3. move it into webapps. mv is atomic, so Tomcat never picks up a half-copied file
sudo chown tomcat:tomcat $TOMCAT_HOME/temp/learnsphere.war
sudo mv $TOMCAT_HOME/temp/learnsphere.war $TOMCAT_HOME/webapps/learnsphere.war

# 4. watch Tomcat deploy it
sudo tail -f $TOMCAT_HOME/logs/catalina.out      # "Deployment of web application archive … has finished"
```

The same steps as a reusable script, also used for rollback: `scripts/deploy-to-tomcat.sh` (see Phase 6.4).

**B. Push through the Tomcat Manager API from Server1** (this is how CI tools deploy)

On **Server1**:

```bash
VERSION=1.0.$BUILD_NUMBER
curl -fsS -u "$NEXUS_USER:$NEXUS_PASSWORD" -o /tmp/learnsphere.war \
  http://<SERVER2_PRIVATE_IP>:8081/repository/maven-releases/com/learnsphere/learnsphere/$VERSION/learnsphere-$VERSION.war

curl -fsS -u ci-deployer:'tomcat-password' -T /tmp/learnsphere.war \
  "http://<SERVER2_PRIVATE_IP>:8080/manager/text/deploy?path=/learnsphere&update=true"
# OK - Deployed application at context path [/learnsphere]
```

### Stage 9: Smoke test

```bash
curl -s http://<SERVER2_PRIVATE_IP>:8080/learnsphere/health
# {"status":"UP","app":"LearnSphere","version":"1.0.1","build":"1","commit":"2468fa7","java":"21.0.x"}
```

Open **`http://<SERVER2_PUBLIC_IP>:8080/learnsphere/`** 🎉 The footer shows the same version, build and commit.

Finally, reset the version change so your working copy is clean for the next run:

```bash
git checkout pom.xml
```

---

## 6. Break it on purpose

A pipeline only proves its worth when it **stops** something. Run each lab, watch which stage
fails, then put things back.

### 6.1 The Quality Gate stops untested code

```bash
mvn clean verify -DskipTests            # builds, but no tests means no coverage
mvn sonar:sonar -Dsonar.host.url=http://localhost:9000 -Dsonar.qualitygate.wait=true
# QUALITY GATE STATUS: FAILED  → BUILD FAILURE
```

In SonarQube: *Coverage 0.0% < 70%*. Nothing is published and nothing is deployed.

*Variation:* add a method with a real bug, e.g. `if (title == title)` or a `null` dereference, to
`CourseService.java`, run Stages 3 and 5 again, and see the Reliability Rating fail the gate.

### 6.2 Trivy stops a vulnerable dependency (Log4Shell)

Add this inside `<dependencies>` in `pom.xml`:

```xml
<dependency>
    <groupId>org.apache.logging.log4j</groupId>
    <artifactId>log4j-core</artifactId>
    <version>2.14.1</version>
</dependency>
```

```bash
trivy fs --scanners vuln,secret --severity HIGH,CRITICAL --exit-code 1 .
# CVE-2021-44228  CRITICAL  log4j-core 2.14.1  fixed in 2.15.0 …   → exit code 1
```

Fix it by upgrading to a current `2.x` version, scan again, then remove the dependency.

*Variation:* commit a fake key such as `AWS_SECRET_ACCESS_KEY=…` in a file and watch the **secret** scanner catch it.

### 6.3 Nexus refuses to overwrite a release

Re-run Stage 7 **without** changing `BUILD_NUMBER`:

```
status code: 400, reason phrase: … learnsphere-1.0.1.pom cannot be updated
```

Releases are immutable, which is why every build needs a new version number.

### 6.4 Roll back in 30 seconds

Publish and deploy a couple of versions, then go back to an older one. It is still in Nexus.
On **Server2**:

```bash
export NEXUS_USER=ci-deployer NEXUS_PASSWORD='your-password' TOMCAT_HOME=/opt/tomcat
sudo -E ./scripts/deploy-to-tomcat.sh 1.0.1
# ✓ learnsphere 1.0.1 is live
```

### 6.5 Make a change and ship it

Edit something visible, such as the headline in `src/main/webapp/index.html` or a course in
`CourseRepository.java`. Commit, push, and run Stages 1–9 again with the next `BUILD_NUMBER`. Watch the
footer change.

---

## 7. Automate it: one script

By now everyone is tired of typing the same commands, which is exactly the point.
`scripts/pipeline.sh` runs Stages 1–9 in order, **stops at the first failure**, numbers builds
automatically, clones into a fresh workspace each time, and keeps a log per build.

```bash
cd ~/learnsphere
cp scripts/pipeline.env.example scripts/pipeline.env
nano scripts/pipeline.env            # repo URL, Sonar token, Nexus/Tomcat IPs and passwords
./scripts/pipeline.sh
```

```
▶ Build #3  version 1.0.3  branch main
══════ STAGE: 1. Checkout ══════
══════ STAGE: 2. Set version ══════
══════ STAGE: 3. Build & unit tests ══════
══════ STAGE: 4. Trivy: source & dependency scan ══════
══════ STAGE: 5. SonarQube analysis + Quality Gate ══════
[INFO] QUALITY GATE STATUS: PASSED
══════ STAGE: 6. Trivy: scan the packaged WAR ══════
══════ STAGE: 7. Publish to Nexus ══════
══════ STAGE: 8. Deploy to Tomcat ══════
OK - Deployed application at context path [/learnsphere]
══════ STAGE: 9. Smoke test ══════
✓ BUILD #3 SUCCEEDED: 1.0.3 is live at http://10.0.0.5:8080/learnsphere/  (32s)
```

Run the Phase 6 labs again through the script, and see each one end with
`✗ BUILD #n FAILED in stage "…". Nothing after it ran.`

Where things are kept: `~/ci/build-number`, `~/ci/workspace/build-N/`, `~/ci/logs/build-N.log`.

---

## 8. The "aha": this is what Jenkins and GitHub Actions do

| What you did by hand | In `pipeline.sh` | Jenkins | GitHub Actions |
|---|---|---|---|
| Logged in to Server1 | runs on Server1 | **agent / node** | **runner** (`runs-on`) |
| Bumped `BUILD_NUMBER` yourself | `~/ci/build-number` | `$BUILD_NUMBER` | `${{ github.run_number }}` |
| `git clone` | stage 1 | `checkout scm` | `actions/checkout` |
| `mvn verify` | stage 3 | `sh 'mvn verify'` | `run: mvn verify` |
| `trivy fs` | stage 4 | `sh 'trivy fs …'` | `aquasecurity/trivy-action` |
| `mvn sonar:sonar … qualitygate.wait` | stage 5 | `withSonarQubeEnv` + `waitForQualityGate` | `sonarqube-scan-action` + quality-gate action |
| `mvn deploy` to Nexus | stage 7 | `sh 'mvn deploy'` | `run: mvn deploy` |
| `curl` to Tomcat Manager | stage 8 | `sh 'curl …'` / deploy plugin | `run: curl …` |
| Passwords in `export` / `pipeline.env` | `pipeline.env` | **Credentials store** | **Secrets** (`${{ secrets.X }}`) |
| You typed `./pipeline.sh` | manual | **webhook trigger** on push | `on: push` |
| Scrolling your terminal | `~/ci/logs/` | build console & history | workflow run logs |
| "It stopped at stage 5" | `set -e` + trap | failed stage turns red | failed step, job stops |

The same pipeline as a `Jenkinsfile`, for comparison:

```groovy
pipeline {
  agent any
  environment { VERSION = "1.0.${BUILD_NUMBER}" }
  stages {
    stage('Version')       { steps { sh 'mvn -q versions:set -DnewVersion=$VERSION -DgenerateBackupPoms=false' } }
    stage('Build & test')  { steps { sh 'mvn clean verify' } }
    stage('Trivy fs')      { steps { sh 'trivy fs --scanners vuln,secret --severity HIGH,CRITICAL --exit-code 1 .' } }
    stage('SonarQube')     { steps { withSonarQubeEnv('sonar') { sh 'mvn sonar:sonar -Dsonar.qualitygate.wait=true' } } }
    stage('Trivy WAR')     { steps { sh 'trivy rootfs --scanners vuln --severity HIGH,CRITICAL --exit-code 1 target/learnsphere' } }
    stage('Publish')       { steps { sh 'mvn deploy -DskipTests -Dnexus.url=$NEXUS_URL' } }
    stage('Deploy')        { steps {
      sh 'curl -fsS -u $NEXUS_CREDS -o app.war "$NEXUS_URL/repository/maven-releases/com/learnsphere/learnsphere/$VERSION/learnsphere-$VERSION.war"'
      sh 'curl -fsS -u $TOMCAT_CREDS -T app.war "$TOMCAT_URL/manager/text/deploy?path=/learnsphere&update=true"'
    } }
  }
}
```

Every line is a command the students already ran. The tool adds the trigger, the agent, the
credentials store, the build history and the UI. It does not add the steps.

---

## 9. Troubleshooting

| Symptom | Cause and fix |
|---|---|
| SonarQube container exits; logs mention `max virtual memory areas vm.max_map_count` | Run step 2.1, then `sudo docker start sonarqube` |
| `mvn sonar:sonar` → `Not authorized` / 401 | `SONAR_TOKEN` not exported in this shell, or the token was revoked |
| Gate passes even with 0% coverage | The project still uses *Sonar way* (new code only). Attach `LearnSphere Gate` (2.6) |
| Coverage shows 0% even with tests | Run `mvn verify` (not just `package`) **before** `sonar:sonar`, so `target/site/jacoco/jacoco.xml` exists |
| `mvn deploy` → **401** | `~/.m2/settings.xml` missing, or `NEXUS_USER`/`NEXUS_PASSWORD` not exported in this shell |
| `mvn deploy` → **403** for every user, even admin | The Nexus Community **EULA hasn't been accepted** (3.2). Otherwise the user's role lacks the repository privileges |
| `mvn deploy` → **400 … cannot be updated** | That release version already exists. Bump `BUILD_NUMBER` |
| `mvn deploy` → `Connection refused` | Wrong IP, Nexus still starting, or NSG blocks 8081 from Server1 |
| `URL …CHANGE-ME-SERVER2-IP…` in an error | You forgot `-Dnexus.url=http://<SERVER2_PRIVATE_IP>:8081` |
| Tomcat Manager → **403 Access Denied** | User lacks `manager-script`, or Server1's IP is not in the `RemoteAddrValve` (4.2). Restart Tomcat after edits |
| App returns 404 at `/learnsphere/` | Check `catalina.out`. Usually `UnsupportedClassVersionError` (Tomcat isn't on Java 21) or `ClassNotFoundException: javax.servlet…` / app ignored (Tomcat 9) |
| Page loads but shows "Could not load courses" | The API failed. Try `curl …/learnsphere/api/courses` and check `catalina.out` |
| Trivy is slow or fails on first run | It downloads its vulnerability DB. Server1 needs outbound internet (`mirror.gcr.io`, `ghcr.io`) |

**Useful commands**

```bash
sudo docker logs -f sonarqube           # Server1
sudo docker logs -f nexus               # Server2
sudo tail -f <TOMCAT_HOME>/logs/catalina.out
sudo systemctl restart tomcat
curl -s localhost:9000/api/system/status
```
