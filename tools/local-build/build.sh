#!/usr/bin/env bash
# Local build of the Skywars plugin jar, for when `mvn package` cannot run because the upstream gcnt Maven
# repository (nexuslite.gcnt.net) is unreachable.
#
# - Core module: compiled from this repository's sources (javac --release 8) against public dependencies,
#   downloaded on first run into the work directory
# - NMS v1_* handlers + SlimeWorldManager implementations: copied from a previously built Skywars jar (BASE_JAR),
#   because compiling them needs the CraftBukkit server jars that only exist on the gcnt repository
# - A link check must report 0 problems, otherwise no jar is produced
#
# Requirements: Git Bash (Windows) or bash, JDK 21 (javac/jar/javap), Python 3, curl, a ~/.m2 with spigot-api
# 1.12.2, PlaceholderAPI 2.11.6, VaultAPI 1.7, jsr305 1.3.9, jetbrains annotations 22.0.0 (any earlier Maven
# attempt downloads these).
#
# Environment variables (all optional except BASE_JAR and PWI_JAR):
#   JAVA21_HOME  JDK 21 home                                 (default: from PATH)
#   M2_REPO      local Maven repository                      (default: ~/.m2/repository)
#   BASE_JAR     Skywars jar to take the NMS handlers from   (default: ~/.m2 skywarsreloaded 5.6.33-1.21.11 jar)
#   PWI_JAR      jar containing PerWorldInventory classes   (me/ebonjaeger/perworldinventory/**), e.g. PWI itself
#                or an old Skywars build that shaded it
#   WORK_DIR     scratch directory                           (default: <repo>/target/local-build)
#   OUT_JAR      output jar                                  (default: <repo>/target/SWR-<version>.jar)
#   CENTRAL      Maven Central mirror                        (default: https://maven.aliyun.com/repository/public)
set -euo pipefail

HERE="$(cd "$(dirname "$0")" && pwd)"
REPO="$(cd "$HERE/../.." && pwd)"

# Native Windows tools (javac, jar, python) do not understand Git Bash paths like /c/Users/...;
# convert every path handed to them. No-op outside Windows bash environments.
native() { if command -v cygpath >/dev/null 2>&1; then cygpath -m "$1"; else echo "$1"; fi; }

if [ -n "${JAVA21_HOME:-}" ]; then BIN="$JAVA21_HOME/bin/"; else BIN=""; fi
JAVAC="${BIN}javac"; JAR="${BIN}jar"; JAVAP="${BIN}javap"
M2="${M2_REPO:-$HOME/.m2/repository}"
VERSION="$(grep -m1 -oE '<revision>[^<]+' "$REPO/pom.xml" | sed 's/<revision>//')"
BASE_JAR="${BASE_JAR:-$M2/com/walrusone/skywarsreloaded/5.6.33-1.21.11/skywarsreloaded-5.6.33-1.21.11.jar}"
WORK="${WORK_DIR:-$REPO/target/local-build}"
OUT="${OUT_JAR:-$REPO/target/SWR-$VERSION.jar}"
CENTRAL="${CENTRAL:-https://maven.aliyun.com/repository/public}"

[ -f "$BASE_JAR" ] || { echo "BASE_JAR not found: $BASE_JAR"; exit 1; }
[ -n "${PWI_JAR:-}" ] && [ -f "$PWI_JAR" ] || { echo "Set PWI_JAR to a jar containing the PerWorldInventory classes"; exit 1; }

mkdir -p "$WORK" "$(dirname "$OUT")"
HERE="$(native "$HERE")"; REPO="$(native "$REPO")"; M2="$(native "$M2")"
BASE_JAR="$(native "$BASE_JAR")"; PWI_JAR="$(native "$PWI_JAR")"; WORK="$(native "$WORK")"; OUT="$(native "$OUT")"
CORE="$REPO/SkyWarsReloadedCore"
D="$WORK/deps"
mkdir -p "$D"

get() { # file url
  [ -s "$D/$1" ] && return 0
  curl -s -f -m 120 -o "$D/$1" "$2" || { echo "download failed: $1 ($2)"; exit 1; }
  echo "downloaded $1"
}
get hd-api-2.4.0.jar "https://repo.codemc.io/repository/maven-public/com/gmail/filoghost/holographicdisplays/holographicdisplays-api/2.4.0/holographicdisplays-api-2.4.0.jar"
get json-smart-1.3.3.jar "$CENTRAL/net/minidev/json-smart/1.3.3/json-smart-1.3.3.jar"
get worldedit-core.jar "https://maven.enginehub.org/repo/com/sk89q/worldedit/worldedit-core/7.2.14/worldedit-core-7.2.14.jar"
get worldedit-bukkit.jar "https://maven.enginehub.org/repo/com/sk89q/worldedit/worldedit-bukkit/7.2.14/worldedit-bukkit-7.2.14.jar"
get paf-spigot-api.jar "https://simonsator.de/repo/de/simonsator/spigot-party-api-for-party-and-friends/1.0.4-RELEASE/spigot-party-api-for-party-and-friends-1.0.4-RELEASE.jar"
get paf-bungee.jar "https://simonsator.de/repo/de/simonsator/BungeecordPartyAndFriends/1.0.90/BungeecordPartyAndFriends-1.0.90.jar"

# PerWorldInventory is not on a reachable public repository
if [ ! -d "$D/pwi/me" ]; then
  python -I -c "import zipfile,sys; z=zipfile.ZipFile(sys.argv[1]); n=[x for x in z.namelist() if x.startswith('me/ebonjaeger/')]; z.extractall(sys.argv[2], n); print('PWI classes:', len(n))" "$PWI_JAR" "$D/pwi"
fi

API="$M2/org/spigotmc/spigot-api/1.12.2-R0.1-SNAPSHOT/spigot-api-1.12.2-R0.1-SNAPSHOT-shaded.jar"
[ -f "$API" ] || API="$M2/org/spigotmc/spigot-api/1.12.2-R0.1-SNAPSHOT/spigot-api-1.12.2-R0.1-SNAPSHOT.jar"

# Compile-only stubs for the Skywars-Extension (only published on the gcnt repository); never packaged
rm -rf "$WORK/stubcls"; mkdir -p "$WORK/stubcls"
"$JAVAC" -nowarn --release 8 -cp "$API" -d "$WORK/stubcls" $(find "$HERE/stubs" -name "*.java")

# Base jar (NMS handlers)
rm -rf "$WORK/basejar"; mkdir -p "$WORK/basejar"
(cd "$WORK/basejar" && "$JAR" xf "$BASE_JAR")

# Compile the whole core module
SEP=":"; case "$(uname -s)" in MINGW*|MSYS*|CYGWIN*) SEP=";";; esac
CP="$API${SEP}$M2/me/clip/placeholderapi/2.11.6/placeholderapi-2.11.6.jar${SEP}$M2/net/milkbowl/vault/VaultAPI/1.7/VaultAPI-1.7.jar${SEP}$M2/com/google/code/findbugs/jsr305/1.3.9/jsr305-1.3.9.jar${SEP}$M2/org/jetbrains/annotations/22.0.0/annotations-22.0.0.jar"
CP="$CP${SEP}$D/hd-api-2.4.0.jar${SEP}$D/json-smart-1.3.3.jar${SEP}$D/worldedit-core.jar${SEP}$D/worldedit-bukkit.jar${SEP}$D/paf-spigot-api.jar${SEP}$D/paf-bungee.jar${SEP}$D/pwi${SEP}$WORK/stubcls"
(cd "$CORE" && find src/main/java -name "*.java") > "$WORK/allsrc.txt"
rm -rf "$WORK/corecls"; mkdir -p "$WORK/corecls"
(cd "$CORE" && "$JAVAC" -J-Duser.language=en -nowarn -encoding UTF-8 --release 8 -Xmaxerrs 1000 -cp "$CP" -d "$WORK/corecls" @"$WORK/allsrc.txt")
echo "core classes: $(find "$WORK/corecls" -name '*.class' | wc -l)"

# Assemble: core + NMS handlers + slime implementations + resources
B="$WORK/basejar/com/walrusone/skywarsreloaded"
F="$WORK/final"
rm -rf "$F"; mkdir -p "$F/com/walrusone/skywarsreloaded/nms"
cp -r "$WORK/corecls/." "$F/"
for d in "$B"/nms/v1_*; do cp -r "$d" "$F/com/walrusone/skywarsreloaded/nms/"; done
for c in ASPWorldManagerImpl ASWMWorldManagerImpl CommonSWMWorldManager LegacySWMWorldManager; do
  cp "$B/managers/worlds/$c"*.class "$F/com/walrusone/skywarsreloaded/managers/worlds/" 2>/dev/null || true
done
cp -r "$CORE/src/main/resources/." "$F/"
sed "s/\${revision}/$VERSION/" "$CORE/src/main/resources/plugin.yml" > "$F/plugin.yml"

# Link check must pass
python -I "$HERE/linkcheck.py" "${BIN}javap" "$F" "$WORK/linkcheck.txt"
if ! grep -q "^unresolved members / unimplemented methods (0):" "$WORK/linkcheck.txt" || ! grep -q "^missing own types (0):" "$WORK/linkcheck.txt"; then
  echo "LINK CHECK FAILED, see $WORK/linkcheck.txt"; exit 1
fi

rm -f "$OUT"
(cd "$F" && "$JAR" cf "$OUT" .)
ls -la "$OUT"
