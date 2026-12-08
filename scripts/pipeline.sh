#!/usr/bin/env bash
# =============================================================================
#  LearnSphere: the whole CI/CD pipeline as one shell script (run on Server1).
#
#  Every stage is a command you already ran by hand in the lab guide. A Jenkins
#  or GitHub Actions pipeline does the same thing: it numbers the build, checks
#  out the code, runs each stage in order, and stops at the first failure.
#
#  Usage:   ./scripts/pipeline.sh            (reads scripts/pipeline.env)
# =============================================================================
set -Eeuo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ENV_FILE="${ENV_FILE:-$SCRIPT_DIR/pipeline.env}"
[[ -f "$ENV_FILE" ]] || { echo "Missing $ENV_FILE (copy pipeline.env.example)"; exit 1; }
# shellcheck disable=SC1090
source "$ENV_FILE"
export NEXUS_USER NEXUS_PASSWORD SONAR_TOKEN   # read by ~/.m2/settings.xml and the Sonar scanner

APP=learnsphere
GROUP_PATH=com/learnsphere
CI_HOME="${CI_HOME:-$HOME/ci}"

# --- Build number: Jenkins keeps a counter per job; so do we ------------------
mkdir -p "$CI_HOME"
BUILD_NUMBER=$(( $(cat "$CI_HOME/build-number" 2>/dev/null || echo 0) + 1 ))
echo "$BUILD_NUMBER" > "$CI_HOME/build-number"
VERSION="1.0.${BUILD_NUMBER}"
WORKSPACE="$CI_HOME/workspace/build-${BUILD_NUMBER}"
LOG="$CI_HOME/logs/build-${BUILD_NUMBER}.log"
mkdir -p "$(dirname "$LOG")"
exec > >(tee -a "$LOG") 2>&1

CURRENT_STAGE="init"
START=$(date +%s)
stage() {
  CURRENT_STAGE="$1"
  printf '\n\033[1;35m══════ STAGE: %s ══════\033[0m  (%ss)\n' "$1" "$(( $(date +%s) - START ))"
}
on_error() {
  printf '\n\033[1;31m✗ BUILD #%s FAILED in stage "%s". Nothing after it ran.\033[0m\n' "$BUILD_NUMBER" "$CURRENT_STAGE"
  printf 'Log: %s\n' "$LOG"
}
trap on_error ERR

echo "▶ Build #${BUILD_NUMBER}  version ${VERSION}  branch ${GIT_BRANCH}"

# -----------------------------------------------------------------------------
stage "1. Checkout"
git clone --depth 1 --branch "$GIT_BRANCH" "$GIT_REPO_URL" "$WORKSPACE"
cd "$WORKSPACE"
GIT_COMMIT=$(git rev-parse --short HEAD)
echo "Commit: $GIT_COMMIT  $(git log -1 --pretty=%s)"

# -----------------------------------------------------------------------------
stage "2. Set version"
mvn -B -q versions:set -DnewVersion="$VERSION" -DgenerateBackupPoms=false
echo "pom.xml version is now $VERSION"

# -----------------------------------------------------------------------------
stage "3. Build & unit tests"
mvn -B clean verify -Dbuild.number="$BUILD_NUMBER" -Dgit.commit="$GIT_COMMIT"

# -----------------------------------------------------------------------------
stage "4. Trivy: source & dependency scan"
trivy fs --scanners vuln,secret --severity "$TRIVY_SEVERITY" --exit-code 1 --no-progress .

# -----------------------------------------------------------------------------
stage "5. SonarQube analysis + Quality Gate"
# sonar.qualitygate.wait=true makes Maven wait for the gate result and FAIL if it fails.
mvn -B sonar:sonar \
  -Dsonar.host.url="$SONAR_HOST_URL" \
  -Dsonar.projectVersion="$VERSION" \
  -Dsonar.qualitygate.wait=true \
  -Dsonar.qualitygate.timeout=300

# -----------------------------------------------------------------------------
stage "6. Trivy: scan the packaged WAR"
# target/learnsphere/ is the exploded WAR: exactly what will run on Tomcat
trivy rootfs --scanners vuln --severity "$TRIVY_SEVERITY" --exit-code 1 --no-progress "target/$APP"

# -----------------------------------------------------------------------------
stage "7. Publish to Nexus"
mvn -B deploy -DskipTests -Dnexus.url="$NEXUS_URL" \
  -Dbuild.number="$BUILD_NUMBER" -Dgit.commit="$GIT_COMMIT"
ARTIFACT_URL="$NEXUS_URL/repository/maven-releases/$GROUP_PATH/$APP/$VERSION/$APP-$VERSION.war"
echo "Published: $ARTIFACT_URL"

# -----------------------------------------------------------------------------
stage "8. Deploy to Tomcat"
if [[ "$DEPLOY_MODE" == "manager" ]]; then
  # Deploy exactly what is in Nexus, not what happens to be in target/
  curl -fsS -u "$NEXUS_USER:$NEXUS_PASSWORD" -o "/tmp/$APP-$VERSION.war" "$ARTIFACT_URL"
  curl -fsS -u "$TOMCAT_USER:$TOMCAT_PASSWORD" -T "/tmp/$APP-$VERSION.war" \
    "$TOMCAT_URL/manager/text/deploy?path=/$APP&update=true" | tee /tmp/deploy-result.txt
  grep -q '^OK' /tmp/deploy-result.txt
  rm -f "/tmp/$APP-$VERSION.war"
else
  echo "DEPLOY_MODE=$DEPLOY_MODE. On Server2 run:"
  echo "  sudo -E ./scripts/deploy-to-tomcat.sh $VERSION"
  trap - ERR
  printf '\n\033[1;32m✓ Build #%s published %s to Nexus.\033[0m\n' "$BUILD_NUMBER" "$VERSION"
  exit 0
fi

# -----------------------------------------------------------------------------
stage "9. Smoke test"
for _ in $(seq 1 30); do
  if curl -fsS "$TOMCAT_URL/$APP/health" 2>/dev/null | grep -q "\"version\":\"$VERSION\""; then
    curl -fsS "$TOMCAT_URL/$APP/health"; echo
    printf '\n\033[1;32m✓ BUILD #%s SUCCEEDED: %s is live at %s/%s/\033[0m  (%ss)\n' \
      "$BUILD_NUMBER" "$VERSION" "$TOMCAT_URL" "$APP" "$(( $(date +%s) - START ))"
    exit 0
  fi
  sleep 2
done
echo "Tomcat did not report version $VERSION within 60 seconds"
false
