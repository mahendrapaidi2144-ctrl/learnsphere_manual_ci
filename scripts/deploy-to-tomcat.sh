#!/usr/bin/env bash
# =============================================================================
#  Run on Server2. Pulls one version of LearnSphere from Nexus and deploys it to
#  the local Tomcat. Use it for the first deployment, and to roll back:
#
#     sudo -E ./deploy-to-tomcat.sh 1.0.7      # deploy (or roll back to) 1.0.7
#
#  Environment (export before running, or edit the defaults below):
#     NEXUS_URL  NEXUS_USER  NEXUS_PASSWORD  TOMCAT_HOME  TOMCAT_OWNER
# =============================================================================
set -Eeuo pipefail

VERSION="${1:?Usage: $0 <version>   e.g. $0 1.0.7}"
APP=learnsphere
NEXUS_URL="${NEXUS_URL:-http://localhost:8081}"
NEXUS_USER="${NEXUS_USER:?export NEXUS_USER first}"
NEXUS_PASSWORD="${NEXUS_PASSWORD:?export NEXUS_PASSWORD first}"
TOMCAT_HOME="${TOMCAT_HOME:-/opt/tomcat}"
TOMCAT_OWNER="${TOMCAT_OWNER:-tomcat}"

URL="$NEXUS_URL/repository/maven-releases/com/learnsphere/$APP/$VERSION/$APP-$VERSION.war"
TMP="$TOMCAT_HOME/temp/$APP-$VERSION.war"

echo "→ Downloading $URL"
curl -fsS -u "$NEXUS_USER:$NEXUS_PASSWORD" -o "$TMP" "$URL"

echo "→ Verifying checksum against Nexus"
EXPECTED=$(curl -fsS -u "$NEXUS_USER:$NEXUS_PASSWORD" "$URL.sha1" | cut -d' ' -f1)
ACTUAL=$(sha1sum "$TMP" | cut -d' ' -f1)
[[ "$EXPECTED" == "$ACTUAL" ]] || { echo "Checksum mismatch!"; rm -f "$TMP"; exit 1; }

echo "→ Deploying to $TOMCAT_HOME/webapps/$APP.war"
chown "$TOMCAT_OWNER:$TOMCAT_OWNER" "$TMP"
# mv on the same filesystem is atomic, so Tomcat never sees a half-copied file
mv -f "$TMP" "$TOMCAT_HOME/webapps/$APP.war"

echo "→ Waiting for Tomcat to start version $VERSION"
for _ in $(seq 1 30); do
  if curl -fsS "http://localhost:8080/$APP/health" 2>/dev/null | grep -q "\"version\":\"$VERSION\""; then
    curl -fsS "http://localhost:8080/$APP/health"; echo
    echo "✓ $APP $VERSION is live: http://<SERVER2_PUBLIC_IP>:8080/$APP/"
    exit 0
  fi
  sleep 2
done
echo "✗ Version $VERSION did not come up. Check: sudo tail -n 100 $TOMCAT_HOME/logs/catalina.out"
exit 1
