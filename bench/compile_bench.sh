#!/usr/bin/env bash
# Compile-time benchmark: VTP vs the same records written by hand vs MapStruct.
# Not part of ./mvnw verify. See bench/README.md for the method and the caveats.
#
#   ./mvnw -q install -DskipTests      # builds the processor jars first
#   bench/compile_bench.sh             # RUNS=5 by default, results in bench/target/compile-results.md
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
WORK="${BENCH_WORK:-$ROOT/bench/target}"
RUNS="${RUNS:-5}"
ENTITIES="${ENTITIES:-50}"
PER_ENTITY="${PER_ENTITY:-4}"
M2="${M2_REPO:-$HOME/.m2/repository}"
ANN="$ROOT/vtp-annotations/target/vtp-annotations-1.0.0.jar"
PROC="$ROOT/vtp-processor/target/vtp-processor-1.0.0.jar"
MS="$M2/org/mapstruct/mapstruct/1.6.3/mapstruct-1.6.3.jar"
MSP="$M2/org/mapstruct/mapstruct-processor/1.6.3/mapstruct-processor-1.6.3.jar"
# same, modest JVM settings for every javac run (shared, low-RAM machine)
LOAD_BEFORE="$(cut -d" " -f1-3 /proc/loadavg)"
JAVAC=(javac -J-Xmx512m -J-XX:+UseSerialGC -encoding UTF-8 -nowarn)

for jar in "$ANN" "$PROC"; do
  [[ -f "$jar" ]] || { echo "missing $jar: run ./mvnw -q install -DskipTests first" >&2; exit 1; }
done
HAVE_MS=1
if [[ ! -f "$MS" || ! -f "$MSP" ]]; then
  echo "MapStruct 1.6.3 not in $M2: skipping it (mvn dependency:get -Dartifact=org.mapstruct:mapstruct-processor:1.6.3)" >&2
  HAVE_MS=0
fi

rm -rf "$WORK" && mkdir -p "$WORK"
python3 "$ROOT/bench/gen_synthetic.py" "$WORK/src-gen" "$ENTITIES" "$PER_ENTITY" >/dev/null
VTP_SRC="$WORK/src-gen/vtp/src"
MS_SRC="$WORK/src-gen/mapstruct/src"
HAND_SRC="$WORK/src-gen/handwritten/src"

# file lists as arrays: the checkout path may contain spaces
sources() { mapfile -t SRCS < <(find "$1" -name '*.java' | sort); }

# --- the hand-written variant is exactly the code VTP generates, compiled without any processor
mkdir -p "$WORK/capture/out" "$WORK/capture/gen"
sources "$VTP_SRC"
"${JAVAC[@]}" -d "$WORK/capture/out" -s "$WORK/capture/gen" -cp "$ANN" -processorpath "$PROC" "${SRCS[@]}" 2>/dev/null
mkdir -p "$(dirname "$HAND_SRC")" && cp -r "$VTP_SRC" "$HAND_SRC"
cp "$WORK"/capture/gen/bench/domain/*.java "$HAND_SRC/bench/domain/"
GENERATED=$(find "$WORK/capture/gen" -name '*.java' | wc -l)
# --- lower bound: a processor that only writes those same records back (bench/replay)
mkdir -p "$WORK/replay"
"${JAVAC[@]}" -d "$WORK/replay" "$ROOT/bench/replay/ReplayProcessor.java"

compile_cmd() { # variant out [extra classpath] -> CMD array
  local variant=$1 out=$2 cp=${3:-}
  case $variant in
    vtp)         CMD=("${JAVAC[@]}" -d "$out" -cp "$ANN${cp:+:$cp}" -processorpath "$PROC") ;;
    handwritten) CMD=("${JAVAC[@]}" -d "$out" -cp "$ANN${cp:+:$cp}" -proc:none) ;;
    mapstruct)   CMD=("${JAVAC[@]}" -d "$out" -cp "$MS${cp:+:$cp}" -processorpath "$MSP") ;;
    replay)      CMD=("${JAVAC[@]}" -d "$out" -cp "$ANN${cp:+:$cp}" -processorpath "$WORK/replay" -processor ReplayProcessor
                      "-Areplay.dir=$WORK/capture/gen") ;;
  esac
}

# run_once <label> <record:0|1> <out-dir> <command...>: one timed javac run, appended to the
# label's samples when record=1. Variants are interleaved run by run (see below) so that load
# from other processes spreads evenly over them.
declare -A WALL CPU RSS
run_once() {
  local label=$1 record=$2 out=$3; shift 3
  rm -rf "$out" && mkdir -p "$out"
  [[ -n "${PREPARE:-}" ]] && eval "$PREPARE"
  /usr/bin/time -f "%e %U %S %M" -o "$WORK/time.txt" "$@" >/dev/null 2>"$WORK/javac.err" \
    || { echo "compilation failed for $label" >&2; cat "$WORK/javac.err" >&2; exit 1; }
  ((record)) || return 0
  read -r wall user sys maxrss <"$WORK/time.txt"
  WALL[$label]+="$wall "; CPU[$label]+="$(echo "$user + $sys" | bc) "; RSS[$label]+="$maxrss "
}
declare -A RESULT
summarise() {
  local label=$1
  RESULT[$label]="$(median ${WALL[$label]}) $(median ${CPU[$label]}) $(($(median ${RSS[$label]} | cut -d. -f1) / 1024)) $(minmax ${WALL[$label]}) $(minmax ${CPU[$label]})"
  echo "  $label: ${RESULT[$label]}" >&2
}
median() { printf '%s\n' "$@" | sort -g | awk '{a[NR]=$1} END {print (NR % 2) ? a[(NR + 1) / 2] : (a[NR / 2] + a[NR / 2 + 1]) / 2}'; }
minmax() { printf '%s\n' "$@" | sort -g | awk 'NR==1{min=$1} {max=$1} END {print min "-" max}'; }
# measure <label> <out-dir> <command...>: one warm-up then RUNS runs of a single build
measure() {
  local label=$1; shift
  for ((i = 0; i <= RUNS; i++)); do run_once "$label" $((i > 0)) "$@"; done
  summarise "$label"
}

echo "full builds ($ENTITIES entities, $((ENTITIES * PER_ENTITY)) projections, $RUNS runs + 1 warm-up)" >&2
VARIANTS=(vtp handwritten replay); ((HAVE_MS)) && VARIANTS+=(mapstruct)
for ((i = 0; i <= RUNS; i++)); do # run 0 is the warm-up of every variant
  for v in "${VARIANTS[@]}"; do
    case $v in vtp | replay) src=$VTP_SRC;; handwritten) src=$HAND_SRC;; mapstruct) src=$MS_SRC;; esac
    compile_cmd $v "$WORK/out/$v"; sources "$src"
    run_once $v $((i > 0)) "$WORK/out/$v" "${CMD[@]}" "${SRCS[@]}"
  done
done
for v in "${VARIANTS[@]}"; do summarise $v; done

# --- incremental: one field added to Article07 (entity + getter + setter)
echo "after adding one field to Article07" >&2
for v in vtp handwritten mapstruct; do
  [[ $v == mapstruct && $HAVE_MS == 0 ]] && continue
  case $v in vtp) src=$VTP_SRC;; handwritten) src=$HAND_SRC;; mapstruct) src=$MS_SRC;; esac
  edited="$WORK/edited/$v"
  rm -rf "$edited" && mkdir -p "$(dirname "$edited")" && cp -r "$src" "$edited"
  cp "$WORK/src-gen/edit/$([[ $v == mapstruct ]] && echo mapstruct || echo vtp)/Article07.java" "$edited/bench/domain/Article07.java"
  # full module rebuild: what Maven always does, and what Gradle does for a non-incremental processor
  compile_cmd $v "$WORK/out/$v-full"; sources "$edited"
  measure "$v-full" "$WORK/out/$v-full" "${CMD[@]}" "${SRCS[@]}"
  # minimal rebuild into the previous output (what an incremental build would recompile)
  base="$WORK/out/$v-base"
  rm -rf "$base" && mkdir -p "$base"
  compile_cmd $v "$base"; sources "$src"
  "${CMD[@]}" "${SRCS[@]}" >/dev/null 2>&1
  files=("$edited/bench/domain/Article07.java" "$edited/bench/service/Article07Service.java")
  if [[ $v == handwritten || $v == mapstruct ]]; then
    mapfile -t -O 2 files < <(find "$edited/bench/domain" -name 'DTOArticle07*.java' -o -name 'Article07Mapper.java')
  fi
  compile_cmd $v "$WORK/out/$v-inc" "$WORK/out/$v-inc"
  # like Maven, drop the stale generated records of the recompiled entity (javac 21 crashes
  # when a processor regenerates a record whose class file is on the classpath: JDK-8337745)
  stale=""; [[ $v == vtp ]] && stale=" && rm -f \"\$WORK/out/$v-inc\"/bench/domain/DTOArticle07*.class"
  PREPARE="rm -rf \"\$WORK/out/$v-inc\" && cp -r \"\$WORK/out/$v-base\" \"\$WORK/out/$v-inc\"$stale" \
    measure "$v-inc" "$WORK/out/$v-inc" "${CMD[@]}" "${files[@]}"
done

{
  echo "# Compile benchmark ($(date -u +%Y-%m-%dT%H:%MZ))"
  echo
  echo "Machine: $(nproc) CPUs, $(awk '/MemTotal/ {printf "%.1f GiB", $2 / 1048576}' /proc/meminfo) RAM, load average before run: $LOAD_BEFORE"
  echo "javac: $(javac -version 2>&1), flags: -J-Xmx512m -J-XX:+UseSerialGC"
  echo "Code base: $ENTITIES entities x 10 fields, $((ENTITIES * PER_ENTITY)) projections ($GENERATED generated records), $RUNS runs + 1 warm-up, medians"
  echo
  echo "| Build | Wall median (s) | CPU user+sys median (s) | Peak RSS median (MiB) | Wall min-max (s) | CPU min-max (s) |"
  echo "|---|---|---|---|---|---|"
  for k in vtp handwritten replay mapstruct vtp-full handwritten-full mapstruct-full vtp-inc handwritten-inc mapstruct-inc; do
    [[ -n "${RESULT[$k]:-}" ]] || continue
    read -r w c r mm cm <<<"${RESULT[$k]}"
    echo "| $k | $w | $c | $r | $mm | $cm |"
  done
} | tee "$WORK/compile-results.md"
